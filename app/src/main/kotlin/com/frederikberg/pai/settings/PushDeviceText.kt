package com.frederikberg.pai.settings

import com.frederikberg.pai.R
import com.frederikberg.pai.contract.PushDeviceKind
import com.frederikberg.pai.kit.settings.PausePreset

/** What a device of this kind is called when it has no name of its own. */
val PushDeviceKind.label: Int
    get() =
        when (this) {
            PushDeviceKind.Iphone -> R.string.settings_device_iphone
            PushDeviceKind.Android -> R.string.settings_device_android
            else -> R.string.settings_device_browser
        }

val PausePreset.label: Int
    get() =
        when (this) {
            PausePreset.Minutes30 -> R.string.settings_pause_30_min
            PausePreset.Hour1 -> R.string.settings_pause_1_h
            PausePreset.Hours3 -> R.string.settings_pause_3_h
            PausePreset.UntilMorning -> R.string.settings_pause_until_morning
        }
