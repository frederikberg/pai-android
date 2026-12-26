package com.frederikberg.pai.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.frederikberg.pai.R

private val WEIGHTS = listOf(400, 500, 600, 700)

/** Google Sans Flex drawn for [opticalSize]: the letters of a title are cut finer than those of a caption. */
private fun flex(opticalSize: Float) =
    FontFamily(
        WEIGHTS.map { weight ->
            Font(
                R.font.google_sans_flex,
                FontWeight(weight),
                variationSettings =
                    FontVariation.Settings(
                        FontVariation.weight(weight),
                        FontVariation.Setting("opsz", opticalSize),
                    ),
            )
        },
    )

private val code =
    FontFamily(
        listOf(400, 600).map { weight ->
            Font(
                R.font.google_sans_code,
                FontWeight(weight),
                variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
            )
        },
    )

private val small = flex(12f)
private val text = flex(15f)
private val large = flex(24f)

/**
 * The type of the app. [display] stops growing at 1.25 times its size, so a first screen's title keeps to a line or
 * two; everything else follows the person's text size.
 *
 * Every style divides words by the rules of the app's own language, English. What a person or PAI wrote is German most
 * of the time and is drawn in the style's [written] form; under the other language's rules the hyphen lands in the wrong
 * place ("Notificati-ons", "Geburt-stage"), and so it does under those of the phone's first language, which the system
 * takes when a style names none. Not hyphenating at all is no way out: a word wider than its line is then cut wherever
 * the line ends.
 */
@Immutable
class PaiTypeStyles(
    density: Density,
) {
    /** The title of a first screen, the greeting. */
    val display =
        style(large, 32.sp, 38.sp, 600).copy(
            fontSize = density.capped(DISPLAY_SIZE),
            lineHeight = density.capped(DISPLAY_LINE),
            letterSpacing = (-0.01).em,
        )

    /** The one title inside a sheet or a card that is not the bar's. */
    val headline = style(large, 24.sp, 30.sp, 600).copy(letterSpacing = (-0.2).sp)

    /** A pushed screen's bar, a sheet's title, a question. */
    val title = style(large, 20.sp, 26.sp, 600)

    /** A row's first line. */
    val row = style(text, 16.sp, 22.sp, 500)

    /** Answers, messages, descriptions, fields. */
    val body = style(text, 16.sp, 24.sp, 400)

    /** Second lines. */
    val body2 = style(text, 14.sp, 20.sp, 400)

    /** Section names. */
    val label = style(text, 14.sp, 20.sp, 600)
    val button = style(text, 15.sp, 20.sp, 600)
    val chip = style(text, 13.sp, 18.sp, 600)

    /** Times, counts, navigation labels. */
    val meta = style(small, 12.sp, 16.sp, 500)

    /** The capitals over a question card, and nowhere else. */
    val over = style(small, 12.sp, 16.sp, 600).copy(letterSpacing = 0.6.sp)

    /** Code, tool output, file paths. Never hyphenated. */
    val mono = TextStyle(fontFamily = code, fontSize = 13.sp, lineHeight = 19.sp, fontWeight = FontWeight.Normal)

    private fun style(
        family: FontFamily,
        size: TextUnit,
        line: TextUnit,
        weight: Int,
    ) = TextStyle(
        fontFamily = family,
        fontSize = size,
        lineHeight = line,
        fontWeight = FontWeight(weight),
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        hyphens = Hyphens.Auto,
        lineBreak = LineBreak.Paragraph,
        localeList = OWN_WORDS,
    )

    private companion object {
        const val DISPLAY_SIZE = 32
        const val DISPLAY_LINE = 38
        const val DISPLAY_MAX_SCALE = 1.25f
        val OWN_WORDS = LocaleList("en-US")

        fun Density.capped(size: Int): TextUnit = (size * fontScale.coerceAtMost(DISPLAY_MAX_SCALE)).dp.toSp()
    }
}

/** The language [written] divides by, for a span of such words inside a line of the app's own. */
internal val WRITTEN_WORDS = LocaleList("de")

/** This style for words that are not the app's own: a message, a title, a name, whatever stands in a field. */
val TextStyle.written: TextStyle get() = copy(localeList = WRITTEN_WORDS)

/** The same styles under Material's names, for stock components and for screens written against them. */
internal fun PaiTypeStyles.material(): Typography =
    Typography(
        displayLarge = display,
        displayMedium = display,
        displaySmall = display,
        headlineLarge = display,
        headlineMedium = headline,
        headlineSmall = headline,
        titleLarge = title,
        titleMedium = row,
        titleSmall = label,
        bodyLarge = body,
        bodyMedium = body2,
        bodySmall = meta,
        labelLarge = button,
        labelMedium = meta,
        labelSmall = meta,
    )

val LocalPaiType = staticCompositionLocalOf { PaiTypeStyles(Density(1f)) }

/** The type styles of the theme in use: `PaiType.row`. */
object PaiType {
    private val current: PaiTypeStyles
        @Composable
        @ReadOnlyComposable
        get() = LocalPaiType.current

    val display
        @Composable @ReadOnlyComposable
        get() = current.display
    val headline
        @Composable @ReadOnlyComposable
        get() = current.headline
    val title
        @Composable @ReadOnlyComposable
        get() = current.title
    val row
        @Composable @ReadOnlyComposable
        get() = current.row
    val body
        @Composable @ReadOnlyComposable
        get() = current.body
    val body2
        @Composable @ReadOnlyComposable
        get() = current.body2
    val label
        @Composable @ReadOnlyComposable
        get() = current.label
    val button
        @Composable @ReadOnlyComposable
        get() = current.button
    val chip
        @Composable @ReadOnlyComposable
        get() = current.chip
    val meta
        @Composable @ReadOnlyComposable
        get() = current.meta
    val over
        @Composable @ReadOnlyComposable
        get() = current.over
    val mono
        @Composable @ReadOnlyComposable
        get() = current.mono
}
