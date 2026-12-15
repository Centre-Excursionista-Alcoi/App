package org.centrexcursionistalcoi.app.ui.reusable.buttons

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mohamedrejeb.calf.ui.button.AdaptiveButton
import com.mohamedrejeb.calf.ui.button.LiquidGlassButtonColors

/*
 * The app's three button variants, all drawn by Calf's AdaptiveButton: Material 3 buttons on Android and desktop, and
 * Cupertino (Liquid Glass on iOS 26+) buttons on iOS. Use these instead of Material's Button, OutlinedButton and
 * TextButton, and pick the variant by the role of the action, not by how it looks on Android:
 *
 *  - [AppButton] (filled): THE action of a screen, form or card: submit, save, log in, book, confirm.
 *  - [AppOutlinedButton]: a secondary action in the content: add to calendar, upload an image, copy, call, "or else".
 *  - [AppTextButton]: low emphasis: the buttons of a dialog, links ("forgot password"), and the actions of a list row.
 *
 * On iOS, Calf draws every variant as a pill: before iOS 26 only the fill tells the variants apart (filled vs plain
 * text), and on iOS 26 filled is tinted glass while the others are untinted glass with colored text. `shape`, `border`,
 * `elevation` and the padding of Material buttons are not used there.
 *
 * [destructive] shows an irreversible action (delete, leave, cancel a booking) in the error color.
 */

@Composable
fun AppButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AdaptiveButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        colors = if (destructive) {
            ButtonDefaults.buttonColors(containerColor = scheme.error, contentColor = scheme.onError)
        } else {
            ButtonDefaults.buttonColors()
        },
        content = content,
    )
}

@Composable
fun AppOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    AdaptiveButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = ButtonDefaults.outlinedShape,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
        elevation = null,
        border = BorderStroke(1.dp, if (enabled) color else color.copy(alpha = DISABLED_ALPHA)),
        liquidGlassColors = plainGlass(color),
        content = content,
    )
}

@Composable
fun AppTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    AdaptiveButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = ButtonDefaults.textShape,
        colors = ButtonDefaults.textButtonColors(contentColor = color),
        elevation = null,
        contentPadding = ButtonDefaults.TextButtonContentPadding,
        liquidGlassColors = plainGlass(color),
        content = content,
    )
}

private const val DISABLED_ALPHA = 0.12f

/** Untinted Liquid Glass (iOS 26) with [content] as text color, for the variants that aren't filled. */
private fun plainGlass(content: Color) = LiquidGlassButtonColors(
    tintColor = Color.Unspecified,
    surfaceColor = Color.Unspecified,
    contentColor = content,
    disabledContentColor = content.copy(alpha = 0.4f),
)
