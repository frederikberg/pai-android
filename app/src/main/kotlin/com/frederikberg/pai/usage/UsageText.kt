package com.frederikberg.pai.usage

import android.content.res.Resources
import androidx.compose.ui.graphics.Color
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.UsagePaceLevel
import com.frederikberg.pai.kit.usage.UsageRow
import com.frederikberg.pai.ui.theme.PaiPalette
import kotlin.math.abs
import kotlin.math.roundToInt

/** What a pace level is painted as; no level (the server drew no line) is neutral rather than a guessed colour. */
fun paceColor(level: UsagePaceLevel?): Color =
    when (level) {
        UsagePaceLevel.OnPace -> PaiPalette.green500
        UsagePaceLevel.SlightlyOver -> PaiPalette.yellow500
        UsagePaceLevel.Over -> PaiPalette.orange500
        UsagePaceLevel.FarOver -> PaiPalette.red500
        else -> PaiPalette.surface500
    }

/** "4 points over a steady pace of 14%", or null when the server drew no line. */
fun UsageRow.paceText(resources: Resources): String? {
    val delta = deltaPoints ?: return null
    val line = linePercent ?: return null
    val points = abs(delta).roundToInt()
    return resources.getString(
        if (delta <= 0) R.string.usage_pace_under else R.string.usage_pace_over,
        points,
        line.roundToInt(),
    )
}

fun UsageRow.label(resources: Resources): String =
    when (window) {
        UsageRow.Window.FiveHour -> resources.getString(R.string.usage_five_hour)
        UsageRow.Window.SevenDay -> resources.getString(R.string.usage_seven_day)
        UsageRow.Window.SevenDayModel -> resources.getString(R.string.usage_seven_day_model, model.orEmpty())
    }

/** The plan windows the server calls nearly full, in words: "the 5-hour window and the 7-day window". */
fun planAlertWords(
    resources: Resources,
    windows: List<String>,
): String =
    windows.joinToString(resources.getString(R.string.usage_window_and)) {
        when (it) {
            "five_hour" -> resources.getString(R.string.usage_window_five_hour)
            "seven_day" -> resources.getString(R.string.usage_window_seven_day)
            else -> it
        }
    }
