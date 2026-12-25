package com.fortitude.sendlater.presentation.ui.components

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import com.fortitude.sendlater.R
import com.fortitude.sendlater.domain.model.FailureReason
import com.fortitude.sendlater.domain.model.MessageStatus
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recurrence
import com.fortitude.sendlater.domain.model.SendOutcome
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

private val dateTimeFormatter: DateTimeFormatter =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

fun formatInstant(instant: Instant, zoneId: ZoneId = ZoneId.systemDefault()): String =
    dateTimeFormatter.format(instant.atZone(zoneId).toLocalDateTime())

fun formatInstantShortYear(
    instant: Instant,
    zoneId: ZoneId = ZoneId.systemDefault(),
    locale: Locale = Locale.getDefault(),
): String {
    val dateTime = instant.atZone(zoneId).toLocalDateTime()
    val datePart = DateTimeFormatter.ofPattern("MMM d ''yy", locale).format(dateTime)
    val timePart = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        .withLocale(locale)
        .format(dateTime)
    return "$datePart, $timePart"
}

fun formatTopBarDate(
    date: LocalDate,
    locale: Locale = Locale.getDefault(),
): String = DateTimeFormatter.ofPattern("EEEE MMM yyyy", locale).format(date)

fun formatDate(dateTime: LocalDateTime): String = dateFormatter.format(dateTime)

fun formatTime(dateTime: LocalDateTime): String = timeFormatter.format(dateTime)

@Composable
fun platformName(platform: Platform): String = when (platform) {
    Platform.WHATSAPP -> stringResource(R.string.platform_whatsapp)
    Platform.WHATSAPP_BUSINESS -> stringResource(R.string.platform_whatsapp_business)
    Platform.TELEGRAM -> stringResource(R.string.platform_telegram)
    Platform.MESSENGER -> stringResource(R.string.platform_messenger)
}

@Composable
fun recurrenceLabel(recurrence: Recurrence): String = when (recurrence) {
    Recurrence.None -> stringResource(R.string.recurrence_none)
    Recurrence.Daily -> stringResource(R.string.recurrence_daily)
    Recurrence.Monthly -> stringResource(R.string.recurrence_monthly)
    Recurrence.Yearly -> stringResource(R.string.recurrence_yearly)
    is Recurrence.Weekly -> {
        val locale = LocalLocale.current.platformLocale
        val days = recurrence.days.sortedBy { it.value }
            .joinToString(", ") { it.getDisplayName(TextStyle.SHORT, locale) }
        stringResource(R.string.recurrence_weekly_days, days)
    }
}

@Composable
fun statusLabel(status: MessageStatus): String = when (status) {
    MessageStatus.SCHEDULED -> stringResource(R.string.status_scheduled)
    MessageStatus.SENDING -> stringResource(R.string.status_sending)
    MessageStatus.SENT -> stringResource(R.string.status_sent)
    MessageStatus.FAILED -> stringResource(R.string.status_failed)
    MessageStatus.NEEDS_ACTION -> stringResource(R.string.status_needs_action)
    MessageStatus.REJECTED -> stringResource(R.string.status_rejected)
    MessageStatus.PAUSED -> stringResource(R.string.status_paused)
}

@Composable
fun outcomeLabel(outcome: SendOutcome): String = when (outcome) {
    SendOutcome.SENT -> stringResource(R.string.outcome_sent)
    SendOutcome.FAILED -> stringResource(R.string.outcome_failed)
    SendOutcome.NEEDS_USER_ACTION -> stringResource(R.string.outcome_needs_action)
    SendOutcome.MISSED -> stringResource(R.string.outcome_missed)
    SendOutcome.REJECTED -> stringResource(R.string.outcome_rejected)
}

@Composable
fun failureReasonLabel(reason: FailureReason): String = when (reason) {
    FailureReason.APP_NOT_INSTALLED -> stringResource(R.string.reason_app_not_installed)
    FailureReason.ACCESSIBILITY_DISABLED -> stringResource(R.string.reason_a11y_disabled)
    FailureReason.SCREEN_LOCKED -> stringResource(R.string.reason_screen_locked)
    FailureReason.SEND_BUTTON_NOT_FOUND -> stringResource(R.string.reason_send_button_not_found)
    FailureReason.TIMEOUT -> stringResource(R.string.reason_timeout)
    FailureReason.INVALID_RECIPIENT -> stringResource(R.string.reason_invalid_recipient)
    FailureReason.DEVICE_OFF -> stringResource(R.string.reason_device_off)
    FailureReason.UNKNOWN -> stringResource(R.string.reason_unknown)
}

fun Context.appVersionName(): String = try {
    packageManager.getPackageInfo(packageName, 0).versionName ?: "0.1.0"
} catch (_: Exception) {
    "0.1.0"
}
