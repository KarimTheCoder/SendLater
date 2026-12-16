package com.fortitude.sendlater.presentation.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.fortitude.sendlater.R
import com.fortitude.sendlater.domain.model.MessageStatus
import com.fortitude.sendlater.domain.model.SendOutcome
import com.fortitude.sendlater.presentation.ui.theme.AutoTextTheme
import com.fortitude.sendlater.presentation.ui.theme.Dimens

@Composable
fun MessageStatusChip(
    status: MessageStatus,
    modifier: Modifier = Modifier,
) {
    val (container, content) = when (status) {
        MessageStatus.SCHEDULED -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        MessageStatus.SENDING -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        MessageStatus.SENT -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        MessageStatus.FAILED -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        MessageStatus.NEEDS_ACTION -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        MessageStatus.REJECTED -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        MessageStatus.PAUSED -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = modifier,
        color = container,
        shape = RoundedCornerShape(8.dp),
    ) {
        Text(
            text = statusLabel(status),
            color = content,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = Dimens.SpaceSm, vertical = Dimens.SpaceXs),
        )
    }
}

@Composable
fun SendOutcomeChip(
    outcome: SendOutcome,
    modifier: Modifier = Modifier,
) {
    val (container, content) = when (outcome) {
        SendOutcome.SENT -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        SendOutcome.NEEDS_USER_ACTION -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        SendOutcome.REJECTED -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        SendOutcome.FAILED, SendOutcome.MISSED ->
            MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
    }
    Surface(
        modifier = modifier,
        color = container,
        shape = RoundedCornerShape(8.dp),
    ) {
        Text(
            text = outcomeLabel(outcome),
            color = content,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = Dimens.SpaceSm, vertical = Dimens.SpaceXs),
        )
    }
}

/**
 * Prominent in-app disclosure required by Google Play before opening Accessibility settings.
 * Dismissing or tapping [onDecline] never grants consent.
 */
@Composable
fun AccessibilityDisclosureDialog(
    onAgree: () -> Unit,
    onDecline: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDecline,
        title = { Text(text = stringResource(R.string.disclosure_title)) },
        text = { Text(text = stringResource(R.string.disclosure_body)) },
        confirmButton = {
            Button(onClick = onAgree) {
                Text(text = stringResource(R.string.disclosure_agree))
            }
        },
        dismissButton = {
            TextButton(onClick = onDecline) {
                Text(text = stringResource(R.string.disclosure_decline))
            }
        },
    )
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun StatusChipsPreview() {
    AutoTextTheme(dynamicColor = false) {
        Surface {
            Row(
                modifier = Modifier.padding(Dimens.SpaceMd),
                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
            ) {
                MessageStatusChip(MessageStatus.SCHEDULED)
                MessageStatusChip(MessageStatus.PAUSED)
                SendOutcomeChip(SendOutcome.FAILED)
            }
        }
    }
}
