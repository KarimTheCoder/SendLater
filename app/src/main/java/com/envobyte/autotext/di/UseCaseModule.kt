package com.envobyte.autotext.di

import com.envobyte.autotext.domain.gateway.CalendarPreferences
import com.envobyte.autotext.domain.repository.HiddenDatesRepository
import com.envobyte.autotext.domain.repository.ImportantDatesRepository
import com.envobyte.autotext.domain.repository.MessageRepository
import com.envobyte.autotext.domain.repository.PeopleGroupRepository
import com.envobyte.autotext.domain.repository.RelationshipRepository
import com.envobyte.autotext.domain.repository.SendLogRepository
import com.envobyte.autotext.domain.scheduler.MessageScheduler
import com.envobyte.autotext.domain.time.TimeProvider
import com.envobyte.autotext.domain.usecase.AcceptGroupSuggestion
import com.envobyte.autotext.domain.usecase.AddExistingPeopleToGroup
import com.envobyte.autotext.domain.usecase.BuildGroupSuggestions
import com.envobyte.autotext.domain.usecase.BuildUpcomingImportantDates
import com.envobyte.autotext.domain.usecase.DeletePeopleGroup
import com.envobyte.autotext.domain.usecase.DeletePerson
import com.envobyte.autotext.domain.usecase.DeleteScheduledMessage
import com.envobyte.autotext.domain.usecase.DismissGroupSuggestion
import com.envobyte.autotext.domain.usecase.FindDueCalendarReminders
import com.envobyte.autotext.domain.usecase.GetScheduledMessage
import com.envobyte.autotext.domain.usecase.HandleAlarmFired
import com.envobyte.autotext.domain.usecase.ImportContactsToGroup
import com.envobyte.autotext.domain.usecase.ManageHiddenDates
import com.envobyte.autotext.domain.usecase.ObserveGroupDetail
import com.envobyte.autotext.domain.usecase.ObserveGroupsWithMembers
import com.envobyte.autotext.domain.usecase.ObservePeopleWithGroups
import com.envobyte.autotext.domain.usecase.ObserveRecentRecipients
import com.envobyte.autotext.domain.usecase.ObserveScheduledMessage
import com.envobyte.autotext.domain.usecase.ObserveScheduledMessages
import com.envobyte.autotext.domain.usecase.ObserveSendHistory
import com.envobyte.autotext.domain.usecase.ObserveUpcomingScheduledMessages
import com.envobyte.autotext.domain.usecase.RecordSendResult
import com.envobyte.autotext.domain.usecase.RejectScheduledMessage
import com.envobyte.autotext.domain.usecase.RemovePersonFromGroup
import com.envobyte.autotext.domain.usecase.RescheduleAll
import com.envobyte.autotext.domain.usecase.ResolveComposeRecipients
import com.envobyte.autotext.domain.usecase.SavePeopleGroup
import com.envobyte.autotext.domain.usecase.SavePerson
import com.envobyte.autotext.domain.usecase.SaveScheduledMessage
import com.envobyte.autotext.domain.usecase.SetMessagePaused
import com.envobyte.autotext.domain.usecase.SetRelationshipOverride
import com.envobyte.autotext.domain.usecase.SnoozeScheduledMessage
import com.envobyte.autotext.domain.usecase.ValidateMessage
import com.envobyte.autotext.domain.usecase.ValidatePeopleGroup
import com.envobyte.autotext.domain.usecase.ValidatePerson
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Domain use cases are plain Kotlin classes; they are wired here so the domain stays DI-free. */
@Module
@InstallIn(SingletonComponent::class)
object UseCaseModule {
    @Provides fun validateMessage() = ValidateMessage()

    @Provides
    fun saveScheduledMessage(repo: MessageRepository, scheduler: MessageScheduler, time: TimeProvider, validate: ValidateMessage) =
        SaveScheduledMessage(repo, scheduler, time, validate)

    @Provides fun observeScheduledMessages(repo: MessageRepository) = ObserveScheduledMessages(repo)
    @Provides fun observeUpcomingScheduledMessages(repo: MessageRepository) = ObserveUpcomingScheduledMessages(repo)
    @Provides fun observeScheduledMessage(repo: MessageRepository) = ObserveScheduledMessage(repo)
    @Provides fun getScheduledMessage(repo: MessageRepository) = GetScheduledMessage(repo)
    @Provides fun observeSendHistory(logs: SendLogRepository) = ObserveSendHistory(logs)

