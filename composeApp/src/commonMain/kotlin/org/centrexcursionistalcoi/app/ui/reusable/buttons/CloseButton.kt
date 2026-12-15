package org.centrexcursionistalcoi.app.ui.reusable.buttons

import org.centrexcursionistalcoi.app.ui.icons.AppIcon
import com.mohamedrejeb.calf.ui.button.AdaptiveIconButton
import androidx.compose.runtime.Composable
import cea_app.composeapp.generated.resources.Res
import cea_app.composeapp.generated.resources.close
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.Close
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.MaterialSymbols
import org.jetbrains.compose.resources.stringResource

@Composable
fun CloseButton(onClick: () -> Unit) {
    AdaptiveIconButton(
        onClick = onClick,
    ) {
        AppIcon(MaterialSymbols.Close, stringResource(Res.string.close))
    }
}
