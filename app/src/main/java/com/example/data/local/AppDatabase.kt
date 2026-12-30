package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.AiProviderEntity
import com.example.data.model.ChatMessageEntity
import com.example.data.model.ProjectEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProviderDao {
    @Query("SELECT * FROM ai_providers ORDER BY priorityOrder ASC, name ASC")
    fun observeAll(): Flow<List<AiProviderEntity>>

    @Query("SELECT * FROM ai_providers ORDER BY priorityOrder ASC, name ASC")
    suspend fun getAll(): List<AiProviderEntity>

    @Query("SELECT * FROM ai_providers WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AiProviderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(provider: AiProviderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(providers: List<AiProviderEntity>)

    @Query("DELETE FROM ai_providers WHERE id = :id AND builtIn = 0")
    suspend fun deleteCustomById(id: String)
}

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects ORDER BY updatedAtEpochMs DESC")
    suspend fun getAll(): List<ProjectEntity>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM chat_messages WHERE projectId = :projectId ORDER BY orderIndex ASC, createdAtEpochMs ASC")
    fun observeForProject(projectId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE projectId = :projectId ORDER BY orderIndex ASC, createdAtEpochMs ASC")
    suspend fun getForProject(projectId: String): List<ChatMessageEntity>

    @Query("SELECT MAX(orderIndex) FROM chat_messages WHERE projectId = :projectId")
    suspend fun getMaxOrderIndex(projectId: String): Long?

    @Query("SELECT COUNT(*) FROM chat_messages WHERE projectId = :projectId")
    fun observeCountForProject(projectId: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(message: ChatMessageEntity)

    @Query("UPDATE chat_messages SET content = :content, status = :status, updatedAtEpochMs = :updatedAt WHERE id = :id")
    suspend fun updateContentAndStatus(id: String, content: String, status: String, updatedAt: Long)

    @Query("DELETE FROM chat_messages WHERE projectId = :projectId")
    suspend fun deleteForProject(projectId: String)

    @Query("DELETE FROM chat_messages WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Database(
    entities = [AiProviderEntity::class, ProjectEntity::class, ChatMessageEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun providerDao(): ProviderDao
    abstract fun projectDao(): ProjectDao
    abstract fun messageDao(): MessageDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "ai_relay_hub.db"
                ).fallbackToDestructiveMigration(true).build().also { instance = it }
            }
        }
    }
}
