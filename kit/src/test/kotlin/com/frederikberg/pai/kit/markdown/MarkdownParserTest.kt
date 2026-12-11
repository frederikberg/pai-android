package com.frederikberg.pai.kit.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {
    private fun kinds(source: String) = MarkdownParser.parse(source).map { it::class.simpleName }

    @Test
    fun aReplyIsCutIntoTheBlocksItIsWrittenIn() {
        val source =
            """
            # Plan

            Some **bold** and `code`.

            - one
            - two
              continued

            > quoted

            ```kotlin
            val x = 1
            ```

            | a | b |
            |---|---|
            | 1 | 2 |

            ---
            """.trimIndent()

        assertEquals(listOf("Heading", "Paragraph", "ListBlock", "Quote", "Code", "Table", "Rule"), kinds(source))
        val list = MarkdownParser.parse(source)[2] as MarkdownBlock.ListBlock
        assertEquals(2, list.items.size)
    }

    @Test
    fun anUnmatchedDelimiterStaysTextAndSwallowsNothing() {
        val spans = InlineParser.parse("2 * 3 = 6 and **done**")
        assertEquals("2 * 3 = 6 and ", spans.first().text)
        assertTrue(spans.last().bold)
        assertEquals("done", spans.last().text)
    }

    @Test
    fun linksAndBareAddressesCarryTheirTarget() {
        val spans = InlineParser.parse("see [the docs](https://example.com/a) or https://example.org/b.")
        assertEquals(listOf("https://example.com/a", "https://example.org/b"), spans.mapNotNull { it.link })
        assertEquals(".", spans.last().text)
    }

    @Test
    fun aFileLineInsideCodeStaysText() {
        val text = "```\npai-file: /tmp/a.png\n```\npai-file: /tmp/b.png"
        val segments = FileMarkers.split(text)
        assertEquals(
            listOf(FileMarkers.Segment.File("/tmp/b.png")),
            segments.filterIsInstance<FileMarkers.Segment.File>(),
        )
    }
}
