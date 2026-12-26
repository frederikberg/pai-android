package com.frederikberg.pai.contract

import kotlinx.serialization.KSerializer

/** A person's settings, sign-ins and usage. */
object SettingsContract : ContractArea {
    override val file = "settings"

    override val models: Map<String, KSerializer<*>> =
        mapOf(
            "GuestMistralRefusal" to GuestMistralRefusal.serializer(),
            "GuestMistralUsage" to GuestMistralUsage.serializer(),
            "GuestShare" to GuestShare.serializer(),
            "GuestUsage" to GuestUsage.serializer(),
            "HelpDocument" to HelpDocument.serializer(),
            "HelpEntry" to HelpEntry.serializer(),
            "HelpGuideStep" to HelpGuideStep.serializer(),
            "HelpSection" to HelpSection.serializer(),
            "MistralUsage" to MistralUsage.serializer(),
            "MistralUsage.guests" to MistralGuests.serializer(),
            "PersonSettingValues" to PersonSettingValues.serializer(),
            "ScopedUsageWindow" to ScopedUsageWindow.serializer(),
            "SettingRefusal" to SettingRefusal.serializer(),
            "SettingSchema" to SettingSchema.serializer(),
            "SettingsResponse" to SettingsResponse.serializer(),
            "SignIn" to SignIn.serializer(),
            "Usage" to Usage.serializer(),
            "UsagePace" to UsagePace.serializer(),
            "UsageWindow" to UsageWindow.serializer(),
            "WatchKey" to WatchKey.serializer(),
            "WatchKeyCreated" to WatchKeyCreated.serializer(),
        )

    override val enums: Map<String, Set<String>> =
        mapOf(
            "UsagePaceLevel" to UsagePaceLevel.known,
            "VoiceSttMode" to VoiceSttMode.known,
            "SettingScope" to SettingScope.known,
            "SettingKind" to SettingKind.known,
            "SignIn.kind" to SignInKind.known,
        )
}
