package org.centrexcursionistalcoi.app.ui.reusable.form

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.mohamedrejeb.calf.cupertino.icons.CupertinoIcon
import com.mohamedrejeb.calf.cupertino.icons.CupertinoIcons
import org.centrexcursionistalcoi.app.ui.platform.usesCupertinoIcons

/*
 * Selection controls. iOS has no checkbox or radio button, so on iOS (usesCupertinoIcons) they are drawn the way iOS apps
 * do: a circle that fills with a checkmark when ticked (for a consent or a choice in a list), and a checkmark beside the
 * chosen option (for a single choice). Everywhere else they are Material's. Pick a switch (FormSwitchRow) instead when
 * the control is a setting that is on or off, not a tick.
 */

/** Both draw in a box of the size of Material's checkbox and radio button, so the rows don't change size with the platform. */
private val SelectionControlSize = 48.dp
private val CupertinoGlyphSize = 24.dp

/**
 * A checkbox: Material's, or on iOS a circle that fills with a checkmark.
 *
 * With a null [onCheckedChange] it only shows the state, and whatever contains it handles the tap (like Material's).
 */
@Composable
fun AppCheckbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (!usesCupertinoIcons) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier, enabled = enabled)
        return
    }
    val toggle = if (onCheckedChange != null) {
        Modifier.toggleable(
            value = checked,
            interactionSource = remember { MutableInteractionSource() },
            indication = null, // iOS doesn't draw a ripple
            enabled = enabled,
            role = Role.Checkbox,
            onValueChange = onCheckedChange,
        )
    } else {
        Modifier
    }
    Box(
        modifier = modifier.size(SelectionControlSize).then(toggle).alpha(if (enabled) 1f else 0.38f),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            CupertinoIcon(
                iconCode = CupertinoIcons.checkmarkCircleFill,
                size = CupertinoGlyphSize,
                tint = MaterialTheme.colorScheme.primary,
                contentDescription = null,
            )
        } else {
            CupertinoIcon(
                iconCode = CupertinoIcons.circle,
                size = CupertinoGlyphSize,
                tint = MaterialTheme.colorScheme.outline,
                contentDescription = null,
            )
        }
    }
}

/**
 * A radio button: Material's, or on iOS a checkmark beside the chosen option (and nothing beside the others).
 *
 * With a null [onClick] it only shows the state, and whatever contains it (a `selectable` row) handles the tap.
 */
@Composable
fun AppRadioButton(
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (!usesCupertinoIcons) {
        RadioButton(selected = selected, onClick = onClick, modifier = modifier, enabled = enabled)
        return
    }
    val select = if (onClick != null) {
        Modifier.selectable(
            selected = selected,
            interactionSource = remember { MutableInteractionSource() },
            indication = null, // iOS doesn't draw a ripple
            enabled = enabled,
            role = Role.RadioButton,
            onClick = onClick,
        )
    } else {
        Modifier
    }
    Box(
        modifier = modifier.size(SelectionControlSize).then(select).alpha(if (enabled) 1f else 0.38f),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            CupertinoIcon(
                iconCode = CupertinoIcons.checkmark,
                size = CupertinoGlyphSize,
                tint = MaterialTheme.colorScheme.primary,
                contentDescription = null,
            )
        }
    }
}
