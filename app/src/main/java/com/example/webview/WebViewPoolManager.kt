package com.example.webview

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.data.model.AiProviderEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URI
import kotlin.coroutines.resume

class WebViewPoolManager(private val appContext: Context) {

    private var maxPoolSize: Int = 5
    private val pool = LinkedHashMap<String, WebView>(8, 0.75f, true)
    private val desktopStates = mutableMapOf<String, Boolean>()
    private val loadedUrls = mutableMapOf<String, String>()

    var onFileChooserRequested: ((ValueCallback<Array<Uri>>?, WebChromeClient.FileChooserParams?) -> Boolean)? = null
    var onPageTitleOrProgress: ((providerId: String, progress: Int, url: String) -> Unit)? = null

    private val desktopUserAgent =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private fun buildCleanMobileUserAgent(rawUa: String): String {
        return rawUa
            .replace("; wv", "")
            .replace(Regex("Version/\\d+\\.\\d+\\s?"), "")
            .trim()
    }

    fun updateMaxPoolSize(max: Int) {
        maxPoolSize = max.coerceIn(3, 8)
        evictIfNeeded()
    }

    private fun evictIfNeeded() {
        val iterator = pool.entries.iterator()
        while (pool.size > maxPoolSize && iterator.hasNext()) {
            val entry = iterator.next()
            val wv = entry.value
            // Only evict detached WebViews so we never yank a visible one
            if (wv.parent == null) {
                iterator.remove()
                desktopStates.remove(entry.key)
                loadedUrls.remove(entry.key)
                wv.stopLoading()
                wv.destroy()
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun getOrCreate(provider: AiProviderEntity): WebView {
        val existing = pool[provider.id]
        if (existing != null) {
            val prevDesktop = desktopStates[provider.id] ?: false
            if (prevDesktop != provider.desktopSite) {
                applyUserAgent(existing, provider.desktopSite)
                desktopStates[provider.id] = provider.desktopSite
                existing.reload()
            }
            return existing
        }

        val webView = WebView(appContext).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                javaScriptCanOpenWindowsAutomatically = true
                setSupportMultipleWindows(false)
                loadWithOverviewMode = true
                useWideViewPort = true
                builtInZoomControls = true
                displayZoomControls = false
                mediaPlaybackRequiresUserGesture = false
                cacheMode = WebSettings.LOAD_DEFAULT
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            }

            applyUserAgent(this, provider.desktopSite)

            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            cookieManager.setAcceptThirdPartyCookies(this, true)

            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    cookieManager.flush()
                    if (url != null) {
                        loadedUrls[provider.id] = url
                        onPageTitleOrProgress?.invoke(provider.id, 100, url)
                    }
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    super.onProgressChanged(view, newProgress)
                    onPageTitleOrProgress?.invoke(provider.id, newProgress, view?.url ?: provider.url)
                }

                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    return onFileChooserRequested?.invoke(filePathCallback, fileChooserParams) ?: false
                }
            }

