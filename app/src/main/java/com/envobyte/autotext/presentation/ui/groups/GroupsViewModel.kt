package com.envobyte.autotext.presentation.ui.groups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.envobyte.autotext.domain.gateway.SystemCapabilities
import com.envobyte.autotext.domain.model.GroupColor
import com.envobyte.autotext.domain.model.GroupIcon
import com.envobyte.autotext.domain.model.GroupPreset
import com.envobyte.autotext.domain.model.GroupSuggestion
import com.envobyte.autotext.domain.model.GroupValidationError
import com.envobyte.autotext.domain.model.GroupWithMembers
import com.envobyte.autotext.domain.model.ImportantDate
import com.envobyte.autotext.domain.model.PeopleGroup
import com.envobyte.autotext.domain.model.Person
import com.envobyte.autotext.domain.model.PersonValidationError
import com.envobyte.autotext.domain.model.PersonWithGroups
import com.envobyte.autotext.domain.model.Platform
import com.envobyte.autotext.domain.model.Relationship
import com.envobyte.autotext.domain.model.RelationshipOverride
import com.envobyte.autotext.domain.repository.ImportantDatesRepository
import com.envobyte.autotext.domain.repository.RelationshipRepository
import com.envobyte.autotext.domain.usecase.AcceptGroupSuggestion
import com.envobyte.autotext.domain.usecase.BuildGroupSuggestions
import com.envobyte.autotext.domain.usecase.DeletePeopleGroup
import com.envobyte.autotext.domain.usecase.DeletePerson
import com.envobyte.autotext.domain.usecase.DismissGroupSuggestion
import com.envobyte.autotext.domain.usecase.GroupDraft
import com.envobyte.autotext.domain.usecase.ObserveGroupsWithMembers
import com.envobyte.autotext.domain.usecase.ObservePeopleWithGroups
import com.envobyte.autotext.domain.usecase.ObserveRecentRecipients
import com.envobyte.autotext.domain.usecase.PersonDraft
import com.envobyte.autotext.domain.usecase.RecentRecipient
import com.envobyte.autotext.domain.usecase.ResolveComposeRecipients
import com.envobyte.autotext.domain.usecase.SaveGroupResult
import com.envobyte.autotext.domain.usecase.SavePeopleGroup
import com.envobyte.autotext.domain.usecase.SavePerson
import com.envobyte.autotext.domain.usecase.SavePersonResult
import com.envobyte.autotext.presentation.ui.recipients.RecipientSelection
import com.envobyte.autotext.presentation.ui.recipients.RecipientSelectionHandoff
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class GroupEditorState(
    val editingId: Long? = null,
    val name: String = "",
    val note: String = "",
    val icon: GroupIcon = GroupIcon.GROUPS,
    val color: GroupColor = GroupColor.BLUE,
    val errors: Set<GroupValidationError> = emptySet(),
    val isSaving: Boolean = false,
)

data class PersonEditorState(
    val editingId: Long? = null,
    val displayName: String = "",
    val phoneNumber: String = "",
    val telegramHandle: String = "",
    val messengerHandle: String = "",
    val relationship: Relationship? = null,
    val addToGroupId: Long? = null,
    val errors: Set<PersonValidationError> = emptySet(),
    val isSaving: Boolean = false,
)

private data class SuggestionInputs(
    val dates: List<ImportantDate>,
    val overrides: List<RelationshipOverride>,
    val dismissed: Set<String>,
)

private data class GroupsControls(
    val query: String = "",
    val groupEditor: GroupEditorState? = null,
    val personEditor: PersonEditorState? = null,
    val pendingDeleteGroup: PeopleGroup? = null,
    val pendingDeletePerson: Person? = null,
)

data class GroupsUiState(
    val isLoading: Boolean = true,
    val query: String = "",
    val recents: List<RecentRecipient> = emptyList(),
    val allRecentsCount: Int = 0,
    val groups: List<GroupWithMembers> = emptyList(),
    val allGroupsCount: Int = 0,
    val people: List<PersonWithGroups> = emptyList(),
    val allPeopleCount: Int = 0,
    val suggestions: List<GroupSuggestion> = emptyList(),
    val groupEditor: GroupEditorState? = null,
    val personEditor: PersonEditorState? = null,
    val pendingDeleteGroup: PeopleGroup? = null,
    val pendingDeletePerson: Person? = null,
)

