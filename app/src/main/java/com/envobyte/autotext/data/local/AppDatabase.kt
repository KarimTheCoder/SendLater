package com.envobyte.autotext.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface MessageDao {
    @Query("SELECT * FROM scheduled_messages ORDER BY CASE WHEN next_fire_at IS NULL THEN 1 ELSE 0 END, next_fire_at, created_at DESC")
    fun observeAll(): Flow<List<MessageEntity>>

    @Query("SELECT * FROM scheduled_messages WHERE id = :id")
    fun observe(id: Long): Flow<MessageEntity?>

    @Query("SELECT * FROM scheduled_messages WHERE id = :id")
    suspend fun get(id: Long): MessageEntity?

    @Query("SELECT * FROM scheduled_messages")
    suspend fun getAll(): List<MessageEntity>

    @Upsert
    suspend fun upsert(entity: MessageEntity): Long

    @Query("DELETE FROM scheduled_messages WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface SendLogDao {
    @Query("SELECT * FROM send_logs ORDER BY attempted_at DESC LIMIT 500")
    fun observeAll(): Flow<List<SendLogEntity>>

    @Query("SELECT * FROM send_logs WHERE message_id = :messageId ORDER BY attempted_at DESC")
    fun observeForMessage(messageId: Long): Flow<List<SendLogEntity>>

    @Insert
    suspend fun insert(entity: SendLogEntity)
}

@Dao
interface HiddenDateDao {
    @Query("SELECT * FROM hidden_important_dates")
    fun observeAll(): Flow<List<HiddenDateEntity>>

    @Query("SELECT * FROM hidden_important_dates")
    suspend fun getAll(): List<HiddenDateEntity>

    @Upsert
    suspend fun upsert(entity: HiddenDateEntity)

    @Query("DELETE FROM hidden_important_dates WHERE event_key = :eventKey")
    suspend fun delete(eventKey: String)
}

@Database(
    entities = [MessageEntity::class, SendLogEntity::class, HiddenDateEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun messageDao(): MessageDao
    abstract fun sendLogDao(): SendLogDao
    abstract fun hiddenDateDao(): HiddenDateDao

    companion object {
        const val NAME = "autotext.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE scheduled_messages ADD COLUMN source_event_key TEXT DEFAULT NULL")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `hidden_important_dates` (
                        `event_key` TEXT NOT NULL,
                        `hidden_for_year` INTEGER,
                        PRIMARY KEY(`event_key`)
                    )
                    """.trimIndent(),
                )
            }
        }
    }
}
