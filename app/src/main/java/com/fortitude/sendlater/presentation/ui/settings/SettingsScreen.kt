package com.fortitude.sendlater.presentation.ui.settings

import android.content.Context
import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fortitude.sendlater.R
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.presentation.ui.components.AccessibilityDisclosureDialog
import com.fortitude.sendlater.presentation.ui.components.LegalLinks
import com.fortitude.sendlater.presentation.ui.components.PlatformBadge
import com.fortitude.sendlater.presentation.ui.components.SystemSettingsIntents
import com.fortitude.sendlater.presentation.ui.components.appVersionName
import com.fortitude.sendlater.presentation.ui.theme.AutoTextTheme
import com.fortitude.sendlater.presentation.ui.theme.Dimens

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }

    if (state.showDisclosureDialog) {
        AccessibilityDisclosureDialog(
            onAgree = {
                viewModel.confirmDisclosure {
                    SystemSettingsIntents.openAccessibilitySettings(context)
                }
            },
            onDecline = viewModel::dismissDisclosure,
        )
    }

    SettingsScreenContent(
        state = state,
        versionName = context.appVersionName(),
        onBack = onBack,
        onAccessibilityClick = {
            viewModel.onAccessibilityRowClick {
                SystemSettingsIntents.openAccessibilitySettings(context)
            }
        },
        onExactAlarmClick = { SystemSettingsIntents.openExactAlarmSettings(context) },
        onFullScreenAlertsClick = { SystemSettingsIntents.openFullScreenIntentSettings(context) },
        onNotificationsClick = { SystemSettingsIntents.openNotificationSettings(context) },
        onBatteryClick = { SystemSettingsIntents.openBatteryOptimizationSettings(context) },
        onAppDetailsClick = { SystemSettingsIntents.openAppDetailsSettings(context) },
        onToggleCalendarReminders = viewModel::setCalendarRemindersEnabled,
        onToggleHolidayReminders = viewModel::setHolidayRemindersEnabled,
        onDisclosureClick = viewModel::showDisclosureReadOnly,
        onPrivacyPolicyClick = { openLegalUrl(context, LegalLinks.PRIVACY_POLICY_URL) },
        onTermsOfServiceClick = { openLegalUrl(context, LegalLinks.TERMS_OF_SERVICE_URL) },
    )
}

