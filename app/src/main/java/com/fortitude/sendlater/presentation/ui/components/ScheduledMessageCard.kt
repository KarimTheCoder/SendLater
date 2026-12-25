package com.fortitude.sendlater.presentation.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.fortitude.sendlater.R
import com.fortitude.sendlater.domain.model.MessageStatus
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.domain.model.Recurrence
import com.fortitude.sendlater.domain.model.ScheduledMessage
import com.fortitude.sendlater.presentation.ui.theme.AutoTextTheme
import com.fortitude.sendlater.presentation.ui.theme.Dimens
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

@Composable
fun ScheduledMessageCard(
    message: ScheduledMessage,
    onClick: () -> Unit,
    onTogglePause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(Dimens.SpaceLg),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlatformLogo(
                    platform = message.platform,
                    contentDescription = platformName(message.platform),
                )
                Text(
                    text = message.recipients.joinToString(", ") { it.label },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                MessageStatusChip(status = message.status)
            }

            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
            ) {
                val timeText = formatInstantShortYear(
                    message.nextFireAt ?: message.anchorInstant,
                    message.zoneId,
                )
                val recurrenceText = recurrenceLabel(message.recurrence)
                val recurrenceStyle = MaterialTheme.typography.labelSmall.toSpanStyle().copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = buildAnnotatedString {
                        append(timeText)
                        withStyle(recurrenceStyle) {
                            append(" · ")
                            append(recurrenceText)
                        }
                    },
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                if (message.askBeforeSend) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.home_ask_badge),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }

                if (message.status == MessageStatus.SCHEDULED || message.status == MessageStatus.PAUSED) {
                    val isPaused = message.status == MessageStatus.PAUSED
                    IconButton(onClick = onTogglePause) {
                        Icon(
                            imageVector = if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            contentDescription = stringResource(
                                if (isPaused) R.string.home_resume_cd else R.string.home_pause_cd,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ScheduledMessageCardPreview() {
    val scheduled = ScheduledMessage(
        id = 1L,
        platform = Platform.WHATSAPP,
        recipients = listOf(Recipient("+8801712345678", "Alice")),
        text = "Happy birthday! Wishing you a wonderful year ahead.",
        anchor = LocalDateTime.parse("2026-12-03T00:00"),
        zoneId = ZoneId.of("UTC"),
        recurrence = Recurrence.Yearly,
        nextFireAt = Instant.parse("2026-12-03T00:00:00Z"),
        status = MessageStatus.SCHEDULED,
        askBeforeSend = false,
        createdAt = Instant.parse("2026-12-02T12:00:00Z"),
    )
    val paused = scheduled.copy(
        id = 2L,
        platform = Platform.TELEGRAM,
        recipients = listOf(Recipient("@bob_dev", "Bob")),
        text = "Quick reminder about tomorrow's standup.",
        recurrence = Recurrence.None,
        status = MessageStatus.PAUSED,
        askBeforeSend = true,
    )
    AutoTextTheme(dynamicColor = false) {
        Surface {
            Column(
                modifier = Modifier.padding(Dimens.SpaceLg),
                verticalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
            ) {
                ScheduledMessageCard(
                    message = scheduled,
                    onClick = {},
                    onTogglePause = {},
                )
                ScheduledMessageCard(
                    message = paused,
                    onClick = {},
                    onTogglePause = {},
                )
            }
        }
    }
}
