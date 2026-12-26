package com.frederikberg.pai.openitems

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.composer.composerHub
import com.frederikberg.pai.composer.draftLines
import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemOwnerKind
import com.frederikberg.pai.kit.composer.OutboxTarget
import com.frederikberg.pai.kit.live.NotificationEvent
import com.frederikberg.pai.kit.live.healSignals
import com.frederikberg.pai.kit.openitems.AddToMessage
import com.frederikberg.pai.kit.openitems.AnswerLines
import com.frederikberg.pai.kit.openitems.ApiOpenItemsRemote
import com.frederikberg.pai.kit.openitems.OpenItemsStore
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.sessions.sessionDirectory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

/**
 * The open items of [connection]: refreshed when the account stream says they changed and on every
 * reconnect, with picks that are still on their way sent again when the connection returns and when
 * the app comes to the front. Picks the server has not taken yet are kept on the phone's files, which
 * are cleared with the rest when the person signs out.
 */
fun AppGraph.openItems(connection: Connection): OpenItemsStore =
    connectionStores.get(connection, OpenItemsStore::class) { scope ->
        val decisionsChanged: Flow<Unit> =
            connection.streams.notifications.events
                .filterIsInstance<NotificationEvent.Signal>()
                .filter { it.name == "decisions" }
                .map { }
        val cameToFront: Flow<Unit> = lifecycle.inFront.filter { it }.map { }
        OpenItemsStore(
            remote = ApiOpenItemsRemote(connection.api),
            scope = scope,
            drafts = draftLines(connection),
            canDecide = { connection.me.capabilities.value.canOpenOpenItems },
            awaitKnown = { connection.me.capabilities.first { it.role != null } },
            refreshOn = merge(decisionsChanged, connection.healSignals()),
            retryOn = merge(connection.healSignals(), cameToFront),
            disk = filesStore(connection, OPEN_ITEMS_AREA),
        )
    }

private const val OPEN_ITEMS_AREA = "openitems"

/** Whether a message from this phone can answer the item: a session that takes messages owns it. */
val OpenItem.answerable: Boolean
    get() = label != null && owner.kind == OpenItemOwnerKind.Session && owner.sessionId != null && !owner.isClosed

/**
 * Sends the picks of [items] as one message to each session that owns some, as the lines the server reads answers
 * from. The text someone is writing for that session stays where it is, minus lines for what has just been sent.
 * The message waits on the phone until the server has it, like any other.
 */
fun AppGraph.sendAnswers(
    connection: Connection,
    items: List<OpenItem>,
) {
    val hub = composerHub(connection)
    val store = openItems(connection)
    items
        .filter { it.answerable }
        .groupBy { it.owner.sessionId.orEmpty() }
        .forEach { (sessionId, group) ->
            val answers = AddToMessage.picked(group)
            if (answers.isEmpty()) return@forEach
            hub.outbox.enqueue(
                OutboxTarget.Session(sessionId),
                AddToMessage.apply(answers, "").trim(),
                draftAttachmentIds = emptyList(),
                inline = emptyList(),
                supersededUploadIds = emptyList(),
            )
            hub.rewrite(sessionId) { draft ->
                answers.fold(draft) { text, item -> AnswerLines.setting(item.label.orEmpty(), null, text) }
            }
            sessionDirectory(connection).noteOwnSend(sessionId)
            answers.forEach { store.markSent(it, it.pick.orEmpty()) }
        }
}
