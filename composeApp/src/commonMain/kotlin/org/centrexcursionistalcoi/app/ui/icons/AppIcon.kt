package org.centrexcursionistalcoi.app.ui.icons

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.mohamedrejeb.calf.cupertino.icons.CupertinoIcon
import org.centrexcursionistalcoi.app.ui.platform.usesCupertinoIcons

/**
 * Draws [imageVector] like [Icon] does, except on iOS, where the icons with a Cupertino counterpart
 * ([CupertinoIconCodes]) are drawn with it instead. Icons without one (and every other platform) are drawn as vectors.
 *
 * The Cupertino glyph is centered in a 24 dp box, at 20 dp, as SF-style glyphs fill their whole box and would look
 * bigger than the Material ones. A [modifier] with another size resizes the box, not the glyph.
 */
@Composable
fun AppIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    val cupertinoCode = if (usesCupertinoIcons) CupertinoIconCodes[imageVector.name] else null
    if (cupertinoCode != null) {
        Box(modifier = modifier.size(24.dp), contentAlignment = Alignment.Center) {
            CupertinoIcon(
                iconCode = cupertinoCode,
                size = 20.dp,
                tint = tint,
                contentDescription = contentDescription,
            )
        }
    } else {
        Icon(imageVector, contentDescription, modifier, tint)
    }
}
