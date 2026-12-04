package com.envobyte.autotext.domain.repository

import com.envobyte.autotext.domain.model.HiddenDateRule
import com.envobyte.autotext.domain.model.ImportantDate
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
