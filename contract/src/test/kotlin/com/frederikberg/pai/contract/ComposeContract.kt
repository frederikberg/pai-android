package com.frederikberg.pai.contract

import kotlinx.serialization.KSerializer

/** The composer: drafts, sending, and the choices a new session starts from. */
object ComposeContract : ContractArea {
    override val file = "compose"

    override val models: Map<String, KSerializer<*>> =
        mapOf(
            "ApiSessionCatalog" to ApiSessionCatalog.serializer(),
            "ApiSessionModelInfo" to ApiSessionModelInfo.serializer(),
            "Draft" to Draft.serializer(),
            "DraftAttachment" to DraftAttachment.serializer(),
            "DraftDiscardResult" to DraftDiscardResult.serializer(),
            "DraftSseEvent" to DraftSseEvent.serializer(),
            "DraftWriteResult" to DraftWriteResult.serializer(),
            "PendingSend" to PendingSend.serializer(),
            "PostMessageResponse" to PostMessageResponse.serializer(),
            "SessionModelInfo" to SessionModelInfo.serializer(),
            "SessionModelsResponse" to SessionModelsResponse.serializer(),
            "SessionType" to SessionType.serializer(),
            "SkillEntry" to SkillEntry.serializer(),
            "SkillListing" to SkillListing.serializer(),
        )

    override val enums: Map<String, Set<String>> =
        mapOf(
            "DraftAttachment.state" to DraftAttachmentState.known,
        )
}
