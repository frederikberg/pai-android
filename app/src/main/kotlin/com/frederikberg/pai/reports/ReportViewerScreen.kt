package com.frederikberg.pai.reports

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.ui.kit.MoreButton
import com.frederikberg.pai.ui.kit.NoticeAction
import com.frederikberg.pai.ui.kit.NoticeCard
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written

object ReportViewerTags {
    const val SCREEN = "report-viewer"
    const val TYPE = "report-type"
    const val TITLE = "report-title"
    const val MENU = "report-actions"
    const val MARK_READ = "report-mark-read"
    const val MARK_UNREAD = "report-mark-unread"
    const val MENU_MOVE = "report-menu-move"
    const val MENU_DELETE = "report-menu-delete"
    const val ARCHIVE = "report-archive"
    const val NOTICE = "report-notice"
    const val PAGE = "report-page"
}

/** What the viewer's frame says about the report on screen. */
data class ReportViewerHeader(
    /** The report's type, small and muted above its title. */
    val chip: String?,
    val title: String?,
    val unread: Boolean = false,
    val archived: Boolean = false,
)

/** What the frame does for the person. */
data class ReportViewerCallbacks(
    val onBack: () -> Unit,
    val onMarkRead: () -> Unit,
    val onMarkUnread: () -> Unit,
    val onArchive: (archived: Boolean) -> Unit,
    val onMove: () -> Unit,
    val onDelete: () -> Unit,
    val onDismissNotice: () -> Unit,
)

/**
 * The reader's frame: back, the report's title and type, archive and the rest in the bar, the page, and at
 * the foot a notice and the owner's bar. The page and the bar are given. [sessionId] is what a problem report
 * is about.
 */
@Composable
fun ReportViewerScreen(
    header: ReportViewerHeader,
    notice: String?,
    callbacks: ReportViewerCallbacks,
    page: @Composable () -> Unit,
    bar: @Composable () -> Unit,
    sessionId: String? = null,
) {
    PaiScaffold(
        modifier = Modifier.testTag(ReportViewerTags.SCREEN),
        topBar = { Bar(header, callbacks, sessionId) },
        bottomBar = {
            Column(Modifier.fillMaxWidth()) {
                notice?.let {
                    NoticeCard(
                        it,
                        Modifier.padding(horizontal = 12.dp, vertical = 4.dp).testTag(ReportViewerTags.NOTICE),
                        hue = PaiHue.Amber,
                        action = NoticeAction(stringResource(R.string.reports_dismiss), callbacks.onDismissNotice),
                    )
                }
                bar()
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).testTag(ReportViewerTags.PAGE)) { page() }
    }
}

@Composable
private fun Bar(
    header: ReportViewerHeader,
    callbacks: ReportViewerCallbacks,
    sessionId: String?,
) {
    PushedBar(
        onBack = callbacks.onBack,
        actions = {
            if (header.title != null) {
                PaiIconButton(
                    if (header.archived) Sign.Unarchive.icon else PaiIcons.archive,
                    stringResource(
                        if (header.archived) R.string.reports_unarchive else R.string.reports_bar_archive,
                    ),
                    { callbacks.onArchive(!header.archived) },
                    Modifier.testTag(ReportViewerTags.ARCHIVE),
                )
                val readWords =
                    stringResource(if (header.unread) R.string.reports_mark_read else R.string.reports_mark_unread)
                val moveWords = stringResource(R.string.reports_transfer)
                val deleteWords = stringResource(R.string.reports_delete)
                MoreButton(Modifier.testTag(ReportViewerTags.MENU)) {
                    Item(
                        readWords,
                        if (header.unread) Sign.Read.icon else Sign.Unread.icon,
                        Modifier.testTag(
                            if (header.unread) ReportViewerTags.MARK_READ else ReportViewerTags.MARK_UNREAD,
                        ),
                    ) { if (header.unread) callbacks.onMarkRead() else callbacks.onMarkUnread() }
                    Item(moveWords, PaiIcons.moveItem, Modifier.testTag(ReportViewerTags.MENU_MOVE)) {
                        callbacks.onMove()
                    }
                    Item(deleteWords, PaiIcons.delete, Modifier.testTag(ReportViewerTags.MENU_DELETE), danger = true) {
                        callbacks.onDelete()
                    }
                    ReportProblem(sessionId)
                }
            }
        },
    ) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Text(
                header.title ?: stringResource(R.string.reports_report_title),
                style = PaiType.title.written,
                color = PaiColors.current.on,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }.testTag(ReportViewerTags.TITLE),
            )
            header.chip?.let {
                Text(
                    it,
                    style = PaiType.meta,
                    color = PaiColors.current.on2,
                    maxLines = 1,
                    modifier = Modifier.testTag(ReportViewerTags.TYPE),
                )
            }
        }
    }
}
