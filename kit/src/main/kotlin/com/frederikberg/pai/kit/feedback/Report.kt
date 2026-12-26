package com.frederikberg.pai.kit.feedback

import kotlinx.serialization.Serializable

/** A file of a report; its bytes are kept beside the report under [id]. */
@Serializable
data class ReportFile(
    val id: String,
    val name: String,
    val type: String,
    /** The picture of the app's own screen taken when the report was opened, which alone is not worth keeping. */
    val isScreen: Boolean = false,
)

/** A space a guest's report without a session can belong to. */
@Serializable
data class ReportSpace(
    val namespace: String,
    val name: String = "",
    val shared: Boolean = false,
)

/** One report, from the first letter typed to the moment the server has it; [id] stays the same through every try. */
@Serializable
data class Report(
    val id: String,
    val text: String = "",
    val files: List<ReportFile> = emptyList(),
    /** The session it was opened from, sent only while [includeSession]. */
    val sessionId: String? = null,
    val includeSession: Boolean = true,
    val namespace: String? = null,
    /** Appended to the words when it is sent: what the phone and the app are. */
    val sentAlong: String = "",
    /** The server's sentence when it turned the report down for good. */
    val refusal: String? = null,
    /** The choices, when the server asks which space the report belongs to. */
    val spaces: List<ReportSpace> = emptyList(),
) {
    /** Something the person wrote or added is in it. */
    val isWorthKeeping: Boolean get() = text.isNotBlank() || files.any { !it.isScreen }

    val canSend: Boolean get() = text.isNotBlank() || files.isNotEmpty()

    /** It waits for the person, not for the network. */
    val needsPerson: Boolean get() = refusal != null || spaces.isNotEmpty()

    val sentSessionId: String? get() = sessionId?.takeIf { includeSession }

    val sentText: String get() = listOf(text.trim(), sentAlong).filter { it.isNotEmpty() }.joinToString("\n\n")

    companion object {
        /** The server's limit on the files of one report. */
        const val MOST_FILES = 20
    }
}
