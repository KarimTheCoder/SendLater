package com.fortitude.sendlater.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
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

@Dao
interface PeopleGroupDao {
    @Query("SELECT * FROM people_groups ORDER BY name COLLATE NOCASE ASC")
    fun observeAllGroups(): Flow<List<PeopleGroupEntity>>

    @Query("SELECT * FROM people_groups WHERE id = :groupId")
    fun observeGroup(groupId: Long): Flow<PeopleGroupEntity?>

    @Query("SELECT * FROM people_groups WHERE id = :groupId")
    suspend fun getGroup(groupId: Long): PeopleGroupEntity?

    @Query("SELECT * FROM people ORDER BY display_name COLLATE NOCASE ASC")
    fun observeAllPeople(): Flow<List<PersonEntity>>

    @Query("SELECT * FROM group_memberships")
    fun observeAllMemberships(): Flow<List<GroupMembershipEntity>>

    @Query("SELECT * FROM people ORDER BY display_name COLLATE NOCASE ASC")
    suspend fun getAllPeople(): List<PersonEntity>

    @Query("SELECT * FROM people WHERE id = :personId")
    suspend fun getPerson(personId: Long): PersonEntity?

    @Upsert
    suspend fun upsertGroup(entity: PeopleGroupEntity): Long

    @Query("DELETE FROM people_groups WHERE id = :groupId")
    suspend fun deleteGroup(groupId: Long)

    @Upsert
    suspend fun upsertPerson(entity: PersonEntity): Long

    @Query("DELETE FROM people WHERE id = :personId")
    suspend fun deletePerson(personId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMemberships(items: List<GroupMembershipEntity>)

    @Query("DELETE FROM group_memberships WHERE group_id = :groupId AND person_id = :personId")
    suspend fun deleteMembership(groupId: Long, personId: Long)
}

@Dao
interface RelationshipDao {
    @Query("SELECT * FROM relationship_overrides")
    fun observeOverrides(): Flow<List<RelationshipOverrideEntity>>

    @Query("SELECT * FROM relationship_overrides")
    suspend fun getOverrides(): List<RelationshipOverrideEntity>

    @Upsert
    suspend fun upsertOverride(entity: RelationshipOverrideEntity)

    @Query("DELETE FROM relationship_overrides WHERE person_key = :personKey")
    suspend fun deleteOverride(personKey: String)

    @Query("SELECT suggestion_key FROM dismissed_group_suggestions")
    fun observeDismissedSuggestions(): Flow<List<String>>

    @Upsert
    suspend fun upsertDismissed(entity: DismissedGroupSuggestionEntity)

    @Query("DELETE FROM dismissed_group_suggestions WHERE suggestion_key = :suggestionKey")
    suspend fun deleteDismissed(suggestionKey: String)
}

@Database(
    entities = [
        MessageEntity::class,
        SendLogEntity::class,
        HiddenDateEntity::class,
        PeopleGroupEntity::class,
        PersonEntity::class,
        GroupMembershipEntity::class,
        RelationshipOverrideEntity::class,
        DismissedGroupSuggestionEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun messageDao(): MessageDao
    abstract fun sendLogDao(): SendLogDao
    abstract fun hiddenDateDao(): HiddenDateDao
    abstract fun peopleGroupDao(): PeopleGroupDao
    abstract fun relationshipDao(): RelationshipDao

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

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `people_groups` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `note` TEXT,
                        `icon` TEXT NOT NULL,
                        `color` TEXT NOT NULL,
                        `created_at` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `people` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `display_name` TEXT NOT NULL,
                        `phone_number` TEXT,
                        `telegram_handle` TEXT,
                        `messenger_handle` TEXT,
                        `created_at` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `group_memberships` (
                        `group_id` INTEGER NOT NULL,
                        `person_id` INTEGER NOT NULL,
                        PRIMARY KEY(`group_id`, `person_id`),
                        FOREIGN KEY(`group_id`) REFERENCES `people_groups`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`person_id`) REFERENCES `people`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_group_memberships_group_id` ON `group_memberships` (`group_id`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_group_memberships_person_id` ON `group_memberships` (`person_id`)",
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `people` ADD COLUMN `relationship` TEXT DEFAULT NULL")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `relationship_overrides` (
                        `person_key` TEXT NOT NULL,
                        `relationship` TEXT,
                        PRIMARY KEY(`person_key`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `dismissed_group_suggestions` (
                        `suggestion_key` TEXT NOT NULL,
                        PRIMARY KEY(`suggestion_key`)
                    )
                    """.trimIndent(),
                )
            }
        }
    }
}