            loadUrl(provider.url)
        }

        pool[provider.id] = webView
        desktopStates[provider.id] = provider.desktopSite
        loadedUrls[provider.id] = provider.url
        evictIfNeeded()
        return webView
    }

    private fun applyUserAgent(webView: WebView, desktopSite: Boolean) {
        val defaultUa = WebSettings.getDefaultUserAgent(appContext)
        webView.settings.userAgentString = if (desktopSite) {
            desktopUserAgent
        } else {
            buildCleanMobileUserAgent(defaultUa)
        }
    }

    fun detachFromParent(webView: WebView) {
        val parent = webView.parent
        if (parent is ViewGroup) {
            parent.removeView(webView)
        }
    }

    fun flushCookies() {
        CookieManager.getInstance().flush()
    }

    fun reload(providerId: String) {
        pool[providerId]?.reload()
    }

    fun goBack(providerId: String): Boolean {
        val wv = pool[providerId] ?: return false
        return if (wv.canGoBack()) {
            wv.goBack()
            true
        } else {
            false
        }
    }

    fun clearCookiesForProvider(provider: AiProviderEntity) {
        val cm = CookieManager.getInstance()
        val host = try {
            URI(provider.url).host.orEmpty()
        } catch (_: Exception) {
            ""
        }
        if (host.isNotBlank()) {
            val baseOrigin = "https://$host"
            val existing = cm.getCookie(baseOrigin).orEmpty()
            existing.split(";").forEach { pair ->
                val name = pair.substringBefore("=").trim()
                if (name.isNotBlank()) {
                    cm.setCookie(baseOrigin, "$name=; Max-Age=0; path=/")
                    val rootDomain = host.removePrefix("www.").removePrefix("chat.")
                    cm.setCookie(baseOrigin, "$name=; Domain=.$rootDomain; Max-Age=0; path=/")
                }
            }
            cm.flush()
        }
        pool[provider.id]?.apply {
            clearCache(false)
            clearHistory()
            loadUrl(provider.url)
        }
    }

    suspend fun evaluateJs(webView: WebView, script: String): String =
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                webView.evaluateJavascript(script) { result ->
                    if (cont.isActive) {
                        cont.resume(unescapeJsResult(result))
                    }
                }
            }
        }

    private fun unescapeJsResult(raw: String?): String {
        if (raw == null || raw == "null") return ""
        return try {
            if (raw.startsWith("\"") && raw.endsWith("\"")) {
                JSONObject("{\"v\":$raw}").optString("v", "")
            } else {
                raw
            }
        } catch (_: Exception) {
            raw.trim('"')
        }
    }

    suspend fun injectPromptAndSend(provider: AiProviderEntity, prompt: String): Boolean {
        val wv = withContext(Dispatchers.Main) { getOrCreate(provider) }
        val escapedPrompt = JSONObject.quote(prompt)
        val script = """
            (function() {
              try {
                const text = $escapedPrompt;
                const selectors = [
                  'textarea#prompt-textarea',
                  'div#prompt-textarea[contenteditable="true"]',
                  'rich-textarea .ql-editor[contenteditable="true"]',
                  'div.ProseMirror[contenteditable="true"]',
                  'textarea[placeholder]',
                  'textarea',
                  'div[contenteditable="true"][role="textbox"]',
                  'div[contenteditable="true"]'
                ];
                let target = null;
                for (const sel of selectors) {
                  const el = document.querySelector(sel);
                  if (el && el.offsetParent !== null) {
                    target = el;
                    break;
                  }
                }
                if (!target) return 'NO_INPUT';
                target.focus();
                if (target.tagName === 'TEXTAREA' || target.tagName === 'INPUT') {
                  const setter = Object.getOwnPropertyDescriptor(window.HTMLTextAreaElement.prototype, 'value')?.set
                    || Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value')?.set;
                  if (setter) setter.call(target, text);
                  else target.value = text;
                  target.dispatchEvent(new Event('input', { bubbles: true }));
                  target.dispatchEvent(new Event('change', { bubbles: true }));
                } else {
                  document.execCommand('selectAll', false, null);
                  document.execCommand('insertText', false, text);
                  if (!target.innerText || target.innerText.trim().length === 0) {
                    target.textContent = text;
                  }
                  target.dispatchEvent(new InputEvent('input', { bubbles: true, inputType: 'insertText', data: text }));
                }
                setTimeout(function() {
                  const sendSelectors = [
                    'button[data-testid="send-button"]',
                    'button[aria-label*="Send" i]',
                    'button[aria-label*="Submit" i]',
                    'button[type="submit"]',
                    'button.send-button'
                  ];
                  for (const s of sendSelectors) {
                    const btn = document.querySelector(s);
                    if (btn && !btn.disabled && btn.offsetParent !== null) {
                      btn.click();
                      return;
                    }
                  }
                  const ev = new KeyboardEvent('keydown', { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true });
                  target.dispatchEvent(ev);
                }, 280);
                return 'SENT';
              } catch (e) {
                return 'ERR:' + (e && e.message ? e.message : 'unknown');
              }
            })();
        """.trimIndent()
        val result = evaluateJs(wv, script)
        return result == "SENT"
    }

    suspend fun extractLatestReply(provider: AiProviderEntity): String {
        val wv = withContext(Dispatchers.Main) { getOrCreate(provider) }
        val script = """
            (function() {
              try {
                const selectors = [
                  '[data-message-author-role="assistant"]',
                  'model-response message-content',
                  '.font-claude-message',
                  '.ds-markdown',
                  '.prose',
                  'article .markdown',
                  '[data-testid*="assistant" i]',
                  '[class*="assistant" i] [class*="message" i]'
                ];
                let candidates = [];
                for (const sel of selectors) {
                  const found = document.querySelectorAll(sel);
                  if (found && found.length > 0) {
                    candidates = Array.from(found);
                    break;
                  }
                }
                if (candidates.length === 0) return '';
                const last = candidates[candidates.length - 1];
                return (last.innerText || last.textContent || '').trim();
              } catch (e) {
                return '';
              }
            })();
        """.trimIndent()
        return evaluateJs(wv, script)
    }

    fun looksRateLimited(text: String): Boolean {
        val lower = text.lowercase()
        return lower.contains("you've reached your limit") ||
            lower.contains("rate limit exceeded") ||
            lower.contains("usage cap") ||
            lower.contains("too many requests") ||
            lower.contains("message limit reached") ||
            lower.contains("quota exceeded") ||
            lower.contains("please try again later")
    }

    fun destroyAll() {
        pool.values.forEach { wv ->
            detachFromParent(wv)
            wv.stopLoading()
            wv.destroy()
        }
        pool.clear()
        desktopStates.clear()
        loadedUrls.clear()
    }
}