private fun openLegalUrl(context: Context, url: String) {
    if (!SystemSettingsIntents.openUrl(context, url)) {
        Toast.makeText(context, R.string.error_no_browser, Toast.LENGTH_SHORT).show()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreenContent(
    state: SettingsUiState,
    versionName: String,
    onBack: () -> Unit,
    onAccessibilityClick: () -> Unit,
    onExactAlarmClick: () -> Unit,
    onFullScreenAlertsClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onBatteryClick: () -> Unit,
    onAppDetailsClick: () -> Unit = {},
    onToggleCalendarReminders: (Boolean) -> Unit = {},
    onToggleHolidayReminders: (Boolean) -> Unit = {},
    onDisclosureClick: () -> Unit,
    onPrivacyPolicyClick: () -> Unit = {},
    onTermsOfServiceClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = Dimens.MaxContentWidth)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                SectionHeader(stringResource(R.string.settings_section_permissions))
                CapabilityRow(
                    title = stringResource(R.string.perm_a11y_title),
                    enabled = state.accessibilityEnabled,
                    onClick = onAccessibilityClick,
                )
                CapabilityRow(
                    title = stringResource(R.string.perm_exact_alarms_title),
                    enabled = state.exactAlarmsEnabled,
                    onClick = onExactAlarmClick,
                )
                CapabilityRow(
                    title = stringResource(R.string.perm_fsi_title),
                    enabled = state.fullScreenIntentEnabled,
                    onClick = onFullScreenAlertsClick,
                )
                CapabilityRow(
                    title = stringResource(R.string.perm_notifications_title),
                    enabled = state.notificationsEnabled,
                    onClick = onNotificationsClick,
                )
                CapabilityRow(
                    title = stringResource(R.string.perm_battery_title),
                    enabled = state.batteryUnrestricted,
                    onClick = onBatteryClick,
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = Dimens.SpaceSm))
                SectionHeader(stringResource(R.string.settings_section_calendar))
                ListItem(
                    onClick = { onToggleCalendarReminders(!state.calendarRemindersEnabled) },
                    supportingContent = { Text(stringResource(R.string.settings_calendar_reminders_desc)) },
                    trailingContent = {
                        Switch(
                            checked = state.calendarRemindersEnabled,
                            onCheckedChange = onToggleCalendarReminders,
                        )
                    },
                ) {
                    Text(stringResource(R.string.settings_calendar_reminders_title))
                }
                ListItem(
                    onClick = { onToggleHolidayReminders(!state.holidayRemindersEnabled) },
                    supportingContent = { Text(stringResource(R.string.settings_holiday_reminders_desc)) },
                    trailingContent = {
                        Switch(
                            checked = state.holidayRemindersEnabled,
                            onCheckedChange = onToggleHolidayReminders,
                        )
                    },
                ) {
                    Text(stringResource(R.string.settings_holiday_reminders_title))
                }
                CapabilityRow(
                    title = stringResource(R.string.perm_contacts_title),
                    enabled = state.contactsPermissionGranted,
                    onClick = onAppDetailsClick,
                )
                CapabilityRow(
                    title = stringResource(R.string.perm_calendar_title),
                    enabled = state.calendarPermissionGranted,
                    onClick = onAppDetailsClick,
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = Dimens.SpaceSm))
                SectionHeader(stringResource(R.string.settings_section_apps))
                Platform.entries.forEach { platform ->
                    val installed = platform in state.installedPlatforms
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.SpaceLg, vertical = Dimens.SpaceMd),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PlatformBadge(platform = platform)
                        Text(
                            text = if (installed) {
                                stringResource(R.string.settings_installed)
                            } else {
                                stringResource(R.string.platform_not_installed)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (installed) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = Dimens.SpaceSm))
                SectionHeader(stringResource(R.string.settings_section_about))
                ListItem(
                    onClick = onDisclosureClick,
                    supportingContent = { Text(stringResource(R.string.settings_disclosure_row_sub)) },
                    leadingContent = { Icon(Icons.Filled.Info, contentDescription = null) },
                ) {
                    Text(stringResource(R.string.settings_disclosure_row))
                }
                ExternalLinkRow(
                    title = stringResource(R.string.settings_privacy_policy_row),
                    subtitle = stringResource(R.string.settings_privacy_policy_row_sub),
                    icon = Icons.Filled.PrivacyTip,
                    onClick = onPrivacyPolicyClick,
                )
                ExternalLinkRow(
                    title = stringResource(R.string.settings_terms_of_service_row),
                    subtitle = stringResource(R.string.settings_terms_of_service_row_sub),
                    icon = Icons.Filled.Description,
                    onClick = onTermsOfServiceClick,
                )
                ListItem(
                    supportingContent = { Text(stringResource(R.string.settings_version_row, versionName)) },
                ) {
                    Text(stringResource(R.string.app_name))
                }
            }
        }
    }
}

@Composable
private fun ExternalLinkRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    ListItem(
        onClick = onClick,
        supportingContent = { Text(subtitle) },
        leadingContent = { Icon(icon, contentDescription = null) },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
    ) {
        Text(title)
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(
            horizontal = Dimens.SpaceLg,
            vertical = Dimens.SpaceSm,
        ),
    )
}

@Composable
private fun CapabilityRow(
    title: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    ListItem(
        onClick = onClick,
        supportingContent = {
            Text(
                text = if (enabled) {
                    stringResource(R.string.perm_granted)
                } else {
                    stringResource(R.string.perm_needed)
                },
            )
        },
        trailingContent = {
            Icon(
                imageVector = if (enabled) Icons.Filled.CheckCircle else Icons.Filled.WarningAmber,
                contentDescription = null,
                tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
        },
    ) {
        Text(title)
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SettingsPreview() {
    AutoTextTheme(dynamicColor = false) {
        SettingsScreenContent(
            state = SettingsUiState(
                notificationsEnabled = true,
                exactAlarmsEnabled = true,
                accessibilityEnabled = false,
                installedPlatforms = setOf(Platform.WHATSAPP, Platform.TELEGRAM),
            ),
            versionName = "0.1.0",
            onBack = {},
            onAccessibilityClick = {},
            onExactAlarmClick = {},
            onFullScreenAlertsClick = {},
            onNotificationsClick = {},
            onBatteryClick = {},
            onDisclosureClick = {},
        )
    }
}
