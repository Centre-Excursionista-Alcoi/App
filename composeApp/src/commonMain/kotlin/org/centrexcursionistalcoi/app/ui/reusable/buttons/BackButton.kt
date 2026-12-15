package org.centrexcursionistalcoi.app.ui.reusable.buttons

import org.centrexcursionistalcoi.app.ui.icons.AppIcon
import com.mohamedrejeb.calf.ui.button.AdaptiveIconButton
import androidx.compose.runtime.Composable
import cea_app.composeapp.generated.resources.Res
import cea_app.composeapp.generated.resources.back
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.ArrowBack
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.MaterialSymbols
import org.jetbrains.compose.resources.stringResource

@Composable
fun BackButton(onClick: () -> Unit) {
    AdaptiveIconButton(
        onClick = onClick
    ) {
        AppIcon(MaterialSymbols.ArrowBack, stringResource(Res.string.back))
    }
}
