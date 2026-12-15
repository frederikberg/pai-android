package com.frederikberg.pai.notifications

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.R

/**
 * The bell with the count of every unread row of the inbox, whatever any filter says, and a press that
 * opens the Notifications app. A header places it wherever it belongs; it holds no state of its own.
 */
@Composable
fun NotificationsBell(
    unread: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(onClick = onClick, modifier = modifier.testTag(NotificationsTags.BELL)) {
        BadgedBox(
            badge = {
                if (unread > 0) Badge { Text(if (unread > MAX_SHOWN) "$MAX_SHOWN+" else unread.toString()) }
            },
        ) {
            Icon(
                Icons.Filled.Notifications,
                contentDescription =
                    if (unread >
                        0
                    ) {
                        stringResource(R.string.notifications_bell_unread, unread)
                    } else {
                        stringResource(R.string.notifications_bell)
                    },
            )
        }
    }
}

private const val MAX_SHOWN = 99
