package com.example.notifyai.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update

@Entity(tableName = "messages")
data class Message(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String,
    val content: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "settings")
data class AppSettings(
    @PrimaryKey val id: Int = 1,
    val provider: String = "openrouter",
    val model: String = "openai/gpt-4o-mini",
    val apiBaseUrl: String = "https://openrouter.ai/api/v1/chat/completions",
    val systemPrompt: String = "You are a helpful assistant. Keep responses concise enough to read in a notification."
)

@Dao
interface ConversationDao {
    @Query("SELECT * FROM messages ORDER BY createdAt ASC, id ASC") suspend fun allMessages(): List<Message>
    @Insert suspend fun addMessage(message: Message): Long
    @Query("DELETE FROM messages") suspend fun clearMessages()
    @Query("SELECT * FROM settings WHERE id = 1 LIMIT 1") suspend fun settings(): AppSettings?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveSettings(settings: AppSettings)
}

@Database(entities = [Message::class, AppSettings::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun conversationDao(): ConversationDao

    companion object {
        @Volatile private var instance: AppDatabase? = null
        fun get(context: android.content.Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: androidx.room.Room.databaseBuilder(
                context.applicationContext, AppDatabase::class.java, "notify-ai.db"
            ).build().also { instance = it }
        }
    }
}
