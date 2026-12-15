package org.centrexcursionistalcoi.app.ui.dialog

import org.centrexcursionistalcoi.app.ui.icons.AppIcon
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.window.DialogProperties
import com.mohamedrejeb.calf.ui.dialog.AdaptiveAlertDialog
import com.mohamedrejeb.calf.ui.dialog.uikit.AlertDialogIosActionStyle
import kotlinx.coroutines.Job

/**
 * A dialog with a title, a plain-text message and one or two buttons: a native `UIAlertController` on iOS, and the
 * Material 3 [androidx.compose.material3.AlertDialog] (with text buttons, as before) anywhere else.
 *
 * Only for dialogs that are exactly that. Calf's dialog takes plain strings and has no per-button state, so anything
 * with custom content (fields, scrolling) or disabled buttons must keep using [androidx.compose.material3.AlertDialog].
 * To confirm an action that runs a [Job], see [JobMessageDialog].
 *
 * @param dismissText The label of the dismiss button, or `null` for a single-button dialog.
 * @param destructive Whether confirming is destructive: on iOS, the confirm button is shown in red.
 * @param errorStyle Shows the dialog in the error colors (Android and desktop; iOS alerts can't be colored), with
 * [icon] above the title if given. Use it for warnings about irreversible actions.
 * @param dismissible Whether the user may close the dialog without a button (back press or tapping outside, on
 * platforms that allow it). iOS alerts can only be closed through their buttons.
 * @param isLoading Shows a [LoadingDialog] instead of the message, while the confirmed action runs.
 */
@Composable
fun MessageDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissText: String? = null,
    destructive: Boolean = false,
    dismissible: Boolean = true,
    errorStyle: Boolean = false,
    icon: ImageVector? = null,
    isLoading: Boolean = false,
) {
    if (isLoading) {
        LoadingDialog()
        return
    }

    val colors = MaterialTheme.colorScheme
    AdaptiveAlertDialog(
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        confirmText = confirmText,
        dismissText = dismissText,
        title = title,
        text = message,
        materialConfirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = if (errorStyle) ButtonDefaults.textButtonColors(contentColor = colors.error) else ButtonDefaults.textButtonColors(),
            ) { Text(confirmText) }
        },
        materialDismissButton = dismissText?.takeIf { it.isNotBlank() }?.let { label ->
            { TextButton(onClick = onDismiss) { Text(label) } }
        },
        materialIcon = icon?.let { { AppIcon(it, title) } },
        containerColor = if (errorStyle) colors.errorContainer else AlertDialogDefaults.containerColor,
        iconContentColor = if (errorStyle) colors.onErrorContainer else AlertDialogDefaults.iconContentColor,
        titleContentColor = if (errorStyle) colors.onErrorContainer else AlertDialogDefaults.titleContentColor,
        textContentColor = if (errorStyle) colors.onErrorContainer else AlertDialogDefaults.textContentColor,
        iosConfirmButtonStyle = if (destructive) AlertDialogIosActionStyle.Destructive else AlertDialogIosActionStyle.Default,
        iosDismissButtonStyle = AlertDialogIosActionStyle.Cancel,
        properties = DialogProperties(
            dismissOnBackPress = dismissible,
            dismissOnClickOutside = dismissible,
        ),
    )
}

/**
 * A [MessageDialog] whose confirm button starts a [Job]: while it runs, a [LoadingDialog] is shown instead (so nothing
 * can be tapped), and the message comes back if the job ends without [onCompleted] closing the dialog.
 *
 * @param onConfirm Starts the work. `null` means there is nothing to wait for, and [onCompleted] is called right away.
 * @param onCompleted Called when the job ends, however it ends. Closing the dialog is up to the caller. It may be
 * called from any thread.
 */
@Composable
fun JobMessageDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Job?,
    onDismiss: () -> Unit,
    dismissText: String? = null,
    onCompleted: () -> Unit = {},
    destructive: Boolean = false,
    errorStyle: Boolean = false,
    icon: ImageVector? = null,
) {
    var isLoading by remember { mutableStateOf(false) }

    MessageDialog(
        title = title,
        message = message,
        confirmText = confirmText,
        onConfirm = {
            val job = onConfirm()
            if (job == null) {
                onCompleted()
            } else {
                isLoading = true
                job.invokeOnCompletion {
                    // Before showing the message again, so a caller that closes the dialog doesn't flash it
                    onCompleted()
                    isLoading = false
                }
            }
        },
        onDismiss = onDismiss,
        dismissText = dismissText,
        destructive = destructive,
        errorStyle = errorStyle,
        icon = icon,
        isLoading = isLoading,
    )
}
