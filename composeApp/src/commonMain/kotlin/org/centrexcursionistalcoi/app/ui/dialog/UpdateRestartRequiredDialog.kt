package org.centrexcursionistalcoi.app.ui.dialog

import androidx.compose.runtime.Composable
import cea_app.composeapp.generated.resources.*
import org.centrexcursionistalcoi.app.platform.PlatformAppUpdates
import org.jetbrains.compose.resources.stringResource

@Composable
fun UpdateRestartRequiredDialog() {
    MessageDialog(
        title = stringResource(Res.string.update_restart_required_title),
        message = stringResource(Res.string.update_restart_required_message),
        confirmText = stringResource(Res.string.update_restart_required_action),
        onConfirm = { PlatformAppUpdates.onRestartRequested() },
        // The dialog cannot be dismissed: the only way out is restarting.
        onDismiss = {},
        dismissible = false,
    )
}
