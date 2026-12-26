package com.frederikberg.pai.contract

import kotlinx.serialization.KSerializer

/** The composer: drafts, sending, and the choices a new session starts from. */
object ComposeContract : ContractArea {
    override val file = "compose"

    override val models: Map<String, KSerializer<*>> =
        mapOf(
            "ApiSessionCatalog" to ApiSessionCatalog.serializer(),
            "ApiSessionGroup" to ApiSessionGroup.serializer(),
            "ApiSessionModelInfo" to ApiSessionModelInfo.serializer(),
            "BrowseResult" to BrowseResult.serializer(),
            "ClaudeAuth" to ClaudeAuth.serializer(),
            "ClaudeLogin" to ClaudeLogin.serializer(),
            "Draft" to Draft.serializer(),
            "DraftAttachment" to DraftAttachment.serializer(),
            "DraftDiscardResult" to DraftDiscardResult.serializer(),
            "DraftSseEvent" to DraftSseEvent.serializer(),
            "DraftWriteResult" to DraftWriteResult.serializer(),
            "FolderFavorite" to FolderFavorite.serializer(),
            "ImageText" to ImageText.serializer(),
            "MistralOffer" to MistralOffer.serializer(),
            "PendingSend" to PendingSend.serializer(),
            "PostMessageResponse" to PostMessageResponse.serializer(),
            "SessionModelGroup" to SessionModelGroup.serializer(),
            "SessionModelInfo" to SessionModelInfo.serializer(),
            "SessionModelsResponse" to SessionModelsResponse.serializer(),
            "SessionType" to SessionType.serializer(),
            "SkillEntry" to SkillEntry.serializer(),
            "SkillListing" to SkillListing.serializer(),
            "VibeAccount" to VibeAccount.serializer(),
        )

    override val enums: Map<String, Set<String>> =
        mapOf(
            "ClaudeLoginState" to ClaudeLoginState.known,
            "CredentialHealth" to CredentialHealth.known,
            "DraftAttachment.state" to DraftAttachmentState.known,
            "DraftAttachment.read_as" to ReadAs.known,
            "DraftAttachment.text_state" to TextState.known,
            "ImageText.state" to ImageTextState.known,
            "MistralOfferReason" to MistralOfferReason.known,
            "SessionBilling" to SessionBilling.known,
        )

    // `start` is what the server judges of the person's start model; its declaration is not in the vendored copy yet.
    override val undeclared: Map<String, Set<String>> = mapOf("SessionModelsResponse" to setOf("start"))
}
