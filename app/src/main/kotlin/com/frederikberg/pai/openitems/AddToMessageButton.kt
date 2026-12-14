package com.frederikberg.pai.openitems

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.openitems.AddToMessage

object AddToMessageTags {
    const val BUTTON = "add-to-message"
}

/**
 * The one button that writes the picks of a scope into the owner's message: `Add 3 to message`, `In
 * your message ✓`, or greyed `Add to message` while nothing is picked or no composer is live. It is
 * always drawn, so nothing around it jumps.
 */
@Composable
fun AddToMessageButton(
    phase: AddToMessage,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label =
        when (phase) {
            AddToMessage.Disabled -> stringResource(R.string.openitems_add_to_message)
            is AddToMessage.Add -> stringResource(R.string.openitems_add_n_to_message, phase.count)
            AddToMessage.Update -> stringResource(R.string.openitems_update_message)
            AddToMessage.InMessage -> stringResource(R.string.openitems_in_your_message_done)
        }
    Button(onClick = onClick, enabled = phase.isEnabled, modifier = modifier.testTag(AddToMessageTags.BUTTON)) {
        Text(label)
    }
}
