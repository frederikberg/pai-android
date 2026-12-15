package com.frederikberg.pai.kit.api

import com.frederikberg.pai.kit.net.ApiClient

/** The Reports app. */
object ReportsRoutes : RouteArea {
    override val calls: Map<String, suspend ApiClient.() -> Unit> =
        mapOf(
            "listReports" to { listReports("inbox", listOf("pai"), "tomato", "2026-11-20T09:00:00+00:00") },
            "getReport" to { getReport("r1") },
            "getReportPage" to { getReportPage("r1") },
            "markReportRead" to { markReportRead("r1", 2, listOf("a1")) },
            "recordReportViewed" to { recordReportViewed("r1", 12, 2, 0.5) },
            "putReportVote" to { putReportVote("r1", "topic-1", 1) },
            "markReportUnread" to { markReportUnread("r1") },
            "markAllReportsRead" to { markAllReportsRead() },
            "setReportArchived" to { setReportArchived("r1", true) },
            "setReportUnarchived" to { setReportArchived("r1", false) },
            "deleteReport" to { deleteReport("r1") },
            "transferReport" to { transferReport("r1", ReportTransferTarget.NewSession) },
        )
}