    @Provides
    fun deleteScheduledMessage(repo: MessageRepository, scheduler: MessageScheduler) = DeleteScheduledMessage(repo, scheduler)

    @Provides
    fun setMessagePaused(repo: MessageRepository, scheduler: MessageScheduler, time: TimeProvider) =
        SetMessagePaused(repo, scheduler, time)

    @Provides
    fun handleAlarmFired(repo: MessageRepository, scheduler: MessageScheduler, time: TimeProvider) =
        HandleAlarmFired(repo, scheduler, time)

    @Provides
    fun recordSendResult(repo: MessageRepository, logs: SendLogRepository, time: TimeProvider) =
        RecordSendResult(repo, logs, time)

    @Provides
    fun rescheduleAll(repo: MessageRepository, scheduler: MessageScheduler, record: RecordSendResult, time: TimeProvider) =
        RescheduleAll(repo, scheduler, record, time)

    @Provides
    fun snoozeScheduledMessage(repo: MessageRepository, scheduler: MessageScheduler, time: TimeProvider) =
        SnoozeScheduledMessage(repo, scheduler, time)

    @Provides
    fun rejectScheduledMessage(repo: MessageRepository, logs: SendLogRepository, time: TimeProvider) =
        RejectScheduledMessage(repo, logs, time)

    @Provides fun buildUpcomingImportantDates() = BuildUpcomingImportantDates()

    @Provides
    fun manageHiddenDates(repo: HiddenDatesRepository) = ManageHiddenDates(repo)

    @Provides
    fun findDueCalendarReminders(
        datesRepo: ImportantDatesRepository,
        messageRepo: MessageRepository,
        hiddenRepo: HiddenDatesRepository,
        buildUpcoming: BuildUpcomingImportantDates,
        prefs: CalendarPreferences,
        time: TimeProvider,
    ) = FindDueCalendarReminders(datesRepo, messageRepo, hiddenRepo, buildUpcoming, prefs, time)

    @Provides fun validatePeopleGroup() = ValidatePeopleGroup()
    @Provides fun validatePerson() = ValidatePerson()
    @Provides fun observeGroupsWithMembers(repo: PeopleGroupRepository) = ObserveGroupsWithMembers(repo)
    @Provides fun observeGroupDetail(repo: PeopleGroupRepository) = ObserveGroupDetail(repo)
    @Provides fun observePeopleWithGroups(repo: PeopleGroupRepository) = ObservePeopleWithGroups(repo)

    @Provides
    fun savePeopleGroup(repo: PeopleGroupRepository, validate: ValidatePeopleGroup, time: TimeProvider) =
        SavePeopleGroup(repo, validate, time)

    @Provides fun deletePeopleGroup(repo: PeopleGroupRepository) = DeletePeopleGroup(repo)

    @Provides
    fun savePerson(repo: PeopleGroupRepository, validate: ValidatePerson, time: TimeProvider) =
        SavePerson(repo, validate, time)

    @Provides
    fun importContactsToGroup(repo: PeopleGroupRepository, time: TimeProvider) =
        ImportContactsToGroup(repo, time)

    @Provides fun addExistingPeopleToGroup(repo: PeopleGroupRepository) = AddExistingPeopleToGroup(repo)
    @Provides fun removePersonFromGroup(repo: PeopleGroupRepository) = RemovePersonFromGroup(repo)
    @Provides fun deletePerson(repo: PeopleGroupRepository) = DeletePerson(repo)
    @Provides fun buildGroupSuggestions() = BuildGroupSuggestions()

    @Provides
    fun acceptGroupSuggestion(groupRepo: PeopleGroupRepository, time: TimeProvider) =
        AcceptGroupSuggestion(groupRepo, time)

    @Provides
    fun setRelationshipOverride(
        relationshipRepo: RelationshipRepository,
        groupRepo: PeopleGroupRepository,
    ) = SetRelationshipOverride(relationshipRepo, groupRepo)

    @Provides
    fun dismissGroupSuggestion(relationshipRepo: RelationshipRepository) =
        DismissGroupSuggestion(relationshipRepo)

    @Provides fun resolveComposeRecipients(validate: ValidateMessage) = ResolveComposeRecipients(validate)

    @Provides
    fun observeRecentRecipients(
        messages: MessageRepository,
        logs: SendLogRepository,
        resolve: ResolveComposeRecipients,
    ) = ObserveRecentRecipients(messages, logs, resolve)
}
