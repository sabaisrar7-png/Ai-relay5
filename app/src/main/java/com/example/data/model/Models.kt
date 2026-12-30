package com.example.data.model

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ConnectionStatus {
    CONNECTED,
    NOT_SIGNED_IN,
    COOLDOWN
}

enum class MessageRole {
    USER,
    ASSISTANT,
    SYSTEM_DIVIDER
}

enum class MessageStatus {
    SENDING,
    STREAMING,
    DONE,
    RATE_LIMITED,
    ERROR
}

enum class TeamRelayRole(val displayName: String, val instruction: String) {
    RESEARCHER(
        "Researcher",
        "Gather key facts, constraints, edge cases, and relevant background for the request. Be structured and concise."
    ),
    PLANNER(
        "Planner",
        "Turn the research into a clear, step-by-step action plan with trade-offs and priorities."
    ),
    BUILDER(
        "Builder",
        "Produce the concrete deliverable (code, copy, specification, or draft solution) following the plan."
    ),
    REVIEWER(
        "Reviewer",
        "Review the deliverable critically for bugs, gaps, or clarity improvements, and summarize final refinements."
    )
}

enum class WorkspaceMode {
    ALL_IN_ONE,
    WEBVIEW
}

enum class AppDestination {
    ONBOARDING,
    MAIN_MENU,
    WORKSPACE,
    SETTINGS
}

@Entity(tableName = "ai_providers")
data class AiProviderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val url: String,
    val accentKey: String,
    val enabled: Boolean,
    val builtIn: Boolean,
    val desktopSite: Boolean = false,
    val priorityOrder: Int,
    val connectionStatus: String = ConnectionStatus.NOT_SIGNED_IN.name,
    val cooldownUntilEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
) {
    fun effectiveStatus(nowMs: Long = System.currentTimeMillis()): ConnectionStatus {
        if (cooldownUntilEpochMs > nowMs) return ConnectionStatus.COOLDOWN
        return enumValues<ConnectionStatus>().firstOrNull { it.name == connectionStatus }
            ?: ConnectionStatus.NOT_SIGNED_IN
    }
}

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val title: String,
    val goal: String,
    val activeProviderId: String,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val role: String,
    val providerId: String,
    val providerName: String,
    val relayRole: String? = null,
    val content: String,
    val status: String,
    val orderIndex: Long,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val updatedAtEpochMs: Long = System.currentTimeMillis()
) {
    fun messageRole(): MessageRole =
        enumValues<MessageRole>().firstOrNull { it.name == role } ?: MessageRole.ASSISTANT

    fun messageStatus(): MessageStatus =
        enumValues<MessageStatus>().firstOrNull { it.name == status } ?: MessageStatus.DONE

    fun teamRoleOrNull(): TeamRelayRole? =
        relayRole?.let { raw -> enumValues<TeamRelayRole>().firstOrNull { it.name == raw } }
}

/** Local-only direct OpenAI-compatible endpoint config (never uploaded to Firestore). */
data class DirectEndpointConfig(
    val baseUrl: String = "",
    val apiKey: String = "",
    val modelName: String = ""
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && apiKey.isNotBlank() && modelName.isNotBlank()
}

// --- Firestore DTOs (strict 1:1 parity with firestore.rules, @Keep, @IgnoreExtraProperties) ---

