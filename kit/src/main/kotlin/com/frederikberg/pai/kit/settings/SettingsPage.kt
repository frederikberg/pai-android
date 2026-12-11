package com.frederikberg.pai.kit.settings

import com.frederikberg.pai.kit.stores.Capabilities

/**
 * The pages of a person's settings, in the order the list shows them. [id] is what the route carries.
 * A page is drawn from the registry keys it names ([registryKeys]) plus whatever it hosts beside
 * them, so a key the server adds to one of those lists appears with no change to a screen.
 */
enum class SettingsPage(
    val id: String,
    /** Registry keys drawn as rows, in order; the server leaves out the ones a person does not have. */
    val registryKeys: List<String> = emptyList(),
) {
    Notifications(
        "notifications",
        listOf("push_alerts", "mail_alerts", "push_agent_messages", "push_reminders", "mail_from_agents", "mail_address"),
    ),
    Appearance("appearance"),
    ;

    /** Whether this person has the page. Notifications are a signed-in person's own; Appearance needs nothing from the server. */
    fun isAvailable(capabilities: Capabilities): Boolean =
        when (this) {
            Notifications -> capabilities.canRegisterPush
            Appearance -> true
        }

    companion object {
        fun of(id: String): SettingsPage? = entries.firstOrNull { it.id == id }

        fun listed(capabilities: Capabilities): List<SettingsPage> = entries.filter { it.isAvailable(capabilities) }
    }
}
