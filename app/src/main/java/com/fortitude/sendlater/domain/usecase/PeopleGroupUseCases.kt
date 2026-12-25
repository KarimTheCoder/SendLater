package com.fortitude.sendlater.domain.usecase

import com.fortitude.sendlater.domain.model.DeviceContactCandidate
import com.fortitude.sendlater.domain.model.GroupColor
import com.fortitude.sendlater.domain.model.GroupIcon
import com.fortitude.sendlater.domain.model.GroupValidationError
import com.fortitude.sendlater.domain.model.GroupWithMembers
import com.fortitude.sendlater.domain.model.PeopleGroup
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.model.PersonValidationError
import com.fortitude.sendlater.domain.model.PersonWithGroups
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.repository.PeopleGroupRepository
import com.fortitude.sendlater.domain.time.TimeProvider
import kotlinx.coroutines.flow.Flow

class ValidatePeopleGroup {
    operator fun invoke(name: String): Set<GroupValidationError> {
        val trimmed = name.trim()
        val errors = mutableSetOf<GroupValidationError>()
        if (trimmed.isEmpty()) {
            errors += GroupValidationError.EMPTY_NAME
        } else if (trimmed.length > MAX_NAME_LENGTH) {
            errors += GroupValidationError.NAME_TOO_LONG
        }
        return errors
    }

    companion object {
        const val MAX_NAME_LENGTH = 50
    }
}

class ValidatePerson {
    operator fun invoke(
        displayName: String,
        phoneNumber: String?,
        telegramHandle: String?,
        messengerHandle: String?,
    ): Set<PersonValidationError> {
        val errors = mutableSetOf<PersonValidationError>()
        if (displayName.trim().isEmpty()) {
            errors += PersonValidationError.EMPTY_NAME
        }
        val phone = phoneNumber?.trim().orEmpty()
        val telegram = telegramHandle?.trim().orEmpty()
        val messenger = messengerHandle?.trim().orEmpty()

        if (phone.isEmpty() && telegram.isEmpty() && messenger.isEmpty()) {
            errors += PersonValidationError.NO_CONTACT_METHOD
        }
        if (phone.isNotEmpty() && !Recipient(phone).isPhoneNumber) {
            errors += PersonValidationError.INVALID_PHONE
        }
        if (telegram.isNotEmpty() && !TELEGRAM_REGEX.matches(telegram)) {
            errors += PersonValidationError.INVALID_TELEGRAM
        }
        if (messenger.isNotEmpty() && (messenger.length < MIN_MESSENGER_LEN || messenger.any(Char::isWhitespace))) {
            errors += PersonValidationError.INVALID_MESSENGER
        }
        return errors
    }

    private companion object {
        val TELEGRAM_REGEX = Regex("^@?[A-Za-z0-9_]{3,32}$")
        const val MIN_MESSENGER_LEN = 2
    }
}

class ObserveGroupsWithMembers(private val repo: PeopleGroupRepository) {
    operator fun invoke(): Flow<List<GroupWithMembers>> = repo.observeGroupsWithMembers()
}

class ObserveGroupDetail(private val repo: PeopleGroupRepository) {
    operator fun invoke(groupId: Long): Flow<GroupWithMembers?> = repo.observeGroup(groupId)
}

class ObservePeopleWithGroups(private val repo: PeopleGroupRepository) {
    operator fun invoke(): Flow<List<PersonWithGroups>> = repo.observePeopleWithGroups()
}

data class GroupDraft(
    val id: Long? = null,
    val name: String,
    val note: String? = null,
    val icon: GroupIcon = GroupIcon.GROUPS,
    val color: GroupColor = GroupColor.BLUE,
)

sealed interface SaveGroupResult {
    data class Success(val id: Long) : SaveGroupResult
    data class Invalid(val errors: Set<GroupValidationError>) : SaveGroupResult
}

class SavePeopleGroup(
    private val repo: PeopleGroupRepository,
    private val validate: ValidatePeopleGroup,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(draft: GroupDraft): SaveGroupResult {
        val errors = validate(draft.name)
        if (errors.isNotEmpty()) return SaveGroupResult.Invalid(errors)

        val now = time.now()
        val existing = draft.id?.let { repo.getGroup(it) }
        val group = PeopleGroup(
            id = draft.id ?: 0L,
            name = draft.name.trim(),
            note = draft.note?.trim()?.ifEmpty { null },
            icon = draft.icon,
            color = draft.color,
            createdAt = existing?.createdAt ?: now,
        )
        val savedId = repo.upsertGroup(group)
        return SaveGroupResult.Success(savedId)
    }
}

class DeletePeopleGroup(private val repo: PeopleGroupRepository) {
    suspend operator fun invoke(groupId: Long) = repo.deleteGroup(groupId)
}

data class PersonDraft(
    val id: Long? = null,
    val displayName: String,
    val phoneNumber: String? = null,
    val telegramHandle: String? = null,
    val messengerHandle: String? = null,
    val relationship: com.fortitude.sendlater.domain.model.Relationship? = null,
    val addToGroupId: Long? = null,
)

