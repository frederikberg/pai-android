package com.frederikberg.pai.usage

import android.content.Context
import android.content.res.Resources
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.GuestCreditState
import com.frederikberg.pai.contract.UsagePaceLevel
import com.frederikberg.pai.kit.usage.Allowance
import com.frederikberg.pai.kit.usage.Budget
import com.frederikberg.pai.ui.kit.PaiTime
import java.time.Instant
import java.time.ZoneId

/** The bar's words for a month past its warning, and the pace colour they are said in. */
data class MonthSays(
    val words: String,
    val level: UsagePaceLevel?,
)

/** The plan windows the server calls nearly full, in words: "the 5-hour window and the 7-day window". */
fun planAlertWords(
    resources: Resources,
    windows: List<String>,
): String =
    windows.joinToString(resources.getString(R.string.usage_window_and)) {
        when (it) {
            "five_hour" -> resources.getString(R.string.usage_window_five_hour)
            "seven_day" -> resources.getString(R.string.usage_window_seven_day)
            "week" -> resources.getString(R.string.usage_window_mistral_week)
            "month" -> resources.getString(R.string.usage_window_mistral_month)
            else -> it
        }
    }

/**
 * The one sentence about a budget, said by Home, Usage, a new session, a session's bar and the usage mark: always
 * what is used, and what happens once it is used up.
 */
fun usageSentence(
    context: Context,
    allowance: Allowance,
    now: Instant = Instant.now(),
): String {
    val resources = context.resources
    val used = allowance.percentUsed
    val model = allowance.model.orEmpty()
    if (allowance.budget == Budget.Ultrafast && allowance.isUsedUp) {
        // The server's month turns over in UTC.
        val day = allowance.resetsAt?.let { PaiTime.date(it.atZone(ZoneId.of("UTC")).toLocalDate()) }.orEmpty()
        val words =
            if (allowance.credit == GuestCreditState.Paused) {
                R.string.usage_up_ultrafast_paused
            } else {
                R.string.usage_up_ultrafast_economy
            }
        return resources.getString(words, day)
    }
    // A guest's Claude share stops nothing when it is full, so it only ever says the number.
    if (allowance.isUsedUp && allowance.budget != Budget.Claude) {
        val name =
            when (allowance.budget) {
                Budget.Mistral -> resources.getString(R.string.usage_name_mistral)
                Budget.FiveHours -> resources.getString(R.string.usage_five_hour)
                Budget.ModelWeek -> model
                else -> resources.getString(R.string.usage_seven_day)
            }
        return allowance.resetsAt
            ?.let { resources.getString(R.string.usage_up_until, name, PaiTime.inSentence(context, it, now)) }
            ?: resources.getString(R.string.usage_up, name)
    }
    return when (allowance.budget) {
        Budget.Ultrafast -> resources.getString(R.string.usage_used_ultrafast, used)
        Budget.Mistral -> resources.getString(R.string.usage_used_mistral, used)
        Budget.Claude -> resources.getString(R.string.usage_used_claude, used)
        Budget.FiveHours -> resources.getString(R.string.usage_used_five_hours, used)
        Budget.Week -> resources.getString(R.string.usage_used_week, used)
        Budget.ModelWeek -> resources.getString(R.string.usage_used_model_week, used, model)
    }
}
