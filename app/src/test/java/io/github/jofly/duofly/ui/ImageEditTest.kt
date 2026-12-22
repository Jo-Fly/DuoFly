package io.github.jofly.duofly.ui

import android.app.Application
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jofly.duofly.ui.edit.Grip
import io.github.jofly.duofly.ui.edit.ImageEdit
import io.github.jofly.duofly.ui.edit.Mark
import io.github.jofly.duofly.ui.edit.Pen
import io.github.jofly.duofly.ui.edit.render
import io.github.jofly.duofly.ui.edit.straightened
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImageEditTest {
    private val size = IntSize(40, 100)

    /** Links oben rot, rechts oben grün, links unten blau, rechts unten weiß. */
    private val picture: ImageBitmap = android.graphics.Bitmap.createBitmap(40, 100, android.graphics.Bitmap.Config.ARGB_8888).apply {
        for (y in 0 until 100) for (x in 0 until 40) {
            setPixel(
                x, y,
                when {
                    x < 20 && y < 50 -> android.graphics.Color.RED
                    y < 50 -> android.graphics.Color.GREEN
                    x < 20 -> android.graphics.Color.BLUE
                    else -> android.graphics.Color.WHITE
                },
            )
        }
    }.asImageBitmap()

    private fun ImageBitmap.colorAt(x: Int, y: Int) = asAndroidBitmap().getPixel(x, y)

    @Test
    fun `Drehen und zurück trifft denselben Punkt`() {
        for (turns in 0..3) {
            val edit = ImageEdit(size, turns)
            val point = Offset(7f, 31f)
            assertEquals(point, edit.unturned(edit.turned(point)))
        }
    }

    @Test
    fun `eine Vierteldrehung im Uhrzeigersinn bringt links unten nach links oben`() {
        val result = render(picture, ImageEdit(size).rotated())
        assertEquals(100, result.width)
        assertEquals(40, result.height)
        assertEquals(android.graphics.Color.BLUE, result.colorAt(10, 5))
        assertEquals(android.graphics.Color.RED, result.colorAt(90, 5))
        assertEquals(android.graphics.Color.WHITE, result.colorAt(10, 35))
        assertEquals(android.graphics.Color.GREEN, result.colorAt(90, 35))
    }

    @Test
    fun `Zuschneiden im gedrehten Bild trifft den richtigen Teil`() {
        for (turns in 0..3) {
            var edit = ImageEdit(size)
            repeat(turns) { edit = edit.rotated() }
            // Das linke obere Viertel dessen, was man gerade sieht.
            val seen = edit.turnedSize
            val area = Rect(0f, 0f, seen.width / 2, seen.height / 2)
            val result = render(picture, edit.withTurnedCrop(area))
            assertEquals(area.width.toInt(), result.width)
            assertEquals(area.height.toInt(), result.height)
            val expected = render(picture, edit).colorAt(3, 3)
            assertEquals("nach $turns Drehungen", expected, result.colorAt(result.width / 2, result.height / 2))
        }
    }

    @Test
    fun `ein Strich bleibt nach dem Drehen an seiner Stelle im Bild`() {
        val mark = Mark(Pen.LINE, Color.Black, 6f, listOf(Offset(2f, 20f), Offset(18f, 20f)))
        val turned = render(picture, ImageEdit(size, marks = listOf(mark)).rotated())
        // (10, 20) liegt nach der Drehung bei (100 - 20, 10).
        assertEquals(android.graphics.Color.BLACK, turned.colorAt(80, 10))
        assertEquals(android.graphics.Color.RED, turned.colorAt(60, 10))
    }

    @Test
    fun `der Marker lässt den Text darunter durchscheinen`() {
        val mark = Mark(Pen.MARKER, Color.Yellow, 20f, listOf(Offset(0f, 25f), Offset(20f, 25f)))
        val color = render(picture, ImageEdit(size, marks = listOf(mark))).colorAt(10, 25)
        assertEquals(255, android.graphics.Color.red(color))
        assertEquals(102f, android.graphics.Color.green(color).toFloat(), 2f)
    }

    @Test
    fun `fast waagerechte Striche werden gerade`() {
        assertEquals(Offset(100f, 10f), straightened(Offset(0f, 10f), Offset(100f, 22f)))
        assertEquals(Offset(5f, 90f), straightened(Offset(5f, 0f), Offset(12f, 90f)))
        assertEquals(Offset(60f, 60f), straightened(Offset(0f, 0f), Offset(60f, 60f)))
    }

    @Test
    fun `der Rahmen bleibt im Bild und behält eine Mindestgröße`() {
        val whole = Rect(0f, 0f, 100f, 200f)
        val frame = Rect(10f, 10f, 90f, 190f)
        val corner = Grip.at(Offset(12f, 8f), frame, reach = 10f)!!
        assertEquals(Rect(0f, 0f, 90f, 190f), corner.drag(frame, Offset(-50f, -50f), whole, 20f))
        assertEquals(Rect(70f, 170f, 90f, 190f), corner.drag(frame, Offset(500f, 500f), whole, 20f))
        val middle = Grip.at(Offset(50f, 100f), frame, reach = 10f)!!
        assertEquals(Rect(20f, 20f, 100f, 200f), middle.drag(frame, Offset(80f, 80f), whole, 20f))
        assertEquals(null, Grip.at(Offset(150f, 100f), frame, reach = 10f))
    }
}
