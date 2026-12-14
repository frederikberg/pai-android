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

/** Where a started Claude sign-in stands. */
@Serializable
@JvmInline
value class ClaudeLoginState(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val AwaitingCode = ClaudeLoginState("awaiting_code")
        val Verifying = ClaudeLoginState("verifying")
        val known: Set<String> = setOf(AwaitingCode, Verifying).map { it.raw }.toSet()
    }
}

/** A Claude sign-in in progress: the whole authorize URL to open. */
@Serializable
data class ClaudeLogin(
    val id: String,
    val url: String,
    val state: ClaudeLoginState,
    @SerialName("started_at") val startedAt: Long = 0,
)

/**
 * `GET /api/auth/claude`: the machine's Claude sign-in as its agent last reported it. [known] false
 * means the agent has not reported, which is not the same as signed out.
 */
@Serializable
data class ClaudeAuth(
    val known: Boolean = false,
    @SerialName("logged_in") val loggedIn: Boolean? = null,
    val health: CredentialHealth? = null,
    /** Epoch ms the account started refusing the credential; null while it accepts it. */
    @SerialName("rejected_since") val rejectedSince: Long? = null,
    val subscription: String? = null,
    /** Epoch ms the short-lived access token expires; refreshed automatically. */
    @SerialName("access_expires_at") val accessExpiresAt: Long? = null,
    /** Epoch ms a real re-sign-in becomes unavoidable. */
    @SerialName("refresh_expires_at") val refreshExpiresAt: Long? = null,
    val login: ClaudeLogin? = null,
    @SerialName("last_error") val lastError: String? = null,
    @SerialName("reported_at") val reportedAt: String? = null,
)
