package com.frederikberg.pai.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * What only the page of one todo reads of the Todos wire, from the same OpenAPI document as `Todos.kt`.
 */

/**
 * One reminder. [kind] `at` rings on [date] at [time]; `before` counts back from the day or the deadline ([basis]
 * `when` or `deadline`), either [offsetMinutes] from its time or [days] from its day at [time].
 */
@Serializable
data class TodoNudge(
    val id: String,
    val kind: String = "at",
    val date: String? = null,
    val time: String? = null,
    val basis: String? = null,
    @SerialName("offset_minutes") val offsetMinutes: Int? = null,
    val days: Int? = null,
    /** `default` when the person's settings made it. */
    val origin: String? = null,
    @SerialName("fire_at") val fireAt: String? = null,
    /** `armed`, `firing`, `fired`, `held`, `missed` or `cancelled`. */
    val state: String = "armed",
    /** How many devices took it once it was sent. */
    val delivered: Int? = null,
)

/** Something a todo points at; [kind] is `session`, `url`, `todo`, ... and [url] opens it. */
@Serializable
data class TodoLink(
    val id: String,
    val kind: String = "url",
    val target: String = "",
    val label: String? = null,
    val url: String = "",
)
