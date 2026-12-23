package io.github.jofly.duofly.learn

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jofly.duofly.data.DuoDatabase
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.data.Shot
import io.github.jofly.duofly.data.ShotStatus
import kotlin.random.Random
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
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
    private fun appStart(seed: Int = 7) = LearnRepository(db, Random(seed), clock = { now })

    private suspend fun fill(language: Language, count: Int, from: Int = 1): List<Long> = (from until from + count).map { i ->
        db.shots().insert(
            Shot(
                path = "/${language.code}/$i.jpg", status = ShotStatus.ACTIVE, language = language,
                position = i.toLong(), takenAt = i.toLong(), modifiedAt = 0, sizeBytes = 0,
            ),
        )
    }

    private suspend fun LearnRepository.now(): LearnView = view.first()!!

    private suspend fun quiz(id: Long) = db.shots().byId(id)!!.quiz

    @Test
    fun `nach einem Neustart geht es am selben Bild weiter, samt Lernrolle und nächstem Bild`() = runTest {
        fill(Language.LATIN, 50)
        fill(Language.CZECH, 50)
        val app = appStart()
        app.switchTo(Language.CZECH)
        repeat(12) { app.rate(3) }
        val czech = app.now()
        app.switchTo(Language.LATIN)
        repeat(30) { app.rate(it % 10 + 1) }
        val before = app.now()

        val restarted = appStart(seed = 99)
        restarted.resume(fallback = null)

        val after = restarted.now()
        assertEquals(Language.LATIN, after.language)
        assertEquals(before.shot, after.shot)
        assertEquals(before.next?.shot, after.next?.shot)
        assertEquals(before.counts, after.counts)
        restarted.switchTo(Language.CZECH)
        assertEquals(czech.shot, restarted.now().shot)
    }

    @Test
    fun `das angekündigte nächste Bild kommt wirklich und behält seinen Schlüssel`() = runTest {
        fill(Language.LATIN, 40)
        val app = appStart()
        app.switchTo(Language.LATIN)
        repeat(60) { step ->
            val before = app.now()
            if (step % 3 == 0) app.next() else app.rate(step % 9 + 1, before.current?.key)
            val after = app.now()
            assertEquals(before.next!!.key, after.current!!.key)
            assertEquals(before.current!!.key, after.previous!!.key)
        }
    }

    @Test
    fun `gezeigt wird nur, was auf der Lernrolle liegt, und nie zweimal hintereinander dasselbe`() = runTest {
        fill(Language.LATIN, 40)
        val app = appStart()
        app.switchTo(Language.LATIN)
        repeat(80) { step ->
            val view = app.now()
            assertTrue(view.current!!.item.quiz.onLearnRoll)
            assertEquals(6, view.counts.learnRoll)
            assertNotEquals(view.shot!!.id, view.next!!.shot.id)
            app.rate(step % 5 + 1)
        }
    }

    @Test
    fun `weiterblättern ohne Bewertung lässt Bewertung und Fragentopf in Ruhe`() = runTest {
        fill(Language.LATIN, 20)
        val app = appStart()
        app.switchTo(Language.LATIN)
        val roll = db.shots().observeLearnRoll(Language.LATIN).first().map { it.id }
        repeat(20) { assertEquals(Advance.MOVED, app.next()) }
        assertEquals(roll, db.shots().observeLearnRoll(Language.LATIN).first().map { it.id })
        assertEquals(20, app.now().counts.unAsked)
        assertTrue(db.shots().all().all { it.quiz.rating == null })
    }

    @Test
    fun `zurück führt über denselben Weg, und eine Bewertung lässt sich verbessern`() = runTest {
        fill(Language.LATIN, 20)
        val app = appStart()
        app.switchTo(Language.LATIN)
        val first = app.now().shot!!.id
        app.rate(10)
        assertTrue(quiz(first).isReady)
        assertTrue(app.previous())
        assertEquals(first, app.now().shot!!.id)
        app.rate(2)
        assertFalse(quiz(first).isReady)
        assertTrue(quiz(first).onLearnRoll)
        assertEquals(1, quiz(first).tasksBlocked)
        assertEquals(20, app.now().counts.unAsked)
    }

    @Test
    fun `ist alles fertig, kommt der Glückwunsch, und von vorn heißt alles wieder in den Topf`() = runTest {
        fill(Language.LATIN, 8)
        val app = appStart()
        app.switchTo(Language.LATIN)
        repeat(7) { assertEquals(Advance.MOVED, app.rate(10)!!.advance) }
        val last = app.now().shot
        assertEquals(Advance.FINISHED, app.rate(10)!!.advance)
        val end = app.now()
        assertTrue(end.isFinished)
        assertNull(end.current)
        assertNull(end.next)
        assertEquals("zurückblättern geht noch", last?.id, end.previous?.shot?.id)
        assertTrue(app.previous())
        assertEquals(last?.id, app.now().shot?.id)
        val before = app.resetUnAskedQuestions()!!
        assertEquals(8, app.now().counts.unAsked)
        assertNotNull(app.now().current)
        app.putBack(before)
        assertEquals(8, app.now().counts.ready)
    }

    @Test
    fun `kommt nach dem Glückwunsch ein neues Bild dazu, geht es weiter`() = runTest {
        fill(Language.LATIN, 1)
        val app = appStart()
        app.switchTo(Language.LATIN)
        app.rate(10)
        val new = fill(Language.LATIN, 1, from = 2).single()
        app.repair()
        assertEquals(new, app.now().shot?.id)
    }

    @Test
    fun `von der Lernrolle werfen lässt das Bild im Fragentopf`() = runTest {
        fill(Language.LATIN, 20)
        val app = appStart()
        app.switchTo(Language.LATIN)
        val before = app.now()
        val thrown = app.throwOffLearnRoll(before.current!!.key)!!
        assertEquals(before.shot!!.id, thrown.itemId)
        assertFalse(quiz(thrown.itemId).onLearnRoll)
        assertFalse(quiz(thrown.itemId).isReady)
        assertEquals(before.counts, app.now().counts)
        assertEquals(before.next!!.shot.id, app.now().shot!!.id)
        assertTrue(app.jumpTo(thrown.itemId))
        assertTrue(quiz(thrown.itemId).onLearnRoll)
        assertEquals(thrown.itemId, app.now().shot!!.id)
        assertEquals(6, app.now().counts.learnRoll)
    }

    @Test
    fun `eine Bewertung für ein Bild, das nicht mehr zu sehen ist, zählt nicht`() = runTest {
        fill(Language.LATIN, 10)
        val app = appStart()
        app.switchTo(Language.LATIN)
        val old = app.now().current!!
        app.next()
        assertNull(app.rate(10, old.key))
        assertNull(quiz(old.shot.id).rating)
    }

    @Test
    fun `eine Gruppe zeigt alle Bilder nacheinander und zählt als eine Karte`() = runTest {
        val ids = fill(Language.LATIN, 12)
        for (follower in listOf(ids[4], ids[5])) db.shots().setGroup(follower, ids[3])
        val app = appStart()
        app.switchTo(Language.LATIN)
        assertEquals(10, app.now().counts.total)
        app.jumpTo(ids[3])
        for (picture in 0..2) {
            val page = app.now().current!!
            assertEquals(ids[3 + picture], page.shot.id)
            assertEquals(picture, page.picture)
            assertEquals(3, page.pictures)
            if (picture < 2) app.next()
        }
        assertTrue(app.previous())
        assertEquals(ids[4], app.now().shot!!.id)
        val restarted = appStart()
        restarted.resume(null)
        assertEquals("auch mitten in der Gruppe", ids[4], restarted.now().shot!!.id)
        restarted.rate(7)
        assertEquals(7, quiz(ids[3]).rating)
        assertNull(quiz(ids[4]).rating)
        assertNotEquals(ids[3], restarted.now().current!!.item.id)
        assertTrue(restarted.previous())
        assertEquals("zurück zum letzten Bild der Gruppe", ids[5], restarted.now().shot!!.id)
    }

    @Test
    fun `wird das gezeigte Bild einer Gruppe zugeordnet, bleibt es zu sehen`() = runTest {
        val ids = fill(Language.LATIN, 12)
        val app = appStart()
        app.switchTo(Language.LATIN)
        app.jumpTo(ids[7])
        db.shots().setGroup(ids[7], ids[6])
        app.repair()
        assertEquals(ids[7], app.now().shot!!.id)
        assertEquals(1, app.now().current!!.picture)
    }

    @Test
    fun `verschwindet das gezeigte Bild, rückt ein anderes nach`() = runTest {
        fill(Language.LATIN, 10)
        val app = appStart()
        app.switchTo(Language.LATIN)
        app.next()
        val gone = app.now().shot!!
        db.shots().update(gone.copy(status = ShotStatus.TRASHED))
        app.repair()
        assertNotEquals(gone.id, app.now().shot!!.id)
        assertEquals(9, app.now().counts.total)
    }

    @Test
    fun `die Größe der Lernrolle wirkt sofort und behält das gezeigte Bild`() = runTest {
        fill(Language.LATIN, 40)
        val app = appStart()
        app.switchTo(Language.LATIN)
        val shown = app.now().shot
        app.setLearnRollSize(15)
        assertEquals(15, app.now().counts.learnRoll)
        app.setLearnRollSize(3)
        assertEquals(3, app.now().counts.learnRoll)
        assertEquals(shown?.id, app.now().shot?.id)
    }

    @Test
    fun `eine leere Sprache zeigt nichts und füllt sich später`() = runTest {
        fill(Language.LATIN, 3)
        val app = appStart()
        app.switchTo(Language.GREEK)
        assertNull(app.now().current)
        assertFalse(app.now().isFinished)
        fill(Language.GREEK, 2)
        app.repair()
        assertNotNull(app.now().current)
        assertNotNull(app.now().next)
    }
}
