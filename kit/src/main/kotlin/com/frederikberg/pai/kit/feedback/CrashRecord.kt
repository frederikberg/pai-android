package com.frederikberg.pai.kit.feedback

import com.frederikberg.pai.contract.ContractJson
import kotlinx.serialization.Serializable
import java.io.File

/**
 * What the app noted about a crash: where it failed, never what it held. An exception's message can quote what was
 * typed or what the server answered, so only class names and stack frames are kept.
 */
@Serializable
data class CrashRecord(
    val exception: String,
    val stack: String,
    val version: String,
    val screen: String?,
    /** UTC, ISO 8601. */
    val at: String,
    /** The person was asked once whether to send it. */
    val offered: Boolean = false,
) {
    val firstLine: String get() = listOfNotNull(exception.substringAfterLast('.'), screen).joinToString(" · ")

    /** The whole note as it is shown and sent. */
    fun text(): String =
        buildString {
            appendLine("Time: $at")
            appendLine("App: $version")
            appendLine("Screen: ${screen ?: "unknown"}")
            appendLine()
            append(stack)
        }

    companion object {
        fun of(
            error: Throwable,
            version: String,
            screen: String?,
            at: String,
        ): CrashRecord {
            val stack =
                generateSequence(error) { it.cause }
                    .take(CAUSES)
                    .mapIndexed { index, cause ->
                        val head = (if (index == 0) "" else "Caused by: ") + cause.javaClass.name
                        (listOf(head) + cause.stackTrace.take(FRAMES).map { "    at $it" }).joinToString("\n")
                    }.joinToString("\n")
            return CrashRecord(error.javaClass.name, stack, version, screen, at)
        }

        private const val CAUSES = 5
        private const val FRAMES = 30
    }
}

/** The last crash, in one file: written while the process dies, so without anything that needs the app to work. */
class CrashFile(
    private val file: File,
) {
    fun read(): CrashRecord? =
        runCatching { ContractJson.decodeFromString(CrashRecord.serializer(), file.readText()) }.getOrNull()

    fun write(record: CrashRecord) {
        file.parentFile?.mkdirs()
        file.writeText(ContractJson.encodeToString(CrashRecord.serializer(), record))
    }

    fun markOffered() {
        read()?.let { write(it.copy(offered = true)) }
    }
}
