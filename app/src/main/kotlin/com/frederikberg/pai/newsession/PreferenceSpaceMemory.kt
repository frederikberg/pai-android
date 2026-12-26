package com.frederikberg.pai.newsession

import android.content.SharedPreferences
import com.frederikberg.pai.kit.composer.SpaceMemory

/** The namespace last picked on this phone, in the composer's preferences file. */
class PreferenceSpaceMemory(
    private val preferences: SharedPreferences,
) : SpaceMemory {
    override var slug: String?
        get() = preferences.getString(SPACE, null)
        set(value) = preferences.edit().putString(SPACE, value).apply()

    private companion object {
        const val SPACE = "ultrafast_space"
    }
}
