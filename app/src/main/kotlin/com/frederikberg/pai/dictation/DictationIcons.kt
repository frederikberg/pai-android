package com.frederikberg.pai.dictation

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The microphone as an [ImageVector], for the help words, which take their symbols in that form. */
internal object DictationIcons {
    val Mic: ImageVector =
        ImageVector
            .Builder("Mic", 24.dp, 24.dp, 24f, 24f)
            .addPath(
                addPathNodes(
                    "M12 14c1.66 0 2.99-1.34 2.99-3L15 5c0-1.66-1.34-3-3-3S9 3.34 9 5v6c0 1.66 1.34 3 3 3zm5.3-3" +
                        "c0 3-2.54 5.1-5.3 5.1S6.7 14 6.7 11H5c0 3.41 2.72 6.23 6 6.72V21h2v-3.28c3.28-.48 6-3.3 " +
                        "6-6.72h-1.7z",
                ),
                fill = SolidColor(Color.Black),
            ).build()
}
