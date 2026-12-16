package com.fortitude.sendlater.domain.scheduler

import java.time.Instant

interface CalendarReminderScheduler {
    fun scheduleDailyCheck(at: Instant)
    fun cancelDailyCheck()
}
