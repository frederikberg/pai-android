package com.frederikberg.pai.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import java.util.Locale

/** The corner radii of the app; a pill or a circle is `CircleShape`. */
object PaiShapes {
    val tag = RoundedCornerShape(7.dp)
    val chip = RoundedCornerShape(10.dp)
    val field = RoundedCornerShape(16.dp)
    val card = RoundedCornerShape(20.dp)
    val tile = RoundedCornerShape(22.dp)
    val pill = RoundedCornerShape(28.dp)
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    internal val material =
        Shapes(extraSmall = chip, small = chip, medium = field, large = card, extraLarge = pill)
}

/** Material's roles set from the tokens, so a stock component matches the parts beside it. */
private fun PaiTokens.material(): ColorScheme {
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = accentContainer,
        onPrimaryContainer = onAccentContainer,
        inversePrimary = accentContainer,
        secondary = on2,
        onSecondary = bg,
        secondaryContainer = accentContainer,
        onSecondaryContainer = onAccentContainer,
        tertiary = assistant,
        onTertiary = if (isDark) bg else onAccent,
        tertiaryContainer = violet.container,
        onTertiaryContainer = violet.text,
        background = bg,
        onBackground = on,
        surface = bg,
        onSurface = on,
        surfaceVariant = field,
        onSurfaceVariant = on2,
        surfaceTint = accent,
        inverseSurface = on,
        inverseOnSurface = bg,
        error = red.text,
        onError = if (isDark) bg else onAccent,
        errorContainer = red.container,
        onErrorContainer = red.text,
        outline = on3,
        outlineVariant = hairline,
        scrim = scrim.copy(alpha = 1f),
        surfaceBright = card,
        surfaceDim = bg,
        surfaceContainerLowest = card,
        surfaceContainerLow = card,
        surfaceContainer = field,
        surfaceContainerHigh = field,
        surfaceContainerHighest = fieldHigh,
    )
}

/** The app's look: its own colours ([PaiColors]), type ([PaiType]), radii ([PaiShapes]) and springs. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PaiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val tokens = if (darkTheme) PaiTokens.Dark else PaiTokens.Light
    val density = LocalDensity.current
    val languages = LocalConfiguration.current.locales
    val german = (0 until languages.size()).any { languages[it].language == Locale.GERMAN.language }
    val type = remember(density, german) { PaiTypeStyles(density, german) }
    val colors = remember(tokens) { tokens.material() }
    val typography = remember(type) { type.material() }
    CompositionLocalProvider(LocalPaiTokens provides tokens, LocalPaiType provides type) {
        MaterialExpressiveTheme(
            colorScheme = colors,
            motionScheme = MotionScheme.expressive(),
            shapes = PaiShapes.material,
            typography = typography,
            content = content,
        )
    }
}
