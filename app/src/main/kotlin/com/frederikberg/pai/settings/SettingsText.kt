package com.frederikberg.pai.settings

import com.frederikberg.pai.R
import com.frederikberg.pai.kit.settings.SettingsPage
import com.frederikberg.pai.platform.ThemeChoice

/** The words of each page in the settings list. */
val SettingsPage.title: Int
    get() =
        when (this) {
            SettingsPage.Notifications -> R.string.settings_notifications
            SettingsPage.Appearance -> R.string.settings_appearance
            SettingsPage.Voices -> R.string.settings_voices
            SettingsPage.Location -> R.string.settings_location
            SettingsPage.Devices -> R.string.settings_sign_ins_title
            SettingsPage.Encryption -> R.string.e2e_title
            SettingsPage.Help -> R.string.settings_help
        }

val SettingsPage.summary: Int
    get() =
        when (this) {
            SettingsPage.Notifications -> R.string.settings_notifications_summary
            SettingsPage.Appearance -> R.string.settings_appearance_summary
            SettingsPage.Voices -> R.string.settings_voices_summary
            SettingsPage.Location -> R.string.settings_location_summary
            SettingsPage.Devices -> R.string.settings_devices_summary
            SettingsPage.Encryption -> R.string.e2e_summary
            SettingsPage.Help -> R.string.settings_help_summary
        }

val ThemeChoice.label: Int
    get() =
        when (this) {
            ThemeChoice.System -> R.string.settings_theme_system
            ThemeChoice.Light -> R.string.settings_theme_light
            ThemeChoice.Dark -> R.string.settings_theme_dark
        }
