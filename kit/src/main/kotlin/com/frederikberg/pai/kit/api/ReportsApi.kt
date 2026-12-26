package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.DynamicReport
import com.frederikberg.pai.contract.DynamicReportResponse
import com.frederikberg.pai.contract.DynamicReportsResponse
import com.frederikberg.pai.contract.ReportItem
import com.frederikberg.pai.contract.ReportItemResponse
import com.frederikberg.pai.kit.net.ApiClient
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.URLEncoder

/** Where a report and its open items can move: a session, the slot of the next new session, or nobody. */
sealed interface ReportTransferTarget {
    data class Session(
        val id: String,
    ) : ReportTransferTarget

    data object NewSession : ReportTransferTarget

    data object Nobody : ReportTransferTarget
}

/**
 * The caller's reports under the given filters, newest first, with the facets of the whole list. [view] is
 * `inbox`, `unread` or `archive`, null for every report; [types] are kinds and PAI report families, any of which a report may be;
 * [before] is the oldest `created_at` of the previous page. [owner] `new` keeps those waiting for the next new session.
 */
suspend fun ApiClient.listReports(
    view: String?,
    types: List<String> = emptyList(),
    text: String = "",
    before: String? = null,
    owner: String? = null,
): DynamicReportsResponse =
    send(
        DynamicReportsResponse.serializer(),
        "/dynamic-reports",
        query =
            query(
                "view" to view,
                "q" to text.trim().takeIf { it.isNotEmpty() },
                "types" to types.takeIf { it.isNotEmpty() }?.joinToString(","),
                "before" to before,
                "owner" to owner,
            ),
    )

/** One report with its items and the fingerprints of the reader's last read. */
suspend fun ApiClient.getReport(id: String): DynamicReport =
    send(DynamicReportResponse.serializer(), "/dynamic-reports/$id").report

/** The report's page as the server serves it; the app loads it as a string, so the token never reaches the page. */
suspend fun ApiClient.getReportPage(id: String): String = sendRaw("/dynamic-reports/$id/page").data.decodeToString()

/**
 * Read up to [version], which the server also counts as one open. [blocks] are the page's block
 * fingerprints, kept for the change marks of the next read.
 */
suspend fun ApiClient.markReportRead(
    id: String,
    version: Int,
    blocks: List<String>? = null,
): DynamicReport =
    send(
        DynamicReportResponse.serializer(),
        "/dynamic-reports/$id/read",
        method = "POST",
        body =
            encode(
                JsonObject.serializer(),
                buildJsonObject {
                    put("version", version)
                    blocks?.let { list -> put("blocks", JsonArray(list.map(::JsonPrimitive))) }
                },
            ),
    ).report

/** One time the report was on screen on the phone: seconds, the version shown, how far down the page. */
suspend fun ApiClient.recordReportViewed(
    id: String,
    seconds: Int,
    version: Int?,
    progress: Double?,
) = sendNoContent(
    "/dynamic-reports/$id/viewed",
    "POST",
    body =
        encode(
            JsonObject.serializer(),
            buildJsonObject {
                put("seconds", seconds)
                put("device", "phone")
                version?.let { put("version", it) }
                progress?.let { put("progress", it) }
            },
        ),
)

/** A thumb on a votable topic: -1, 1, or 0 to clear it. */
suspend fun ApiClient.putReportVote(
    id: String,
    key: String,
    vote: Int,
): ReportItem =
    send(
        ReportItemResponse.serializer(),
        "/dynamic-reports/$id/items/${URLEncoder.encode(key, "UTF-8").replace("+", "%20")}",
        method = "PUT",
        body = encode(JsonObject.serializer(), buildJsonObject { put("vote", vote) }),
    ).item

suspend fun ApiClient.markReportUnread(id: String): DynamicReport = writeReport(id, "unread")

/** Every unread report of the caller's list, read without counting an open. */
suspend fun ApiClient.markAllReportsRead() = sendNoContent("/dynamic-reports/read-all", "POST")

/** Takes the report out of the inbox, or puts it back. */
suspend fun ApiClient.setReportArchived(
    id: String,
    archived: Boolean,
): DynamicReport = writeReport(id, if (archived) "archive" else "unarchive")

suspend fun ApiClient.deleteReport(id: String) = sendNoContent("/dynamic-reports/$id", "DELETE")

/** Gives the report and its open items to [target]. */
suspend fun ApiClient.transferReport(
    id: String,
    target: ReportTransferTarget,
): DynamicReport {
    val to =
        when (target) {
            is ReportTransferTarget.Session -> buildJsonObject { put("session_id", target.id) }
            ReportTransferTarget.NewSession -> buildJsonObject { put("new", true) }
            ReportTransferTarget.Nobody -> buildJsonObject { put("none", true) }
        }
    return send(
        DynamicReportResponse.serializer(),
        "/dynamic-reports/$id/transfer",
        method = "POST",
        body = encode(JsonObject.serializer(), buildJsonObject { put("to", to) }),
    ).report
}

private suspend fun ApiClient.writeReport(
    id: String,
    action: String,
): DynamicReport = send(DynamicReportResponse.serializer(), "/dynamic-reports/$id/$action", method = "POST").report
