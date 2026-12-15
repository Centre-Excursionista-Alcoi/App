package org.centrexcursionistalcoi.app.ui.dialog

import androidx.compose.runtime.Composable
import cea_app.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
fun LogoutConfirmationDialog(
    onLogoutRequested: () -> Unit,
    onDismissRequested: () -> Unit
) {
    MessageDialog(
        title = stringResource(Res.string.logout_confirmation_title),
        message = stringResource(Res.string.logout_confirmation_message),
        confirmText = stringResource(Res.string.logout),
        onConfirm = onLogoutRequested,
        dismissText = stringResource(Res.string.cancel),
        onDismiss = onDismissRequested,
        destructive = true,
    )
}
