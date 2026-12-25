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

/** `GET /api/usage`; every field is absent while the server has no recent report. */
@Serializable
data class Usage(
    @SerialName("five_hour") val fiveHour: UsageWindow? = null,
    @SerialName("seven_day") val sevenDay: UsageWindow? = null,
    @SerialName("seven_day_models") val sevenDayModels: List<ScopedUsageWindow> = emptyList(),
    @SerialName("reported_at") val reportedAt: String? = null,
    /** Present for a guest only. */
    val guest: GuestUsage? = null,
)