sealed interface SavePersonResult {
    data class Success(val id: Long) : SavePersonResult
    data class Invalid(val errors: Set<PersonValidationError>) : SavePersonResult
}

class SavePerson(
    private val repo: PeopleGroupRepository,
    private val validate: ValidatePerson,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(draft: PersonDraft): SavePersonResult {
        val errors = validate(
            displayName = draft.displayName,
            phoneNumber = draft.phoneNumber,
            telegramHandle = draft.telegramHandle,
            messengerHandle = draft.messengerHandle,
        )
        if (errors.isNotEmpty()) return SavePersonResult.Invalid(errors)

        val cleanName = draft.displayName.trim()
        val cleanPhone = draft.phoneNumber?.trim()?.ifEmpty { null }
        val cleanTelegram = draft.telegramHandle?.trim()?.ifEmpty { null }?.let {
            if (it.startsWith("@")) it else "@$it"
        }
        val cleanMessenger = draft.messengerHandle?.trim()?.ifEmpty { null }

        val now = time.now()
        val personToSave: Person = if (draft.id != null) {
            val existing = repo.getPerson(draft.id)
            Person(
                id = draft.id,
                displayName = cleanName,
                phoneNumber = cleanPhone,
                telegramHandle = cleanTelegram,
                messengerHandle = cleanMessenger,
                createdAt = existing?.createdAt ?: now,
                relationship = draft.relationship,
            )
        } else {
            val allPeople = repo.getAllPeople()
            val matchKey = Person.phoneMatchKeyOf(cleanPhone)
            val tgKey = cleanTelegram?.removePrefix("@")?.lowercase()
            val msKey = cleanMessenger?.lowercase()
            val matched = when {
                matchKey != null -> allPeople.firstOrNull { it.phoneMatchKey == matchKey }
                else -> null
            } ?: tgKey?.let { key ->
                allPeople.firstOrNull { it.telegramHandle?.trim()?.removePrefix("@")?.lowercase() == key }
            } ?: msKey?.let { key ->
                allPeople.firstOrNull { it.messengerHandle?.trim()?.lowercase() == key }
            }
            if (matched != null) {
                matched.copy(
                    displayName = cleanName.ifEmpty { matched.displayName },
                    phoneNumber = cleanPhone ?: matched.phoneNumber,
                    telegramHandle = cleanTelegram ?: matched.telegramHandle,
                    messengerHandle = cleanMessenger ?: matched.messengerHandle,
                    relationship = draft.relationship ?: matched.relationship,
                )
            } else {
                Person(
                    id = 0L,
                    displayName = cleanName,
                    phoneNumber = cleanPhone,
                    telegramHandle = cleanTelegram,
                    messengerHandle = cleanMessenger,
                    createdAt = now,
                    relationship = draft.relationship,
                )
            }
        }

        val savedId = repo.upsertPerson(personToSave)
        draft.addToGroupId?.let { groupId ->
            repo.addMembersToGroup(groupId, listOf(savedId))
        }
        return SavePersonResult.Success(savedId)
    }
}

class ImportContactsToGroup(
    private val repo: PeopleGroupRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(
        groupId: Long,
        candidates: List<DeviceContactCandidate>,
    ): Int {
        if (candidates.isEmpty()) return 0
        val existingByPhoneKey = repo.getAllPeople()
            .mapNotNull { person -> person.phoneMatchKey?.let { it to person } }
            .toMap()
            .toMutableMap()

        val resolvedIds = linkedSetOf<Long>()
        val now = time.now()

        for (candidate in candidates) {
            val cleanPhone = candidate.phoneNumber.trim()
            val cleanName = candidate.displayName.trim().ifEmpty { cleanPhone }
            if (cleanPhone.isEmpty()) continue
            val key = Person.phoneMatchKeyOf(cleanPhone)
            val existing = key?.let { existingByPhoneKey[it] }
            if (existing != null) {
                resolvedIds += existing.id
            } else {
                val created = Person(
                    id = 0L,
                    displayName = cleanName,
                    phoneNumber = cleanPhone,
                    createdAt = now,
                    relationship = candidate.relationship,
                )
                val newId = repo.upsertPerson(created)
                val saved = created.copy(id = newId)
                if (key != null) {
                    existingByPhoneKey[key] = saved
                }
                resolvedIds += newId
            }
        }

        if (resolvedIds.isNotEmpty()) {
            repo.addMembersToGroup(groupId, resolvedIds)
        }
        return resolvedIds.size
    }
}

class AddExistingPeopleToGroup(private val repo: PeopleGroupRepository) {
    suspend operator fun invoke(groupId: Long, personIds: Collection<Long>) {
        if (personIds.isNotEmpty()) {
            repo.addMembersToGroup(groupId, personIds)
        }
    }
}

class RemovePersonFromGroup(private val repo: PeopleGroupRepository) {
    suspend operator fun invoke(groupId: Long, personId: Long) =
        repo.removeMemberFromGroup(groupId, personId)
}

class DeletePerson(private val repo: PeopleGroupRepository) {
    suspend operator fun invoke(personId: Long) = repo.deletePerson(personId)
}
