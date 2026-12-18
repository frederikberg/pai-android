package com.frederikberg.pai.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * A person's end-to-end encryption key as the server keeps it (`GET`/`PUT /api/e2e/key`). The TypeScript
 * snapshot has no declaration of it, so these follow the server's contract (`docs/architecture/e2e.md`) by
 * hand, as the Todos models do.
 */

/** What the server stores of a person's key: nothing in it opens anything without the secret. */
@Serializable
data class E2EKeyRow(
    val kid: String,
    @SerialName("public_key") val publicKey: String,
    @SerialName("wrapped_private") val wrappedPrivate: String,
    @SerialName("created_at") val createdAt: String? = null,
)

/** `PUT /api/e2e/key`: exactly these three values. */
@Serializable
data class E2EKeyUpload(
    val kid: String,
    @SerialName("public_key") val publicKey: String,
    @SerialName("wrapped_private") val wrappedPrivate: String,
)
