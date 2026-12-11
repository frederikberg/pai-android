package com.frederikberg.pai.composer

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.composer.InMemoryPendingSends
import com.frederikberg.pai.kit.composer.PendingSends
import com.frederikberg.pai.kit.drafts.DraftLines
import com.frederikberg.pai.kit.drafts.InMemoryDraftLines
import com.frederikberg.pai.kit.session.Connection

/** What [connection]'s sessions have been sent that their transcripts do not show yet. */
fun AppGraph.pendingSends(connection: Connection): PendingSends =
    connectionStores.get(connection, PendingSends::class) { InMemoryPendingSends() }

/** Adds lines to a draft of [connection] from outside the composer. */
fun AppGraph.draftLines(connection: Connection): DraftLines =
    connectionStores.get(connection, DraftLines::class) { InMemoryDraftLines() }
