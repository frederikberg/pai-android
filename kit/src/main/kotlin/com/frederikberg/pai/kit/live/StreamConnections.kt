package com.frederikberg.pai.kit.live

import com.frederikberg.pai.kit.auth.CredentialRefreshing
import com.frederikberg.pai.kit.net.RequestFactory
import com.frederikberg.pai.kit.terminal.TerminalStream
import kotlinx.coroutines.CoroutineScope
import okhttp3.OkHttpClient
import java.util.Collections

/**
 * Builds the app's event streams around one sign-in and keeps track of the open ones, so the app
 * going to the background, coming back, or the network returning reaches every stream at once.
 *
 * [notifications] lives as long as the sign-in; a session stream is opened by the screen that shows
 * the session and closed when the screen goes ([openSession] hands it out already registered).
 */
class StreamConnections(
    private val scope: CoroutineScope,
    private val requests: RequestFactory,
    private val transport: SseTransport,
    private val credentialRefresher: CredentialRefreshing?,
    private val onAuthenticationFailure: () -> Unit,
    private val timing: SseTiming = SseTiming(),
) {
    private val open: MutableSet<TypedStream<*>> = Collections.synchronizedSet(LinkedHashSet())

    @Volatile private var inBackground = false

    /** Sessions whose transcript stream the background leaves open; see [keepSessionsOpen]. */
    @Volatile private var keptOpen: Set<String> = emptySet()

    val notifications: NotificationStream =
        NotificationStream(scope) { callbacks -> client(callbacks, NotificationStream.PATH, null) }.also { open += it }

    /**
     * A transcript stream for [sessionId]. With [resumeFromEventId] the server sends only what follows
     * that entry; without it a fresh connection replays the whole history, newest page first.
     */
    fun openSession(
        sessionId: String,
        resumeFromEventId: Long? = null,
    ): SessionStream {
        val stream =
            SessionStream(sessionId, scope) { callbacks ->
                client(callbacks, SessionStream.pathOf(sessionId), resumeFromEventId?.toString())
            }
        open += stream
        if (inBackground && sessionId !in keptOpen) stream.pause()
        return stream
    }

    /** A session's terminal stream, registered so the background, the foreground and the network reach it like the others. */
    fun openTerminal(sessionId: String): TerminalStream {
        val stream = TerminalStream(scope) { callbacks -> client(callbacks, TerminalStream.pathOf(sessionId), null) }
        open += stream
        if (inBackground) stream.pause()
        return stream
    }

    /** Closes a terminal stream and forgets it. */
    fun closeTerminal(stream: TerminalStream) {
        open -= stream
        stream.close()
    }

    /** Closes a session stream and forgets it. */
    fun closeSession(stream: SessionStream) {
        open -= stream
        stream.close()
    }

    fun pause() {
        inBackground = true
        snapshot().forEach { if (!isKeptOpen(it)) it.pause() }
    }

    /**
     * The sessions whose transcript stream stays open while the app is in the background, for what must go on
     * being heard out of sight. Only the streams named here are spared; everything else still closes. Changing
     * the set takes effect at once, in either direction.
     */
    fun keepSessionsOpen(sessionIds: Set<String>) {
        keptOpen = sessionIds
        if (!inBackground) return
        snapshot().filterIsInstance<SessionStream>().forEach { if (isKeptOpen(it)) it.resume() else it.pause() }
    }

    private fun isKeptOpen(stream: TypedStream<*>) = stream is SessionStream && stream.sessionId in keptOpen

    fun resume() {
        inBackground = false
        snapshot().forEach { it.resume() }
    }

    fun networkPathRestored() = snapshot().forEach { it.networkPathRestored() }

    /** Sign-out: every stream closes for good. */
    fun closeAll() {
        snapshot().forEach { it.close() }
        open.clear()
    }

    private fun snapshot(): List<TypedStream<*>> = synchronized(open) { open.toList() }

    private fun client(
        callbacks: SseCallbacks,
        path: String,
        initialEventId: String?,
    ) = SseClient(
        scope = scope,
        requests = requests,
        transport = transport,
        callbacks = callbacks,
        path = path,
        initialEventId = initialEventId,
        credentialRefresher = credentialRefresher,
        onAuthenticationFailure = onAuthenticationFailure,
        timing = timing,
    )

    /** Convenience for the app wiring, where the transport is built from the app's OkHttp client. */
    companion object {
        fun forClient(
            scope: CoroutineScope,
            requests: RequestFactory,
            httpClient: OkHttpClient,
            credentialRefresher: CredentialRefreshing?,
            onAuthenticationFailure: () -> Unit,
        ) = StreamConnections(
            scope,
            requests,
            OkHttpSseTransport(httpClient),
            credentialRefresher,
            onAuthenticationFailure,
        )
    }
}
