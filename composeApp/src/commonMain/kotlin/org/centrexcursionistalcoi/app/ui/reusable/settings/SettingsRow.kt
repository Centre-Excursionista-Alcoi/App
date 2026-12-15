package org.centrexcursionistalcoi.app.ui.reusable.settings

import com.mohamedrejeb.calf.ui.gesture.adaptiveClickable
import org.centrexcursionistalcoi.app.ui.icons.AppIcon
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import cea_app.composeapp.generated.resources.Res
import cea_app.composeapp.generated.resources.settings_adjust
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.ChevronRight
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.MaterialSymbols
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.Square
import org.jetbrains.compose.resources.stringResource

@Composable
fun SettingsRow(
    title: String,
    summary: String? = null,
    icon: ImageVector? = null,
    contentDescription: String? = title,
    trailingContent: @Composable (() -> Unit)? = null,
    colors: ListItemColors = ListItemDefaults.colors(),
    shape: Shape = RectangleShape,
    onClick: (() -> Unit)? = null,
) {
    ListItem(
        colors = colors,
        content = { Text(title) },
        leadingContent = {
            AppIcon(
                imageVector = icon ?: MaterialSymbols.Square,
                contentDescription = contentDescription,
                tint = if (icon != null) LocalContentColor.current else Color.Transparent,
            )
        },
        supportingContent = summary?.let {
            { Text(it) }
        },
        trailingContent = {
            if (onClick != null) {
                trailingContent?.invoke() ?: run {
                    AppIcon(
                        imageVector = MaterialSymbols.ChevronRight,
                        contentDescription = stringResource(Res.string.settings_adjust),
                        tint = LocalContentColor.current.copy(alpha = .8f),
                    )
                }
            }
        },
        modifier = Modifier
            .adaptiveClickable(enabled = onClick != null, onClick = { onClick?.invoke() })
            .clip(shape)
    )
}
