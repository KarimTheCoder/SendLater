package com.envobyte.autotext.presentation.ui.compose

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.envobyte.autotext.domain.model.Platform
import com.envobyte.autotext.domain.model.Recipient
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

    private fun createViewModel() = ComposeViewModel(
        savedStateHandle = SavedStateHandle(),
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
}
