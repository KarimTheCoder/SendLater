package com.fortitude.sendlater.presentation.ui.groups

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fortitude.sendlater.domain.gateway.SystemCapabilities
import com.fortitude.sendlater.domain.model.DeviceContactCandidate
import com.fortitude.sendlater.domain.model.GroupWithMembers
import com.fortitude.sendlater.domain.model.Person
import com.fortitude.sendlater.domain.repository.DeviceContactsRepository
import com.fortitude.sendlater.domain.usecase.AddExistingPeopleToGroup
import com.fortitude.sendlater.domain.usecase.DeletePeopleGroup
import com.fortitude.sendlater.domain.usecase.GroupDraft
import com.fortitude.sendlater.domain.usecase.ImportContactsToGroup
import com.fortitude.sendlater.domain.usecase.ObserveGroupDetail
import com.fortitude.sendlater.domain.usecase.ObservePeopleWithGroups
import com.fortitude.sendlater.domain.usecase.PersonDraft
import com.fortitude.sendlater.domain.usecase.RemovePersonFromGroup
import com.fortitude.sendlater.domain.usecase.SaveGroupResult
import com.fortitude.sendlater.domain.usecase.SavePeopleGroup
import com.fortitude.sendlater.domain.usecase.SavePerson
import com.fortitude.sendlater.domain.usecase.SavePersonResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class AddMembersMode {
    CONTACTS,
    SAVED_PEOPLE,
}

sealed interface GroupDetailEvent {
    data object GroupDeleted : GroupDetailEvent
}

private data class GroupDetailControls(
    val memberQuery: String = "",
    val hasContactsPermission: Boolean = false,
    val isLoadingContacts: Boolean = false,
    val showAddMembersDialog: Boolean = false,
    val addMembersMode: AddMembersMode = AddMembersMode.CONTACTS,
    val pickerQuery: String = "",
    val selectedContactKeys: Set<Pair<Long, String>> = emptySet(),
    val selectedSavedPersonIds: Set<Long> = emptySet(),
    val groupEditor: GroupEditorState? = null,
    val personEditor: PersonEditorState? = null,
    val showDeleteGroupConfirm: Boolean = false,
)

data class GroupDetailUiState(
    val isLoading: Boolean = true,
    val groupWithMembers: GroupWithMembers? = null,
    val memberQuery: String = "",
    val filteredMembers: List<Person> = emptyList(),
    val hasContactsPermission: Boolean = false,
    val isLoadingContacts: Boolean = false,
    val deviceContacts: List<DeviceContactCandidate> = emptyList(),
    val availableSavedPeople: List<Person> = emptyList(),
    val showAddMembersDialog: Boolean = false,
    val addMembersMode: AddMembersMode = AddMembersMode.CONTACTS,
    val pickerQuery: String = "",
    val selectedContactKeys: Set<Pair<Long, String>> = emptySet(),
    val selectedSavedPersonIds: Set<Long> = emptySet(),
    val groupEditor: GroupEditorState? = null,
    val personEditor: PersonEditorState? = null,
    val showDeleteGroupConfirm: Boolean = false,
)

