package com.frederikberg.pai.kit.regex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Android compiles a pattern with ICU, not with the JVM's engine, and ICU refuses what the JVM lets
 * through. A bare `}` is the one that has crashed the app: every JVM test passed while the pattern
 * threw on a phone. ICU cannot run on the JVM, so this reads every `Regex("…")` in the app's sources
 * and checks the literal against the rules ICU applies.
 */
class AndroidRegexTest {
    @Test
    fun aBareClosingBraceIsRefused() {
        // The decision title pattern as it was when it crashed every session on a phone.
        val crashed = """\s*\{(?:#[^}\s]+|blocks)}\s*"""

        assertEquals(listOf("a } that closes no quantifier, at index 24"), IcuRules.problems(crashed))
    }

    @Test
    fun aBareOpeningBraceIsRefused() {
        assertEquals(1, IcuRules.problems("""a{b""").size)
    }

    @Test
    fun whatIcuAcceptsPasses() {
        listOf(
            """\s*\{(?:#[^}\s]+|blocks)\}\s*""",
            """^ {0,3}(#{1,6})[ \t]+(.*?)$""",
            """a{2}b{2,}c{2,5}?""",
            """[{}]""",
            """\p{L}+\x{1F4CE}""",
            """\Q{}\E""",
            """(?<name>\d+)""",
        ).forEach { assertEquals(it, emptyList<String>(), IcuRules.problems(it)) }
    }

    @Test
    fun theLiteralsOfAKotlinSourceAreReadAsTheCompilerReadsThem() {
        val source =
            "val a = Regex(\"\\\\s+\\\\{x}\")\n" +
                "val b = Regex(\"\"\"\\{y}\"\"\", RegexOption.IGNORE_CASE)\n" +
                "val c = Regex(\"^\${Regex.escape(key)}: (.*)\$\")\n" +
                "val d = Regex(pattern)\n"

        val found = RegexLiterals.of(source)

        assertEquals(listOf("""\s+\{x}""", """\{y}""", "^x: (.*)$"), found.literals)
        assertEquals(1, found.computed)
    }

    @Test
    fun everyPatternOfTheAppIsOneIcuAccepts() {
        val scanned = sourceFiles().map { it to RegexLiterals.of(it.readText()) }
        val patterns = scanned.sumOf { (_, found) -> found.literals.size }
        assertTrue("the scan finds the app's patterns ($patterns)", patterns > 20)

        val failures =
            scanned.flatMap { (file, found) ->
                found.literals.flatMap { pattern -> IcuRules.problems(pattern).map { "${file.name}: $pattern: $it" } } +
                    List(found.computed) { "${file.name}: a pattern that is not a string literal cannot be checked" }
            }

        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    /** The Kotlin sources that ship: every module's main and debug source sets, relative to the module under test. */
    private fun sourceFiles(): List<File> =
        listOf("contract", "kit", "app").flatMap { module ->
            listOf("main", "debug").flatMap { set ->
                File("../$module/src/$set").walkTopDown().filter { it.extension == "kt" }.toList()
            }
        }
}

/** The rules of ICU's pattern syntax that the JVM's engine does not enforce. */
object IcuRules {
    private val quantifier = Regex("""\{\d+(,\d*)?}""")

    /** What ICU would refuse in [pattern], each with the index it names. */
    fun problems(pattern: String): List<String> {
        val problems = mutableListOf<String>()
        var classDepth = 0
        var i = 0
        while (i < pattern.length) {
            when (val c = pattern[i]) {
                '\\' -> i = afterEscape(pattern, i)
                '[' -> {
                    classDepth++
                    i++
                }
                ']' -> {
                    if (classDepth > 0) classDepth--
                    i++
                }
                '{' ->
                    if (classDepth == 0) {
                        val quantified = quantifier.matchAt(pattern, i)
                        if (quantified == null) problems += "a { that opens no quantifier, at index $i"
                        i = quantified?.range?.last?.plus(1) ?: (i + 1)
                    } else {
                        i++
                    }
                '}' -> {
                    if (classDepth == 0) problems += "a } that closes no quantifier, at index $i"
                    i++
                }
                else -> i += if (c.isHighSurrogate()) 2 else 1
            }
        }
        return problems
    }

    /** The index after the escape starting at [at]: `\p{…}`, `\x{…}` and `\N{…}` carry a braced name, `\Q…\E` quotes. */
    private fun afterEscape(
        pattern: String,
        at: Int,
    ): Int {
        val next = pattern.getOrNull(at + 1) ?: return at + 1
        return when {
            next == 'Q' -> pattern.indexOf("\\E", at + 2).let { if (it < 0) pattern.length else it + 2 }
            next in "pPxN" && pattern.getOrNull(at + 2) == '{' ->
                pattern.indexOf('}', at + 3).let { if (it < 0) pattern.length else it + 1 }
            else -> at + 2
        }
    }
}

/** The pattern literals of a Kotlin source: the first argument of every `Regex(`. */
object RegexLiterals {
    class Found(
        val literals: List<String>,
        /** Calls whose pattern is not a string literal and so cannot be read here. */
        val computed: Int,
    )

    fun of(source: String): Found {
        val literals = mutableListOf<String>()
        var computed = 0
        var from = 0
        while (true) {
            val call = source.indexOf("Regex(", from)
            if (call < 0) break
            from = call + "Regex(".length
            if (call > 0 && (source[call - 1].isLetterOrDigit() || source[call - 1] == '.')) continue
            var start = from
            while (source[start].isWhitespace()) start++
            when {
                source.startsWith("\"\"\"", start) -> {
                    val end = source.indexOf("\"\"\"", start + 3)
                    literals += template(source.substring(start + 3, end), raw = true)
                    from = end + 3
                }
                source.startsWith("\"", start) -> {
                    val end = closingQuote(source, start + 1)
                    literals += template(source.substring(start + 1, end), raw = false)
                    from = end + 1
                }
                else -> computed++
            }
        }
        return Found(literals, computed)
    }

    private fun closingQuote(
        source: String,
        from: Int,
    ): Int {
        var i = from
        while (source[i] != '"') i += if (source[i] == '\\') 2 else 1
        return i
    }

    /** The text of a literal as the compiler builds it, each `$` template standing for one letter. */
    private fun template(
        body: String,
        raw: Boolean,
    ): String {
        val out = StringBuilder()
        var i = 0
        while (i < body.length) {
            val c = body[i]
            when {
                c == '\\' && !raw -> {
                    val (text, length) = escape(body, i)
                    out.append(text)
                    i += length
                }
                c == '$' && body.getOrNull(i + 1) == '{' -> {
                    var depth = 0
                    var j = i + 1
                    do {
                        if (body[j] == '{') depth++
                        if (body[j] == '}') depth--
                        j++
                    } while (depth > 0)
                    out.append('x')
                    i = j
                }
                c == '$' && body.getOrNull(i + 1)?.let { it.isLetter() || it == '_' } == true -> {
                    var j = i + 1
                    while (j < body.length && (body[j].isLetterOrDigit() || body[j] == '_')) j++
                    out.append('x')
                    i = j
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        return out.toString()
    }

    private fun escape(
        body: String,
        at: Int,
    ): Pair<String, Int> =
        when (val c = body[at + 1]) {
            'n' -> "\n" to 2
            't' -> "\t" to 2
            'r' -> "\r" to 2
            'b' -> "\b" to 2
            'u' ->
                body
                    .substring(at + 2, at + 6)
                    .toInt(16)
                    .toChar()
                    .toString() to 6
            else -> c.toString() to 2
        }
}
