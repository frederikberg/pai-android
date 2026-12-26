package com.frederikberg.pai.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * What makes a screen fall out of the app's look, or makes the keyboard cover a field, is not written at all: the
 * shared parts in `ui/kit` have the filled field, the icons and the keyboard's room.
 *
 * `src/test/resources/old-look/<package>.txt` names the files of a package that were written before the shared parts
 * and still hold such a thing, one per line. A file leaves the list with the thing; no file joins it.
 */
class LookGuardTest {
    private val sources = File("src/main/kotlin/com/frederikberg/pai")
    private val files = sources.walk().filter { it.extension == "kt" }.toList()
    private val listed =
        File("src/test/resources/old-look")
            .listFiles()
            .orEmpty()
            .flatMap { it.readLines() }
            .filter { it.isNotBlank() }
            .toSet()

    private fun found(): Map<String, List<String>> =
        files
            .associate { file ->
                val code = file.readLines().filterNot { it.trim().startsWith("*") || it.trim().startsWith("//") }
                file.relativeTo(sources).path to
                    FORBIDDEN.filter { (what, _) -> code.any(what::containsMatchIn) }.map { it.second }
            }.filter { (path, what) -> what.isNotEmpty() && path !in ALLOWED }

    @Test
    fun `no screen brings its own outlined box, stock icon, endless motion or keyboard room`() {
        assertTrue("no sources under ${sources.absolutePath}", files.any { it.name == "MainActivity.kt" })

        val offending = found().filterKeys { it !in listed }

        assertEquals("use the shared parts of ui/kit", emptyMap<String, List<String>>(), offending)
    }

    @Test
    fun `a file that no longer needs it is off the list`() {
        assertEquals("delete these lines from src/test/resources/old-look", emptySet<String>(), listed - found().keys)
    }

    private companion object {
        /** The parts that hold the keyboard's room or follow it, and what screens without them use. */
        val ALLOWED =
            setOf(
                "ui/kit/PaiScaffold.kt",
                "ui/kit/PaiSheet.kt",
                "ui/kit/PaiField.kt",
                "ui/kit/PaiTimeInput.kt",
                "ui/AboveKeyboard.kt",
            )

        val FORBIDDEN =
            listOf(
                Regex("""\bOutlined(TextField|Button|Card|IconButton)\b""") to "an outlined box",
                Regex("""\b(Assist|Filter|Input|Suggestion)Chip\(""") to "a stock chip, which is outlined",
                Regex("""\bSegmentedButton""") to "a segmented row, which does not wrap",
                Regex("""\bmaterial\.icons\b""") to "a stock icon",
                Regex("""\b(rememberInfiniteTransition|infiniteRepeatable)\b""") to "a motion without an end",
                Regex("""\b(Circular|Linear)(Wavy)?ProgressIndicator\(\s*\)""") to "a spinner without an end",
                Regex("""\bimePadding\(|\bWindowInsets\.ime\b""") to "keyboard room of its own",
                Regex("""\bdynamic(Light|Dark)ColorScheme\b""") to "the wallpaper's colours",
            )
    }
}
