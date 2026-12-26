package com.frederikberg.pai.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.ui.kit.IconSquare
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiHueColors
import com.frederikberg.pai.ui.theme.PaiType

/** The kind's icon of a feed row, with the blue dot before it while the row is unread. */
@Composable
fun UnreadIcon(
    icon: Int,
    hue: PaiHue,
    unread: Boolean,
) {
    val words = stringResource(R.string.notifications_row_unread_dot)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier
                .size(9.dp)
                .then(
                    if (unread) {
                        Modifier
                            .background(PaiColors.current.accent, CircleShape)
                            .semantics { contentDescription = words }
                    } else {
                        Modifier
                    },
                ),
        )
        IconSquare(icon, hue, size = 32.dp)
    }
}

/** What shows behind a row while it is swiped: the word and icon of what letting go does. */
@Composable
fun SwipeHint(
    icon: Int,
    text: String,
    colors: PaiHueColors,
    atEnd: Boolean,
) = SwipeHint(icon, text, colors.container, colors.text, atEnd)

@Composable
fun SwipeHint(
    icon: Int,
    text: String,
    fill: Color,
    ink: Color,
    atEnd: Boolean,
) {
    Box(
        Modifier.fillMaxSize().background(fill).padding(horizontal = 20.dp),
        contentAlignment = if (atEnd) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaiIcon(icon, null, tint = ink)
            Text(text, style = PaiType.label, color = ink)
        }
    }
}
