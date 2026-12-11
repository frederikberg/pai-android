package com.frederikberg.pai.contract

import kotlinx.serialization.KSerializer

/** Open items and decisions, and a session's subagents. */
object OpenItemsContract : ContractArea {
    override val file = "openitems"

    override val models: Map<String, KSerializer<*>> =
        mapOf(
            "DecisionMovedTo" to DecisionMovedTo.serializer(),
            "OpenItem" to OpenItem.serializer(),
            "OpenItemCounts" to OpenItemCounts.serializer(),
            "OpenItemOwner" to OpenItemOwner.serializer(),
            "OpenItemReport" to OpenItemReport.serializer(),
            "OpenItemsResponse" to OpenItemsResponse.serializer(),
            "SubagentControls" to SubagentControls.serializer(),
            "SubagentControlsResponse" to SubagentControlsResponse.serializer(),
            "SubagentNudge" to SubagentNudge.serializer(),
        )

    override val enums: Map<String, Set<String>> =
        mapOf(
            "OpenItemKind" to OpenItemKind.known,
            "OpenItemState" to OpenItemState.known,
            "OpenItemOwner.kind" to OpenItemOwnerKind.known,
            "SubagentControls.agent_state" to SubagentAgentState.known,
            "SubagentMessageLands" to SubagentMessageLands.known,
            "SubagentNudge.kind" to SubagentNudgeKind.known,
            "SubagentNudgeState" to SubagentNudgeState.known,
        )
}
