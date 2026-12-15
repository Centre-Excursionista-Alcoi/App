package org.centrexcursionistalcoi.app.ui.dialog

import org.centrexcursionistalcoi.app.ui.reusable.form.AppTextField
import org.centrexcursionistalcoi.app.ui.reusable.buttons.AppTextButton
import org.centrexcursionistalcoi.app.ui.icons.AppIcon
import com.mohamedrejeb.calf.ui.button.AdaptiveIconButton
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import cea_app.composeapp.generated.resources.Res
import cea_app.composeapp.generated.resources.cancel
import cea_app.composeapp.generated.resources.create_inventory_item_nfc_id
import cea_app.composeapp.generated.resources.create_inventory_item_variation
import cea_app.composeapp.generated.resources.management_inventory_item_edit
import cea_app.composeapp.generated.resources.none
import cea_app.composeapp.generated.resources.remove
import cea_app.composeapp.generated.resources.submit
import cea_app.composeapp.generated.resources.undo
import kotlinx.coroutines.Job
import org.centrexcursionistalcoi.app.data.ReferencedInventoryItem
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.MaterialSymbols
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.Remove
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.Undo
import org.centrexcursionistalcoi.app.ui.utils.optional
import org.jetbrains.compose.resources.stringResource

@Composable
fun EditInventoryItemDialog(
    item: ReferencedInventoryItem,
    onSubmit: (variation: String, nfcId: ByteArray?) -> Job,
    onDismissRequested: () -> Unit
) {
    var isLoading by remember { mutableStateOf(false) }
    var variation by remember { mutableStateOf("") }
    var nfcId by remember { mutableStateOf(item.nfcId) }

    val isDirty = variation != item.variation || !nfcId.contentEquals(item.nfcId)

    AlertDialog(
        onDismissRequest = { if (!isLoading) onDismissRequested() },
        title = { Text(stringResource(Res.string.management_inventory_item_edit)) },
        text = {
            Column {
                AppTextField(
                    value = variation,
                    onValueChange = { variation = it },
                    label = { Text(stringResource(Res.string.create_inventory_item_variation).optional()) },
                    singleLine = true,
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth(),
                )
                AppTextField(
                    value = nfcId?.toHexString() ?: stringResource(Res.string.none),
                    onValueChange = { },
                    label = { Text(stringResource(Res.string.create_inventory_item_nfc_id).optional()) },
                    readOnly = true,
                    singleLine = true,
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        if (nfcId != null) {
                            AdaptiveIconButton(
                                onClick = { nfcId = null }
                            ) { AppIcon(MaterialSymbols.Remove, stringResource(Res.string.remove)) }
                        } else {
                            AdaptiveIconButton(
                                onClick = { nfcId = item.nfcId }
                            ) { AppIcon(MaterialSymbols.Undo, stringResource(Res.string.undo)) }
                        }
                    }
                )
            }
        },
        confirmButton = {
            AppTextButton(
                enabled = !isLoading && isDirty,
                onClick = {
                    isLoading = true
                    onSubmit(variation, nfcId).invokeOnCompletion { onDismissRequested() }
                }
            ) { Text(stringResource(Res.string.submit)) }
        },
        dismissButton = {
            AppTextButton(
                enabled = !isLoading,
                onClick = { onDismissRequested() }
            ) { Text(stringResource(Res.string.cancel)) }
        },
    )
}
