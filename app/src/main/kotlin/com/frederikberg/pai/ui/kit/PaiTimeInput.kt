package com.frederikberg.pai.ui.kit

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimeInputDefaults
import androidx.compose.material3.TimePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.ui.theme.PaiColors
import kotlinx.coroutines.flow.collectLatest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Hours and minutes typed into two boxes: filled like every field, the one being typed in tinted, neither outlined. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaiTimeInput(
    state: TimePickerState,
    onTouch: () -> Unit = {},
) {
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
        modifier =
            Modifier.bringIntoViewRequester(requester).onFocusChanged {
                focused = it.hasFocus
                if (it.hasFocus) onTouch()
            },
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

/** A sheet that asks for a time of day, given and answered as minutes since midnight; [done] names its button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaiTimeSheet(
    title: String,
    minute: Int,
    done: String,
    onDismiss: () -> Unit,
    doneModifier: Modifier = Modifier,
    onPick: (Int) -> Unit,
) {
    val state = rememberTimePickerState(minute / 60, minute % 60)
    PaiSheet(
        onDismiss = onDismiss,
        title = title,
        footer = { sheet ->
            PaiButton(done, { sheet.close { onPick(state.hour * 60 + state.minute) } }, doneModifier.fillMaxWidth())
        },
    ) {
        Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
            PaiTimeInput(state)
        }
    }
}

/** The day as Material's date picker names it: its midnight in UTC. */
fun LocalDate.pickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

/** The day a millisecond value of Material's date picker stands for. */
fun Long.pickedDay(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
