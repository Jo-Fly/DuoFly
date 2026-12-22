package io.github.jofly.duofly.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.learn.Scheduler
import io.github.jofly.duofly.ui.theme.BadgeColors
import io.github.jofly.duofly.ui.theme.RatingColors
import io.github.jofly.duofly.ui.theme.Tones
import io.github.jofly.duofly.ui.theme.colorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeTest {

    private fun assertReadable(what: String, text: Color, on: Color, least: Double = 4.5) {
        val contrast = Tones.contrast(text.toArgb(), on.toArgb())
        assertTrue("$what: Kontrast nur %.2f".format(contrast), contrast >= least)
    }

    @Test
    fun `Text ist in jeder Sprache hell und dunkel lesbar`() {
        for (language in Language.entries) for (isDark in listOf(false, true)) {
            val where = "${language.label}, ${if (isDark) "dunkel" else "hell"}"
            colorScheme(language.hue, isDark).run {
                assertReadable("$where Grundtext", onSurface, surface)
                val surfaces = listOf(surface, surfaceContainerLow, surfaceContainer, surfaceContainerHigh, surfaceContainerHighest)
                for (background in surfaces) {
                    assertReadable("$where Nebentext", onSurfaceVariant, background)
                    assertReadable("$where Hauptfarbe als Text", primary, background)
                    assertReadable("$where Fehlertext", error, background)
                    assertReadable("$where Rahmen", outline, background, least = 3.0)
                }
                assertReadable("$where Knopf", onPrimary, primary)
                assertReadable("$where Sprachauswahl", onPrimaryContainer, primaryContainer)
                assertReadable("$where Nebenfläche", onSecondaryContainer, secondaryContainer)
                assertReadable("$where Kontrastfläche", onTertiaryContainer, tertiaryContainer)
                assertReadable("$where Fehlerfläche", onErrorContainer, errorContainer)
                assertReadable("$where Meldung", inverseOnSurface, inverseSurface)
                assertReadable("$where Knopf in Meldung", inversePrimary, inverseSurface)
            }
            BadgeColors(language, isDark).run { assertReadable("$where Abzeichen", letter, container) }
        }
    }

    @Test
    fun `Zahlen auf der Bewertungsleiste sind lesbar`() {
        for (isDark in listOf(false, true)) RatingColors(isDark).run {
            for (rating in Scheduler.RATINGS) {
                assertReadable("Stufe $rating ruhig", onCalm(rating), calm(rating))
                assertReadable("Stufe $rating kräftig", onVivid, vivid(rating))
            }
        }
    }

    @Test
    fun `Helligkeit wird für jeden Farbton getroffen`() {
        for (hue in 0 until 360 step 15) for (tone in listOf(5f, 20f, 40f, 60f, 80f, 95f)) {
            assertEquals("Farbton $hue", tone, Tones.toneOf(Tones.argb(hue.toFloat(), 0.2f, tone)), 0.7f)
        }
        assertEquals(21.0, Tones.contrast(Color.White.toArgb(), Color.Black.toArgb()), 0.01)
    }

    @Test
    fun `die Sprachen haben gut unterscheidbare Farbtöne`() {
        val hues = Language.entries.map { it.hue }.sorted()
        val gaps = hues.zipWithNext { a, b -> b - a } + (hues.first() + 360 - hues.last())
        assertTrue("kleinster Abstand ${gaps.min()}", gaps.min() >= 30)
    }
}
