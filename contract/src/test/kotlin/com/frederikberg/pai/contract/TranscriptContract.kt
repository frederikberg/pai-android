package com.frederikberg.pai.contract

import kotlinx.serialization.KSerializer

/** One session's transcript: its messages and the events of its stream. */
object TranscriptContract : ContractArea {
    override val file = "transcript"

    override val models: Map<String, KSerializer<*>> =
        mapOf(
            "ArcSseEvent" to ArcSseEvent.serializer(),
            "BashEditDiff" to BashEditDiff.serializer(),
            "BashEditDiffFile" to BashEditDiffFile.serializer(),
            "BashEditDiffHunk" to BashEditDiffHunk.serializer(),
            "ForkResponse" to ForkResponse.serializer(),
            "HookSummary" to HookSummary.serializer(),
            "Message" to Message.serializer(),
            "MessageFindResult" to MessageFindResult.serializer(),
            "SseBatchEvent" to SseBatchEvent.serializer(),
            "SseInitEvent" to SseInitEvent.serializer(),
            "SseProcessingEvent" to SseProcessingEvent.serializer(),
            "SseStatusEvent" to SseStatusEvent.serializer(),
            "TokenUsage" to TokenUsage.serializer(),
            "ToolCall" to ToolCall.serializer(),
            "ToolResult" to ToolResult.serializer(),
        )

    override val enums: Map<String, Set<String>> =
        mapOf(
            "Message.type" to MessageType.known,
            "VoiceTakeState" to VoiceTakeState.known,
        )
}
