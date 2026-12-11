package com.frederikberg.pai.sessions

import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** A drawing pin; the core icon set has none. */
private val Pin: ImageVector =
    ImageVector
        .Builder("Pin", 24.dp, 24.dp, 24f, 24f)
        .path(fill = SolidColor(Color.Black)) {
            moveTo(16f, 9f)
            verticalLineTo(4f)
            lineToRelative(1f, 0f)
            curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1f)
            curveToRelative(0f, -0.55f, -0.45f, -1f, -1f, -1f)
            horizontalLineTo(7f)
            curveToRelative(-0.55f, 0f, -1f, 0.45f, -1f, 1f)
            curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
            lineToRelative(1f, 0f)
            verticalLineToRelative(5f)
            curveToRelative(0f, 1.66f, -1.34f, 3f, -3f, 3f)
            horizontalLineToRelative(0f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(5.97f)
            verticalLineToRelative(7f)
            lineToRelative(1f, 1f)
            lineToRelative(1f, -1f)
            verticalLineToRelative(-7f)
            horizontalLineTo(19f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(0f)
            curveToRelative(-1.66f, 0f, -3f, -1.34f, -3f, -3f)
            close()
        }.build()

@Composable
fun PinIcon(
    contentDescription: String?,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Icon(Pin, contentDescription, modifier, tint)
}
