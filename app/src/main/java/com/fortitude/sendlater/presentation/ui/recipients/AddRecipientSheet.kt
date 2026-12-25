package com.fortitude.sendlater.presentation.ui.recipients

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.fortitude.sendlater.R
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.presentation.ui.components.PlatformIcon
import com.fortitude.sendlater.presentation.ui.components.platformName
import com.fortitude.sendlater.presentation.ui.theme.AutoTextTheme
import com.fortitude.sendlater.presentation.ui.theme.Dimens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddRecipientBottomSheet(
    state: AddRecipientSheetState,
    onSelectTab: (AddRecipientTab) -> Unit,
    onToggleWhatsAppBusiness: (Boolean) -> Unit,
    onAddressChange: (String) -> Unit,
    onNameChange: (String) -> Unit,
    onSaveToPeopleChange: (Boolean) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        AddRecipientSheetContent(
            state = state,
            onSelectTab = onSelectTab,
            onToggleWhatsAppBusiness = onToggleWhatsAppBusiness,
            onAddressChange = onAddressChange,
            onNameChange = onNameChange,
            onSaveToPeopleChange = onSaveToPeopleChange,
            onSubmit = onSubmit,
        )
    }
}

@Composable
fun AddRecipientSheetContent(
    state: AddRecipientSheetState,
    onSelectTab: (AddRecipientTab) -> Unit,
    onToggleWhatsAppBusiness: (Boolean) -> Unit,
    onAddressChange: (String) -> Unit,
    onNameChange: (String) -> Unit,
    onSaveToPeopleChange: (Boolean) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val addressError = when (state.error) {
        AddRecipientError.INVALID_PHONE -> stringResource(R.string.add_recipient_err_phone)
        AddRecipientError.INVALID_TELEGRAM -> stringResource(R.string.add_recipient_err_telegram)
        AddRecipientError.INVALID_MESSENGER -> stringResource(R.string.add_recipient_err_messenger)
        AddRecipientError.NAME_REQUIRED_TO_SAVE, null -> null
    }
    val nameError = if (state.error == AddRecipientError.NAME_REQUIRED_TO_SAVE) {
        stringResource(R.string.add_recipient_err_name_required)
    } else {
        null
    }

    val addressLabel = when (state.tab) {
        AddRecipientTab.WHATSAPP -> stringResource(R.string.add_recipient_whatsapp_label)
        AddRecipientTab.TELEGRAM -> stringResource(R.string.add_recipient_telegram_label)
        AddRecipientTab.MESSENGER -> stringResource(R.string.add_recipient_messenger_label)
    }
    val addressHint = when (state.tab) {
        AddRecipientTab.WHATSAPP -> stringResource(R.string.add_recipient_whatsapp_hint)
        AddRecipientTab.TELEGRAM -> stringResource(R.string.add_recipient_telegram_hint)
        AddRecipientTab.MESSENGER -> stringResource(R.string.add_recipient_messenger_hint)
    }
    val keyboardType = when (state.tab) {
        AddRecipientTab.WHATSAPP -> KeyboardType.Text
        AddRecipientTab.TELEGRAM -> KeyboardType.Text
        AddRecipientTab.MESSENGER -> KeyboardType.Uri
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = Dimens.SpaceLg)
            .padding(bottom = Dimens.SpaceLg),
        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceMd),
    ) {
        Text(
            text = stringResource(R.string.add_recipient_sheet_title),
            style = MaterialTheme.typography.titleLarge,
        )

        PrimaryTabRow(selectedTabIndex = state.tab.ordinal) {
            AddRecipientTab.entries.forEach { tab ->
                val iconPlatform = when (tab) {
                    AddRecipientTab.WHATSAPP -> if (state.useWhatsAppBusiness) Platform.WHATSAPP_BUSINESS else Platform.WHATSAPP
                    AddRecipientTab.TELEGRAM -> Platform.TELEGRAM
                    AddRecipientTab.MESSENGER -> Platform.MESSENGER
                }
                val label = when (tab) {
                    AddRecipientTab.WHATSAPP -> stringResource(R.string.platform_whatsapp)
                    AddRecipientTab.TELEGRAM -> stringResource(R.string.platform_telegram)
                    AddRecipientTab.MESSENGER -> "${stringResource(R.string.platform_messenger)} (${stringResource(R.string.badge_beta)})"
                }
                Tab(
                    selected = state.tab == tab,
                    onClick = { onSelectTab(tab) },
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            PlatformIcon(
                                platform = iconPlatform,
                                tint = if (state.tab == tab) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    },
                )
            }
        }

        if (state.tab == AddRecipientTab.WHATSAPP) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.add_recipient_use_wa_business),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Switch(
                    checked = state.useWhatsAppBusiness,
                    onCheckedChange = onToggleWhatsAppBusiness,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs)) {
            OutlinedTextField(
                value = state.addressInput,
                onValueChange = onAddressChange,
                label = { Text(addressLabel) },
                placeholder = { Text(addressHint) },
                singleLine = true,
                isError = addressError != null,
                supportingText = {
                    when {
                        addressError != null -> Text(addressError)
                        state.parsedPreview != null -> {
                            val preview = state.parsedPreview!!
                            Text(
                                text = stringResource(
                                    R.string.add_recipient_parsed_preview,
                                    preview.address,
                                    platformName(state.targetPlatform),
                                ),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = keyboardType,
                    imeAction = ImeAction.Next,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (state.tab == AddRecipientTab.MESSENGER) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(Dimens.SpaceMd),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.add_recipient_messenger_help_title),
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Text(
                            text = stringResource(R.string.add_recipient_messenger_help_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = state.nameInput,
            onValueChange = onNameChange,
            label = {
                Text(
                    stringResource(
                        if (state.saveToPeople) R.string.add_recipient_name_required else R.string.add_recipient_name_optional,
                    ),
                )
            },
            singleLine = true,
            isError = nameError != null,
            supportingText = nameError?.let { msg -> { Text(msg) } },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onSubmit() }),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = Dimens.SpaceMd)) {
                Text(
                    text = stringResource(R.string.add_recipient_save_to_people),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = stringResource(R.string.add_recipient_save_to_people_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = state.saveToPeople,
                onCheckedChange = onSaveToPeopleChange,
            )
        }

        Button(
            onClick = onSubmit,
            enabled = !state.isSaving,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.add_recipient_confirm))
        }
        Spacer(Modifier.height(Dimens.SpaceXs))
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AddRecipientSheetMessengerPreview() {
    AutoTextTheme(dynamicColor = false) {
        Surface {
            AddRecipientSheetContent(
                state = AddRecipientSheetState(
                    tab = AddRecipientTab.MESSENGER,
                    addressInput = "https://m.me/john.doe",
                    nameInput = "John Doe",
                    saveToPeople = true,
                ),
                onSelectTab = {},
                onToggleWhatsAppBusiness = {},
                onAddressChange = {},
                onNameChange = {},
                onSaveToPeopleChange = {},
                onSubmit = {},
            )
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AddRecipientSheetWhatsAppPreview() {
    AutoTextTheme(dynamicColor = false) {
        Surface {
            AddRecipientSheetContent(
                state = AddRecipientSheetState(
                    tab = AddRecipientTab.WHATSAPP,
                    useWhatsAppBusiness = true,
                    addressInput = "+8801712345678",
                    saveToPeople = false,
                ),
                onSelectTab = {},
                onToggleWhatsAppBusiness = {},
                onAddressChange = {},
                onNameChange = {},
                onSaveToPeopleChange = {},
                onSubmit = {},
            )
        }
    }
}
