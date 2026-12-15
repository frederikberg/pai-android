package com.frederikberg.pai.push

import android.content.SharedPreferences
import androidx.core.content.edit
import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.kit.push.PushOptOut
import com.frederikberg.pai.kit.push.PushRecord
import com.frederikberg.pai.kit.push.PushRecordStore

/** This phone's helper-app subscription as the server last confirmed it; nothing secret, so plain preferences. */
class PushRecordPreferences(
    private val prefs: SharedPreferences,
) : PushRecordStore {
    override fun read(): PushRecord? =
        prefs.getString(RECORD, null)?.let {
            runCatching { ContractJson.decodeFromString(PushRecord.serializer(), it) }.getOrNull()
        }

    override fun write(record: PushRecord) {
        prefs.edit { putString(RECORD, ContractJson.encodeToString(PushRecord.serializer(), record)) }
    }

    override fun clear() {
        prefs.edit { remove(RECORD) }
    }

    private companion object {
        const val RECORD = "record"
    }
}

class PushOptOutPreference(
    private val prefs: SharedPreferences,
) : PushOptOut {
    override var turnedOff: Boolean
        get() = prefs.getBoolean(TURNED_OFF, false)
        set(value) {
            prefs.edit { putBoolean(TURNED_OFF, value) }
        }

    private companion object {
        const val TURNED_OFF = "turned_off"
    }
}
