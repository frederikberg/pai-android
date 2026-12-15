package com.frederikberg.pai.kit.stores

import com.frederikberg.pai.contract.MeResponse
import com.frederikberg.pai.contract.UserRole

/**
 * What the signed-in person may see, read from the one place that knows: `GET /api/me`. Until the
 * answer arrives nothing owner-only is offered, and a role this app does not know is a guest's: the
 * server refuses the owner's routes to a guest anyway, so showing less is the safe misreading.
 */
data class Capabilities(
    val role: UserRole?,
) {
    /** The owner reaches every namespace and the surfaces only they have. */
    val isOwner: Boolean get() = role == UserRole.Owner

    /** Alert notifications and their push channel exist for the owner only. */
    val seesAlerts: Boolean get() = isOwner

    /** Any signed-in person the server knows a role for; the per-person apps are open to a guest too. */
    private val isPerson: Boolean get() = role == UserRole.Owner || role == UserRole.Guest

    /** Open items and decisions: a guest's sessions ask real decisions. */
    val canOpenOpenItems: Boolean get() = isPerson

    /** Which reports a caller reaches follows from their namespaces on the server. */
    val canOpenReports: Boolean get() = isPerson

    val canOpenTodos: Boolean get() = isPerson

    /** Every person has an inbox: a guest's holds their namespaces' rows and their own todo rows. */
    val canOpenNotifications: Boolean get() = isPerson

    /** Replies are read aloud for any person; the voice and speed are theirs to choose. */
    val canOpenVoices: Boolean get() = isPerson

    val canOpenAlarm: Boolean get() = isPerson

    /** A guest's phone sends its latest position for the weather; nothing more is kept. */
    val canOpenWeather: Boolean get() = isPerson

    /** A push subscription belongs to the signed-in person, a guest's included. */
    val canRegisterPush: Boolean get() = isPerson

    companion object {
        /** Before the first answer: the least a person can have. */
        val Unknown = Capabilities(null)

        fun of(me: MeResponse?): Capabilities = if (me == null) Unknown else Capabilities(me.role)
    }
}
