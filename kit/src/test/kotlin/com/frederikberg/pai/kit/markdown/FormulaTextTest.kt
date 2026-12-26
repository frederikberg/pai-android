package com.frederikberg.pai.kit.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormulaTextTest {
    @Test
    fun aSumOrAConversionReadsAsALine() {
        assertEquals("g = 2 · 23\u202Fkg", FormulaText.of("""g = 2 \cdot 23\,\text{kg}"""))
        assertEquals("K = 2 · (59,90 + 5,20)", FormulaText.of("""K=2 \cdot \left(59{,}90 + 5{,}20\right)"""))
        assertEquals("180°C", FormulaText.of("""180^\circ C"""))
        assertEquals("x² + y₁₂", FormulaText.of("""x^2 + y_{12}"""))
    }

    @Test
    fun whatBelongsTogetherStaysTogetherInALine() {
        assertEquals("(a + b)/2", FormulaText.of("""\frac{a + b}{2}"""))
        assertEquals("√(x + 1)", FormulaText.of("""\sqrt{x + 1}"""))
        assertEquals("2^(a/b)", FormulaText.of("""2^{\frac{a}{b}}"""))
    }

    @Test
    fun whatALineCannotSayIsLeftToTheCaller() {
        listOf(
            """\begin{pmatrix} 1 & 2 \end{pmatrix}""",
            """\sqrt[3]{x}""",
            """\frac{1}{2""",
            """\unknown{x}""",
            """a } b""",
            "",
        ).forEach { assertNull(it, FormulaText.of(it)) }
    }

    @Test
    fun aFormulaInAnAnswerLosesItsSignsAndAPriceKeepsThem() {
        fun spans(text: String) =
            InlineParser.parse(text).filter { it.code } to InlineParser.parse(text).joinToString("") { it.text }

        assertEquals(emptyList<Span>() to "Also 2 · 3 Stück.", spans("""Also ${'$'}2 \cdot 3${'$'} Stück."""))
        assertEquals(emptyList<Span>() to "5$ oder 6$", spans("5$ oder 6$"))
        val raw = """${'$'}\unknown{x}${'$'}"""
        assertEquals(listOf(Span(raw, code = true)) to raw, spans(raw))
    }
}
