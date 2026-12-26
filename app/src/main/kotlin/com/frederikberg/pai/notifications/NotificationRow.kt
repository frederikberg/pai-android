package com.frederikberg.pai.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.PaiNotification
import com.frederikberg.pai.kit.notifications.GoneTarget
import com.frederikberg.pai.kit.notifications.NotificationTarget
import com.frederikberg.pai.kit.notifications.isUnread
import com.frederikberg.pai.kit.notifications.listBody
import com.frederikberg.pai.kit.notifications.listTitle
import com.frederikberg.pai.kit.notifications.plainPreview
import com.frederikberg.pai.kit.transcript.ServerTime
import com.frederikberg.pai.ui.SlideBackAfterSwipe
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.PressMenu
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.isLargeText
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written
import java.time.Instant

/** The mark of a notification kind: the icon of the app a tap opens, in that app's hue. */
data class KindStyle(
    val icon: Int,
    val hue: PaiHue,
)

/** The kind's mark; a kind this app does not know is a plain bell. */
fun kindStyle(channel: String?): KindStyle =
    when (channel) {
        "sessions" -> KindStyle(Sign.Session.icon, PaiHue.Blue)
        "alerts" -> KindStyle(Sign.Warning.icon, PaiHue.Amber)
        "todos" -> KindStyle(Sign.Todos.icon, PaiHue.Green)
        "reports" -> KindStyle(Sign.Reports.icon, PaiHue.Indigo)
        "reminders" -> KindStyle(Sign.Reminder.icon, PaiHue.Sky)
        else -> KindStyle(Sign.Bell.icon, PaiHue.Rose)
    }

/** What a row asks of the list around it. */
class NotificationRowCallbacks(
    val onOpen: (PaiNotification) -> Unit,
    val onToggleRead: (PaiNotification) -> Unit,
)

/**
 * One feed row: the kind's icon with a dot while unread, the title and time, up to two lines of the body. A tap
 * opens what it is about ([NotificationTarget]); a swipe to the right, the long-press menu and the accessibility
 * action each toggle read and unread, which are each other's reverse. A body that does not fit gets a chevron
 * that opens it in place; [expanded] shows all of it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationRow(
    row: PaiNotification,
    channel: String?,
    now: Instant,
    expanded: Boolean,
    callbacks: NotificationRowCallbacks,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val toggleLabel =
        stringResource(
            if (row.isUnread) R.string.notifications_row_mark_read else R.string.notifications_row_mark_unread,
        )
    val openLabel = stringResource(R.string.notifications_row_open)
    val current by rememberUpdatedState(row)
    val swipe = rememberSwipeToDismissBoxState()
    swipe.SlideBackAfterSwipe { callbacks.onToggleRead(current) }
    PressMenu(
        items = {
            Item(
                toggleLabel,
                if (row.isUnread) Sign.Read.icon else Sign.Unread.icon,
                Modifier.testTag(NotificationsTags.ACTION_TOGGLE_READ),
            ) { callbacks.onToggleRead(row) }
            Item(openLabel, PaiIcons.openInNew) { callbacks.onOpen(row) }
        },
        modifier = modifier,
    ) { openMenu ->
        SwipeToDismissBox(
            state = swipe,
            enableDismissFromEndToStart = false,
            backgroundContent = {
                SwipeHint(
                    if (row.isUnread) Sign.Read.icon else Sign.Unread.icon,
                    toggleLabel,
                    PaiColors.current.accentContainer,
                    PaiColors.current.onAccentContainer,
                    atEnd = false,
                )
            },
        ) {
            RowContent(
                row = row,
                channel = channel,
                now = now,
                expanded = expanded,
                onExpand = onExpand,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(PaiColors.current.bg)
                        .combinedClickable(
                            role = Role.Button,
                            onClick = { callbacks.onOpen(row) },
                            onLongClick = openMenu,
                        ).semantics {
                            customActions =
                                listOf(
                                    CustomAccessibilityAction(toggleLabel) { callbacks.onToggleRead(row).let { true } },
                                )
                        }.testTag(NotificationsTags.row(row.id)),
            )
        }
    }
}

@Composable
private fun RowContent(
    row: PaiNotification,
    channel: String?,
    now: Instant,
    expanded: Boolean,
    onExpand: () -> Unit,
    modifier: Modifier,
) {
    val unread = row.isUnread
    val style = kindStyle(channel)
    val context = LocalContext.current
    val time = ServerTime.instant(row.createdAt)?.let { PaiTime.moment(context, it, now) }
    val gone = (NotificationTarget.of(row) as? NotificationTarget.InPlace)?.gone
    val preview = remember(row.id, row.body) { plainPreview(row.listBody) }
    // Whether the two lines cut something off, which only the layout knows.
    var cut by remember(row.id, row.body) { mutableStateOf(false) }
    Row(
        modifier.heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        UnreadIcon(style.icon, style.hue, unread)
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            val title: @Composable (Modifier) -> Unit = {
                val style = PaiType.row.written
                Text(
                    row.listTitle,
                    style = if (unread) style.copy(fontWeight = FontWeight.SemiBold) else style,
                    color = PaiColors.current.on,
                    modifier = it,
                )
            }
            // In large text the time would squeeze the title, so it goes under it.
            if (isLargeText()) {
                title(Modifier)
                time?.let { Text(it, style = PaiType.meta, color = PaiColors.current.on3) }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    title(Modifier.weight(1f))
                    time?.let { Text(it, style = PaiType.meta, color = PaiColors.current.on3) }
                }
            }
            if (preview.isNotEmpty()) {
                Text(
                    // Closed, the two lines are filled: a blank line between paragraphs would leave the second empty.
                    if (expanded) preview else preview.replace(WHITESPACE, " "),
                    style = PaiType.body2.written,
                    color = PaiColors.current.on2,
                    maxLines = if (expanded) Int.MAX_VALUE else PREVIEW_LINES,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { if (!expanded) cut = it.hasVisualOverflow },
                )
            }
            if (expanded) Extra(row, gone)
        }
        if (cut) {
            PaiIconButton(
                if (expanded) PaiIcons.expandLess else PaiIcons.expandMore,
                stringResource(
                    if (expanded) R.string.notifications_row_more_text else R.string.notifications_row_all_text,
                ),
                onExpand,
                Modifier.align(Alignment.Bottom).testTag(NotificationsTags.more(row.id)),
            )
        }
    }
}

/** What an opened row adds under its body: that what it pointed to is gone, or how an alert stands. */
@Composable
private fun Extra(
    row: PaiNotification,
    gone: GoneTarget?,
) {
    if (gone != null) {
        Text(
            stringResource(
                if (gone == GoneTarget.Todo) R.string.notifications_gone_todo else R.string.notifications_gone_report,
            ),
            style = PaiType.label,
            color = PaiColors.current.on2,
            modifier = Modifier.testTag(NotificationsTags.GONE),
        )
    }
    row.alert?.let { alert ->
        Text(
            stringResource(
                if (alert.active) {
                    R.string.notifications_footer_alert_active
                } else {
                    R.string.notifications_footer_alert_resolved
                },
                alert.key,
            ),
            style = PaiType.meta,
            color = PaiColors.current.on2,
        )
    }
}

private const val PREVIEW_LINES = 2
private val WHITESPACE = Regex("""\s+""")
