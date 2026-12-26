package com.frederikberg.pai.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.ui.Notices
import com.frederikberg.pai.ui.NoticesOn
import com.frederikberg.pai.ui.kit.ChipRow
import com.frederikberg.pai.ui.kit.FirstScreenBar
import com.frederikberg.pai.ui.kit.LocalNoticeBoard
import com.frederikberg.pai.ui.kit.MoreButton
import com.frederikberg.pai.ui.kit.NoticeBoard
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiFab
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRefresh
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.PaiSnackbarHost
import com.frederikberg.pai.ui.kit.PressMenu
import com.frederikberg.pai.ui.kit.ReorderHandle
import com.frederikberg.pai.ui.kit.focusWhenShown
import com.frederikberg.pai.ui.kit.hairlineAbove
import com.frederikberg.pai.ui.kit.rememberReorderState
import com.frederikberg.pai.ui.kit.reorderable
import com.frederikberg.pai.ui.theme.PaiTheme
import kotlinx.coroutines.delay

/**
 * The shared parts of `ui/kit` in motion, for what no test shows: a sheet with a field over the real keyboard, a row
 * dragged by its handle, a message moving the floating button. Debug builds only:
 * `adb shell am start -n com.frederikberg.pai/.debug.PartsActivity`.
 */
class PartsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PaiTheme {
                val notices = remember { Notices() }
                val board = remember { NoticeBoard() }
                NoticesOn(board, notices)
                CompositionLocalProvider(LocalNoticeBoard provides board) {
                    Box(Modifier.fillMaxSize()) {
                        Parts(notices)
                        PaiSnackbarHost(board, Modifier.align(Alignment.BottomCenter))
                    }
                }
            }
        }
    }
}

@Composable
private fun Parts(notices: Notices) {
    val rows = remember { mutableStateListOf(*Array(24) { "Row ${it + 1}" }) }
    val list = rememberLazyListState()
    val reorder =
        rememberReorderState(list, onDropped = { notices.show("Moved", "Undo") }) { from, over ->
            rows.add(rows.indexOf(over), rows.removeAt(rows.indexOf(from)))
        }
    var sheet by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(refreshing) {
        delay(1500)
        refreshing = false
    }
    PaiScaffold(
        topBar = {
            FirstScreenBar("Parts", onBack = {}, count = rows.size.toString()) {
                MoreButton { Item("Say something", PaiIcons.info) { notices.show("Something was done", "Undo") } }
            }
        },
        fab = { PaiFab(PaiIcons.add, "Add", { sheet = true }) },
    ) { padding ->
        PaiRefresh(refreshing, { refreshing = true }) {
            LazyColumn(Modifier.fillMaxSize(), list, contentPadding = padding) {
                items(rows.size, key = { rows[it] }) { index ->
                    val row = rows[index]
                    PressMenu(
                        { Item("Delete", PaiIcons.delete, danger = true) { rows.remove(row) } },
                        Modifier.reorderable(reorder, row),
                    ) { open ->
                        PaiRow(
                            row,
                            Modifier.hairlineAbove(index > 0),
                            trailing = { ReorderHandle(reorder, row, row) },
                            onLongClick = open,
                            onClick = {},
                        )
                    }
                }
            }
        }
    }
    if (sheet) AddSheet(notices, { rows.add(0, it) }, { sheet = false })
}

@Composable
private fun AddSheet(
    notices: Notices,
    onAdd: (String) -> Unit,
    onClose: () -> Unit,
) {
    val text = rememberTextFieldState()
    PaiSheet(
        onClose,
        title = "Add a row",
        footer = {
            PaiButton(
                "Add",
                {
                    onAdd(text.text.toString())
                    text.clearText()
                    notices.show("Added", "Undo")
                },
                Modifier.fillMaxWidth(),
            )
        },
    ) {
        ChipRow { listOf("Today", "Tomorrow", "Someday").forEach { PaiChip(it, onClick = {}) } }
        PaiGroup(Modifier.padding(16.dp)) { repeat(8) { PaiRow("Something above the field") } }
        PaiField(text, "Name", Modifier.padding(horizontal = 16.dp).focusWhenShown())
    }
}
