package com.fortitude.sendlater.di

import android.content.Context
import androidx.room.Room
import com.fortitude.sendlater.data.calendar.ImportantDatesRepositoryImpl
import com.fortitude.sendlater.data.contacts.DeviceContactsRepositoryImpl
import com.fortitude.sendlater.data.local.AppDatabase
import com.fortitude.sendlater.data.local.HiddenDateDao
import com.fortitude.sendlater.data.local.MessageDao
import com.fortitude.sendlater.data.local.PeopleGroupDao
import com.fortitude.sendlater.data.local.RelationshipDao
import com.fortitude.sendlater.data.local.SendLogDao
import com.fortitude.sendlater.data.prefs.CalendarPreferencesImpl
import com.fortitude.sendlater.data.prefs.OnboardingStoreImpl
import com.fortitude.sendlater.data.repository.HiddenDatesRepositoryImpl
import com.fortitude.sendlater.data.repository.MessageRepositoryImpl
import com.fortitude.sendlater.data.repository.PeopleGroupRepositoryImpl
import com.fortitude.sendlater.data.repository.RelationshipRepositoryImpl
import com.fortitude.sendlater.data.repository.SendLogRepositoryImpl
import com.fortitude.sendlater.data.scheduler.AlarmCalendarReminderScheduler
import com.fortitude.sendlater.data.scheduler.AlarmMessageScheduler
import com.fortitude.sendlater.data.system.SystemCapabilitiesImpl
import com.fortitude.sendlater.domain.gateway.CalendarPreferences
import com.fortitude.sendlater.domain.gateway.OnboardingStore
import com.fortitude.sendlater.domain.gateway.SystemCapabilities
import com.fortitude.sendlater.domain.repository.DeviceContactsRepository
import com.fortitude.sendlater.domain.repository.HiddenDatesRepository
import com.fortitude.sendlater.domain.repository.ImportantDatesRepository
import com.fortitude.sendlater.domain.repository.MessageRepository
import com.fortitude.sendlater.domain.repository.PeopleGroupRepository
import com.fortitude.sendlater.domain.repository.RelationshipRepository
import com.fortitude.sendlater.domain.repository.SendLogRepository
import com.fortitude.sendlater.domain.scheduler.CalendarReminderScheduler
import com.fortitude.sendlater.domain.scheduler.MessageScheduler
import com.fortitude.sendlater.domain.time.TimeProvider
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.time.Instant
import java.time.ZoneId
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4)
            .build()

    @Provides
    fun messageDao(db: AppDatabase): MessageDao = db.messageDao()

    @Provides
    fun sendLogDao(db: AppDatabase): SendLogDao = db.sendLogDao()

    @Provides
    fun hiddenDateDao(db: AppDatabase): HiddenDateDao = db.hiddenDateDao()

    @Provides
    fun peopleGroupDao(db: AppDatabase): PeopleGroupDao = db.peopleGroupDao()

    @Provides
    fun relationshipDao(db: AppDatabase): RelationshipDao = db.relationshipDao()

    @Provides
    @Singleton
    @ApplicationScope
    fun applicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @Singleton
    fun timeProvider(): TimeProvider = object : TimeProvider {
        override fun now(): Instant = Instant.now()
        override fun zone(): ZoneId = ZoneId.systemDefault()
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DataBindingsModule {
    @Binds
    @Singleton
    abstract fun messageRepository(impl: MessageRepositoryImpl): MessageRepository

    @Binds
    @Singleton
    abstract fun sendLogRepository(impl: SendLogRepositoryImpl): SendLogRepository

    @Binds
    @Singleton
    abstract fun scheduler(impl: AlarmMessageScheduler): MessageScheduler

    @Binds
    @Singleton
    abstract fun capabilities(impl: SystemCapabilitiesImpl): SystemCapabilities

    @Binds
    @Singleton
    abstract fun onboardingStore(impl: OnboardingStoreImpl): OnboardingStore

    @Binds
    @Singleton
    abstract fun importantDatesRepository(impl: ImportantDatesRepositoryImpl): ImportantDatesRepository

    @Binds
    @Singleton
    abstract fun hiddenDatesRepository(impl: HiddenDatesRepositoryImpl): HiddenDatesRepository

    @Binds
    @Singleton
    abstract fun calendarPreferences(impl: CalendarPreferencesImpl): CalendarPreferences

    @Binds
    @Singleton
    abstract fun calendarReminderScheduler(impl: AlarmCalendarReminderScheduler): CalendarReminderScheduler

    @Binds
    @Singleton
    abstract fun peopleGroupRepository(impl: PeopleGroupRepositoryImpl): PeopleGroupRepository

    @Binds
    @Singleton
    abstract fun deviceContactsRepository(impl: DeviceContactsRepositoryImpl): DeviceContactsRepository

    @Binds
    @Singleton
    abstract fun relationshipRepository(impl: RelationshipRepositoryImpl): RelationshipRepository
}
