package com.frederikberg.pai.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * What `POST /api/session/{id}/clone` and `/reset` answer: the copy's row or the reset session's.
 * [launchError] set means the conversation exists and its launch failed; resuming starts it.
 * [removed] counts the later messages a reset took out, 0 for a clone.
 */
@Serializable
data class ForkResponse(
    val status: String,
    val session: Session,
    @SerialName("launch_error") val launchError: String? = null,
    val removed: Int = 0,
)
