package com.example.data.repository

import android.content.Context
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.RelaySettings
import com.example.data.model.AiProviderEntity
import com.example.data.model.ChatMessageEntity
import com.example.data.model.ConnectionStatus
import com.example.data.model.DefaultRoster
import com.example.data.model.DirectEndpointConfig
import com.example.data.model.MessageRole
import com.example.data.model.MessageStatus
import com.example.data.model.ProjectEntity
import com.example.data.model.TeamRelayRole
import com.example.data.remote.FirestoreSyncRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.util.UUID

class RelayRepository(
    context: Context,
    private val db: AppDatabase = AppDatabase.getInstance(context),
    val prefs: AppPreferences = AppPreferences(context),
    private val firestoreSync: FirestoreSyncRepository = FirestoreSyncRepository(context)
) {
    val providersFlow: Flow<List<AiProviderEntity>> = db.providerDao().observeAll()
    val projectsFlow: Flow<List<ProjectEntity>> = db.projectDao().observeAll()
    val settingsFlow: Flow<RelaySettings> = prefs.settingsFlow

    fun observeMessages(projectId: String): Flow<List<ChatMessageEntity>> =
        db.messageDao().observeForProject(projectId)

    fun observeMessageCount(projectId: String): Flow<Int> =
        db.messageDao().observeCountForProject(projectId)

    fun observeDirectEndpoints(providerIds: List<String>): Flow<Map<String, DirectEndpointConfig>> =
        prefs.observeDirectEndpoints(providerIds)

    suspend fun getDirectEndpoint(providerId: String): DirectEndpointConfig =
        prefs.getDirectEndpoint(providerId)

    suspend fun saveDirectEndpoint(providerId: String, config: DirectEndpointConfig) =
        prefs.saveDirectEndpoint(providerId, config)

    suspend fun ensureSeeded() {
        val existingProviders = db.providerDao().getAll()
        if (existingProviders.isEmpty()) {
            db.providerDao().upsertAll(DefaultRoster.builtInProviders)
        }
        val existingProjects = db.projectDao().getAll()
        if (existingProjects.isEmpty()) {
            val defaultProj = ProjectEntity(
                id = "proj_default",
                title = "General Relay",
                goal = "Help think, research, draft, and review ideas cleanly across models.",
                activeProviderId = "gemini"
            )
            db.projectDao().upsert(defaultProj)
            prefs.setActiveProjectId(defaultProj.id)
        } else {
            val settings = prefs.settingsFlow.first()
            if (settings.activeProjectId.isBlank() || existingProjects.none { it.id == settings.activeProjectId }) {
                prefs.setActiveProjectId(existingProjects.first().id)
            }
        }
    }

    suspend fun getProviders(): List<AiProviderEntity> = db.providerDao().getAll()

    suspend fun getProvider(id: String): AiProviderEntity? = db.providerDao().getById(id)

    suspend fun upsertProvider(provider: AiProviderEntity, syncUid: String?) {
        val updated = provider.copy(updatedAtEpochMs = System.currentTimeMillis())
        db.providerDao().upsert(updated)
        if (!syncUid.isNullOrBlank()) {
            firestoreSync.upsertProvider(updated)
        }
    }

    suspend fun addCustomProvider(name: String, url: String, syncUid: String?): AiProviderEntity {
        val normalizedUrl = url.trim().let {
            if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it"
        }
        val count = db.providerDao().getAll().size
        val accents = listOf("gemini_blue", "deepseek_cyan", "qwen_violet", "chatgpt_teal", "claude_amber")
        val id = "custom_" + UUID.randomUUID().toString().replace("-", "").take(10)
        val provider = AiProviderEntity(
            id = id,
            name = name.trim().take(60),
            url = normalizedUrl.take(500),
            accentKey = accents[count % accents.size],
            enabled = true,
            builtIn = false,
            priorityOrder = count,
            connectionStatus = ConnectionStatus.NOT_SIGNED_IN.name
        )
        upsertProvider(provider, syncUid)
        return provider
    }

    suspend fun deleteCustomProvider(providerId: String, syncUid: String?) {
        db.providerDao().deleteCustomById(providerId)
        if (!syncUid.isNullOrBlank()) {
            firestoreSync.deleteProvider(providerId)
        }
    }

    suspend fun createProject(title: String, goal: String, activeProviderId: String, syncUid: String?): ProjectEntity {
        val now = System.currentTimeMillis()
        val proj = ProjectEntity(
            id = "proj_" + UUID.randomUUID().toString().replace("-", "").take(10),
            title = title.trim().take(120).ifBlank { "New Project" },
            goal = goal.trim().take(1000),
            activeProviderId = activeProviderId.ifBlank { "gemini" },
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        db.projectDao().upsert(proj)
        prefs.setActiveProjectId(proj.id)
        if (!syncUid.isNullOrBlank()) {
            firestoreSync.upsertProject(proj)
        }
        return proj
    }

    suspend fun updateProject(project: ProjectEntity, syncUid: String?) {
        val updated = project.copy(updatedAtEpochMs = System.currentTimeMillis())
        db.projectDao().upsert(updated)
        if (!syncUid.isNullOrBlank()) {
            firestoreSync.upsertProject(updated)
        }
    }

    suspend fun deleteProject(projectId: String, syncUid: String?) {
        db.messageDao().deleteForProject(projectId)
        db.projectDao().deleteById(projectId)
        if (!syncUid.isNullOrBlank()) {
            firestoreSync.deleteProject(projectId)
        }
        val remaining = db.projectDao().getAll()
        if (remaining.isEmpty()) {
            createProject(
                title = "General Relay",
                goal = "Help think, research, draft, and review ideas cleanly across models.",
                activeProviderId = "gemini",
                syncUid = syncUid
            )
        } else {
            prefs.setActiveProjectId(remaining.first().id)
        }
    }

    suspend fun getMessages(projectId: String): List<ChatMessageEntity> =
        db.messageDao().getForProject(projectId)

    suspend fun appendMessage(
        projectId: String,
        role: MessageRole,
        providerId: String,
        providerName: String,
        content: String,
        status: MessageStatus,
        relayRole: TeamRelayRole? = null,
        syncUid: String? = null
    ): ChatMessageEntity {
        val nextOrder = (db.messageDao().getMaxOrderIndex(projectId) ?: 0L) + 1L
        val now = System.currentTimeMillis()
        val msg = ChatMessageEntity(
            id = "msg_" + UUID.randomUUID().toString().replace("-", "").take(12),
            projectId = projectId,
            role = role.name,
            providerId = providerId,
            providerName = providerName,
            relayRole = relayRole?.name,
            content = content,
            status = status.name,
            orderIndex = nextOrder,
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        db.messageDao().upsert(msg)
        db.projectDao().getById(projectId)?.let { proj ->
            val touched = proj.copy(updatedAtEpochMs = now)
            db.projectDao().upsert(touched)
            if (!syncUid.isNullOrBlank()) {
                firestoreSync.upsertProject(touched)
            }
        }
        if (!syncUid.isNullOrBlank()) {
            firestoreSync.upsertMessage(msg)
        }
        return msg
    }

    suspend fun updateMessageContentAndStatus(
        messageId: String,
        projectId: String,
        content: String,
        status: MessageStatus,
        syncUid: String?
    ) {
        val now = System.currentTimeMillis()
        db.messageDao().updateContentAndStatus(messageId, content, status.name, now)
        if (!syncUid.isNullOrBlank()) {
            val full = db.messageDao().getForProject(projectId).firstOrNull { it.id == messageId }
            if (full != null) {
                firestoreSync.upsertMessage(full)
            }
        }
    }

    suspend fun pushAllLocalToCloud(uid: String): Result<Unit> {
        return try {
            val providers = db.providerDao().getAll()
            for (p in providers) {
                firestoreSync.upsertProvider(p).getOrThrow()
            }
            val projects = db.projectDao().getAll()
            for (proj in projects) {
                firestoreSync.upsertProject(proj).getOrThrow()
                val msgs = db.messageDao().getForProject(proj.id)
                for (m in msgs) {
                    firestoreSync.upsertMessage(m).getOrThrow()
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeCloudProjects(uid: String): Flow<List<ProjectEntity>> =
        firestoreSync.observeProjects(uid)

    fun observeCloudProviders(uid: String): Flow<List<AiProviderEntity>> =
        firestoreSync.observeProviders(uid)

    fun observeCloudMessages(uid: String, projectId: String): Flow<List<ChatMessageEntity>> =
        firestoreSync.observeMessages(uid, projectId)

    suspend fun mergeCloudProviders(remote: List<AiProviderEntity>) {
        if (remote.isEmpty()) return
        val localMap = db.providerDao().getAll().associateBy { it.id }
        val merged = remote.filter { r ->
            val l = localMap[r.id]
            l == null || r.updatedAtEpochMs >= l.updatedAtEpochMs
        }
        if (merged.isNotEmpty()) {
            db.providerDao().upsertAll(merged)
        }
    }

    suspend fun mergeCloudProjects(remote: List<ProjectEntity>) {
        for (r in remote) {
            val local = db.projectDao().getById(r.id)
            if (local == null || r.updatedAtEpochMs >= local.updatedAtEpochMs) {
                db.projectDao().upsert(r)
            }
        }
    }

    suspend fun mergeCloudMessages(remote: List<ChatMessageEntity>) {
        for (r in remote) {
            db.messageDao().upsert(r)
        }
    }
}
