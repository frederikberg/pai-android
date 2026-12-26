package com.frederikberg.pai.share

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.composer.PictureBytes
import com.frederikberg.pai.composer.rememberPicture
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.NoticeCard
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiCard
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiMenu
import com.frederikberg.pai.ui.kit.PaiRadio
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written

object ShareTags {
    const val NEW_SESSION = "share-new-session"
    const val SESSION = "share-session"
    const val TODO = "share-todo"
    const val TITLE = "share-todo-title"
    const val DO = "share-do"
}

/** One session a share can go into. */
data class ShareTarget(
    val id: String,
    val title: String,
)

data class SharedFile(
    val name: String,
    val picture: PictureBytes? = null,
)

enum class ShareWay { NewSession, Session, Todo }

/** What the share sheet shows. */
data class ShareState(
    val text: String?,
    /** Null while they are read. */
    val files: List<SharedFile>? = emptyList(),
    val way: ShareWay = ShareWay.NewSession,
    /** Null while the list is read. */
    val sessions: List<ShareTarget>? = null,
    val session: String? = null,
    val lists: List<ShareTarget> = emptyList(),
    val list: String? = null,
    val error: String? = null,
    val signedIn: Boolean = true,
    /** It is being done; nothing can be asked for twice. */
    val working: Boolean = false,
)

/**
 * What another app shares, over that app: what it is, the three places it can go, and one button that puts it there.
 * Nothing is sent into a session from here; it stands in the message box of the one picked.
 */
@Composable
fun ShareScreen(
    state: ShareState,
    todoTitle: TextFieldState,
    onWay: (ShareWay) -> Unit,
    onSession: (String) -> Unit,
    onList: (String) -> Unit,
    onDo: () -> Unit,
    onClose: () -> Unit,
) = PaiSheet(
    onClose,
    title = stringResource(R.string.compose_share_sheet),
    footer = {
        if (state.signedIn) {
            val ready =
                when (state.way) {
                    ShareWay.NewSession -> true
                    ShareWay.Session -> state.session != null
                    ShareWay.Todo -> todoTitle.text.isNotBlank()
                }
            PaiButton(
                stringResource(
                    when {
                        state.working -> R.string.compose_share_working
                        state.way == ShareWay.NewSession -> R.string.compose_share_open_session
                        state.way == ShareWay.Session -> R.string.compose_share_into_session
                        else -> R.string.compose_share_create_todo
                    },
                ),
                onDo,
                Modifier.fillMaxWidth().testTag(ShareTags.DO),
                enabled = ready && !state.working && state.files != null,
            )
        }
    },
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Shared(state)
        state.error?.let { NoticeCard(it, hue = PaiHue.Red, icon = Sign.Attention.icon) }
        if (!state.signedIn) {
            NoticeCard(stringResource(R.string.compose_share_signed_out), icon = PaiIcons.info)
            return@Column
        }
        PaiGroup {
            Way(
                state,
                ShareWay.NewSession,
                Sign.Add.icon,
                R.string.compose_new_session_title,
                ShareTags.NEW_SESSION,
                onWay,
            )
            Way(state, ShareWay.Session, Sign.Session.icon, R.string.compose_share_a_session, ShareTags.SESSION, onWay)
            Way(state, ShareWay.Todo, Sign.Todos.icon, R.string.compose_share_new_todo, ShareTags.TODO, onWay)
        }
        when (state.way) {
            ShareWay.NewSession -> Unit
            ShareWay.Session -> Sessions(state, onSession)
            ShareWay.Todo -> {
                PaiField(
                    todoTitle,
                    stringResource(R.string.compose_share_todo_title),
                    Modifier.fillMaxWidth().testTag(ShareTags.TITLE),
                    singleLine = false,
                )
                ListChip(state, onList)
            }
        }
    }
}

@Composable
private fun Shared(state: ShareState) {
    val colors = PaiColors.current
    val text = state.text?.trim().orEmpty()
    if (text.isNotEmpty()) {
        PaiCard(shape = PaiShapes.field) {
            Text(
                text,
                style = PaiType.body2,
                color = colors.on,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            )
        }
    }
    val files = state.files ?: return LoadingText()
    if (files.isEmpty()) return
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        files.forEach { file ->
            val picture = rememberPicture(file.picture, THUMBNAIL_EDGE)
            if (picture != null) {
                Image(picture, file.name, Modifier.size(72.dp).clip(PaiShapes.field), contentScale = ContentScale.Crop)
            } else {
                PaiChip(file.name, icon = if (file.picture != null) PaiIcons.image else PaiIcons.draft)
            }
        }
    }
}

@Composable
private fun Way(
    state: ShareState,
    way: ShareWay,
    icon: Int,
    title: Int,
    tag: String,
    onWay: (ShareWay) -> Unit,
) = PaiRow(
    stringResource(title),
    Modifier.testTag(tag),
    leading = { PaiIcon(icon, null, tint = PaiColors.current.on2) },
    trailing = { PaiRadio(state.way == way) },
    onClick = { if (!state.working) onWay(way) },
)

@Composable
private fun Sessions(
    state: ShareState,
    onSession: (String) -> Unit,
) {
    val sessions = state.sessions ?: return LoadingText()
    if (sessions.isEmpty()) {
        if (state.error == null) {
            Text(
                stringResource(R.string.compose_share_no_sessions),
                style = PaiType.body2,
                color = PaiColors.current.on2,
            )
        }
        return
    }
    PaiGroup {
        sessions.forEach { session ->
            PaiRow(
                session.title,
                titleStyle = PaiType.row.written,
                trailing = { PaiRadio(state.session == session.id) },
                onClick = { if (!state.working) onSession(session.id) },
            )
        }
    }
}

@Composable
private fun ListChip(
    state: ShareState,
    onList: (String) -> Unit,
) {
    val chosen = state.lists.firstOrNull { it.id == state.list } ?: return
    var open by remember { mutableStateOf(false) }
    Box {
        PaiChip(chosen.title, icon = PaiIcons.formatListBulleted, dropdown = true, onClick = { open = true })
        PaiMenu(open, { open = false }) {
            state.lists.forEach { list -> Item(list.title, PaiIcons.formatListBulleted) { onList(list.id) } }
        }
    }
}

private const val THUMBNAIL_EDGE = 256
