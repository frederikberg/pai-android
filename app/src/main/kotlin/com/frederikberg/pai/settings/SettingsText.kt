package com.frederikberg.pai.settings

import com.frederikberg.pai.R
import com.frederikberg.pai.kit.settings.PausePreset
import com.frederikberg.pai.kit.settings.SettingProblem
import com.frederikberg.pai.kit.settings.SettingsPage
import com.frederikberg.pai.platform.ThemeChoice

/** The words of each page of the settings list. */
val SettingsPage.title: Int
    get() =
        when (this) {
            SettingsPage.Notifications -> R.string.start_notifications
            SettingsPage.Appearance -> R.string.settings_appearance
        }

val SettingsPage.summary: Int
    get() =
        when (this) {
            SettingsPage.Notifications -> R.string.settings_notifications_summary
            SettingsPage.Appearance -> R.string.settings_appearance_summary
        }

val ThemeChoice.label: Int
    get() =
        when (this) {
            ThemeChoice.System -> R.string.settings_theme_system
            ThemeChoice.Light -> R.string.settings_theme_light
            ThemeChoice.Dark -> R.string.settings_theme_dark
        }

val PausePreset.label: Int
    get() =
        when (this) {
            PausePreset.Minutes30 -> R.string.settings_pause_30_minutes
            PausePreset.Hour1 -> R.string.settings_pause_1_hour
            PausePreset.Hours3 -> R.string.settings_pause_3_hours
            PausePreset.UntilMorning -> R.string.settings_pause_until_morning
        }

val SettingProblem.text: Int
    get() =
        when (this) {
            SettingProblem.NotANumber -> R.string.settings_problem_number
            SettingProblem.NotAWholeNumber -> R.string.settings_problem_whole_number
            SettingProblem.NotJson -> R.string.settings_problem_json
            SettingProblem.NotAnObject -> R.string.settings_problem_object
        }
