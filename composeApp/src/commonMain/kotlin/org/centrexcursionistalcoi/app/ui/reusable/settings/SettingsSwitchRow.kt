package org.centrexcursionistalcoi.app.ui.reusable.settings

import com.mohamedrejeb.calf.ui.toggle.AdaptiveSwitch
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector

@Composable
fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    summary: String? = null,
    icon: ImageVector? = null,
    contentDescription: String? = title,
) {
    SettingsRow(
        title = title,
        summary = summary,
        icon = icon,
        contentDescription = contentDescription,
        trailingContent = {
            AdaptiveSwitch(checked, onCheckedChange)
        },
        onClick = { onCheckedChange(!checked) }
    )
}
