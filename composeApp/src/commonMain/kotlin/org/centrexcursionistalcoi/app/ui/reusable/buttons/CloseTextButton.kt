package org.centrexcursionistalcoi.app.ui.reusable.buttons

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import cea_app.composeapp.generated.resources.Res
import cea_app.composeapp.generated.resources.close
import org.jetbrains.compose.resources.stringResource

@Composable
fun CloseTextButton(onClick: () -> Unit) {
    AppTextButton(
        onClick = onClick,
    ) {
        Text(stringResource(Res.string.close))
    }
}
