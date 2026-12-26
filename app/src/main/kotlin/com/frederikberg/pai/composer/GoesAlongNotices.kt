package com.frederikberg.pai.composer

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.composer.TakenOff
import com.frederikberg.pai.kit.composer.Thing
import com.frederikberg.pai.kit.session.Connection
import kotlinx.coroutines.launch

/**
 * Takes things off the message of the next new session, and says so with Undo. It outlives the screen it was
 * tapped on.
 */
fun AppGraph.takeOffWithUndo(
    connection: Connection,
    things: List<Thing>,
) {
    appScope.launch {
        val taken = goesAlong(connection).takeOff(things).await()
        sayTakenOff(taken)
    }
}

/** What a take-off came to: the refusal, or the line with Undo. */
fun AppGraph.sayTakenOff(taken: TakenOff) {
    val context = appContext
    taken.refusal?.let { notices.show(context.getString(R.string.compose_not_taken_off, it)) }
    if (taken.count == 0) return
    val words =
        if (taken.dismissed > 0) R.string.compose_taken_off_dismissed else R.string.compose_taken_off
    notices.show(context.getString(words), context.getString(R.string.compose_taken_off_undo)) {
        appScope.launch { taken.undo()?.let { notices.show(it) } }
    }
}
