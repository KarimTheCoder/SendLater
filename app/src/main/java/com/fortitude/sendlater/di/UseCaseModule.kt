package com.fortitude.sendlater.di

import com.fortitude.sendlater.domain.gateway.CalendarPreferences
import com.fortitude.sendlater.domain.repository.HiddenDatesRepository
import com.fortitude.sendlater.domain.repository.ImportantDatesRepository
import com.fortitude.sendlater.domain.repository.MessageRepository
import com.fortitude.sendlater.domain.repository.PeopleGroupRepository
import com.fortitude.sendlater.domain.repository.RelationshipRepository
import com.fortitude.sendlater.domain.repository.SendLogRepository
import com.fortitude.sendlater.domain.scheduler.MessageScheduler
import com.fortitude.sendlater.domain.time.TimeProvider
import com.fortitude.sendlater.domain.usecase.AcceptGroupSuggestion
import com.fortitude.sendlater.domain.usecase.AddExistingPeopleToGroup
import com.fortitude.sendlater.domain.usecase.BuildGroupSuggestions
import com.fortitude.sendlater.domain.usecase.BuildUpcomingImportantDates
import com.fortitude.sendlater.domain.usecase.DeletePeopleGroup
import com.fortitude.sendlater.domain.usecase.DeletePerson
import com.fortitude.sendlater.domain.usecase.DeleteScheduledMessage
import com.fortitude.sendlater.domain.usecase.DismissGroupSuggestion
import com.fortitude.sendlater.domain.usecase.FindDueCalendarReminders
import com.fortitude.sendlater.domain.usecase.GetScheduledMessage
import com.fortitude.sendlater.domain.usecase.HandleAlarmFired
import com.fortitude.sendlater.domain.usecase.ImportContactsToGroup
import com.fortitude.sendlater.domain.usecase.ManageHiddenDates
import com.fortitude.sendlater.domain.usecase.ObserveGroupDetail
import com.fortitude.sendlater.domain.usecase.ObserveGroupsWithMembers
import com.fortitude.sendlater.domain.usecase.ObservePeopleWithGroups
import com.fortitude.sendlater.domain.usecase.ObserveRecentRecipients
import com.fortitude.sendlater.domain.usecase.ObserveScheduledMessage
import com.fortitude.sendlater.domain.usecase.ObserveScheduledMessages
import com.fortitude.sendlater.domain.usecase.ObserveSendHistory
import com.fortitude.sendlater.domain.usecase.ObserveUpcomingScheduledMessages
import com.fortitude.sendlater.domain.usecase.RecordSendResult
import com.fortitude.sendlater.domain.usecase.RejectScheduledMessage
import com.fortitude.sendlater.domain.usecase.RemovePersonFromGroup
import com.fortitude.sendlater.domain.usecase.RescheduleAll
import com.fortitude.sendlater.domain.usecase.ResolveComposeRecipients
import com.fortitude.sendlater.domain.usecase.SavePeopleGroup
import com.fortitude.sendlater.domain.usecase.SavePerson
import com.fortitude.sendlater.domain.usecase.SaveScheduledMessage
import com.fortitude.sendlater.domain.usecase.SetMessagePaused
import com.fortitude.sendlater.domain.usecase.SetRelationshipOverride
import com.fortitude.sendlater.domain.usecase.SnoozeScheduledMessage
import com.fortitude.sendlater.domain.usecase.ValidateMessage
import com.fortitude.sendlater.domain.usecase.ValidatePeopleGroup
import com.fortitude.sendlater.domain.usecase.ValidatePerson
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
