package com.fortitude.sendlater.presentation.ui.onboarding

import android.Manifest
import android.content.res.Configuration
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fortitude.sendlater.R
import com.fortitude.sendlater.presentation.ui.components.AccessibilityDisclosureDialog
import com.fortitude.sendlater.presentation.ui.components.SystemSettingsIntents
import com.fortitude.sendlater.presentation.ui.theme.AutoTextTheme
import com.fortitude.sendlater.presentation.ui.theme.Dimens

@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refresh()
    }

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

    OnboardingScreenContent(
        state = state,
        onEnableNotifications = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !state.notificationsEnabled) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                SystemSettingsIntents.openNotificationSettings(context)
            }
        },
        onEnableExactAlarms = { SystemSettingsIntents.openExactAlarmSettings(context) },
        onEnableFullScreenAlerts = { SystemSettingsIntents.openFullScreenIntentSettings(context) },
        onEnableAccessibility = viewModel::requestAccessibilitySetup,
        onConfigureBattery = { SystemSettingsIntents.openBatteryOptimizationSettings(context) },
        onContinue = { viewModel.completeOnboarding(onFinished) },
    )
}

@Composable
fun OnboardingScreenContent(
    state: OnboardingUiState,
    onEnableNotifications: () -> Unit,
    onEnableExactAlarms: () -> Unit,
    onEnableFullScreenAlerts: () -> Unit,
    onEnableAccessibility: () -> Unit,
    onConfigureBattery: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier = modifier.fillMaxSize()) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            val wide = maxWidth >= Dimens.WideBreakpoint
            Column(
                modifier = Modifier
                    .widthIn(max = Dimens.MaxContentWidth)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Dimens.SpaceLg, vertical = Dimens.SpaceXl),
                verticalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
            ) {
                Text(
                    text = stringResource(R.string.onboarding_title),
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    text = stringResource(R.string.onboarding_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(Dimens.SpaceXs))

                if (wide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceMd)) {
                        PermissionCard(
                            icon = Icons.Filled.Notifications,
                            title = stringResource(R.string.perm_notifications_title),
                            description = stringResource(R.string.perm_notifications_desc),
                            granted = state.notificationsEnabled,
                            actionLabel = stringResource(R.string.action_enable),
                            onAction = onEnableNotifications,
                            modifier = Modifier.weight(1f),
                        )
                        PermissionCard(
                            icon = Icons.Filled.Alarm,
                            title = stringResource(R.string.perm_exact_alarms_title),
                            description = stringResource(R.string.perm_exact_alarms_desc),
                            granted = state.exactAlarmsEnabled,
                            actionLabel = stringResource(R.string.action_enable),
                            onAction = onEnableExactAlarms,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceMd)) {
                        PermissionCard(
                            icon = Icons.Filled.AccessibilityNew,
                            title = stringResource(R.string.perm_a11y_title),
                            description = stringResource(R.string.perm_a11y_desc),
                            granted = state.accessibilityEnabled,
                            actionLabel = stringResource(R.string.action_enable),
                            onAction = onEnableAccessibility,
                            modifier = Modifier.weight(1f),
                        )
                        PermissionCard(
                            icon = Icons.Filled.BatterySaver,
                            title = stringResource(R.string.perm_battery_title),
                            description = stringResource(R.string.perm_battery_desc),
                            granted = state.batteryUnrestricted,
                            actionLabel = stringResource(R.string.action_configure),
                            onAction = onConfigureBattery,
                            isOptional = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (!state.fullScreenIntentEnabled) {
                        PermissionCard(
                            icon = Icons.Filled.NotificationsActive,
                            title = stringResource(R.string.perm_fsi_title),
                            description = stringResource(R.string.perm_fsi_desc),
                            granted = false,
                            actionLabel = stringResource(R.string.action_enable),
                            onAction = onEnableFullScreenAlerts,
                        )
                    }
                } else {
                    PermissionCard(
                        icon = Icons.Filled.Notifications,
                        title = stringResource(R.string.perm_notifications_title),
                        description = stringResource(R.string.perm_notifications_desc),
                        granted = state.notificationsEnabled,
                        actionLabel = stringResource(R.string.action_enable),
                        onAction = onEnableNotifications,
                    )
                    PermissionCard(
                        icon = Icons.Filled.Alarm,
                        title = stringResource(R.string.perm_exact_alarms_title),
                        description = stringResource(R.string.perm_exact_alarms_desc),
                        granted = state.exactAlarmsEnabled,
                        actionLabel = stringResource(R.string.action_enable),
                        onAction = onEnableExactAlarms,
                    )
                    if (!state.fullScreenIntentEnabled) {
                        PermissionCard(
                            icon = Icons.Filled.NotificationsActive,
                            title = stringResource(R.string.perm_fsi_title),
                            description = stringResource(R.string.perm_fsi_desc),
                            granted = false,
                            actionLabel = stringResource(R.string.action_enable),
                            onAction = onEnableFullScreenAlerts,
                        )
                    }
                    PermissionCard(
                        icon = Icons.Filled.AccessibilityNew,
                        title = stringResource(R.string.perm_a11y_title),
                        description = stringResource(R.string.perm_a11y_desc),
                        granted = state.accessibilityEnabled,
                        actionLabel = stringResource(R.string.action_enable),
                        onAction = onEnableAccessibility,
                    )
                    PermissionCard(
                        icon = Icons.Filled.BatterySaver,
                        title = stringResource(R.string.perm_battery_title),
                        description = stringResource(R.string.perm_battery_desc),
                        granted = state.batteryUnrestricted,
                        actionLabel = stringResource(R.string.action_configure),
                        onAction = onConfigureBattery,
                        isOptional = true,
                    )
                }

                Spacer(Modifier.height(Dimens.SpaceSm))

                if (state.accessibilityEnabled) {
                    Button(
                        onClick = onContinue,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = stringResource(R.string.action_continue))
                    }
                } else {
                    TextButton(
                        onClick = onContinue,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = stringResource(R.string.action_skip_for_now))
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    isOptional: Boolean = false,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (granted) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(Dimens.SpaceLg),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (granted) Icons.Filled.CheckCircle else icon,
                    contentDescription = null,
                    tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = title, style = MaterialTheme.typography.titleMedium)
                    val status = when {
                        granted -> stringResource(R.string.perm_granted)
                        isOptional -> stringResource(R.string.perm_optional)
                        else -> stringResource(R.string.perm_needed)
                    }
                    Text(
                        text = status,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!granted) {
                    OutlinedButton(onClick = onAction) {
                        Text(text = actionLabel)
                    }
                }
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun OnboardingPreview() {
    AutoTextTheme(dynamicColor = false) {
        OnboardingScreenContent(
            state = OnboardingUiState(notificationsEnabled = true, exactAlarmsEnabled = true),
            onEnableNotifications = {},
            onEnableExactAlarms = {},
            onEnableFullScreenAlerts = {},
            onEnableAccessibility = {},
            onConfigureBattery = {},
            onContinue = {},
        )
    }
}
