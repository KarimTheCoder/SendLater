package com.envobyte.autotext.domain.scheduler

import java.time.Instant

interface CalendarReminderScheduler {
    fun scheduleDailyCheck(at: Instant)
    fun cancelDailyCheck()
}
