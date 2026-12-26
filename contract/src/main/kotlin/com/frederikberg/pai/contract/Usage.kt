package com.frederikberg.pai.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Where a usage window stands against a steady pace through it. */
@Serializable
data class UsagePace(
    @SerialName("line_percent") val linePercent: Double,
    @SerialName("delta_points") val deltaPoints: Double,
    val level: UsagePaceLevel,
    val since: String? = null,
    @SerialName("since_reason") val sinceReason: String? = null,
    @SerialName("forecast_percent") val forecastPercent: Double? = null,
    @SerialName("full_at") val fullAt: String? = null,
)

@Serializable
data class UsageWindow(
    val utilization: Double,
    @SerialName("resets_at") val resetsAt: String? = null,
    val pace: UsagePace? = null,
)

/** A weekly cap that applies to one model rather than the whole plan. */
@Serializable
data class ScopedUsageWindow(
    val model: String,
    val utilization: Double,
    @SerialName("resets_at") val resetsAt: String? = null,
    val pace: UsagePace? = null,
)

/**
 * The guests' common share of the plan's week, sent to a guest only. Every guest namespace together
 * may use [limitPercent] of the plan's week; [percent] passes 100 once the share is used up.
 */
@Serializable
data class GuestShare(
    val percent: Double,
    @SerialName("used_percent") val usedPercent: Double,
    @SerialName("limit_percent") val limitPercent: Double,
    /** Where [percent] lands at the reset at this pace; null early in the week. */
    @SerialName("forecast_percent") val forecastPercent: Double? = null,
    val level: UsagePaceLevel,
    @SerialName("resets_at") val resetsAt: String,
    val source: String? = null,
)

@Serializable
data class GuestUsage(
    /** Null while the week or its calibration is unknown. */
    val share: GuestShare? = null,
    /** The plan's windows (`five_hour`, `seven_day`) that are nearly full for everybody. */
    @SerialName("plan_alert") val planAlert: List<String> = emptyList(),
)

/**
 * The Mistral plan as the server last read it, for the owner. A window or figure not known yet is null,
 * never 0.
 */
@Serializable
data class MistralUsage(
    val plan: String? = null,
    val week: UsageWindow? = null,
    val month: UsageWindow? = null,
    @SerialName("five_hour") val fiveHour: UsageWindow? = null,
    val payg: Boolean? = null,
    @SerialName("api_month") val apiMonth: UsageWindow? = null,
    @SerialName("reported_at") val reportedAt: String? = null,
    val stale: Boolean = false,
    /** `billing` or `session`, kept as the server writes it. */
    val source: String? = null,
    val guests: MistralGuests? = null,
)

/** The guests' common share of the Mistral week, inside [MistralUsage]. */
@Serializable
data class MistralGuests(
    val share: GuestShare? = null,
)

/**
 * A guest's view of the Mistral plan: the guests' common share of its week, which unlike Claude's stops their
 * Mistral sessions at 100 % until it resets.
 */
@Serializable
data class GuestMistralUsage(
    /** Null while the week or its pricing is unknown; the guests are let through meanwhile. */
    val share: GuestShare? = null,
    /** The plan's windows (`week`, `month`) that are nearly full for everybody. */
    @SerialName("plan_alert") val planAlert: List<String> = emptyList(),
    /** Whether a Mistral session can be started or sent into right now, and until when it cannot. */
    val available: Boolean = true,
    val until: String? = null,
)

/** The 409 a guest's create, send or switch onto a Mistral model gets once the guests' share is used up. */
@Serializable
data class GuestMistralRefusal(
    val code: String,
    val detail: String,
    val until: String? = null,
) {
    companion object {
        const val USED_UP = "guest_mistral_used_up"
    }
}

/** `GET /api/usage`; every field is absent while the server has no recent report. */
@Serializable
data class Usage(
    @SerialName("five_hour") val fiveHour: UsageWindow? = null,
    @SerialName("seven_day") val sevenDay: UsageWindow? = null,
    @SerialName("seven_day_models") val sevenDayModels: List<ScopedUsageWindow> = emptyList(),
    @SerialName("reported_at") val reportedAt: String? = null,
    /** Present for a guest only. */
    val guest: GuestUsage? = null,
    /** The owner's Mistral plan; absent for a guest and while Vibe is not installed. */
    val mistral: MistralUsage? = null,
    /** A guest's Mistral share; absent for the owner and while Vibe is not installed. */
    @SerialName("guest_mistral") val guestMistral: GuestMistralUsage? = null,
)
