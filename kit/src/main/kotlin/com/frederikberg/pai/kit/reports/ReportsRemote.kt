package com.frederikberg.pai.kit.reports

import com.frederikberg.pai.contract.DynamicReport
import com.frederikberg.pai.contract.DynamicReportsResponse
import com.frederikberg.pai.kit.api.ReportTransferTarget
import com.frederikberg.pai.kit.api.deleteReport
import com.frederikberg.pai.kit.api.listReports
import com.frederikberg.pai.kit.api.markAllReportsRead
import com.frederikberg.pai.kit.api.markReportRead
import com.frederikberg.pai.kit.api.markReportUnread
import com.frederikberg.pai.kit.api.setReportArchived
import com.frederikberg.pai.kit.api.transferReport
import com.frederikberg.pai.kit.net.ApiClient

/** The server calls the list needs, as an interface so a test can answer them. */
interface ReportsRemote {
    suspend fun list(
        query: ReportListQuery,
        before: String?,
    ): DynamicReportsResponse

    suspend fun markRead(report: DynamicReport): DynamicReport

    suspend fun markUnread(id: String): DynamicReport

    suspend fun markAllRead()

    suspend fun setArchived(
        id: String,
        archived: Boolean,
    ): DynamicReport

    suspend fun delete(id: String)

    suspend fun transfer(
        id: String,
        target: ReportTransferTarget,
    ): DynamicReport
}

class ApiReportsRemote(
    private val api: ApiClient,
) : ReportsRemote {
    override suspend fun list(
        query: ReportListQuery,
        before: String?,
    ) = api.listReports(query.view.wire, query.types, query.text, before)

    override suspend fun markRead(report: DynamicReport) = api.markReportRead(report.id, report.version)

    override suspend fun markUnread(id: String) = api.markReportUnread(id)

    override suspend fun markAllRead() = api.markAllReportsRead()

    override suspend fun setArchived(
        id: String,
        archived: Boolean,
    ) = api.setReportArchived(id, archived)

    override suspend fun delete(id: String) = api.deleteReport(id)

    override suspend fun transfer(
        id: String,
        target: ReportTransferTarget,
    ) = api.transferReport(id, target)
}
