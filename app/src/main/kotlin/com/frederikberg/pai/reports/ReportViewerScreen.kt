package com.frederikberg.pai.reports

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R

object ReportViewerTags {
    const val SCREEN = "report-viewer"
    const val TYPE = "report-type"
    const val TITLE = "report-title"
    const val MENU = "report-actions"
    const val MARK_READ = "report-mark-read"
    const val MARK_UNREAD = "report-mark-unread"
    const val MENU_ARCHIVE = "report-menu-archive"
    const val MENU_DELETE = "report-menu-delete"
    const val ARCHIVE = "report-archive"
    const val NOTICE = "report-notice"
    const val NOTICE_DISMISS = "report-notice-dismiss"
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
    val onDelete: () -> Unit,
    val onDismissNotice: () -> Unit,
)

/**
 * The reader's frame: back, the report's type and title, its actions, the page with the archive button over
 * its corner, a line for the foot of the screen, and the owner's bar. The page and the bar are given.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportViewerScreen(
    header: ReportViewerHeader,
    notice: String?,
    callbacks: ReportViewerCallbacks,
    page: @Composable () -> Unit,
    bar: @Composable () -> Unit,
) {
    Scaffold(
        modifier = Modifier.testTag(ReportViewerTags.SCREEN),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        header.chip?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag(ReportViewerTags.TYPE),
                            )
                        }
                        Text(
                            header.title ?: stringResource(R.string.reports_report_title),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag(ReportViewerTags.TITLE),
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = callbacks.onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = { if (header.title != null) ReportMenu(header, callbacks) },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            Box(Modifier.weight(1f).fillMaxWidth().testTag(ReportViewerTags.PAGE)) {
                page()
                if (header.title != null) {
                    ExtendedFloatingActionButton(
                        onClick = { callbacks.onArchive(!header.archived) },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).testTag(ReportViewerTags.ARCHIVE),
                    ) {
                        Text(
                            stringResource(
                                if (header.archived) R.string.reports_unarchive else R.string.reports_archive,
                            ),
                        )
                    }
                }
            }
            notice?.let { NoticeBar(it, callbacks.onDismissNotice) }
            bar()
        }
    }
}

@Composable
private fun ReportMenu(
    header: ReportViewerHeader,
    callbacks: ReportViewerCallbacks,
) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }, modifier = Modifier.testTag(ReportViewerTags.MENU)) {
        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.reports_viewer_menu))
    }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        DropdownMenuItem(
            text = {
                Text(
                    stringResource(if (header.unread) R.string.reports_mark_read else R.string.reports_mark_unread),
                )
            },
            onClick = {
                open = false
                if (header.unread) callbacks.onMarkRead() else callbacks.onMarkUnread()
            },
            modifier =
                Modifier.testTag(
                    if (header.unread) ReportViewerTags.MARK_READ else ReportViewerTags.MARK_UNREAD,
                ),
        )
        DropdownMenuItem(
            text = {
                Text(
                    stringResource(if (header.archived) R.string.reports_unarchive else R.string.reports_archive),
                )
            },
            onClick = {
                open = false
                callbacks.onArchive(!header.archived)
            },
            modifier = Modifier.testTag(ReportViewerTags.MENU_ARCHIVE),
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.reports_delete), color = MaterialTheme.colorScheme.error) },
            onClick = {
                open = false
                callbacks.onDelete()
            },
            modifier = Modifier.testTag(ReportViewerTags.MENU_DELETE),
        )
    }
}

@Composable
private fun NoticeBar(
    text: String,
    onDismiss: () -> Unit,
) {
    Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth().testTag(ReportViewerTags.NOTICE)) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).padding(vertical = 8.dp),
            )
            TextButton(onClick = onDismiss, modifier = Modifier.testTag(ReportViewerTags.NOTICE_DISMISS)) {
                Text(stringResource(R.string.reports_dismiss))
            }
        }
    }
}
