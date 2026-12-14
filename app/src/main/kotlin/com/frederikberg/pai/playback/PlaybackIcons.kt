package com.frederikberg.pai.playback

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The few glyphs the player needs that the core icon set lacks, drawn from Material's own 24dp paths. */
internal object PlaybackIcons {
    private fun glyph(
        name: String,
        path: String,
    ): ImageVector =
        ImageVector
            .Builder(name, 24.dp, 24.dp, 24f, 24f)
            .addPath(addPathNodes(path), fill = SolidColor(Color.Black))
            .build()

    val Pause = glyph("Pause", "M6 19h4V5H6v14zm8-14v14h4V5h-4z")
    val SkipPrevious = glyph("SkipPrevious", "M6 6h2v12H6zm3.5 6l8.5 6V6z")
    val SkipNext = glyph("SkipNext", "M6 18l8.5-6L6 6v12zM16 6v12h2V6h-2z")

    /** An arrow turning back; the seconds are written over it. */
    val Replay =
        glyph(
            "Replay",
            "M12 5V1L7 6l5 5V7c3.31 0 6 2.69 6 6s-2.69 6-6 6-6-2.69-6-6H4c0 4.42 3.58 8 8 8s8-3.58 8-8-3.58-8-8-8z",
        )

    /** An arrow turning forward; the seconds are written over it. */
    val Forward =
        glyph(
            "Forward",
            "M12 5V1l5 5-5 5V7c-3.31 0-6 2.69-6 6s2.69 6 6 6 6-2.69 6-6h2c0 4.42-3.58 8-8 8s-8-3.58-8-8 3.58-8 8-8z",
        )

    val Headphones =
        glyph(
            "Headphones",
            "M12 1c-4.97 0-9 4.03-9 9v7c0 1.66 1.34 3 3 3h3v-8H5v-2c0-3.87 3.13-7 7-7s7 3.13 7 7v2h-4v8h3" +
                "c1.66 0 3-1.34 3-3v-7c0-4.97-4.03-9-9-9z",
        )

    val Expand = glyph("Expand", "M21 11V3h-8l3.29 3.29-10 10L3 13v8h8l-3.29-3.29 10-10z")
    val PowerOff =
        glyph(
            "PowerOff",
            "M13 3h-2v10h2V3zm4.83 2.17l-1.42 1.42C17.99 7.86 19 9.81 19 12c0 3.87-3.13 7-7 7s-7-3.13-7-7" +
                "c0-2.19 1.01-4.14 2.58-5.42L6.17 5.17C4.23 6.82 3 9.26 3 12c0 4.97 4.03 9 9 9s9-4.03 9-9" +
                "c0-2.74-1.23-5.18-3.17-6.83z",
        )
}
