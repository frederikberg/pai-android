package com.frederikberg.pai.kit.net

import com.frederikberg.pai.contract.ContractJson
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException

/**
 * What went wrong with a request, classified by what the caller must do about it.
 *
 * The server's own refusals are JSON with a `detail`. Anything in front of it (the login proxy)
 * answers without one, which is what separates a refused credential from a refused request: an
 * invalid bearer gets a bare non-JSON 403 from the proxy, a missing one a 401, while the app's own
 * 403s always carry a `detail`.
 */
sealed class ApiError(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    /**
     * The server answered with a JSON body carrying `detail`: text, or an object with a `message` (and
     * a `code` naming the refusal) as the playback and settings routes send it.
     */
    class Detail(
        val detail: String,
        override val statusCode: Int,
        val code: String? = null,
        /** The whole answer, for a refusal that carries more than its sentence. */
        val body: String = "",
    ) : ApiError(detail)

    /** The server answered with a body that is not JSON, or has no `detail`; the status line is all there is. */
    class Http(
        override val statusCode: Int,
        val reason: String,
    ) : ApiError("HTTP $statusCode: $reason")

    /** The request never got an answer: no network, a timeout, a dropped connection. */
    class Transport(
        message: String,
        cause: Throwable? = null,
    ) : ApiError(message, cause) {
        /**
         * Whether the request certainly did not reach the server: no connection was made, in none of the attempts
         * OkHttp folded into this failure. False where it cannot be told, a timeout above all.
         */
        val neverLeft: Boolean
            get() = cause?.let { listOf(it, *it.suppressed).all(::isWithoutConnection) } == true

        private fun isWithoutConnection(failure: Throwable) =
            failure is UnknownHostException || failure is ConnectException || failure is NoRouteToHostException
    }

    /** The answer arrived but is not the shape the app expected. */
    class Decoding(
        val technicalDetail: String,
        cause: Throwable? = null,
    ) : ApiError("The server's response could not be read.", cause)

    /**
     * A 3xx, or an HTML body, on an API call: a login page came back instead of JSON, most commonly a
     * cookie-only single sign-on redirecting a request it does not recognise.
     */
    class ProxyRequiresBrowserLogin :
        ApiError(
            "This server's login proxy wants a browser sign-in and does not accept an access token " +
                "for API requests.",
        )

    /** The HTTP status the server answered with, when it answered at all. */
    open val statusCode: Int? get() = null

    /**
     * The server or the proxy in front of it refused the credential rather than the request: a 401, or
     * a 403 that is not the app's own. Asked of the error so no call site has to remember the rule.
     */
    val isAuthenticationFailure: Boolean
        get() =
            when (this) {
                is Detail -> statusCode == 401
                is Http -> statusCode == 401 || statusCode == 403
                else -> false
            }

    /** The app itself refused this one request (a JSON 403): the credential is fine, the request is not theirs to make. */
    val isForbidden: Boolean get() = this is Detail && statusCode == 403

    /**
     * The server removed this device from the user's list of signed-in devices, or does not recognise it
     * (`device_unrecognised`, which fails closed the same way). Renewing the token
     * would only mint another one for the same device, so nothing is retried.
     */
    val isDeviceRevoked: Boolean get() = this is Detail && detail in DEVICE_REMOVED_DETAILS

    /**
     * The link or a busy server failed, not the server's verdict on the request: the same request sent again can
     * succeed. Every write the app retries asks this, so they agree on what is worth another try.
     */
    val isTransient: Boolean
        get() = this is Transport || statusCode?.let { it >= 500 || it in TRANSIENT_STATUSES } == true

    /** Whether a refused request is worth sending again under a renewed token. */
    val canBeRenewed: Boolean get() = isAuthenticationFailure && !isDeviceRevoked

    /** Whether the session is over: a rejected credential or a revoked device. */
    val endsSession: Boolean get() = isAuthenticationFailure || isDeviceRevoked

    /** What the person should see; never empty. */
    val userMessage: String get() = message.orEmpty().ifBlank { "Something went wrong." }

    companion object {
        /** The `detail` of the 401 a revoked device gets. */
        const val DEVICE_REVOKED_DETAIL = "device_revoked"

        /** The `detail` of the 401 a device the server does not recognise gets. */
        const val DEVICE_UNRECOGNISED_DETAIL = "device_unrecognised"

        private val DEVICE_REMOVED_DETAILS = setOf(DEVICE_REVOKED_DETAIL, DEVICE_UNRECOGNISED_DETAIL)

        /** Request Timeout, Too Early, Too Many Requests: refusals that say "not now" rather than "no". */
        private val TRANSIENT_STATUSES = setOf(408, 425, 429)

        /** Classifies a non-2xx answer the transport already has in hand. */
        fun from(
            statusCode: Int,
            body: ByteArray,
        ): ApiError {
            val detail = detailOf(body)
            return if (detail != null) {
                Detail(detail.first, statusCode, detail.second, body.decodeToString())
            } else {
                Http(statusCode, reasonPhrase(statusCode))
            }
        }

        /** The sentence of a `detail`, with the refusal `code` an object-shaped one carries. */
        private fun detailOf(body: ByteArray): Pair<String, String?>? {
            val root =
                runCatching { ContractJson.parseToJsonElement(body.decodeToString()) }
                    .getOrNull()
                    .let { it as? JsonObject }
            // Todos answers `{error, message}` instead; without reading it a refusal of the person's
            // own request would look like the login proxy's and end the session.
            todosRefusal(root)?.let { return it }
            val element = root?.get("detail")

            fun text(value: kotlinx.serialization.json.JsonElement?): String? =
                (value as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotEmpty() }
            if (element is JsonObject) return text(element["message"])?.let { it to text(element["code"]) }
            return text(element)?.let { it to null }
        }

        private fun todosRefusal(root: JsonObject?): Pair<String, String?>? {
            val code = (root?.get("error") as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
            val message = (root["message"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
            return message?.takeIf { it.isNotEmpty() }?.let { it to code }
        }

        private fun reasonPhrase(statusCode: Int): String =
            when (statusCode) {
                400 -> "Bad Request"
                401 -> "Unauthorized"
                403 -> "Forbidden"
                404 -> "Not Found"
                409 -> "Conflict"
                413 -> "Payload Too Large"
                422 -> "Unprocessable Entity"
                429 -> "Too Many Requests"
                500 -> "Internal Server Error"
                501 -> "Not Implemented"
                502 -> "Bad Gateway"
                503 -> "Service Unavailable"
                504 -> "Gateway Timeout"
                else -> "Error"
            }
    }
}
