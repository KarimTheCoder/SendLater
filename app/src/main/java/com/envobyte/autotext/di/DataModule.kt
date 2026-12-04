package com.envobyte.autotext.di

import android.content.Context
import androidx.room.Room
import com.envobyte.autotext.data.calendar.ImportantDatesRepositoryImpl
import com.envobyte.autotext.data.contacts.DeviceContactsRepositoryImpl
import com.envobyte.autotext.data.local.AppDatabase
import com.envobyte.autotext.data.local.HiddenDateDao
import com.envobyte.autotext.data.local.MessageDao
import com.envobyte.autotext.data.local.PeopleGroupDao
import com.envobyte.autotext.data.local.RelationshipDao
import com.envobyte.autotext.data.local.SendLogDao
import com.envobyte.autotext.data.prefs.CalendarPreferencesImpl
import com.envobyte.autotext.data.prefs.OnboardingStoreImpl
import com.envobyte.autotext.data.repository.HiddenDatesRepositoryImpl
import com.envobyte.autotext.data.repository.MessageRepositoryImpl
import com.envobyte.autotext.data.repository.PeopleGroupRepositoryImpl
import com.envobyte.autotext.data.repository.RelationshipRepositoryImpl
import com.envobyte.autotext.data.repository.SendLogRepositoryImpl
import com.envobyte.autotext.data.scheduler.AlarmCalendarReminderScheduler
import com.envobyte.autotext.data.scheduler.AlarmMessageScheduler
import com.envobyte.autotext.data.system.SystemCapabilitiesImpl
import com.envobyte.autotext.domain.gateway.CalendarPreferences
import com.envobyte.autotext.domain.gateway.OnboardingStore
import com.envobyte.autotext.domain.gateway.SystemCapabilities
import com.envobyte.autotext.domain.repository.DeviceContactsRepository
import com.envobyte.autotext.domain.repository.HiddenDatesRepository
import com.envobyte.autotext.domain.repository.ImportantDatesRepository
import com.envobyte.autotext.domain.repository.MessageRepository
import com.envobyte.autotext.domain.repository.PeopleGroupRepository
import com.envobyte.autotext.domain.repository.RelationshipRepository
import com.envobyte.autotext.domain.repository.SendLogRepository
import com.envobyte.autotext.domain.scheduler.CalendarReminderScheduler
import com.envobyte.autotext.domain.scheduler.MessageScheduler
import com.envobyte.autotext.domain.time.TimeProvider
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
