package com.envobyte.autotext.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "scheduled_messages")
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val platform: String,
    /** JSON array of {address, name}. */
    @ColumnInfo(name = "recipients_json") val recipientsJson: String,
    val text: String,
    /** ISO-8601 local date-time, e.g. 2026-12-02T21:00. */
    val anchor: String,
    @ColumnInfo(name = "zone_id") val zoneId: String,
    @ColumnInfo(name = "recurrence_type") val recurrenceType: String,
    /** Bitmask of DayOfWeek (Monday = bit 0) for weekly rules. */
    @ColumnInfo(name = "recurrence_days") val recurrenceDays: Int,
    @ColumnInfo(name = "next_fire_at") val nextFireAt: Long?,
    val status: String,
    @ColumnInfo(name = "ask_before_send") val askBeforeSend: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "last_sent_at") val lastSentAt: Long?,
    @ColumnInfo(name = "source_event_key") val sourceEventKey: String? = null,
)

@Entity(
    tableName = "send_logs",
    foreignKeys = [
        ForeignKey(
            entity = MessageEntity::class,
            parentColumns = ["id"],
            childColumns = ["message_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("message_id")],
)
data class SendLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "message_id") val messageId: Long,
    val platform: String,
    @ColumnInfo(name = "recipient_address") val recipientAddress: String,
    @ColumnInfo(name = "recipient_name") val recipientName: String?,
    val text: String,
    @ColumnInfo(name = "attempted_at") val attemptedAt: Long,
    @ColumnInfo(name = "outcome") val outcome: String,
    val reason: String?,
)

@Entity(tableName = "hidden_important_dates")
data class HiddenDateEntity(
    @PrimaryKey @ColumnInfo(name = "event_key") val eventKey: String,
    @ColumnInfo(name = "hidden_for_year") val hiddenForYear: Int?,
)
