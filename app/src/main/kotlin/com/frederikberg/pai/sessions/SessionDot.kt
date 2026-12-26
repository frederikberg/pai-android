package com.frederikberg.pai.sessions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.StateDot
import com.frederikberg.pai.ui.kit.StateRing
import com.frederikberg.pai.ui.theme.PaiColors

/** The sign of what the server says a session shows; an unknown state is drawn as closed. */
fun stateSign(displayState: DisplayState?): Sign =
    when (displayState) {
        DisplayState.Starting -> Sign.Starting
        DisplayState.Working -> Sign.Working
        DisplayState.Done -> Sign.Done
        DisplayState.Blocked -> Sign.Waiting
        DisplayState.Error -> Sign.Attention
        else -> Sign.Closed
    }

/** A session's state as a dot, or as a ring while it works; used wherever a session is named. */
@Composable
fun SessionDot(
    displayState: DisplayState?,
    modifier: Modifier = Modifier,
    size: Dp = 9.dp,
) {
    val color = PaiColors.roles.dot(displayState)
    if (displayState == DisplayState.Working) {
        // A ring of the dot's size reads smaller than the dot.
        StateRing(color, modifier, size + 1.dp)
    } else {
        StateDot(color, modifier, size)
    }
}

/** The mark that stands beside the dot of a session that waits on the person or needs their attention. */
@Composable
fun StateSignMark(
    displayState: DisplayState?,
    size: Dp = 18.dp,
) {
    val sign = stateSign(displayState)
    if (sign.icon != 0) PaiIcon(sign.icon, null, tint = sign.tint, size = size)
}

/** The width of [StateSign] with a mark, so that the words beside a legend's dots line up. */
val STATE_SLOT = 28.dp

/** The dot and its mark together, where no row keeps them apart. */
@Composable
fun StateSign(
    displayState: DisplayState?,
    modifier: Modifier = Modifier,
    size: Dp = 9.dp,
) {
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        SessionDot(displayState, size = size)
        StateSignMark(displayState, size = size * 1.6f)
    }
}
