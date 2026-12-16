package com.fortitude.sendlater.data.calendar

import com.fortitude.sendlater.domain.model.ImportantDate
import com.fortitude.sendlater.domain.repository.ImportantDatesRepository
import com.fortitude.sendlater.domain.usecase.ImportantDateMerger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

class ImportantDatesRepositoryImpl @Inject constructor(
    private val contactsSource: ContactsEventDataSource,
    private val calendarSource: CalendarEventDataSource,
) : ImportantDatesRepository {

    override suspend fun fetchDeviceImportantDates(): List<ImportantDate> = withContext(Dispatchers.IO) {
        val contactsScan = contactsSource.load()
        val calendarDates = calendarSource.load()
        ImportantDateMerger.merge(
            contactDates = contactsScan.dates,
            calendarDates = calendarDates,
            uniqueContactPhonesByNormalizedName = contactsScan.uniquePhonesByNormalizedName,
        )
    }
}
