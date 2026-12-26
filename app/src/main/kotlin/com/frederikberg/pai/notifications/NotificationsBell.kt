package com.frederikberg.pai.notifications

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.R
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons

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
    PaiIconButton(
        icon = PaiIcons.notifications,
        description =
            if (unread > 0) {
                stringResource(R.string.notifications_bell_unread, unread)
            } else {
                stringResource(R.string.notifications_bell)
            },
        onClick = onClick,
        modifier = modifier.testTag(NotificationsTags.BELL),
        badge = unread,
    )
}
