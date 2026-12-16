package com.fortitude.sendlater.presentation.automation

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fortitude.sendlater.R
import com.fortitude.sendlater.domain.model.MessageStatus
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.model.Recurrence
import com.fortitude.sendlater.domain.model.ScheduledMessage
import com.fortitude.sendlater.presentation.automation.notification.SendNotifications
import com.fortitude.sendlater.presentation.ui.components.PlatformBadge
import com.fortitude.sendlater.presentation.ui.components.formatInstant
import com.fortitude.sendlater.presentation.ui.theme.AutoTextTheme
import com.fortitude.sendlater.presentation.ui.theme.Dimens
import dagger.hilt.android.AndroidEntryPoint
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject

/**
 * Full-screen alarm confirmation shown when a scheduled message comes due (both over the lock
 * screen and while unlocked). Offers Send (prompting device unlock first if locked), Snooze
 * (5 min), and Reject.
 */
@AndroidEntryPoint
class ScheduledAlarmActivity : ComponentActivity() {

    @Inject lateinit var alarmRinger: AlarmRinger
    @Inject lateinit var notifications: SendNotifications

    private val viewModel: ScheduledAlarmViewModel by viewModels()
    private var messageId: Long = -1L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockScreenWindow()
        handleIntent(intent)

        setContent {
            AutoTextTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(state.message?.id, state.autoSendPending, state.isLoading) {
                    if (!state.isLoading && state.autoSendPending) {
                        viewModel.consumeAutoSend()
                        if (state.message != null) {
                            handleSendAction()
                        } else {
                            finish()
                        }
                    }
                }

                ScheduledAlarmScreenContent(
                    state = state,
                    onSend = ::handleSendAction,
                    onSnooze = ::handleSnoozeAction,
                    onReject = ::handleRejectAction,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        val keyguard = getSystemService(KeyguardManager::class.java)
        viewModel.refreshLockState(keyguard.isKeyguardLocked)
    }

    override fun onDestroy() {
        if (isFinishing && messageId > 0L) {
            alarmRinger.stop(messageId)
        }
        super.onDestroy()
    }

    private fun configureLockScreenWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun handleIntent(intent: Intent) {
        messageId = intent.getLongExtra(EXTRA_MESSAGE_ID, -1L)
        if (messageId <= 0L) {
            finish()
            return
        }
        val autoSend = intent.getBooleanExtra(EXTRA_AUTO_SEND, false)
        val keyguard = getSystemService(KeyguardManager::class.java)
        viewModel.load(messageId, isLocked = keyguard.isKeyguardLocked, autoSend = autoSend)
    }

    private fun handleSendAction() {
        stopAlerting()
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (!keyguard.isKeyguardLocked) {
            viewModel.sendConfirmed()
            finish()
            return
        }
        keyguard.requestDismissKeyguard(
            this,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    viewModel.sendConfirmed()
                    finish()
                }

                override fun onDismissCancelled() {
                    viewModel.onUnlockCancelled()
                }

                override fun onDismissError() {
                    viewModel.onUnlockCancelled()
                }
            },
        )
    }

    private fun handleSnoozeAction() {
        stopAlerting()
        viewModel.snooze { finish() }
    }

    private fun handleRejectAction() {
        stopAlerting()
        viewModel.reject { finish() }
    }

    private fun stopAlerting() {
        if (messageId > 0L) {
            alarmRinger.stop(messageId)
            notifications.cancelScheduledAlarm(messageId)
        }
    }

    companion object {
        private const val EXTRA_MESSAGE_ID = "extra_alarm_message_id"
        private const val EXTRA_AUTO_SEND = "extra_alarm_auto_send"

        fun intent(context: Context, messageId: Long, autoSend: Boolean = false): Intent =
            Intent(context, ScheduledAlarmActivity::class.java)
                .putExtra(EXTRA_MESSAGE_ID, messageId)
                .putExtra(EXTRA_AUTO_SEND, autoSend)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduledAlarmScreenContent(
    state: ScheduledAlarmUiState,
    onSend: () -> Unit,
    onSnooze: () -> Unit,
    onReject: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier = modifier.fillMaxSize()) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.Center,
        ) {
            when {
                state.isLoading -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = stringResource(R.string.alarm_loading),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                state.message == null -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
                        modifier = Modifier.padding(Dimens.SpaceLg),
                    ) {
                        Text(
                            text = stringResource(R.string.detail_not_found),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        OutlinedButton(onClick = onReject) {
                            Text(text = stringResource(R.string.action_ok))
                        }
                    }
                }
                else -> {
                    val message = state.message
                    Column(
                        modifier = Modifier
                            .widthIn(max = Dimens.MaxContentWidth)
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = Dimens.SpaceLg, vertical = Dimens.SpaceXl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Alarm,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(36.dp),
                                )
                            }

                            Text(
                                text = stringResource(R.string.alarm_title),
                                style = MaterialTheme.typography.headlineSmall,
                                textAlign = TextAlign.Center,
                            )

                            if (state.isLocked) {
                                Text(
                                    text = stringResource(R.string.alarm_subtitle_locked),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }

                            if (state.unlockCancelled) {
                                Text(
                                    text = stringResource(R.string.alarm_unlock_cancelled),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    textAlign = TextAlign.Center,
                                )
                            }

                            Spacer(Modifier.height(Dimens.SpaceXs))

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                ),
                            ) {
                                Column(
                                    modifier = Modifier.padding(Dimens.SpaceLg),
                                    verticalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        PlatformBadge(platform = message.platform)
                                        Text(
                                            text = formatInstant(
                                                message.nextFireAt ?: message.anchorInstant,
                                                message.zoneId,
                                            ),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
                                        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
                                    ) {
                                        message.recipients.forEach { recipient ->
                                            AssistChip(onClick = {}, label = { Text(recipient.label) })
                                        }
                                    }

                                    Text(
                                        text = message.text,
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = Dimens.SpaceXl),
                            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
                        ) {
                            Button(
                                onClick = onSend,
                                enabled = !state.isActing,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                                Text(
                                    text = stringResource(R.string.alarm_action_send),
                                    modifier = Modifier.padding(start = Dimens.SpaceSm),
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
                            ) {
                                FilledTonalButton(
                                    onClick = onSnooze,
                                    enabled = !state.isActing,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Filled.Snooze, contentDescription = null)
                                    Text(
                                        text = stringResource(R.string.alarm_action_snooze),
                                        modifier = Modifier.padding(start = Dimens.SpaceXs),
                                    )
                                }

                                OutlinedButton(
                                    onClick = onReject,
                                    enabled = !state.isActing,
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error,
                                    ),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = null)
                                    Text(
                                        text = stringResource(R.string.alarm_action_reject),
                                        modifier = Modifier.padding(start = Dimens.SpaceXs),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ScheduledAlarmPreview() {
    val sample = ScheduledMessage(
        id = 1L,
        platform = Platform.WHATSAPP,
        recipients = listOf(Recipient("+917005382133", "Sis")),
        text = "Happy birthday! Wishing you all the best today.",
        anchor = LocalDateTime.parse("2026-12-03T21:30"),
        zoneId = ZoneId.of("UTC"),
        recurrence = Recurrence.None,
        nextFireAt = Instant.parse("2026-12-03T21:30:00Z"),
        status = MessageStatus.SENDING,
        askBeforeSend = false,
        createdAt = Instant.parse("2026-12-03T12:00:00Z"),
    )
    AutoTextTheme(dynamicColor = false) {
        ScheduledAlarmScreenContent(
            state = ScheduledAlarmUiState(
                isLoading = false,
                message = sample,
                isLocked = true,
            ),
            onSend = {},
            onSnooze = {},
            onReject = {},
        )
    }
}
