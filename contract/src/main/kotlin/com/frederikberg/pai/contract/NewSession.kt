package com.frederikberg.pai.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A folder marked as a shortcut in the folder picker, kept on the server so every client shows it. */
@Serializable
data class FolderFavorite(
    val path: String,
    @SerialName("created_at") val createdAt: String? = null,
)

/** `GET /api/browse`: the subfolders of [path]. */
@Serializable
data class BrowseResult(
    val path: String,
    val directories: List<String> = emptyList(),
    /** The folders the machine allows browsing; empty means no boundary is known, not that nothing is allowed. */
    val roots: List<String> = emptyList(),
)

/** What the machine's stored Claude credential is worth. */
@Serializable
@JvmInline
value class CredentialHealth(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val Ok = CredentialHealth("ok")
        val Rejected = CredentialHealth("rejected")
        val SignedOut = CredentialHealth("signed_out")
        val known: Set<String> = setOf(Ok, Rejected, SignedOut).map { it.raw }.toSet()
    }
}

/**
 * `GET /api/auth/claude`: the machine's Claude sign-in as its agent last reported it. [known] false
 * means the agent has not reported, which is not the same as signed out.
 */
@Serializable
data class ClaudeAuth(
    val known: Boolean = false,
    @SerialName("logged_in") val loggedIn: Boolean? = null,
    val health: CredentialHealth? = null,
    @SerialName("last_error") val lastError: String? = null,
    @SerialName("reported_at") val reportedAt: String? = null,
)
