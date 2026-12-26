package com.frederikberg.pai.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * One colour with a meaning, in the three strengths a screen needs: [solid] for a fill, a ring or a dot,
 * [text] for words and icons on the background or on [container], and [container] as the pale fill behind them.
 */
@Immutable
data class PaiHueColors(
    val solid: Color,
    val text: Color,
    val container: Color,
)

/** The hues of the app: what a chip, an icon square or a notice is coloured by. */
enum class PaiHue { Blue, Red, Amber, Green, Sky, Rose, Violet, Teal, Indigo, Fuchsia, Grey }

/**
 * Every colour of the app, once per mode. They come from the server's web app, so the clients read as one
 * product; the phone's wallpaper palette is not used. A pairing of text and fill that is not one of a hue's own
 * is measured (at least 4.5 to 1) before it is used.
 */
@Immutable
data class PaiTokens(
    val isDark: Boolean,
    /** Every screen's background. */
    val bg: Color,
    /** Cards, grouped lists, the navigation bar, sheets. */
    val card: Color,
    /** Fields, chips, soft buttons, groups inside a sheet, code. */
    val field: Color,
    /** A pressed field, the track of a switch that is off. */
    val fieldHigh: Color,
    val on: Color,
    /** Second lines and the icons of rows. */
    val on2: Color,
    /** Times, counts, placeholders. */
    val on3: Color,
    /** The line between two rows. */
    val hairline: Color,
    /** A sheet's handle and the dot of a closed session; never text. */
    val outline: Color,
    val accent: Color,
    val onAccent: Color,
    /** Links and text buttons. */
    val accentText: Color,
    val accentContainer: Color,
    val onAccentContainer: Color,
    /** The assistant's spark, and nothing else. */
    val assistant: Color,
    val scrim: Color,
    val red: PaiHueColors,
    val amber: PaiHueColors,
    val sky: PaiHueColors,
    val green: PaiHueColors,
    val rose: PaiHueColors,
    val violet: PaiHueColors,
    val teal: PaiHueColors,
    val indigo: PaiHueColors,
    val fuchsia: PaiHueColors,
) {
    val blue: PaiHueColors get() = PaiHueColors(accent, accentText, accentContainer)
    val grey: PaiHueColors get() = PaiHueColors(on3, on2, this.field)

    fun hue(hue: PaiHue): PaiHueColors =
        when (hue) {
            PaiHue.Blue -> blue
            PaiHue.Red -> red
            PaiHue.Amber -> amber
            PaiHue.Green -> green
            PaiHue.Sky -> sky
            PaiHue.Rose -> rose
            PaiHue.Violet -> violet
            PaiHue.Teal -> teal
            PaiHue.Indigo -> indigo
            PaiHue.Fuchsia -> fuchsia
            PaiHue.Grey -> grey
        }

    companion object {
        private fun hue(
            solid: Long,
            text: Long,
            container: Long,
        ) = PaiHueColors(Color(solid), Color(text), Color(container))

        val Light =
            PaiTokens(
                isDark = false,
                bg = Color(0xFFF5F7FB),
                card = Color(0xFFFFFFFF),
                field = Color(0xFFE9EEF6),
                fieldHigh = Color(0xFFDDE5F0),
                on = Color(0xFF0F172A),
                on2 = Color(0xFF475569),
                on3 = Color(0xFF5B6B82),
                hairline = Color(0xFFE2E8F0),
                outline = Color(0xFFC3CEDC),
                accent = Color(0xFF2563EB),
                onAccent = Color(0xFFFFFFFF),
                accentText = Color(0xFF1D4ED8),
                accentContainer = Color(0xFFDBEAFE),
                onAccentContainer = Color(0xFF1E3A8A),
                assistant = Color(0xFF7C3AED),
                scrim = Color(0x610F172A),
                red = hue(0xFFDC2626, 0xFFB91C1C, 0xFFFEE2E2),
                amber = hue(0xFFF59E0B, 0xFFA14A08, 0xFFFEF3C7),
                sky = hue(0xFF0EA5E9, 0xFF0369A1, 0xFFE0F2FE),
                green = hue(0xFF16A34A, 0xFF15803D, 0xFFDCFCE7),
                rose = hue(0xFFF43F5E, 0xFFBE123C, 0xFFFFE4E6),
                violet = hue(0xFF7C3AED, 0xFF6D28D9, 0xFFEDE9FE),
                teal = hue(0xFF0D9488, 0xFF0F766E, 0xFFCCFBF1),
                indigo = hue(0xFF4F46E5, 0xFF4338CA, 0xFFE0E7FF),
                fuchsia = hue(0xFFC026D3, 0xFFA21CAF, 0xFFFAE8FF),
            )

        val Dark =
            PaiTokens(
                isDark = true,
                bg = Color(0xFF060A14),
                card = Color(0xFF0F1729),
                field = Color(0xFF18233A),
                fieldHigh = Color(0xFF212E49),
                on = Color(0xFFE6ECF5),
                on2 = Color(0xFFA9B6CA),
                on3 = Color(0xFF8C9AB1),
                hairline = Color(0xFF1B2740),
                outline = Color(0xFF34425C),
                accent = Color(0xFF2563EB),
                onAccent = Color(0xFFFFFFFF),
                accentText = Color(0xFF8AB8FF),
                accentContainer = Color(0xFF142F66),
                onAccentContainer = Color(0xFFD5E4FF),
                assistant = Color(0xFFA78BFA),
                scrim = Color(0x8C000000),
                red = hue(0xFFEF4444, 0xFFFCA5A5, 0xFF43161B),
                amber = hue(0xFFF59E0B, 0xFFFCD34D, 0xFF3A2907),
                sky = hue(0xFF38BDF8, 0xFF7DD3FC, 0xFF0B2E44),
                green = hue(0xFF22C55E, 0xFF86EFAC, 0xFF0F3320),
                rose = hue(0xFFFB7185, 0xFFFDA4AF, 0xFF45141F),
                violet = hue(0xFF8B5CF6, 0xFFC4B5FD, 0xFF2A1D55),
                teal = hue(0xFF14B8A6, 0xFF5EEAD4, 0xFF0B3531),
                indigo = hue(0xFF6366F1, 0xFFA5B4FC, 0xFF1E2356),
                fuchsia = hue(0xFFD946EF, 0xFFF0ABFC, 0xFF40124A),
            )
    }
}
