package com.frederikberg.pai.notifications

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.NotificationKind
import com.frederikberg.pai.contract.PaiNotification
import com.frederikberg.pai.kit.notifications.GoneTarget
import com.frederikberg.pai.kit.notifications.NotificationTarget
import com.frederikberg.pai.kit.notifications.isUnread
import com.frederikberg.pai.kit.notifications.listBody
import com.frederikberg.pai.kit.notifications.listTitle
import com.frederikberg.pai.kit.notifications.plainPreview
import com.frederikberg.pai.kit.sessions.SessionTime
import com.frederikberg.pai.ui.theme.PaiColors
import java.time.Instant
import java.time.ZoneId

/** The mark of a notification kind: the icon of the app a tap opens, in that kind's colour. */
data class KindStyle(
    val icon: ImageVector,
    val color: Color,
)

/** The kind's mark; a kind this app does not know is a plain bell. */
@Composable
fun kindStyle(channel: String?): KindStyle {
    val roles = PaiColors.roles
    return when (channel) {
        "sessions" -> KindStyle(Icons.Filled.Email, MaterialTheme.colorScheme.onSurfaceVariant)
        "alerts" -> KindStyle(Icons.Filled.Warning, roles.warn)
        "todos" -> KindStyle(Icons.Filled.CheckCircle, roles.dotDone)
        "reports" -> KindStyle(Icons.AutoMirrored.Filled.List, roles.assistantMark)
        "reminders" -> KindStyle(Icons.Filled.Notifications, roles.dotWorking)
        else -> KindStyle(Icons.Filled.Notifications, MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** What a row asks of the list around it. */
class NotificationRowCallbacks(
    val onOpen: (PaiNotification) -> Unit,
    val onToggleRead: (PaiNotification) -> Unit,
)

/**
 * One feed row: an unread dot and bold title while unread, the kind's icon, the time, a clamped preview
 * and a muted footer line. A tap opens the row ([NotificationTarget]); a swipe to the right, the long-press
 * menu and the accessibility action each toggle read and unread, which are each other's reverse.
 * [expanded] shows the whole body in place, which a row with nowhere else to go opens into.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun NotificationRow(
    row: PaiNotification,
    channel: String?,
    now: Instant,
    expanded: Boolean,
    callbacks: NotificationRowCallbacks,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val toggleLabel =
        stringResource(
            if (row.isUnread) R.string.notifications_row_mark_read else R.string.notifications_row_mark_unread,
        )
    val swipe = rememberSwipeToDismissBoxState()
    // The swipe changes the row's mark, never removes it: once it settles the row slides back.
    LaunchedEffect(swipe.currentValue) {
        if (swipe.currentValue == SwipeToDismissBoxValue.StartToEnd) {
            callbacks.onToggleRead(row)
            swipe.reset()
        }
    }
    SwipeToDismissBox(
        state = swipe,
        enableDismissFromEndToStart = false,
        modifier = modifier,
        backgroundContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        MaterialTheme.colorScheme.secondaryContainer,
                    ).padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(toggleLabel, color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        },
    ) {
        Box(Modifier.background(MaterialTheme.colorScheme.surface)) {
            RowContent(
                row = row,
                channel = channel,
                now = now,
                expanded = expanded,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .combinedClickable(onClick = { callbacks.onOpen(row) }, onLongClick = { menuOpen = true })
                        .semantics {
                            customActions =
                                listOf(
                                    CustomAccessibilityAction(toggleLabel) { callbacks.onToggleRead(row).let { true } },
                                )
                        }.testTag(NotificationsTags.row(row.id)),
            )
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(toggleLabel) },
                    onClick = {
                        menuOpen = false
                        callbacks.onToggleRead(row)
                    },
                    modifier = Modifier.testTag(NotificationsTags.ACTION_TOGGLE_READ),
                )
            }
        }
    }
}

@Composable
private fun RowContent(
    row: PaiNotification,
    channel: String?,
    now: Instant,
    expanded: Boolean,
    modifier: Modifier,
) {
    val unread = row.isUnread
    val style = kindStyle(channel)
    val unreadLabel = stringResource(R.string.notifications_row_unread_dot)
    val time = SessionTime.label(row.createdAt, now, ZoneId.systemDefault(), Locale.current.platformLocale)
    val gone = (NotificationTarget.of(row) as? NotificationTarget.InPlace)?.gone
    Row(modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .padding(top = 7.dp, end = 8.dp)
                .size(8.dp)
                .background(if (unread) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape)
                .semantics { if (unread) contentDescription = unreadLabel },
        )
        Icon(
            style.icon,
            contentDescription = null,
            tint = style.color,
            modifier = Modifier.padding(top = 2.dp, end = 10.dp).size(20.dp),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                Text(
                    row.listTitle,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (unread) FontWeight.Bold else FontWeight.Normal,
                    maxLines = if (expanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                time?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val preview = remember(row.id, row.body) { plainPreview(row.listBody) }
            if (preview.isNotEmpty()) {
                Text(
                    preview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (expanded) Int.MAX_VALUE else PREVIEW_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (expanded && gone != null) {
                Text(
                    stringResource(
                        if (gone ==
                            GoneTarget.Todo
                        ) {
                            R.string.notifications_gone_todo
                        } else {
                            R.string.notifications_gone_report
                        },
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag(NotificationsTags.GONE),
                )
            }
            footer(row)?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The muted line under a row: what raised it, in the words of the app it opens. */
@Composable
private fun footer(row: PaiNotification): String? {
    val alert = row.alert
    return when {
        row.kind == NotificationKind.Todo -> stringResource(R.string.notifications_footer_todo)
        row.kind == NotificationKind.Report -> stringResource(R.string.notifications_footer_report)
        alert != null -> {
            val state =
                if (alert.active) {
                    R.string.notifications_footer_alert_active
                } else {
                    R.string.notifications_footer_alert_resolved
                }
            stringResource(state, alert.key)
        }
        row.reminderName != null -> stringResource(R.string.notifications_footer_reminder, row.reminderName.orEmpty())
        row.sessionTitle != null && row.taskName != null ->
            stringResource(R.string.notifications_footer_session, row.taskName.orEmpty(), row.sessionTitle.orEmpty())
        else -> row.sessionTitle ?: row.taskName
    }
}

private const val PREVIEW_LINES = 4
