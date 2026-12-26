package com.frederikberg.pai.settings

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.core.content.edit
import com.frederikberg.pai.AppGraph

/** A microphone this phone can record with; [key] stays the same when it is unplugged and plugged in again. */
data class PhoneInput(
    val key: String,
    val type: Int,
    val name: String,
)

/** Which microphone dictation records with and whether it withholds silence: this phone's own, never synced. */
class PhoneMicrophone(
    private val context: Context,
    private val prefs: SharedPreferences,
) {
    var ignoreSilence: Boolean
        get() = prefs.getBoolean(IGNORE_SILENCE, true)
        set(value) = prefs.edit { putBoolean(IGNORE_SILENCE, value) }

    /** Null records with whatever the phone picks. */
    var chosen: String?
        get() = prefs.getString(DEVICE, null)
        set(value) = prefs.edit { putString(DEVICE, value) }

    fun inputs(): List<PhoneInput> = devices().map { it.input() }

    /** The chosen microphone while it is there. */
    fun preferred(): AudioDeviceInfo? = chosen?.let { key -> devices().firstOrNull { it.input().key == key } }

    private fun devices(): List<AudioDeviceInfo> =
        context
            .getSystemService(AudioManager::class.java)
            .getDevices(AudioManager.GET_DEVICES_INPUTS)
            .filter { it.type in TYPES }
            .distinctBy { it.input().key }

    private fun AudioDeviceInfo.input() = PhoneInput("$type:$productName", type, productName.toString())

    private companion object {
        const val IGNORE_SILENCE = "ignore_silence"
        const val DEVICE = "microphone"
        val TYPES =
            setOf(
                AudioDeviceInfo.TYPE_BUILTIN_MIC,
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_USB_DEVICE,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            )
    }
}

fun AppGraph.phoneMicrophone(): PhoneMicrophone = PhoneMicrophone(appContext, prefs("dictation"))
