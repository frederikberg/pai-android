package com.frederikberg.pai.sessions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.ui.theme.PaiColors

/** A session's state as a dot, coloured by what the server says it shows; used wherever a session is named. */
@Composable
fun SessionDot(
    displayState: DisplayState?,
    modifier: Modifier = Modifier,
) {
    Box(modifier.size(8.dp).background(PaiColors.roles.dot(displayState), CircleShape))
}
