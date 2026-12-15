package org.centrexcursionistalcoi.app.ui.dialog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mohamedrejeb.calf.ui.progress.AdaptiveCircularProgressIndicator

/**
 * A modal that only shows a loading indicator (and, optionally, a [label]). The user can't dismiss it: back presses and
 * taps outside do nothing, so show it only while some work runs and stop showing it when that finishes.
 *
 * Calf's alert dialogs are native `UIAlertController`s on iOS and can't hold a spinner, so this is a plain Compose
 * [Dialog] everywhere.
 */
@Composable
fun LoadingDialog(label: String? = null) {
    Dialog(
        onDismissRequest = { /* cannot be dismissed */ },
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                AdaptiveCircularProgressIndicator()
                label?.let { Text(it) }
            }
        }
    }
}