@HiltViewModel
class GroupDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    observeGroupDetail: ObserveGroupDetail,
    observePeopleWithGroups: ObservePeopleWithGroups,
    private val deviceContactsRepository: DeviceContactsRepository,
    private val savePeopleGroup: SavePeopleGroup,
    private val deletePeopleGroup: DeletePeopleGroup,
    private val savePerson: SavePerson,
    private val importContactsToGroup: ImportContactsToGroup,
    private val addExistingPeopleToGroup: AddExistingPeopleToGroup,
    private val removePersonFromGroup: RemovePersonFromGroup,
    private val capabilities: SystemCapabilities,
) : ViewModel() {

    private val groupId: Long = savedStateHandle.get<Long>("groupId") ?: -1L
    private val deviceContactsFlow = MutableStateFlow<List<DeviceContactCandidate>>(emptyList())
    private val controls = MutableStateFlow(
        GroupDetailControls(hasContactsPermission = capabilities.hasContactsPermission()),
    )

    private val _events = MutableSharedFlow<GroupDetailEvent>()
    val events: SharedFlow<GroupDetailEvent> = _events.asSharedFlow()

    val uiState: StateFlow<GroupDetailUiState> = combine(
        observeGroupDetail(groupId),
        observePeopleWithGroups(),
        deviceContactsFlow,
        controls,
    ) { detail, allPeople, contacts, ctrl ->
        val members = detail?.members.orEmpty()
        val memberIds = members.map(Person::id).toSet()

        val mq = ctrl.memberQuery.trim().lowercase()
        val filteredMembers = if (mq.isEmpty()) {
            members
        } else {
            members.filter { m ->
                m.displayName.lowercase().contains(mq) ||
                    m.phoneNumber?.lowercase()?.contains(mq) == true ||
                    m.telegramHandle?.lowercase()?.contains(mq) == true ||
                    m.messengerHandle?.lowercase()?.contains(mq) == true
            }
        }

        val pq = ctrl.pickerQuery.trim().lowercase()
        val filteredContacts = if (pq.isEmpty()) {
            contacts
        } else {
            contacts.filter { c ->
                c.displayName.lowercase().contains(pq) || c.phoneNumber.lowercase().contains(pq)
            }
        }

        val availableSaved = allPeople.map { it.person }
            .filterNot { it.id in memberIds }
            .let { list ->
                if (pq.isEmpty()) {
                    list
                } else {
                    list.filter { p ->
                        p.displayName.lowercase().contains(pq) ||
                            p.phoneNumber?.lowercase()?.contains(pq) == true ||
                            p.telegramHandle?.lowercase()?.contains(pq) == true ||
                            p.messengerHandle?.lowercase()?.contains(pq) == true
                    }
                }
            }

        GroupDetailUiState(
            isLoading = false,
            groupWithMembers = detail,
            memberQuery = ctrl.memberQuery,
            filteredMembers = filteredMembers,
            hasContactsPermission = ctrl.hasContactsPermission,
            isLoadingContacts = ctrl.isLoadingContacts,
            deviceContacts = filteredContacts,
            availableSavedPeople = availableSaved,
            showAddMembersDialog = ctrl.showAddMembersDialog,
            addMembersMode = ctrl.addMembersMode,
            pickerQuery = ctrl.pickerQuery,
            selectedContactKeys = ctrl.selectedContactKeys,
            selectedSavedPersonIds = ctrl.selectedSavedPersonIds,
            groupEditor = ctrl.groupEditor,
            personEditor = ctrl.personEditor,
            showDeleteGroupConfirm = ctrl.showDeleteGroupConfirm,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = GroupDetailUiState(),
    )

    fun refreshContacts() {
        val granted = capabilities.hasContactsPermission()
        controls.update { it.copy(hasContactsPermission = granted, isLoadingContacts = granted) }
        if (!granted) {
            deviceContactsFlow.value = emptyList()
            return
        }
        viewModelScope.launch {
            val loaded = deviceContactsRepository.fetchDeviceContacts()
            deviceContactsFlow.value = loaded
            controls.update { it.copy(isLoadingContacts = false) }
        }
    }

    fun updateMemberQuery(query: String) {
        controls.update { it.copy(memberQuery = query) }
    }

    fun openAddMembersDialog() {
        controls.update {
            it.copy(
                showAddMembersDialog = true,
                pickerQuery = "",
                selectedContactKeys = emptySet(),
                selectedSavedPersonIds = emptySet(),
            )
        }
        refreshContacts()
    }

    fun dismissAddMembersDialog() {
        controls.update {
            it.copy(
                showAddMembersDialog = false,
                selectedContactKeys = emptySet(),
                selectedSavedPersonIds = emptySet(),
            )
        }
    }

    fun selectAddMembersMode(mode: AddMembersMode) {
        controls.update { it.copy(addMembersMode = mode) }
    }

    fun updatePickerQuery(query: String) {
        controls.update { it.copy(pickerQuery = query) }
    }

    fun toggleContactCandidate(candidate: DeviceContactCandidate) {
        val key = candidate.contactId to candidate.phoneNumber
        controls.update { ctrl ->
            val updated = if (key in ctrl.selectedContactKeys) {
                ctrl.selectedContactKeys - key
            } else {
                ctrl.selectedContactKeys + key
            }
            ctrl.copy(selectedContactKeys = updated)
        }
    }

    fun toggleSavedPerson(personId: Long) {
        controls.update { ctrl ->
            val updated = if (personId in ctrl.selectedSavedPersonIds) {
                ctrl.selectedSavedPersonIds - personId
            } else {
                ctrl.selectedSavedPersonIds + personId
            }
            ctrl.copy(selectedSavedPersonIds = updated)
        }
    }

    fun confirmAddSelectedMembers() {
        val ctrl = controls.value
        val contactKeys = ctrl.selectedContactKeys
        val savedIds = ctrl.selectedSavedPersonIds
        val mode = ctrl.addMembersMode
        controls.update {
            it.copy(
                showAddMembersDialog = false,
                selectedContactKeys = emptySet(),
                selectedSavedPersonIds = emptySet(),
            )
        }
        viewModelScope.launch {
            if (mode == AddMembersMode.CONTACTS && contactKeys.isNotEmpty()) {
                val chosen = deviceContactsFlow.value.filter { (it.contactId to it.phoneNumber) in contactKeys }
                importContactsToGroup(groupId, chosen)
            } else if (mode == AddMembersMode.SAVED_PEOPLE && savedIds.isNotEmpty()) {
                addExistingPeopleToGroup(groupId, savedIds)
            }
        }
    }

    fun addSinglePickedContact(displayName: String, phoneNumber: String) {
        controls.update { it.copy(showAddMembersDialog = false) }
        viewModelScope.launch {
            importContactsToGroup(
                groupId = groupId,
                candidates = listOf(
                    DeviceContactCandidate(
                        contactId = -1L,
                        displayName = displayName,
                        phoneNumber = phoneNumber,
                    ),
                ),
            )
        }
    }

    fun openManualAddToGroup() {
        controls.update {
            it.copy(
                showAddMembersDialog = false,
                personEditor = PersonEditorState(addToGroupId = groupId),
            )
        }
    }

    fun openEditMember(person: Person) {
        controls.update {
            it.copy(
                personEditor = PersonEditorState(
                    editingId = person.id,
                    displayName = person.displayName,
                    phoneNumber = person.phoneNumber.orEmpty(),
                    telegramHandle = person.telegramHandle.orEmpty(),
                    messengerHandle = person.messengerHandle.orEmpty(),
                    relationship = person.relationship,
                ),
            )
        }
    }

    fun updatePersonEditor(transform: (PersonEditorState) -> PersonEditorState) {
        controls.update { ctrl ->
            val current = ctrl.personEditor ?: return@update ctrl
            ctrl.copy(personEditor = transform(current))
        }
    }

    fun dismissPersonEditor() {
        controls.update { it.copy(personEditor = null) }
    }

    fun saveEditedPerson() {
        val editor = controls.value.personEditor ?: return
        if (editor.isSaving) return
        controls.update { it.copy(personEditor = editor.copy(isSaving = true)) }
        viewModelScope.launch {
            val result = savePerson(
                PersonDraft(
                    id = editor.editingId,
                    displayName = editor.displayName,
                    phoneNumber = editor.phoneNumber,
                    telegramHandle = editor.telegramHandle,
                    messengerHandle = editor.messengerHandle,
                    relationship = editor.relationship,
                    addToGroupId = editor.addToGroupId,
                ),
            )
            when (result) {
                is SavePersonResult.Success -> controls.update { it.copy(personEditor = null) }
                is SavePersonResult.Invalid -> controls.update {
                    it.copy(personEditor = it.personEditor?.copy(isSaving = false, errors = result.errors))
                }
            }
        }
    }

    fun removeMember(personId: Long) {
        viewModelScope.launch {
            removePersonFromGroup(groupId, personId)
        }
    }

    fun openEditGroup() {
        val group = uiState.value.groupWithMembers?.group ?: return
        controls.update {
            it.copy(
                groupEditor = GroupEditorState(
                    editingId = group.id,
                    name = group.name,
                    note = group.note.orEmpty(),
                    icon = group.icon,
                    color = group.color,
                ),
            )
        }
    }

    fun updateGroupEditor(transform: (GroupEditorState) -> GroupEditorState) {
        controls.update { ctrl ->
            val current = ctrl.groupEditor ?: return@update ctrl
            ctrl.copy(groupEditor = transform(current))
        }
    }

    fun dismissGroupEditor() {
        controls.update { it.copy(groupEditor = null) }
    }

    fun saveGroup() {
        val editor = controls.value.groupEditor ?: return
        if (editor.isSaving) return
        controls.update { it.copy(groupEditor = editor.copy(isSaving = true)) }
        viewModelScope.launch {
            val result = savePeopleGroup(
                GroupDraft(
                    id = editor.editingId,
                    name = editor.name,
                    note = editor.note,
                    icon = editor.icon,
                    color = editor.color,
                ),
            )
            when (result) {
                is SaveGroupResult.Success -> controls.update { it.copy(groupEditor = null) }
                is SaveGroupResult.Invalid -> controls.update {
                    it.copy(groupEditor = it.groupEditor?.copy(isSaving = false, errors = result.errors))
                }
            }
        }
    }

    fun requestDeleteGroup() {
        controls.update { it.copy(showDeleteGroupConfirm = true) }
    }

    fun cancelDeleteGroup() {
        controls.update { it.copy(showDeleteGroupConfirm = false) }
    }

    fun confirmDeleteGroup() {
        controls.update { it.copy(showDeleteGroupConfirm = false) }
        viewModelScope.launch {
            deletePeopleGroup(groupId)
            _events.emit(GroupDetailEvent.GroupDeleted)
        }
    }
}
