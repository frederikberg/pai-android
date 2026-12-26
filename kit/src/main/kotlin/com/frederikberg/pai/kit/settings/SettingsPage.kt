package com.frederikberg.pai.kit.settings

import com.frederikberg.pai.kit.stores.Capabilities

/**
 * The pages of a person's settings, in the order the list shows them. [id] is what the route carries,
 * so a link from a newer build that names a page this build lacks resolves to nothing.
 */
enum class SettingsPage(
    val id: String,
) {
    Microphone("microphone"),
    Notifications("notifications"),
    Voices("voices"),
    Appearance("appearance"),
    Location("location"),
    Devices("devices"),
    Encryption("encryption"),
    History("history"),
    ThisPhone("this-phone"),
    Help("help"),
    ;

    /** Whether this person has the page. */
    fun isAvailable(capabilities: Capabilities): Boolean =
        when (this) {
            Microphone, History, ThisPhone -> true
            Notifications -> capabilities.canRegisterPush
            Appearance -> true
            Voices -> capabilities.canOpenVoices
            Location -> capabilities.canOpenWeather
            Devices -> true
            Encryption -> capabilities.canOpenTodos
            Help -> true
        }

    companion object {
        fun of(id: String): SettingsPage? = entries.firstOrNull { it.id == id }

        fun listed(capabilities: Capabilities): List<SettingsPage> = entries.filter { it.isAvailable(capabilities) }
    }
}
