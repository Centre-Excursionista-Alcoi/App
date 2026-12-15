package org.centrexcursionistalcoi.app.ui.dialog

import androidx.compose.runtime.Composable
import cea_app.composeapp.generated.resources.*
import org.centrexcursionistalcoi.app.platform.PlatformAppUpdates
import org.jetbrains.compose.resources.stringResource

@Composable
fun UpdateAvailableDialog() {
    MessageDialog(
        title = stringResource(Res.string.update_available_title),
        message = stringResource(Res.string.update_available_message),
        confirmText = stringResource(Res.string.update_available_action),
        onConfirm = { PlatformAppUpdates.startUpdate() },
        // iOS alerts close only through their buttons, so dismissing must be offered as one
        dismissText = stringResource(Res.string.close),
        onDismiss = { PlatformAppUpdates.dismissUpdateAvailable() },
    )
}
