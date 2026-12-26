package com.frederikberg.pai.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.jvm.JvmInline

/** `GET /api/usage/credit` for a guest: their own share of the month's ultra-fast, with no amount of money in it. */
@Serializable
data class GuestCredit(
    val enabled: Boolean,
    val share: GuestCreditShare? = null,
)

/** How far through the month's allowance a guest is; [percent] is what is used and may pass 100. */
@Serializable
data class GuestCreditShare(
    val state: GuestCreditState,
    val percent: Double,
    val level: UsagePaceLevel,
    @SerialName("resets_at") val resetsAt: String,
)

/** `economy`: the allowance is used and a simpler model answers; `paused`: no replies until the refill. */
@Serializable
@JvmInline
value class GuestCreditState(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val Ok = GuestCreditState("ok")
        val Warning = GuestCreditState("warning")
        val Economy = GuestCreditState("economy")
        val Paused = GuestCreditState("paused")
        val known = setOf("ok", "warning", "economy", "paused")
    }
}
