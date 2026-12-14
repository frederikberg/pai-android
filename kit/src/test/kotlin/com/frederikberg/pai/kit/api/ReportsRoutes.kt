package com.frederikberg.pai.kit.api

import com.frederikberg.pai.kit.net.ApiClient

/** The Reports app. */
object ReportsRoutes : RouteArea {
    override val calls: Map<String, suspend ApiClient.() -> Unit> =
        mapOf(
            "listReports" to { listReports("inbox", listOf("pai"), "tomato", "2026-11-20T09:00:00+00:00") },
            "markReportRead" to { markReportRead("r1", 2) },
            "markReportUnread" to { markReportUnread("r1") },
            "markAllReportsRead" to { markAllReportsRead() },
            "setReportArchived" to { setReportArchived("r1", true) },
            "setReportUnarchived" to { setReportArchived("r1", false) },
            "deleteReport" to { deleteReport("r1") },
            "transferReport" to { transferReport("r1", ReportTransferTarget.NewSession) },
        )
}
