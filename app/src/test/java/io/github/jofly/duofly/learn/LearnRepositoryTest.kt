package io.github.jofly.duofly.learn

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jofly.duofly.data.DuoDatabase
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.data.LearnMode
import io.github.jofly.duofly.data.Shot
import io.github.jofly.duofly.data.ShotStatus
import kotlin.random.Random
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = Application::class)
class LearnRepositoryTest {
    private val db = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(), DuoDatabase::class.java,
    ).allowMainThreadQueries().build()
    private var now = 1_800_000_000_000L

    @After
    fun close() = db.close()

    /** Ein neues Repository auf derselben Datenbank verhält sich wie ein Neustart der App. */
    private fun appStart(seed: Int = 7) = LearnRepository(db, Scheduler(Random(seed)), clock = { now })

    private suspend fun fill(language: Language, count: Int, from: Int = 1) {
        for (i in from until from + count) {
            db.shots().insert(
                Shot(
                    path = "/${language.code}/$i.jpg", status = ShotStatus.ACTIVE, language = language,
                    position = i.toLong(), takenAt = i.toLong(), modifiedAt = 0, sizeBytes = 0,
                ),
            )
        }
    }

    private suspend fun LearnRepository.shown(): String? = view.first()?.shot?.path

    @Test
    fun `nach einem Neustart geht es am selben Bild in derselben Sprache weiter`() = runTest {
        fill(Language.LATIN, 50)
        fill(Language.CZECH, 50)
        appStart().apply {
            switchTo(Language.CZECH)
            repeat(12) { next() }
            switchTo(Language.LATIN)
            repeat(30) { next() }
        }

        val restarted = appStart()
        restarted.resume(fallback = null)

        val view = restarted.view.first()!!
        assertEquals(Language.LATIN, view.language)
        assertEquals("/la/31.jpg", view.shot?.path)
        assertEquals(31, view.rank)
        assertEquals(50, view.total)
    }

    @Test
    fun `dieselbe Sprache noch einmal zu wählen, vergisst weder Rückweg noch angezeigtes Bild`() = runTest {
        fill(Language.LATIN, 10)
        val app = appStart()
        app.switchTo(Language.LATIN)
        repeat(3) { app.next() }
        val shown = app.view.first()!!.current!!
        app.switchTo(Language.LATIN)
        assertEquals(shown.key, app.view.first()!!.current!!.key)
        assertTrue(app.previous())
        app.next()
        assertTrue(app.rate(3, app.view.first()!!.current!!.key) != null)
    }

    @Test
    fun `jede Sprache behält ihr eigenes Lesezeichen`() = runTest {
        fill(Language.LATIN, 20)
        fill(Language.GREEK, 20)
        val app = appStart()
        app.switchTo(Language.LATIN)
        repeat(5) { app.next() }
        app.switchTo(Language.GREEK)
        assertEquals("/el/1.jpg", app.shown())
        repeat(9) { app.next() }
        app.switchTo(Language.LATIN)
        assertEquals("/la/6.jpg", app.shown())
        app.switchTo(Language.GREEK)
        assertEquals("/el/10.jpg", app.shown())
    }

    @Test
    fun `auch mitten in einer Wiederholung bleibt das Bild nach dem Neustart stehen`() = runTest {
        fill(Language.LATIN, 200)
        val app = appStart()
        app.switchTo(Language.LATIN)
        app.rate(1)
        while (!app.view.first()!!.isReview) app.next()
        val review = app.view.first()!!

        val restarted = appStart(seed = 99)
        restarted.resume(null)
        val after = restarted.view.first()!!
        assertEquals("/la/1.jpg", after.shot?.path)
        assertTrue(after.isReview)
        assertEquals(review.rank, after.rank)

        restarted.rate(10)
        assertEquals("/la/${review.rank + 1}.jpg", restarted.shown())
    }

    @Test
    fun `nicht gewusste Bilder kommen bald wieder, sichere nicht`() = runTest {
        fill(Language.LATIN, 300)
        val app = appStart()
        app.switchTo(Language.LATIN)
        app.rate(1)
        app.rate(10)
        val shown = List(40) { app.shown().also { _ -> app.next() } }
        assertTrue("Bild 1 fehlt in $shown", "/la/1.jpg" in shown)
        assertFalse("Bild 2 war sicher gewusst", "/la/2.jpg" in shown)
    }

    @Test
    fun `die Reihe kommt trotz vieler Wiederholungen voran`() = runTest {
        fill(Language.LATIN, 500)
        val app = appStart()
        app.switchTo(Language.LATIN)
        repeat(200) { app.rate(1) }
        val rank = app.view.first()!!.rank
        assertTrue("erst bei Bild $rank", rank > 45)
    }

    @Test
    fun `zurück und wieder vor zeigt dieselben Bilder`() = runTest {
        fill(Language.LATIN, 100)
        val app = appStart()
        app.switchTo(Language.LATIN)
        val seen = mutableListOf(app.shown())
        repeat(25) {
            app.rate(if (it % 3 == 0) 2 else 9)
            seen += app.shown()
        }
        for (i in seen.lastIndex - 1 downTo 0) {
            assertTrue(app.previous())
            assertEquals(seen[i], app.shown())
        }
        assertFalse("vor dem ersten Bild gibt es nichts", app.previous())
        for (i in 1..seen.lastIndex) {
            app.next()
            assertEquals(seen[i], app.shown())
        }
    }

    @Test
    fun `nach einem Neustart führt zurück in der Reihe rückwärts`() = runTest {
        fill(Language.LATIN, 20)
        appStart().apply {
            switchTo(Language.LATIN)
            repeat(9) { next() }
        }
        val app = appStart()
        app.resume(null)
        app.previous()
        assertEquals("/la/9.jpg", app.shown())
        app.previous()
        assertEquals("/la/8.jpg", app.shown())
        app.next()
        assertEquals("/la/9.jpg", app.shown())
    }

    @Test
    fun `eine korrigierte Bewertung ersetzt die falsche`() = runTest {
        fill(Language.LATIN, 20)
        val app = appStart()
        app.switchTo(Language.LATIN)
        val wrong = app.rate(1)!!
        app.previous()
        val right = app.rate(9)!!
        assertEquals(wrong.shotId, right.shotId)
        assertEquals("als wäre es die erste Bewertung", 6, right.memory.stage)
        assertEquals(9, db.shots().byId(right.shotId)?.memory?.rating)
    }

    @Test
    fun `wird das gezeigte Bild gelöscht, rückt das nächste nach`() = runTest {
        fill(Language.LATIN, 10)
        val app = appStart()
        app.switchTo(Language.LATIN)
        repeat(4) { app.next() }
        val current = app.view.first()!!.shot!!
        db.shots().update(current.copy(status = ShotStatus.TRASHED))
        assertNull(app.shown())
        app.repair()
        assertEquals("/la/6.jpg", app.shown())
        assertEquals(5, app.view.first()!!.rank)
    }

    @Test
    fun `wird das letzte Bild gelöscht, bleibt das davor`() = runTest {
        fill(Language.LATIN, 3)
        val app = appStart()
        app.switchTo(Language.LATIN)
        repeat(2) { app.next() }
        db.shots().update(app.view.first()!!.shot!!.copy(language = Language.ITALIAN))
        app.repair()
        assertEquals("/la/2.jpg", app.shown())
    }

    @Test
    fun `neu einsortierte Bilder verschieben das Lesezeichen nicht`() = runTest {
        fill(Language.LATIN, 10)
        val app = appStart()
        app.switchTo(Language.LATIN)
        repeat(9) { app.next() }
        assertEquals(Advance.END_OF_ROW, app.next())
        assertEquals("/la/10.jpg", app.shown())
        fill(Language.LATIN, 5, from = 11)
        assertEquals("/la/10.jpg", app.shown())
        assertEquals(Advance.MOVED, app.next())
        assertEquals("/la/11.jpg", app.shown())
    }

    @Test
    fun `nur Schwache zeigt nur schlecht gewusste und kehrt an die alte Stelle zurück`() = runTest {
        fill(Language.LATIN, 60)
        val app = appStart()
        app.switchTo(Language.LATIN)
        repeat(40) { app.rate(if (it % 4 == 0) 3 else 10) }
        val before = app.view.first()!!

        assertTrue(app.setMode(LearnMode.WEAK))
        repeat(15) {
            val view = app.view.first()!!
            assertTrue("${view.shot?.path} war gut gewusst", view.shot!!.memory!!.rating <= 5)
            app.next()
        }
        assertTrue(app.setMode(LearnMode.ALL))
        assertEquals(before.rank, app.view.first()!!.rank)
        assertFalse(app.view.first()!!.isReview)
    }

    @Test
    fun `ohne schwache Bilder bleibt der Modus, wie er ist`() = runTest {
        fill(Language.LATIN, 5)
        val app = appStart()
        app.switchTo(Language.LATIN)
        assertFalse(app.setMode(LearnMode.WEAK))
        assertEquals(LearnMode.ALL, app.view.first()!!.mode)
    }

    @Test
    fun `im Modus nur Schwache verlässt ein gewusstes Bild den Stapel`() = runTest {
        fill(Language.LATIN, 5)
        val app = appStart()
        app.switchTo(Language.LATIN)
        repeat(3) { app.rate(2) }
        app.setMode(LearnMode.WEAK)
        val results = List(3) { app.rate(8)!!.advance }
        assertEquals(Advance.NO_WEAK_LEFT, results.last())
        assertEquals(0, app.view.first()!!.weak)
    }

    @Test
    fun `Sprung zu einer Bildnummer setzt das Lesezeichen`() = runTest {
        fill(Language.LATIN, 1000)
        val app = appStart()
        app.switchTo(Language.LATIN)
        assertTrue(app.jumpToRank(742))
        assertEquals(742, app.view.first()!!.rank)
        app.next()
        assertEquals("/la/743.jpg", app.shown())
    }

    @Test
    fun `das vorausgeladene Bild ist auch das nächste`() = runTest {
        fill(Language.LATIN, 100)
        val app = appStart()
        app.switchTo(Language.LATIN)
        repeat(60) {
            val before = app.view.first()!!
            app.rate(if (it % 2 == 0) 1 else 8)
            val after = app.view.first()!!
            // Gleicher Schlüssel: Der Bildschirm kann von einem zum anderen gleiten, ohne neu zu laden.
            assertEquals(before.next!!.key, after.current!!.key)
            assertEquals(before.next.shot.path, after.shot?.path)
            assertEquals(before.current!!.key, after.previous!!.key)
        }
    }

    @Test
    fun `auch das vorige Bild steht schon fest`() = runTest {
        fill(Language.LATIN, 20)
        appStart().apply {
            switchTo(Language.LATIN)
            repeat(9) { next() }
        }
        val app = appStart()
        app.resume(null)
        repeat(4) {
            val before = app.view.first()!!
            assertTrue(app.previous())
            val after = app.view.first()!!
            assertEquals(before.previous!!.key, after.current!!.key)
            assertEquals(before.current!!.key, after.next!!.key)
        }
        assertEquals("/la/6.jpg", app.shown())
    }

    @Test
    fun `ein verspäteter Tipp bewertet nicht das falsche Bild`() = runTest {
        fill(Language.LATIN, 5)
        val app = appStart()
        app.switchTo(Language.LATIN)
        val first = app.view.first()!!.current!!
        app.next()
        assertNull(app.rate(1, key = first.key))
        assertEquals(0, db.shots().all().count { it.memory != null })
        assertEquals(Advance.MOVED, app.rate(1, key = app.view.first()!!.current!!.key)?.advance)
    }

    @Test
    fun `eine Sprache ohne Bilder ist leer und füllt sich später von selbst`() = runTest {
        val app = appStart()
        app.switchTo(Language.SPANISH)
        assertNull(app.shown())
        assertEquals(0, app.view.first()!!.total)
        fill(Language.SPANISH, 3)
        app.repair()
        assertEquals("/es/1.jpg", app.shown())
        assertNotEquals(0, app.view.first()!!.total)
    }
}
