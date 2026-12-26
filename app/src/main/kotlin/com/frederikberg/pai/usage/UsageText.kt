package com.frederikberg.pai.usage

import android.content.res.Resources
import androidx.compose.ui.graphics.Color
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.UsagePaceLevel
import com.frederikberg.pai.ui.theme.PaiPalette

/** What a pace level is painted as; no level (the server drew no line) is neutral rather than a guessed colour. */
fun paceColor(level: UsagePaceLevel?): Color =
    when (level) {
        UsagePaceLevel.OnPace -> PaiPalette.green500
        UsagePaceLevel.SlightlyOver -> PaiPalette.yellow500
        UsagePaceLevel.Over -> PaiPalette.orange500
        UsagePaceLevel.FarOver -> PaiPalette.red500
        else -> PaiPalette.surface500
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
            "week" -> resources.getString(R.string.usage_window_mistral_week)
            "month" -> resources.getString(R.string.usage_window_mistral_month)
            else -> it
        }
    }
