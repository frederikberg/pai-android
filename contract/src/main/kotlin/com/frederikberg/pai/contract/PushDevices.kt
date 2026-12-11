package com.frederikberg.pai.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** What kind of device a push device row is. */
@Serializable
@JvmInline
value class PushDeviceKind(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val Iphone = PushDeviceKind("iphone")
        val Browser = PushDeviceKind("browser")
        val known: Set<String> = setOf(Iphone, Browser).map { it.raw }.toSet()
    }
}

/** A phone's daily sleep window, written by that phone itself. */
@Serializable
data class PushDeviceSleep(
    /** `HH:MM` in [tz]. */
    val start: String,
    val end: String,
    val tz: String,
    /** Whether the server is holding this device's pushes back right now. */
    val active: Boolean = false,
    @SerialName("skip_until") val skipUntil: String? = null,
)

/** `GET /api/push/devices`: one of the caller's own phones or browsers and what it chose. */
@Serializable
data class PushDevice(
    val id: String,
    val kind: PushDeviceKind,
    val name: String = "",
    /** The caller's own sign-in, or the subscription id sent with the request. */
    @SerialName("this_device") val thisDevice: Boolean = false,
    /** A browser is switched off by unsubscribing, so this is always true there. */
    @SerialName("push_enabled") val pushEnabled: Boolean = true,
    @SerialName("paused_until") val pausedUntil: String? = null,
    val sleep: PushDeviceSleep? = null,
    @SerialName("sleep_skip_until") val sleepSkipUntil: String? = null,
    @SerialName("muted_channels") val mutedChannels: List<String> = emptyList(),
    @SerialName("last_success_at") val lastSuccessAt: String? = null,
)
