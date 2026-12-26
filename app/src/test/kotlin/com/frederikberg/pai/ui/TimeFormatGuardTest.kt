package com.frederikberg.pai.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * A time or a date a person reads is written by `ui/kit/PaiTime.kt` and nowhere else, so that every screen says it the
 * same way and follows the phone's 12 or 24 hour setting. Code without a `Context` is handed the words
 * (`kit/time/ClockWords`). The wire's own timestamps (`yyyy-MM-dd'T'…`) and the names of
 * files (`yyyy-MM-dd-HH-mm…`) are not for people.
 */
class TimeFormatGuardTest {
    private val roots = listOf(File("src/main/kotlin"), File("../kit/src/main/kotlin"))

    @Test
    fun `nothing formats a date or a time of day outside the shared helper`() {
        val files = roots.flatMap { root -> root.walk().filter { it.extension == "kt" }.toList() }
        assertTrue("no sources", files.any { it.name == "PaiTime.kt" } && files.any { it.name == "AlarmTime.kt" })

        val offending =
            files
                .filterNot { it.name == "PaiTime.kt" }
                .flatMap { file ->
                    val code =
                        file
                            .readLines()
                            .filterNot { it.trim().startsWith("*") || it.trim().startsWith("//") }
                            .joinToString("\n")
                    FORMATTERS.findAll(code).map { "${file.name}: ${it.value}" }.toList()
                }

        assertEquals("use PaiTime", emptyList<String>(), offending)
    }

    private companion object {
        val FORMATTERS =
            Regex(
                """ofPattern\((?!\s*"yyyy-MM-dd(?:'T'|-HH-mm))|\bofLocalized\w+""" +
                    """|\bSimpleDateFormat\b|\bDateUtils\b""" +
                    """|getBestDateTimePattern|\bDateFormat\.get\w+|getDisplayName\(\s*(java\.time\.format\.)?TextStyle""",
            )
    }
}
