package com.example.data.model

enum class OpenRouterTier(val label: String) {
    FLAGSHIP("Flagship"),
    FREE("Free Tier")
}

data class OpenRouterModelItem(
    val id: String,
    val name: String,
    val contextLength: Int,
    val freeTier: Boolean,
    val promptPriceLabel: String
)

data class OpenRouterSlotPreset(
    val providerId: String,
    val displayName: String,
    val flagshipModelId: String,
    val freeModelId: String
)

data class OpenRouterConfig(
    val apiKey: String = "",
    val tier: OpenRouterTier = OpenRouterTier.FLAGSHIP,
    val slotOverrides: Map<String, String> = emptyMap()
) {
    val isConnected: Boolean
        get() = apiKey.isNotBlank()

    fun resolvedModelFor(providerId: String): String? {
        val override = slotOverrides[providerId]?.trim()
        if (!override.isNullOrEmpty()) return override
        val slot = OpenRouterPresets.topSixSlots.firstOrNull { it.providerId == providerId } ?: return null
        return when (tier) {
            OpenRouterTier.FLAGSHIP -> slot.flagshipModelId
            OpenRouterTier.FREE -> slot.freeModelId
        }
    }

    /** Also matches custom AI providers added directly from OpenRouter (stored as `openrouter:<modelId>`). */
    fun resolvedModelForProvider(provider: AiProviderEntity): String? {
        if (provider.url.startsWith(OpenRouterPresets.VIRTUAL_URL_PREFIX)) {
            return provider.url.removePrefix(OpenRouterPresets.VIRTUAL_URL_PREFIX).trim().ifBlank { null }
        }
        return resolvedModelFor(provider.id)
    }

    fun isSlotOverridden(providerId: String): Boolean =
        !slotOverrides[providerId].isNullOrBlank()
}

object OpenRouterPresets {
    const val BASE_URL = "https://openrouter.ai/api/v1"
    const val MODELS_URL = "https://openrouter.ai/api/v1/models"
    const val APP_REFERER = "https://airelayhub.local"
    const val APP_TITLE = "AI Relay Hub"
    const val VIRTUAL_URL_PREFIX = "openrouter://"

    val topSixSlots: List<OpenRouterSlotPreset> = listOf(
        OpenRouterSlotPreset(
            providerId = "chatgpt",
            displayName = "ChatGPT",
            flagshipModelId = "openai/gpt-6.3-astra",
            freeModelId = "openrouter/free"
        ),
        OpenRouterSlotPreset(
            providerId = "claude",
            displayName = "Claude",
            flagshipModelId = "anthropic/claude-opus-5.6",
            freeModelId = "z-ai/glm-5.3:free"
        ),
        OpenRouterSlotPreset(
            providerId = "gemini",
            displayName = "Gemini",
            flagshipModelId = "google/gemini-4-argon",
            freeModelId = "google/gemma-4-31b-it:free"
        ),
        OpenRouterSlotPreset(
            providerId = "deepseek",
            displayName = "DeepSeek",
            flagshipModelId = "deepseek/deepseek-v4.1-flash",
            freeModelId = "nvidia/nemotron-3.5-super-vl:free"
        ),
        OpenRouterSlotPreset(
            providerId = "grok",
            displayName = "Grok",
            flagshipModelId = "x-ai/grok-4.7",
            freeModelId = "nvidia/nemotron-3.5-lightning:free"
        ),
        OpenRouterSlotPreset(
            providerId = "meta_ai",
            displayName = "Meta AI",
            flagshipModelId = "meta-llama/llama-3.3-70b-instruct",
            freeModelId = "nvidia/nemotron-3-ultra-550b-a55b:free"
        )
    )

    val topSixProviderIds: Set<String> = topSixSlots.map { it.providerId }.toSet()

    /**
     * Full verified curated catalog shown immediately before/alongside the live OpenRouter fetch.
     * Users can tap "Browse Live Models" anytime to pull the full live /api/v1/models list
     * (including Neon, Astra, and newly launched free or flagship models) and add any of them.
     */
    val featuredCatalog: List<OpenRouterModelItem> = listOf(
        // OpenAI
        OpenRouterModelItem("openai/gpt-6.3-astra", "GPT-6.3 Astra", 0, false, "Flagship"),
        OpenRouterModelItem("openai/gpt-6-sol", "GPT-6 Sol", 0, false, "Flagship"),
        OpenRouterModelItem("openai/gpt-5.5", "GPT-5.5", 0, false, "Flagship"),
        // Anthropic
        OpenRouterModelItem("anthropic/claude-opus-5.6", "Claude Opus 5.6", 0, false, "Flagship"),
        OpenRouterModelItem("anthropic/claude-sonnet-4.6", "Claude Sonnet 4.6", 0, false, "Flagship"),
        // Google
        OpenRouterModelItem("google/gemini-4-argon", "Gemini 4 Argon", 0, false, "Flagship"),
        OpenRouterModelItem("google/gemini-4-hydrogen", "Gemini 4 Hydrogen", 0, false, "Flagship"),
        OpenRouterModelItem("google/gemini-3.5-flash", "Gemini 3.5 Flash", 0, false, "Flagship"),
        // DeepSeek
        OpenRouterModelItem("deepseek/deepseek-v4.1-flash", "DeepSeek V4.1 Flash", 0, false, "Flagship"),
        // xAI
        OpenRouterModelItem("x-ai/grok-4.7", "Grok 4.7", 0, false, "Flagship"),
        OpenRouterModelItem("x-ai/grok-4.20-multi-agent", "Grok 4.20 Multi-Agent", 0, false, "Flagship"),
        // Meta
        OpenRouterModelItem("meta-llama/llama-3.3-70b-instruct", "Llama 3.3 70B Instruct", 0, false, "Open-Weight"),
        // Auto-Routers
        OpenRouterModelItem("openrouter/auto", "OpenRouter Auto Router", 0, false, "Dynamic"),
        OpenRouterModelItem("openrouter/auto-code", "OpenRouter Auto Code", 0, false, "Dynamic"),
        OpenRouterModelItem("openrouter/free", "OpenRouter Free Auto-Router", 0, true, "Free ($0)"),
        // Free-Tier Models
        OpenRouterModelItem("google/gemma-4-31b-it:free", "Gemma 4 31B (Free)", 0, true, "Free ($0)"),
        OpenRouterModelItem("google/gemma-4-26b-a4b-it:free", "Gemma 4 26B A4B (Free)", 0, true, "Free ($0)"),
        OpenRouterModelItem("nvidia/nemotron-3.5-super-vl:free", "Nemotron 3.5 Super VL (Free)", 1_000_000, true, "Free ($0)"),
        OpenRouterModelItem("nvidia/nemotron-3.5-lightning:free", "Nemotron 3.5 Lightning (Free)", 0, true, "Free ($0)"),
        OpenRouterModelItem("nvidia/nemotron-3-ultra-550b-a55b:free", "Nemotron 3 Ultra 550B (Free)", 0, true, "Free ($0)"),
        OpenRouterModelItem("z-ai/glm-5.3:free", "GLM 5.3 (Free)", 0, true, "Free ($0)"),
        OpenRouterModelItem("prime-intellect/intellect-4:free", "Intellect 4 (Free)", 0, true, "Free ($0)")
    )
}
