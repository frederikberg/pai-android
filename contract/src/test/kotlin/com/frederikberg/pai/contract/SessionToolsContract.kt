package com.frederikberg.pai.contract

import kotlinx.serialization.KSerializer

/** A session's terminal and reading replies aloud. */
object SessionToolsContract : ContractArea {
    override val file = "sessiontools"

    override val models: Map<String, KSerializer<*>> =
        mapOf(
            "PlaybackManifest" to PlaybackManifest.serializer(),
            "PlaybackSegment" to PlaybackSegment.serializer(),
            "PlaybackUsage" to PlaybackUsage.serializer(),
            "PlaybackVoiceChoice" to PlaybackVoiceChoice.serializer(),
            "PlaybackVoices" to PlaybackVoices.serializer(),
        )
}
