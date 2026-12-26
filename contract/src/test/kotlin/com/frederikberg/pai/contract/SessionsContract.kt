package com.frederikberg.pai.contract

import kotlinx.serialization.KSerializer

/** The session list, a session row, and what an action on a session answers. */
object SessionsContract : ContractArea {
    override val file = "sessions"

    override val models: Map<String, KSerializer<*>> =
        mapOf(
            "ActivityCounts" to ActivityCounts.serializer(),
            "AnswerBlockerResponse" to AnswerBlockerResponse.serializer(),
            "Blocker" to Blocker.serializer(),
            "BlockerOption" to BlockerOption.serializer(),
            "CancelResponse" to CancelResponse.serializer(),
            "CloseResponse" to CloseResponse.serializer(),
            "DeleteResponse" to DeleteResponse.serializer(),
            "GuestCredit" to GuestCredit.serializer(),
            "GuestCreditShare" to GuestCreditShare.serializer(),
            "MoveToBackgroundResponse" to MoveToBackgroundResponse.serializer(),
            "ResumeResponse" to ResumeResponse.serializer(),
            "SetSessionModelResponse" to SetSessionModelResponse.serializer(),
            "SecretPrompt" to SecretPrompt.serializer(),
            "Session" to Session.serializer(),
            "SessionSearchResult" to SessionSearchRanking.serializer(),
            "WithdrawPendingResponse" to WithdrawPendingResponse.serializer(),
            "WithdrawnSend" to WithdrawnSend.serializer(),
        )

    override val enums: Map<String, Set<String>> =
        mapOf(
            "SessionStatus" to SessionStatus.known,
            "GuestCreditShare.state" to GuestCreditState.known,
            "SessionState" to SessionState.known,
            "TurnState" to TurnState.known,
            "DisplayState" to DisplayState.known,
            "BlockerKind" to BlockerKind.known,
            "SessionKind" to SessionKind.known,
            "SessionEngine" to SessionEngine.known,
            "CloseResponse.status" to CloseStatus.known,
            "ResumeResponse.status" to ResumeStatus.known,
            "DeleteResponse.status" to DeleteStatus.known,
            "AnswerBlockerResponse.status" to AnswerBlockerStatus.known,
            "MoveToBackgroundResponse.status" to BackgroundStatus.known,
            "SetSessionModelResponse.applied" to ModelSwitchApplied.known,
        )

    // The interface extends Session; only what it adds is the ranking's.
    override val addsToBase = setOf("SessionSearchResult")
}