@HiltViewModel
class GroupsViewModel @Inject constructor(
    observeGroupsWithMembers: ObserveGroupsWithMembers,
    observePeopleWithGroups: ObservePeopleWithGroups,
    observeRecentRecipients: ObserveRecentRecipients,
    private val importantDatesRepository: ImportantDatesRepository,
    relationshipRepository: RelationshipRepository,
    private val capabilities: SystemCapabilities,
    private val buildGroupSuggestions: BuildGroupSuggestions,
    private val acceptGroupSuggestion: AcceptGroupSuggestion,
    private val dismissGroupSuggestion: DismissGroupSuggestion,
    private val savePeopleGroup: SavePeopleGroup,
    private val deletePeopleGroup: DeletePeopleGroup,
    private val savePerson: SavePerson,
    private val deletePerson: DeletePerson,
    private val resolveComposeRecipients: ResolveComposeRecipients,
    private val handoff: RecipientSelectionHandoff = RecipientSelectionHandoff(),
) : ViewModel() {

    private val deviceDates = MutableStateFlow<List<ImportantDate>>(emptyList())
    private val controls = MutableStateFlow(GroupsControls())

    private val suggestionInputs = combine(
        deviceDates,
        relationshipRepository.observeOverrides(),
        relationshipRepository.observeDismissedSuggestions(),
        ::SuggestionInputs,
    )

    val uiState: StateFlow<GroupsUiState> = combine(
        observeGroupsWithMembers(),
        observePeopleWithGroups(),
        observeRecentRecipients(),
        suggestionInputs,
        controls,
    ) { groups, people, recents, inputs, ctrl ->
        val q = ctrl.query.trim().lowercase()
        val filteredRecents = if (q.isEmpty()) {
            recents
        } else {
            recents.filter { r ->
                r.recipient.label.lowercase().contains(q) ||
                    r.recipient.address.lowercase().contains(q)
            }
        }
        val filteredGroups = if (q.isEmpty()) {
            groups
        } else {
            groups.filter { g ->
                g.group.name.lowercase().contains(q) ||
                    g.group.note?.lowercase()?.contains(q) == true ||
                    g.members.any { it.displayName.lowercase().contains(q) }
            }
        }
        val filteredPeople = if (q.isEmpty()) {
            people
        } else {
            people.filter { p ->
                p.person.displayName.lowercase().contains(q) ||
                    p.person.phoneNumber?.lowercase()?.contains(q) == true ||
                    p.person.telegramHandle?.lowercase()?.contains(q) == true ||
                    p.person.messengerHandle?.lowercase()?.contains(q) == true ||
                    p.groups.any { it.name.lowercase().contains(q) }
            }
        }
        val suggestions = buildGroupSuggestions(
            dates = inputs.dates,
            peopleWithGroups = people,
            groupsWithMembers = groups,
            overrides = inputs.overrides,
            dismissedSuggestions = inputs.dismissed,
        )
        GroupsUiState(
            isLoading = false,
            query = ctrl.query,
            recents = filteredRecents,
            allRecentsCount = recents.size,
            groups = filteredGroups,
            allGroupsCount = groups.size,
            people = filteredPeople,
            allPeopleCount = people.size,
            suggestions = suggestions,
            groupEditor = ctrl.groupEditor,
            personEditor = ctrl.personEditor,
            pendingDeleteGroup = ctrl.pendingDeleteGroup,
            pendingDeletePerson = ctrl.pendingDeletePerson,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = GroupsUiState(),
    )

    init {
        refreshSuggestions()
    }

    fun recentKey(recent: RecentRecipient): String =
        resolveComposeRecipients.recipientDedupKey(recent.recipient)

    fun stageComposeForRecent(recent: RecentRecipient) {
        val targetKey = recentKey(recent)
        val matched = uiState.value.people.firstOrNull { entry ->
            Platform.entries.any { platform ->
                entry.person.recipientFor(platform)?.let { target ->
                    resolveComposeRecipients.recipientDedupKey(target) == targetKey
                } == true
            }
        }
        val selection = if (matched != null) {
            RecipientSelection(selectedPersonIds = listOf(matched.person.id))
        } else {
            RecipientSelection(directRecipients = listOf(recent.recipient))
        }
        handoff.putInitialForCompose(selection)
    }

    fun stageComposeForPerson(person: Person) {
        handoff.putInitialForCompose(RecipientSelection(selectedPersonIds = listOf(person.id)))
    }

    fun stageComposeForGroup(groupId: Long) {
        handoff.putInitialForCompose(RecipientSelection(selectedGroupIds = listOf(groupId)))
    }

    fun refreshSuggestions() {
        val hasPerm = capabilities.hasContactsPermission() || capabilities.hasCalendarPermission()
        if (!hasPerm) {
            deviceDates.value = emptyList()
            return
        }
        viewModelScope.launch {
            deviceDates.value = importantDatesRepository.fetchDeviceImportantDates()
        }
    }

    fun acceptSuggestion(suggestion: GroupSuggestion) {
        viewModelScope.launch {
            acceptGroupSuggestion(suggestion)
        }
    }

    fun dismissSuggestion(suggestion: GroupSuggestion) {
        viewModelScope.launch {
            dismissGroupSuggestion(suggestion.suggestionKey)
        }
    }

    fun updateQuery(query: String) {
        controls.update { it.copy(query = query) }
    }

    fun openNewGroup(preset: GroupPreset? = null) {
        controls.update {
            it.copy(
                groupEditor = if (preset != null) {
                    GroupEditorState(name = preset.name, icon = preset.icon, color = preset.color)
                } else {
                    GroupEditorState()
                },
            )
        }
    }

    fun openEditGroup(group: PeopleGroup) {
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
                    it.copy(
                        groupEditor = it.groupEditor?.copy(isSaving = false, errors = result.errors),
                    )
                }
            }
        }
    }

    fun requestDeleteGroup(group: PeopleGroup) {
        controls.update { it.copy(pendingDeleteGroup = group) }
    }

    fun cancelDeleteGroup() {
        controls.update { it.copy(pendingDeleteGroup = null) }
    }

    fun confirmDeleteGroup() {
        val group = controls.value.pendingDeleteGroup ?: return
        controls.update { it.copy(pendingDeleteGroup = null) }
        viewModelScope.launch {
            deletePeopleGroup(group.id)
        }
    }

    fun openNewPerson() {
        controls.update { it.copy(personEditor = PersonEditorState()) }
    }

    fun openEditPerson(person: Person) {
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
                    it.copy(
                        personEditor = it.personEditor?.copy(isSaving = false, errors = result.errors),
                    )
                }
            }
        }
    }

    fun requestDeletePerson(person: Person) {
        controls.update { it.copy(pendingDeletePerson = person) }
    }

    fun cancelDeletePerson() {
        controls.update { it.copy(pendingDeletePerson = null) }
    }

    fun confirmDeletePerson() {
        val person = controls.value.pendingDeletePerson ?: return
        controls.update { it.copy(pendingDeletePerson = null) }
        viewModelScope.launch {
            deletePerson(person.id)
        }
    }
}
