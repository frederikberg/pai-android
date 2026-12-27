package com.frederikberg.pai.transcript

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.composer.pendingSends
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.transcript.ApiTranscriptRemote
import com.frederikberg.pai.kit.transcript.TranscriptFacts
import com.frederikberg.pai.kit.transcript.Transcripts

/** The transcripts of [connection]'s sessions, one store per session opened. */
fun AppGraph.transcripts(connection: Connection): Transcripts =
    connectionStores.get(connection, Transcripts::class) { scope ->
        Transcripts(
            ApiTranscriptRemote(connection.api, connection.streams),
            scope,
            connection.sessionEvents,
            // Read when a session is opened, not here: the composer reads this area's facts as it is built.
            ownPending = { sessionId -> pendingSends(connection).pending(sessionId) },
            live = sessionStreams,
        )
    }

/** What the transcripts open on this phone know that sending needs. */
fun AppGraph.transcriptFacts(connection: Connection): TranscriptFacts = transcripts(connection)
