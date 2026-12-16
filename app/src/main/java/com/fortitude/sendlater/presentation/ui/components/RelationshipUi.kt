package com.fortitude.sendlater.presentation.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.fortitude.sendlater.R
import com.fortitude.sendlater.domain.model.Relationship
import com.fortitude.sendlater.presentation.ui.theme.AutoTextTheme

@Composable
fun relationshipLabel(relationship: Relationship?): String = when (relationship) {
    Relationship.PARTNER -> stringResource(R.string.rel_partner)
    Relationship.PARENT -> stringResource(R.string.rel_parent)
    Relationship.SIBLING -> stringResource(R.string.rel_sibling)
    Relationship.FAMILY -> stringResource(R.string.rel_family)
    Relationship.FRIEND -> stringResource(R.string.rel_friend)
    Relationship.COLLEAGUE -> stringResource(R.string.rel_colleague)
    Relationship.CLASSMATE -> stringResource(R.string.rel_classmate)
    Relationship.BOSS -> stringResource(R.string.rel_boss)
    null -> stringResource(R.string.rel_none)
}

@Composable
fun RelationshipPickerDialog(
    selected: Relationship?,
    onSelect: (Relationship?) -> Unit,
    onDismiss: () -> Unit,
) {
    val options: List<Relationship?> = listOf(null) + Relationship.entries
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rel_picker_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                options.forEach { option ->
                    ListItem(
                        modifier = Modifier.clickable { onSelect(option) },
                        trailingContent = if (option == selected) {
                            {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        } else null,
                    ) {
                        Text(relationshipLabel(option))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RelationshipPickerPreview() {
    AutoTextTheme(dynamicColor = false) {
        RelationshipPickerDialog(
            selected = Relationship.PARENT,
            onSelect = {},
            onDismiss = {},
        )
    }
}
