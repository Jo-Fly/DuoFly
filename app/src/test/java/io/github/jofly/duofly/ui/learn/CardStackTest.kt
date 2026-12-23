package io.github.jofly.duofly.ui.learn

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CardStackTest {
    @get:Rule val rule = createComposeRule()
    private var current by mutableLongStateOf(2)
    private var zoomed = false
    private var thrown = 0

    private fun show() = rule.setContent {
        MaterialTheme {
            CardStack(
                current - 1, current, current + 1, { current++; true }, { current--; true },
                Modifier.size(300.dp, 500.dp).testTag("Stapel"),
                onThrow = { thrown++; current++; true },
            ) { _, isCurrent, isZoomed, modifier ->
                if (isCurrent) zoomed = isZoomed
                Box(modifier.size(200.dp, 440.dp))
            }
        }
    }

    private fun touch(block: androidx.compose.ui.test.TouchInjectionScope.() -> Unit) {
        rule.onNodeWithTag("Stapel").performTouchInput(block)
        rule.waitForIdle()
    }

    @Test
    fun `wischt viele Male`() {
        show()
        repeat(4) { touch { swipeLeft() } }
        assertEquals(6, current)
    }

    @Test
    fun `zoomt nach Wischen`() {
        show()
        for (round in 1..3) {
            touch { doubleClick() }
            assertEquals("Runde $round", true, zoomed)
            touch { doubleClick() }
            assertEquals("Runde $round zurueck", false, zoomed)
            touch { swipeLeft() }
        }
    }

    @Test
    fun `zoomt mit zwei Fingern nach Wischen`() {
        show()
        touch { swipeLeft() }
        touch { pinch(center - Offset(10f, 0f), center - Offset(90f, 0f), center + Offset(10f, 0f), center + Offset(90f, 0f)) }
        assertEquals(true, zoomed)
    }

    @Test
    fun `zoomt auch wenn der erste Finger schon rutscht`() {
        show()
        touch {
            down(0, center); repeat(5) { moveBy(0, Offset(0f, 12f)) }
            down(1, center + Offset(30f, 60f)); repeat(8) { moveBy(1, Offset(12f, 12f)) }
            up(0); up(1)
        }
        assertEquals(true, zoomed)
    }

    /** Ein Tipp an den Rand wartet erst ab, ob ein zweiter folgt. */
    private fun tap(side: Float) {
        touch { click(Offset(width * side, height / 2f)) }
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
    }

    @Test
    fun `blättert durch Tippen an den Rand, beliebig oft`() {
        show()
        repeat(4) { tap(0.92f) }
        assertEquals(6, current)
        repeat(3) { tap(0.08f) }
        assertEquals(3, current)
        tap(0.5f)
        assertEquals("in der Mitte geschieht nichts", 3, current)
    }

    @Test
    fun `Doppeltippen am Rand vergrößert, statt zu blättern`() {
        show()
        touch { doubleClick(Offset(width * 0.92f, height / 2f)) }
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        assertEquals(true, zoomed)
        assertEquals(2, current)
        tap(0.92f)
        assertEquals("vergrößert blättert kein Tipp weiter", 2, current)
    }

    @Test
    fun `nach unten wischen wirft die Karte weg, mehrmals hintereinander`() {
        show()
        repeat(3) { touch { swipeDown(startY = height * 0.3f, endY = height * 0.9f) } }
        assertEquals(3, thrown)
        assertEquals(5, current)
        touch { down(center); repeat(5) { moveBy(Offset(0f, 8f), 200) }; up() }
        assertEquals("ein kleines Stück genügt nicht", 3, thrown)
    }
}
