package com.frederikberg.pai.kit.live

import com.frederikberg.pai.kit.session.Connection
import kotlinx.coroutines.flow.Flow

/**
 * When a store must read its data over REST again: each time the account stream (re)connects. The
 * stream replays nothing it missed, and it reconnects after every drop and on every return to the
 * foreground (the background closes it), so these are exactly the moments a store's copy may have
 * fallen behind. The rule for every store: collect the stream, read over REST, and read again on
 * each signal. A fixture run has no stream and never signals.
 */
fun Connection.healSignals(): Flow<Unit> = streams.notifications.connects
