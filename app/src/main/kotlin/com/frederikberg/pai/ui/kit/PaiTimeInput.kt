package com.frederikberg.pai.ui.kit

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimeInputDefaults
import androidx.compose.material3.TimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.frederikberg.pai.ui.theme.PaiColors

/** Hours and minutes typed into two boxes: filled like every field, the one being typed in tinted, neither outlined. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaiTimeInput(state: TimePickerState) {
    val colors = PaiColors.current
    TimeInput(
        state,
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
