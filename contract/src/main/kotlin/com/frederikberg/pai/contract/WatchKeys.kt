package com.frederikberg.pai.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `GET /api/watch-keys`: one active key of a Garmin watch, never its secret; [hint] is the key's first characters. */
@Serializable
data class WatchKey(
    val id: String,
    val name: String,
    val hint: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("last_used_at") val lastUsedAt: String? = null,
)

/** `POST /api/watch-keys`: the only answer that carries the plain [key], which is never served again. */
@Serializable
data class WatchKeyCreated(
    val id: String,
    val name: String,
    val key: String,
)
