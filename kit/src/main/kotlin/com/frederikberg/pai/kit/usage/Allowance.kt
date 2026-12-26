package com.frederikberg.pai.kit.usage

import com.frederikberg.pai.contract.GuestCredit
import com.frederikberg.pai.contract.GuestCreditState
import com.frederikberg.pai.contract.UsagePaceLevel
import com.frederikberg.pai.kit.settings.parseIsoInstant
import java.time.Instant
import kotlin.math.roundToInt

/** [used] percent as a whole number, so that 0 only ever means nothing was used and 100 that it is used up. */
fun percentUsedOf(used: Double): Int =
    when {
        used <= 0 -> 0
        used >= 100 -> 100
        else -> used.roundToInt().coerceIn(1, 99)
    }

/** From this share used, in percent, on much of a budget is used up, where the server says nothing of it itself. */
const val MUCH_USED = 80

/** What a person may use up, in the order in which the first of two equally full ones is named. */
enum class Budget { Ultrafast, Mistral, Claude, FiveHours, Week, ModelWeek }

/** One budget as every place that speaks of it says it: by what is used of it. */
data class Allowance(
    val budget: Budget,
    val percentUsed: Int,
    val resetsAt: Instant? = null,
    val level: UsagePaceLevel? = null,
    /** The model a scoped weekly cap is for. */
    val model: String? = null,
    /** Set where the month of ultra-fast is used up, saying what happens now. */
    val credit: GuestCreditState? = null,
    val forecastPercent: Double? = null,
    val fullAt: Instant? = null,
    /** The server's verdict that the month of ultra-fast is past its warning. */
    val warning: Boolean = false,
) {
    val isUsedUp: Boolean get() =
        percentUsed >= 100 ||
            credit == GuestCreditState.Economy ||
            credit == GuestCreditState.Paused

    val isMuch: Boolean
        get() =
            isUsedUp ||
                if (budget == Budget.Ultrafast) {
                    warning
                } else {
                    percentUsed >= MUCH_USED ||
                        level == UsagePaceLevel.Over ||
                        level == UsagePaceLevel.FarOver
                }
}

/** The month of ultra-fast; null where the person has none. */
fun ultrafastAllowance(credit: GuestCredit?): Allowance? {
    val share = credit?.takeIf { it.enabled }?.share ?: return null
    val state = share.state.takeIf { it == GuestCreditState.Economy || it == GuestCreditState.Paused }
    return Allowance(
        Budget.Ultrafast,
        if (state != null) 100 else percentUsedOf(share.percent),
        parseIsoInstant(share.resetsAt),
        share.level,
        credit = state,
        warning = share.state != GuestCreditState.Ok,
    )
}

/**
 * What limits this person: a guest's month of ultra-fast and shares of the week, and the plan's own windows for
 * whoever has no share of Claude's.
 */
fun UsageState.allowances(): List<Allowance> {
    val claude =
        guest?.share?.let {
            Allowance(
                Budget.Claude,
                percentUsedOf(it.percent),
                parseIsoInstant(it.resetsAt),
                it.level,
                forecastPercent = it.forecastPercent,
            )
        }
    val mistral =
        guestMistral?.let { guest ->
            val share = guest.share ?: return@let null
            Allowance(
                Budget.Mistral,
                if (guest.available) percentUsedOf(share.percent) else 100,
                parseIsoInstant(guest.until) ?: parseIsoInstant(share.resetsAt),
                share.level,
            )
        }
    val windows =
        if (claude != null) {
            emptyList()
        } else {
            rows.map {
                Allowance(
                    when (it.window) {
                        UsageRow.Window.FiveHour -> Budget.FiveHours
                        UsageRow.Window.SevenDay -> Budget.Week
                        UsageRow.Window.SevenDayModel -> Budget.ModelWeek
                    },
                    percentUsedOf(it.percent),
                    it.resetsAt,
                    it.level,
                    it.model,
                    forecastPercent = it.forecastPercent,
                    fullAt = it.fullAt,
                )
            }
        }
    return listOfNotNull(ultrafastAllowance(credit), mistral, claude) + windows
}

/** The one a single line names: the most used, the hard stops first among equals. */
fun UsageState.tightest(): Allowance? =
    allowances().minWithOrNull(compareByDescending<Allowance> { it.percentUsed }.thenBy { it.budget })
