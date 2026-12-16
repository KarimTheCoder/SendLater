package com.fortitude.sendlater.domain.time

import java.time.Instant
import java.time.ZoneId

interface TimeProvider {
    fun now(): Instant
    fun zone(): ZoneId
}
