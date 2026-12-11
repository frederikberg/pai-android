package com.frederikberg.pai.kit.terminal

import com.frederikberg.pai.kit.api.TerminalScroll
import com.frederikberg.pai.kit.api.sendTerminalInput
import com.frederikberg.pai.kit.api.sendTerminalScroll
import com.frederikberg.pai.kit.net.ApiClient

/** [TerminalRemote] over the session's own REST routes. */
class ApiTerminalRemote(
    private val api: ApiClient,
    private val sessionId: String,
) : TerminalRemote {
    override suspend fun input(
        data: String,
        literal: Boolean,
    ) = api.sendTerminalInput(sessionId, data, literal)

    override suspend fun scroll(direction: TerminalScroll) = api.sendTerminalScroll(sessionId, direction)
}
