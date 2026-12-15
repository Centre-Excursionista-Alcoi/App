package org.centrexcursionistalcoi.app.ui.dialog

import androidx.compose.runtime.*
import cea_app.composeapp.generated.resources.*
import kotlinx.coroutines.Job
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.MaterialSymbols
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.Warning
import org.jetbrains.compose.resources.stringResource

@Composable
fun RemoveAccountDialog(
    onConfirm: () -> Job,
    onDismissRequest: () -> Unit
) {
    JobMessageDialog(
        title = stringResource(Res.string.settings_remove_account_title),
        message = stringResource(Res.string.settings_remove_account_message),
        confirmText = stringResource(Res.string.confirm),
        onConfirm = onConfirm,
        dismissText = stringResource(Res.string.close),
        onDismiss = onDismissRequest,
        destructive = true,
        errorStyle = true,
        icon = MaterialSymbols.Warning,
    )
}
