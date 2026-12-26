package com.frederikberg.pai.kit.usage

import com.frederikberg.pai.contract.GuestCredit
import com.frederikberg.pai.contract.GuestCreditState
import com.frederikberg.pai.contract.UsagePaceLevel
import com.frederikberg.pai.kit.settings.parseIsoInstant
import java.time.Instant
import kotlin.math.ceil
import kotlin.math.max

/** What of [used] percent is left, rounded up so that 0 only ever means nothing is left. */
fun percentLeftOf(used: Double): Int = max(0, ceil(100 - used).toInt())

/** From this share left, in percent, on there is little left. */
const val LITTLE_LEFT = 20

/** What a person may use up, in the order in which the first of two equally full ones is named. */
enum class Budget { Ultrafast, Mistral, Claude, FiveHours, Week, ModelWeek }

/** One budget as every place that speaks of it says it: by what is left of it. */
data class Allowance(
    val budget: Budget,
    val percentLeft: Int,
    val resetsAt: Instant? = null,
    val level: UsagePaceLevel? = null,
    /** The model a scoped weekly cap is for. */
    val model: String? = null,
    /** Set where the month of ultra-fast is used up, saying what happens now. */
    val credit: GuestCreditState? = null,
    val forecastPercent: Double? = null,
    val fullAt: Instant? = null,
) {
    val isUsedUp: Boolean get() =
        percentLeft == 0 ||
            credit == GuestCreditState.Economy ||
            credit == GuestCreditState.Paused

    val isLow: Boolean
        get() =
            isUsedUp ||
                percentLeft <= LITTLE_LEFT ||
                level == UsagePaceLevel.Over ||
                level == UsagePaceLevel.FarOver
}

/** The month of ultra-fast; null where the person has none. */
fun ultrafastAllowance(credit: GuestCredit?): Allowance? {
    val share = credit?.takeIf { it.enabled }?.share ?: return null
    val state = share.state.takeIf { it == GuestCreditState.Economy || it == GuestCreditState.Paused }
    return Allowance(
        Budget.Ultrafast,
        if (state != null) 0 else percentLeftOf(share.percent),
        parseIsoInstant(share.resetsAt),
        share.level,
        credit = state,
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
                percentLeftOf(it.percent),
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
                if (guest.available) percentLeftOf(share.percent) else 0,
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
                    percentLeftOf(it.percent),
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

/** The one a single line names: the least left, the hard stops first among equals. */
fun UsageState.tightest(): Allowance? = allowances().minWithOrNull(compareBy({ it.percentLeft }, { it.budget }))
