package com.frederikberg.pai.transcript

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.transcript.InMemoryTranscriptFacts
import com.frederikberg.pai.kit.transcript.TranscriptFacts

/** What the transcripts open on this phone know that sending needs. */
fun AppGraph.transcriptFacts(connection: Connection): TranscriptFacts =
    connectionStores.get(connection, TranscriptFacts::class) { InMemoryTranscriptFacts() }
