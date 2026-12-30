package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.model.AiProviderEntity
import com.example.data.model.ChatMessageEntity
import com.example.data.model.FirestoreChatMessage
import com.example.data.model.FirestoreProject
import com.example.data.model.FirestoreProviderConfig
import com.example.data.model.ProjectEntity
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreSyncRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth get() = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before syncing to Firestore.")
        }
        return uid
    }

    private fun safeDocId(raw: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifBlank { "item" }
    }

    fun observeProjects(uid: String): Flow<List<ProjectEntity>> = flow {
        require(uid.isNotBlank()) { "UID must not be blank" }
        val path = "users/$uid/projects"
        emitAll(
            db.collection("users").document(uid).collection("projects")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { dto ->
                        val createdMs = dto.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                        val updatedMs = dto.updatedAt?.toDate()?.time ?: createdMs
                        ProjectEntity(
                            id = dto.id,
                            title = dto.title.ifBlank { "Untitled Project" },
                            goal = dto.goal,
                            activeProviderId = dto.activeProviderId.ifBlank { "gemini" },
                            createdAtEpochMs = createdMs,
                            updatedAtEpochMs = updatedMs
                        )
                    }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeProviders(uid: String): Flow<List<AiProviderEntity>> = flow {
        require(uid.isNotBlank()) { "UID must not be blank" }
        val path = "users/$uid/providers"
        emitAll(
            db.collection("users").document(uid).collection("providers")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreProviderConfig::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { dto ->
                        val updatedMs = dto.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                        AiProviderEntity(
                            id = dto.id,
                            name = dto.name.ifBlank { "AI" },
                            url = dto.url,
                            accentKey = dto.accentKey.ifBlank { "gemini_blue" },
                            enabled = dto.enabled,
                            builtIn = dto.builtIn,
                            desktopSite = dto.desktopSite,
                            priorityOrder = dto.priorityOrder.toInt(),
                            connectionStatus = dto.connectionStatus,
                            cooldownUntilEpochMs = dto.cooldownUntilEpochMs,
                            updatedAtEpochMs = updatedMs
                        )
                    }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMessages(uid: String, projectId: String): Flow<List<ChatMessageEntity>> = flow {
        require(uid.isNotBlank() && projectId.isNotBlank())
        val safeProjId = safeDocId(projectId)
        val path = "users/$uid/projects/$safeProjId/messages"
        emitAll(
            db.collection("users").document(uid)
                .collection("projects").document(safeProjId)
                .collection("messages")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { dto ->
                        val createdMs = dto.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                        val updatedMs = dto.updatedAt?.toDate()?.time ?: createdMs
                        ChatMessageEntity(
                            id = dto.id,
                            projectId = dto.projectId.ifBlank { safeProjId },
                            role = dto.role,
                            providerId = dto.providerId,
                            providerName = dto.providerName,
                            relayRole = dto.relayRole,
                            content = dto.content,
                            status = dto.status,
                            orderIndex = dto.orderIndex,
                            createdAtEpochMs = createdMs,
                            updatedAtEpochMs = updatedMs
                        )
                    }.sortedBy { it.orderIndex }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertProject(project: ProjectEntity): Result<Unit> {
        var docPath = "users/unauthenticated/projects/${project.id}"
        return try {
            val uid = requireUserId()
            val safeId = safeDocId(project.id)
            val docRef = db.collection("users").document(uid).collection("projects").document(safeId)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "title" to project.title.trim().take(120).ifBlank { "Untitled Project" },
                        "goal" to project.goal.take(1000),
                        "activeProviderId" to project.activeProviderId.take(80).ifBlank { "gemini" },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to project.title.trim().take(120).ifBlank { "Untitled Project" },
                        "goal" to project.goal.take(1000),
                        "activeProviderId" to project.activeProviderId.take(80).ifBlank { "gemini" },
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        var docPath = "users/unauthenticated/projects/$projectId"
        return try {
            val uid = requireUserId()
            val safeId = safeDocId(projectId)
            val docRef = db.collection("users").document(uid).collection("projects").document(safeId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertMessage(message: ChatMessageEntity): Result<Unit> {
        var docPath = "users/unauthenticated/projects/${message.projectId}/messages/${message.id}"
        return try {
            val uid = requireUserId()
            val safeProj = safeDocId(message.projectId)
            val safeMsg = safeDocId(message.id)
            val docRef = db.collection("users").document(uid)
                .collection("projects").document(safeProj)
                .collection("messages").document(safeMsg)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                val updates = mutableMapOf<String, Any?>(
                    "providerId" to message.providerId.take(80),
                    "providerName" to message.providerName.take(80),
                    "content" to message.content.take(30000),
                    "status" to message.status,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!message.relayRole.isNullOrBlank()) {
                    updates["relayRole"] = message.relayRole
                }
                docRef.update(updates.filterValues { it != null }).await()
            } else {
                val payload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "projectId" to safeProj,
                    "role" to message.role,
                    "providerId" to message.providerId.take(80),
                    "providerName" to message.providerName.take(80),
                    "content" to message.content.take(30000),
                    "status" to message.status,
                    "orderIndex" to message.orderIndex.coerceAtLeast(0L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!message.relayRole.isNullOrBlank()) {
                    payload["relayRole"] = message.relayRole
                }
                docRef.set(payload.filterValues { it != null }).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertProvider(provider: AiProviderEntity): Result<Unit> {
        var docPath = "users/unauthenticated/providers/${provider.id}"
        return try {
            val uid = requireUserId()
            val safeId = safeDocId(provider.id)
            val docRef = db.collection("users").document(uid).collection("providers").document(safeId)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "name" to provider.name.trim().take(60).ifBlank { "AI" },
                        "url" to provider.url.trim().take(500),
                        "accentKey" to provider.accentKey.take(32).ifBlank { "gemini_blue" },
                        "enabled" to provider.enabled,
                        "desktopSite" to provider.desktopSite,
                        "priorityOrder" to provider.priorityOrder.coerceIn(0, 200),
                        "connectionStatus" to provider.connectionStatus,
                        "cooldownUntilEpochMs" to provider.cooldownUntilEpochMs.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "name" to provider.name.trim().take(60).ifBlank { "AI" },
                        "url" to provider.url.trim().take(500),
                        "accentKey" to provider.accentKey.take(32).ifBlank { "gemini_blue" },
                        "enabled" to provider.enabled,
                        "builtIn" to provider.builtIn,
                        "desktopSite" to provider.desktopSite,
                        "priorityOrder" to provider.priorityOrder.coerceIn(0, 200),
                        "connectionStatus" to provider.connectionStatus,
                        "cooldownUntilEpochMs" to provider.cooldownUntilEpochMs.coerceAtLeast(0L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProvider(providerId: String): Result<Unit> {
        var docPath = "users/unauthenticated/providers/$providerId"
        return try {
            val uid = requireUserId()
            val safeId = safeDocId(providerId)
            val docRef = db.collection("users").document(uid).collection("providers").document(safeId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
