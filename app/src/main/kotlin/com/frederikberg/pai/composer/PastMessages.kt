package com.frederikberg.pai.composer

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.composer.SentMessage
import com.frederikberg.pai.kit.drafts.NEW_DRAFT_KEY
import com.frederikberg.pai.kit.nav.DeepLink
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.ui.kit.EmptyState
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.hairlineAbove
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written
import java.time.Instant

/** What was sent from this phone: a tap puts it below what the message in [sessionId] holds. */
@Composable
fun PastMessagesRoute(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
    sessionId: String?,
) {
    val hub = graph.composerHub(connection)
    val messages by hub.sentMessages.messages.collectAsState()
    PastMessagesScreen(messages, nav::back) { message ->
        hub.drafts.appendLines(sessionId ?: NEW_DRAFT_KEY, listOf(message.text))
        if (sessionId == null) graph.tellPutIntoNew()
        nav.back()
    }
}

/** The new message may not be the screen below: this list is in Settings too. */
internal fun AppGraph.tellPutIntoNew() =
    notices.show(
        appContext.getString(R.string.compose_put_into_new),
        appContext.getString(R.string.compose_open),
    ) { deepLinks.post(DeepLink.CreateSession(null)) }

@Composable
fun PastMessagesScreen(
    messages: List<SentMessage>,
    onBack: () -> Unit,
    onUse: (SentMessage) -> Unit,
) = PaiScaffold(topBar = { PushedBar(stringResource(R.string.compose_past_messages_title), onBack) }) { padding ->
    if (messages.isEmpty()) {
        EmptyState(
            Sign.PastMessages.icon,
            stringResource(R.string.compose_past_messages_empty_title),
            stringResource(R.string.compose_past_messages_empty_text),
            Modifier.padding(padding),
            hue = PaiHue.Blue,
        )
        return@PaiScaffold
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        items(messages, key = { it.atMs.toString() + it.text.hashCode() }) { message ->
            PaiRow(
                title = message.text,
                modifier = Modifier.padding(horizontal = 4.dp).hairlineAbove(message != messages.first()),
                second = PaiTime.moment(LocalContext.current, Instant.ofEpochMilli(message.atMs)),
                titleStyle = PaiType.body.written,
                onClick = { onUse(message) },
            )
        }
    }
}