@Keep
@IgnoreExtraProperties
data class FirestoreProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val goal: String = "",
    val activeProviderId: String = "gemini",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val role: String = MessageRole.USER.name,
    val providerId: String = "gemini",
    val providerName: String = "Gemini",
    val relayRole: String? = null,
    val content: String = "",
    val status: String = MessageStatus.DONE.name,
    val orderIndex: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreProviderConfig(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val url: String = "",
    val accentKey: String = "gemini_blue",
    val enabled: Boolean = true,
    val builtIn: Boolean = true,
    val desktopSite: Boolean = false,
    val priorityOrder: Long = 0L,
    val connectionStatus: String = ConnectionStatus.NOT_SIGNED_IN.name,
    val cooldownUntilEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object DefaultRoster {
    /**
     * All 12 built-in web chatbots.
     * Per confirmed user preference, only the top 4 (Gemini, ChatGPT, Claude, DeepSeek)
     * are pre-checked by default in the wizard; the other 8 are one tap away.
     * Default Fallback Priority Chain matches prompt order:
     * ChatGPT -> Claude -> Gemini -> Meta Muse -> DeepSeek -> Qwen -> Kimi -> Grok -> Perplexity -> Mistral Vibe -> Copilot -> Meta AI.
     */
    val builtInProviders: List<AiProviderEntity> = listOf(
        AiProviderEntity(
            id = "gemini",
            name = "Gemini",
            url = "https://gemini.google.com/",
            accentKey = "gemini_blue",
            enabled = true,
            builtIn = true,
            priorityOrder = 2
        ),
        AiProviderEntity(
            id = "chatgpt",
            name = "ChatGPT",
            url = "https://chatgpt.com/",
            accentKey = "chatgpt_teal",
            enabled = true,
            builtIn = true,
            priorityOrder = 0
        ),
        AiProviderEntity(
            id = "claude",
            name = "Claude",
            url = "https://claude.ai/",
            accentKey = "claude_amber",
            enabled = true,
            builtIn = true,
            priorityOrder = 1
        ),
        AiProviderEntity(
            id = "meta_muse",
            name = "Meta Muse",
            url = "https://muse.ai/",
            accentKey = "meta_muse_indigo",
            enabled = false,
            builtIn = true,
            priorityOrder = 3
        ),
        AiProviderEntity(
            id = "deepseek",
            name = "DeepSeek",
            url = "https://chat.deepseek.com/",
            accentKey = "deepseek_cyan",
            enabled = true,
            builtIn = true,
            priorityOrder = 4
        ),
        AiProviderEntity(
            id = "grok",
            name = "Grok",
            url = "https://grok.com/",
            accentKey = "grok_slate",
            enabled = false,
            builtIn = true,
            priorityOrder = 7
        ),
        AiProviderEntity(
            id = "perplexity",
            name = "Perplexity",
            url = "https://www.perplexity.ai/",
            accentKey = "perplexity_sky",
            enabled = false,
            builtIn = true,
            priorityOrder = 8
        ),
        AiProviderEntity(
            id = "qwen",
            name = "Qwen",
            url = "https://chat.qwen.ai/",
            accentKey = "qwen_violet",
            enabled = false,
            builtIn = true,
            priorityOrder = 5
        ),
        AiProviderEntity(
            id = "kimi",
            name = "Kimi",
            url = "https://kimi.ai/",
            accentKey = "kimi_blue",
            enabled = false,
            builtIn = true,
            priorityOrder = 6
        ),
        AiProviderEntity(
            id = "mistral_vibe",
            name = "Mistral Vibe",
            url = "https://chat.mistral.ai/",
            accentKey = "mistral_orange",
            enabled = false,
            builtIn = true,
            priorityOrder = 9
        ),
        AiProviderEntity(
            id = "microsoft_copilot",
            name = "Microsoft Copilot",
            url = "https://copilot.microsoft.com/",
            accentKey = "copilot_emerald",
            enabled = false,
            builtIn = true,
            priorityOrder = 10
        ),
        AiProviderEntity(
            id = "meta_ai",
            name = "Meta AI",
            url = "https://www.meta.ai/",
            accentKey = "meta_ai_azure",
            enabled = false,
            builtIn = true,
            priorityOrder = 11
        )
    )

    val defaultTeamAssignments: Map<TeamRelayRole, String> = mapOf(
        TeamRelayRole.RESEARCHER to "gemini",
        TeamRelayRole.PLANNER to "claude",
        TeamRelayRole.BUILDER to "chatgpt",
        TeamRelayRole.REVIEWER to "deepseek"
    )
}
