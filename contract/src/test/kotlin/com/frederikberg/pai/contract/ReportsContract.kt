package com.frederikberg.pai.contract

import kotlinx.serialization.KSerializer

/** The Reports app. */
object ReportsContract : ContractArea {
    override val file = "reports"

    override val models: Map<String, KSerializer<*>> =
        mapOf(
            "DynamicReport" to DynamicReport.serializer(),
            "DynamicReport.decisions" to ReportDecisionCount.serializer(),
            "DynamicReport.open_items" to ReportOpenItems.serializer(),
            "ReportFacets" to ReportFacets.serializer(),
            "ReportFacets.kinds" to ReportKindFacets.serializer(),
            "ReportFacets.families" to ReportFamilyFacet.serializer(),
            "ReportItem" to ReportItem.serializer(),
        )

    override val enums: Map<String, Set<String>> =
        mapOf(
            "DynamicReportFormat" to DynamicReportFormat.known,
            "DynamicReportKind" to DynamicReportKind.known,
            "ReportItemKind" to ReportItemKind.known,
        )
}
