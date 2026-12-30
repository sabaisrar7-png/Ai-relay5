package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.model.AiProviderEntity
import com.example.data.model.OpenRouterPresets
import com.example.ui.theme.providerAccentColor
import com.example.ui.viewmodel.RelayUiState
import com.example.webview.WebViewPoolManager

@Composable
fun WebViewTabsPane(
    uiState: RelayUiState,
    webViewPool: WebViewPoolManager,
    onSelectProvider: (String) -> Unit,
    onToggleDesktopSite: (String) -> Unit,
    onHandoff: (fromId: String, targetId: String, note: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val webProviders = remember(uiState.providers) {
        val real = uiState.providers.filter { !it.url.startsWith(OpenRouterPresets.VIRTUAL_URL_PREFIX) }
        real.filter { it.enabled }.sortedBy { it.priorityOrder }.ifEmpty { real }
    }
    val selectedIsVirtual = uiState.activeProvider?.url?.startsWith(OpenRouterPresets.VIRTUAL_URL_PREFIX) == true
    val activeProvider = if (selectedIsVirtual) {
        uiState.activeProvider!!
    } else {
        uiState.activeProvider ?: webProviders.firstOrNull() ?: return
    }
    val providers = webProviders
    var showHandoffDialog by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        // Slim WebView Controls Toolbar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = { webViewPool.goBack(activeProvider.id) },
                    modifier = Modifier.testTag("webview_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "WebView back")
                }
                IconButton(
                    onClick = { webViewPool.reload(activeProvider.id) },
                    modifier = Modifier.testTag("webview_reload_button")
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Reload")
                }
                IconButton(
                    onClick = { onToggleDesktopSite(activeProvider.id) },
                    modifier = Modifier.testTag("webview_desktop_toggle")
                ) {
                    Icon(
                        Icons.Filled.DesktopWindows,
                        contentDescription = "Toggle Desktop Site",
                        tint = if (activeProvider.desktopSite) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = activeProvider.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                )
                FilledTonalButton(
                    onClick = { showHandoffDialog = true },
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("webview_handoff_button")
                ) {
                    Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Handoff", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        if (uiState.webViewProgress in 1..99) {
            LinearProgressIndicator(
                progress = { uiState.webViewProgress / 100f },
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Persistent WebView Content Area (or API-only notice for virtual OpenRouter models)
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (activeProvider.url.startsWith(OpenRouterPresets.VIRTUAL_URL_PREFIX)) {
                val modelId = activeProvider.url.removePrefix(OpenRouterPresets.VIRTUAL_URL_PREFIX)
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "${activeProvider.name} runs via OpenRouter API",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Model ID: $modelId\nSwitch back to All-in-One Chat to message this model, or pick a web AI tab below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                key(activeProvider.id) {
                    AndroidView(
                        factory = {
                            webViewPool.getOrCreate(activeProvider).also { wv ->
                                webViewPool.detachFromParent(wv)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Horizontally Scrollable Bottom AI Switcher Bar (respects navigationBars inset!)
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(providers, key = { it.id }) { prov ->
                    val selected = prov.id == activeProvider.id
                    val accent = providerAccentColor(prov.accentKey)
                    Surface(
                        onClick = { onSelectProvider(prov.id) },
                        shape = RoundedCornerShape(50),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("tab_ai_${prov.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(accent)
                            )
                            Text(
                                text = prov.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }

    if (showHandoffDialog) {
        HandoffFromTabDialog(
            fromProvider = activeProvider,
            allProviders = uiState.providers.filter { it.id != activeProvider.id },
            onDismiss = { showHandoffDialog = false },
            onConfirm = { targetId, note ->
                showHandoffDialog = false
                onHandoff(activeProvider.id, targetId, note)
            }
        )
    }
}

@Composable
private fun HandoffFromTabDialog(
    fromProvider: AiProviderEntity,
    allProviders: List<AiProviderEntity>,
    onDismiss: () -> Unit,
    onConfirm: (targetId: String, note: String) -> Unit
) {
    var selectedId by remember {
        mutableStateOf(allProviders.firstOrNull { it.enabled }?.id ?: allProviders.firstOrNull()?.id ?: "")
    }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Handoff from ${fromProvider.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Capture the latest reply (or add a note) and continue in Unified Chat with another AI:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Optional summary/snippet (leave blank to auto-capture)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(allProviders.take(8), key = { it.id }) { prov ->
                        val active = prov.id == selectedId
                        Surface(
                            onClick = { selectedId = prov.id },
                            shape = RoundedCornerShape(50),
                            color = if (active) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Text(
                                    prov.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedId, note) },
                enabled = selectedId.isNotBlank()
            ) {
                Text("Handoff Now")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
