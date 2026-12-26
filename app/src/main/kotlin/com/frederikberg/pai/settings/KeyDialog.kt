package com.frederikberg.pai.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType

/** A key in mono on a field, to read or copy. */
@Composable
fun KeyBlock(
    key: String,
    modifier: Modifier = Modifier,
) {
    SelectionContainer {
        Text(
            key,
            style = PaiType.mono,
            color = PaiColors.current.on,
            modifier =
                modifier
                    .fillMaxWidth()
                    .clip(PaiShapes.field)
                    .background(PaiColors.current.field)
                    .padding(12.dp),
        )
    }
}

/** Shows a key that must not be lost: nothing but its one button closes it. */
@Composable
fun KeyDialog(
    title: String,
    done: String,
    doneEnabled: Boolean,
    doneModifier: Modifier,
    onDone: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = PaiColors.current
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text(title, style = PaiType.title) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        },
        confirmButton = { PaiButton(done, onDone, doneModifier, enabled = doneEnabled) },
        shape = PaiShapes.pill,
        containerColor = colors.card,
        titleContentColor = colors.on,
        textContentColor = colors.on2,
        tonalElevation = 0.dp,
    )
}
