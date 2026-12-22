package io.github.jofly.duofly.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.learn.Scheduler

/** Farbton der App, solange noch keine Sprache gewählt ist (das Blau des Startsymbols). */
private const val HOME_HUE = 265f

/** Farben der zehn Bewertungsstufen, von „gar nicht“ (rot) bis „sehr gut“ (grün). */
@Immutable
class RatingColors(isDark: Boolean) {
    /** Ruhige Fläche, solange niemand die Leiste berührt. */
    private val calm = scale(if (isDark) 0.075f else 0.085f, if (isDark) 38f else 86f)
    private val onCalm = scale(0.05f, if (isDark) 92f else 22f)

    /** Kräftige Fläche für die gewählte Stufe und Abzeichen; in Hell und Dunkel gleich. */
    private val vivid = scale(0.16f, 72f)
    val onVivid = Color(Tones.argb(60f, 0.02f, 8f))

    fun calm(rating: Int) = calm[rating - 1]
    fun onCalm(rating: Int) = onCalm[rating - 1]
    fun vivid(rating: Int) = vivid[rating - 1]

    private fun scale(chroma: Float, tone: Float) = Scheduler.RATINGS.map { rating ->
        // Von Rot über Gelb nach Grün; in OKLCH bleibt dabei jede Stufe gleich hell.
        val hue = 25f + (150f - 25f) * (rating - 1) / 9f
        Color(Tones.argb(hue, chroma, tone))
    }
}

private val LocalRatingColors = staticCompositionLocalOf { RatingColors(isDark = false) }

val MaterialTheme.ratingColors: RatingColors
    @Composable @ReadOnlyComposable get() = LocalRatingColors.current

private val LocalBadgeColors = staticCompositionLocalOf { emptyMap<Language, BadgeColors>() }

@Composable @ReadOnlyComposable
fun MaterialTheme.badgeColors(language: Language): BadgeColors = LocalBadgeColors.current.getValue(language)

@Composable
fun DuoFlyTheme(language: Language?, isDark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val hue = language?.hue ?: HOME_HUE
    val colors = remember(hue, isDark) { colorScheme(hue, isDark) }
    val ratings = remember(isDark) { RatingColors(isDark) }
    val badges = remember(isDark) { Language.entries.associateWith { BadgeColors(it, isDark) } }
    MaterialExpressiveTheme(colorScheme = colors, motionScheme = MotionScheme.expressive(), typography = typography) {
        CompositionLocalProvider(LocalRatingColors provides ratings, LocalBadgeColors provides badges, content = content)
    }
}

/**
 * Überschriften in der Serifenschrift des Systems: Sie enthält Griechisch, Kyrillisch und alle Akzente
 * und lässt die Buchstaben der Sprachen wie in einem Lehrbuch aussehen. Bedienelemente bleiben schlicht.
 */
private val typography = Typography().run {
    val title = FontFamily.Serif
    copy(
        displaySmallEmphasized = displaySmallEmphasized.copy(fontFamily = title, fontWeight = FontWeight.Bold),
        headlineLargeEmphasized = headlineLargeEmphasized.copy(fontFamily = title, fontWeight = FontWeight.Bold),
        headlineMediumEmphasized = headlineMediumEmphasized.copy(fontFamily = title, fontWeight = FontWeight.Bold),
        headlineSmallEmphasized = headlineSmallEmphasized.copy(fontFamily = title, fontWeight = FontWeight.Bold),
        titleLargeEmphasized = titleLargeEmphasized.copy(fontFamily = title, fontWeight = FontWeight.Bold),
    )
}

