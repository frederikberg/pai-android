package com.frederikberg.pai.settings

import com.frederikberg.pai.R
import com.frederikberg.pai.kit.settings.SettingsPage
import com.frederikberg.pai.platform.ThemeChoice
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.theme.PaiHue

/** The words of each page in the settings list. */
val SettingsPage.title: Int
    get() =
        when (this) {
            SettingsPage.Microphone -> R.string.settings_microphone
            SettingsPage.Notifications -> R.string.settings_notifications
            SettingsPage.Appearance -> R.string.settings_appearance
            SettingsPage.Voices -> R.string.settings_voices
            SettingsPage.NewSessions -> R.string.settings_new_sessions
            SettingsPage.Location -> R.string.settings_location
            SettingsPage.Devices -> R.string.settings_sign_ins_title
            SettingsPage.Encryption -> R.string.e2e_title
            SettingsPage.History -> R.string.settings_history
            SettingsPage.ThisPhone -> R.string.settings_this_phone
            SettingsPage.Help -> R.string.settings_help
        }

val SettingsPage.icon: Int
    get() =
        when (this) {
            SettingsPage.Microphone -> Sign.Dictate.filled
            SettingsPage.Notifications -> Sign.Bell.filled
            SettingsPage.Voices -> Sign.Voices.filled
            SettingsPage.NewSessions -> PaiIcons.editSquare
            SettingsPage.Appearance -> PaiIcons.paletteFill
            SettingsPage.Location -> Sign.Location.filled
            SettingsPage.Devices -> PaiIcons.devices
            SettingsPage.Encryption -> PaiIcons.lockFill
            SettingsPage.History -> PaiIcons.history
            SettingsPage.ThisPhone -> PaiIcons.smartphone
            SettingsPage.Help -> Sign.Help.filled
        }

val SettingsPage.hue: PaiHue
    get() =
        when (this) {
            SettingsPage.Microphone -> PaiHue.Rose
            SettingsPage.Notifications -> PaiHue.Red
            SettingsPage.Voices -> PaiHue.Violet
            SettingsPage.NewSessions -> PaiHue.Indigo
            SettingsPage.Appearance, SettingsPage.History, SettingsPage.ThisPhone -> PaiHue.Grey
            SettingsPage.Location -> PaiHue.Sky
            SettingsPage.Devices -> PaiHue.Green
            SettingsPage.Encryption -> PaiHue.Indigo
            SettingsPage.Help -> PaiHue.Teal
        }

val ThemeChoice.label: Int
    get() =
        when (this) {
            ThemeChoice.System -> R.string.settings_theme_system
            ThemeChoice.Light -> R.string.settings_theme_light
            ThemeChoice.Dark -> R.string.settings_theme_dark
        }
