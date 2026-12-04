package com.envobyte.autotext.presentation.ui.compose

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.envobyte.autotext.domain.model.Platform
import com.envobyte.autotext.domain.model.Recipient
import com.envobyte.autotext.domain.model.Recurrence
import com.envobyte.autotext.domain.model.Relationship
import com.envobyte.autotext.domain.model.TemplateTone
import com.envobyte.autotext.domain.model.ValidationError
import com.envobyte.autotext.domain.usecase.GetScheduledMessage
import com.envobyte.autotext.domain.usecase.SaveScheduledMessage
import com.envobyte.autotext.domain.usecase.ValidateMessage
import com.envobyte.autotext.fakes.FakeMessageRepository
import com.envobyte.autotext.fakes.FakeScheduler
import com.envobyte.autotext.fakes.FakeSystemCapabilities
import com.envobyte.autotext.fakes.FakeTime
import com.envobyte.autotext.fakes.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ComposeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val zone = ZoneId.of("Asia/Dhaka")
    private val now = LocalDateTime.parse("2026-12-02T20:00").atZone(zone).toInstant()
    private val repo = FakeMessageRepository()
    private val scheduler = FakeScheduler()
    private val time = FakeTime(now, zone)
    private val validate = ValidateMessage()
    private val saveUseCase = SaveScheduledMessage(repo, scheduler, time, validate)
    private val capabilities = FakeSystemCapabilities(installed = setOf(Platform.TELEGRAM))

    private fun createViewModel(savedStateHandle: SavedStateHandle = SavedStateHandle()) = ComposeViewModel(
        savedStateHandle = savedStateHandle,
        getScheduledMessage = GetScheduledMessage(repo),
        saveScheduledMessage = saveUseCase,
        validateMessage = validate,
        capabilities = capabilities,
        time = time,
    )

    @Test
    fun `invalid save reports validation errors`() = runTest {
        val vm = createViewModel()
        vm.save()
        val state = vm.uiState.value
        assertTrue(ValidationError.NO_RECIPIENTS in state.validationErrors)
        assertTrue(ValidationError.EMPTY_TEXT in state.validationErrors)
        assertTrue(repo.getAll().isEmpty())
    }

    @Test
    fun `valid save persists message, arms alarm, and emits Saved event`() = runTest {
        val vm = createViewModel()
        vm.events.test {
            vm.updateRecipientInput("@alice_dev")
            vm.addTypedRecipient()
            vm.updateText("Daily standup reminder")
            vm.save()

            val event = awaitItem()
            assertTrue(event is ComposeEvent.Saved)
            val savedId = (event as ComposeEvent.Saved).id
            val saved = repo.get(savedId)!!
            assertEquals(Platform.TELEGRAM, saved.platform)
            assertEquals(listOf(Recipient("@alice_dev")), saved.recipients)
            assertTrue(scheduler.alarms.containsKey(savedId))
        }
    }

    @Test
    fun `calendar event prefill sets 9am date, Yearly recurrence, template chips, and sourceEventKey`() = runTest {
        val prefillHandle = SavedStateHandle(
            mapOf(
                "eventKey" to "BIRTHDAY:alex:12-06",
                "recipientAddress" to "+15551234567",
                "recipientName" to "Alex Smith",
                "dateIso" to "2026-12-06",
                "occasion" to "BIRTHDAY",
                "personName" to "Alex Smith",
            ),
        )
        val vm = createViewModel(prefillHandle)
        val initial = vm.uiState.value
        assertEquals(RecurrenceOption.YEARLY, initial.recurrenceOption)
        assertEquals(LocalDateTime.parse("2026-12-06T09:00"), initial.scheduledAt)
        assertEquals(listOf(Recipient("+15551234567", "Alex Smith")), initial.recipients)
        assertEquals(3, initial.suggestedTemplates.size)
        assertTrue(initial.text.contains("Alex"))

        val shortTemplate = initial.suggestedTemplates.first { it.tone == TemplateTone.SHORT }
        vm.applyTemplate(shortTemplate)
        vm.save()

        val saved = repo.getAll().single()
        assertEquals("BIRTHDAY:alex:12-06", saved.sourceEventKey)
        assertEquals(Recurrence.Yearly, saved.recurrence)
        assertEquals(shortTemplate.text, saved.text)
    }

    @Test
    fun `prefill with Boss relationship defaults to Formal template and updates cleanly on switch`() = runTest {
        val prefillHandle = SavedStateHandle(
            mapOf(
                "eventKey" to "BIRTHDAY:morgan:12-10",
                "recipientAddress" to "+15559990000",
                "recipientName" to "Morgan",
                "dateIso" to "2026-12-10",
                "occasion" to "BIRTHDAY",
                "personName" to "Morgan",
                "relationship" to "BOSS",
            ),
        )
        val vm = createViewModel(prefillHandle)
        val initial = vm.uiState.value
        assertEquals(Relationship.BOSS, initial.selectedRelationship)
        assertTrue(initial.text.contains("continued success"))

        vm.selectPrefillRelationship(Relationship.PARTNER)
        val switched = vm.uiState.value
        assertEquals(Relationship.PARTNER, switched.selectedRelationship)
        assertTrue(switched.text.contains("my love"))
    }

    @Test
    fun `holiday prefill sets None recurrence, empty recipients, curated holiday templates, and adapts tone`() = runTest {
        val prefillHandle = SavedStateHandle(
            mapOf(
                "eventKey" to "HOLIDAY:christmas day",
                "recipientAddress" to "",
                "recipientName" to "",
                "dateIso" to "2026-12-25",
                "occasion" to "HOLIDAY",
                "personName" to "Christmas Day",
            ),
        )
        val vm = createViewModel(prefillHandle)
        val initial = vm.uiState.value
        assertEquals(RecurrenceOption.NONE, initial.recurrenceOption)
        assertTrue(initial.recipients.isEmpty())
        assertEquals(LocalDateTime.parse("2026-12-25T09:00"), initial.scheduledAt)
        assertTrue(initial.text.contains("Christmas"))

        vm.selectPrefillRelationship(Relationship.PARTNER)
        assertTrue(vm.uiState.value.text.contains("celebrate this day with you"))
    }
}
