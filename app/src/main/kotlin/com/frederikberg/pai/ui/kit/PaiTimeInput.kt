package com.frederikberg.pai.ui.kit

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimeInputDefaults
import androidx.compose.material3.TimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import com.frederikberg.pai.ui.theme.PaiColors
import kotlinx.coroutines.flow.collectLatest

/** Hours and minutes typed into two boxes: filled like every field, the one being typed in tinted, neither outlined. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaiTimeInput(state: TimePickerState) {
    val colors = PaiColors.current
    var focused by remember { mutableStateOf(false) }
    val requester = remember { BringIntoViewRequester() }
    val keyboard = WindowInsets.ime
    val density = LocalDensity.current
    LaunchedEffect(focused, density) {
        if (focused) snapshotFlow { keyboard.getBottom(density) }.collectLatest { requester.bringIntoView() }
    }
    TimeInput(
        state,
        modifier = Modifier.bringIntoViewRequester(requester).onFocusChanged { focused = it.hasFocus },
        colors =
            TimeInputDefaults.colors(
                timeTextFieldColors =
                    OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = colors.accentContainer,
                        unfocusedContainerColor = colors.field,
                        focusedTextColor = colors.onAccentContainer,
                        unfocusedTextColor = colors.on,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                    ),
            ),
    )
}