/** Alle Farbrollen einer Sprache. Der Farbton wechselt, die Helligkeiten (und damit der Kontrast) nicht. */
internal fun colorScheme(hue: Float, isDark: Boolean): ColorScheme {
    fun main(tone: Float) = Color(Tones.argb(hue, if (tone > 85f) 0.075f else 0.135f, tone))
    fun quiet(tone: Float) = Color(Tones.argb(hue, 0.045f, tone))
    fun contrast(tone: Float) = Color(Tones.argb((hue + 75f) % 360f, 0.09f, tone))
    fun error(tone: Float) = Color(Tones.argb(25f, 0.17f, tone))
    fun base(tone: Float) = Color(Tones.argb(hue, 0.012f, tone))
    fun line(tone: Float) = Color(Tones.argb(hue, 0.022f, tone))
    val scheme = if (isDark) {
        darkColorScheme(
            primary = main(80f), onPrimary = main(20f),
            primaryContainer = main(30f), onPrimaryContainer = main(90f), inversePrimary = main(40f),
            secondary = quiet(80f), onSecondary = quiet(20f),
            secondaryContainer = quiet(28f), onSecondaryContainer = quiet(90f),
            tertiary = contrast(80f), onTertiary = contrast(20f),
            tertiaryContainer = contrast(30f), onTertiaryContainer = contrast(90f),
            error = error(80f), onError = error(20f), errorContainer = error(30f), onErrorContainer = error(90f),
            background = base(6f), onBackground = base(91f), surface = base(6f), onSurface = base(91f),
            surfaceVariant = line(30f), onSurfaceVariant = line(80f), surfaceTint = main(80f),
            inverseSurface = base(90f), inverseOnSurface = base(20f),
            outline = line(60f), outlineVariant = line(32f),
            surfaceBright = base(25f), surfaceDim = base(6f), surfaceContainerLowest = base(4f),
            surfaceContainerLow = base(10f), surfaceContainer = base(13f),
            surfaceContainerHigh = base(18f), surfaceContainerHighest = base(23f),
        )
    } else {
        lightColorScheme(
            primary = main(40f), onPrimary = main(100f),
            primaryContainer = main(90f), onPrimaryContainer = main(25f), inversePrimary = main(80f),
            secondary = quiet(40f), onSecondary = quiet(100f),
            secondaryContainer = quiet(90f), onSecondaryContainer = quiet(25f),
            tertiary = contrast(40f), onTertiary = contrast(100f),
            tertiaryContainer = contrast(90f), onTertiaryContainer = contrast(25f),
            error = error(40f), onError = error(100f), errorContainer = error(90f), onErrorContainer = error(25f),
            background = base(95f), onBackground = base(10f), surface = base(95f), onSurface = base(10f),
            surfaceVariant = line(88f), onSurfaceVariant = line(32f), surfaceTint = main(40f),
            inverseSurface = base(20f), inverseOnSurface = base(95f),
            outline = line(50f), outlineVariant = line(80f),
            surfaceBright = base(98f), surfaceDim = base(86f), surfaceContainerLowest = base(100f),
            surfaceContainerLow = base(97f), surfaceContainer = base(93f),
            surfaceContainerHigh = base(91f), surfaceContainerHighest = base(88f),
        )
    }
    return scheme.copy(
        primaryFixed = main(90f), primaryFixedDim = main(80f),
        onPrimaryFixed = main(12f), onPrimaryFixedVariant = main(30f),
        secondaryFixed = quiet(90f), secondaryFixedDim = quiet(80f),
        onSecondaryFixed = quiet(12f), onSecondaryFixedVariant = quiet(30f),
        tertiaryFixed = contrast(90f), tertiaryFixedDim = contrast(80f),
        onTertiaryFixed = contrast(12f), onTertiaryFixedVariant = contrast(30f),
    )
}

/** Hintergrund und Schrift für das Abzeichen einer Sprache; unabhängig davon, welche gerade aktiv ist. */
@Immutable
class BadgeColors(language: Language, isDark: Boolean) {
    val container = Color(Tones.argb(language.hue, 0.13f, if (isDark) 80f else 42f))
    val letter = Color(Tones.argb(language.hue, 0.05f, if (isDark) 15f else 98f))
}
