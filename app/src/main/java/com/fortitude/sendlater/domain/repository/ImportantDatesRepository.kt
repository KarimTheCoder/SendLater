package com.fortitude.sendlater.domain.repository

import com.fortitude.sendlater.domain.model.HiddenDateRule
import com.fortitude.sendlater.domain.model.ImportantDate
import kotlinx.coroutines.flow.Flow

interface ImportantDatesRepository {
    suspend fun fetchDeviceImportantDates(): List<ImportantDate>
}

interface HiddenDatesRepository {
    fun observeAll(): Flow<List<HiddenDateRule>>
    suspend fun getAll(): List<HiddenDateRule>
    suspend fun hide(rule: HiddenDateRule)
    suspend fun unhide(eventKey: String)
}
