package com.fortitude.sendlater.domain.scheduler

import java.time.Instant

/** Wakes the app at a given instant for a message. Implemented with AlarmManager. */
interface MessageScheduler {
    fun schedule(messageId: Long, at: Instant)
    fun cancel(messageId: Long)
}
