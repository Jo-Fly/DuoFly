package io.github.jofly.duofly.files

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jofly.duofly.data.AppState
import io.github.jofly.duofly.data.DuoDatabase
import io.github.jofly.duofly.data.KeptApart
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.data.ShotStatus
import io.github.jofly.duofly.learn.LearnRepository
import io.github.jofly.duofly.recognize.Reading
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = Application::class)
class BackupTest {
    @get:Rule
    val storage = TemporaryFolder()
    private var now = 1_800_000_000_000L
    private val screenshots get() = File(storage.root, "Pictures/Screenshots")
    private val file get() = File(storage.root, "Documents/DuoFly/duofly-sicherung.json")
    private val installations = ArrayList<Installation>()

    /** Eine frisch installierte App mit leerer Datenbank, aber demselben Speicher. */
    private inner class Installation {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), DuoDatabase::class.java).build()
        private val folders = ScreenshotFolders(storage.root)
        val library = Library(db, folders, clock = { now })
        val backup = Backup(db, file) { now }
        val sorter = Sorter(
            db, folders, library,
            { image, _, _, language -> Reading(Reading.Origin.DUOLINGO, language, null, image.readText()) },
            backup, clock = { now },
        )
        val learn = LearnRepository(db, rand = Random(5), clock = { now })

        init {
            installations += this
        }
    }

    @After
    fun close() = installations.forEach { it.db.close() }

    private fun image(path: String, content: String) = File(screenshots, path).apply {
        parentFile!!.mkdirs()
        writeText(content)
        setLastModified(now - 3_600_000)
    }

    private fun lesson(count: Int, from: Int = 1) {
        for (i in from until from + count) image("Latein/bild$i.jpg", "sententia $i")
    }

    private suspend fun Installation.learnTo(image: Int) {
        sorter.run()
        learn.switchTo(Language.LATIN)
        repeat(3) { learn.rate(if (it % 2 == 0) 3 else 9) }
        learn.jumpTo(db.shots().all().single { it.fileName == "bild$image.jpg" }.id)
    }

    @Test
    fun `nach einer Neuinstallation sind Stelle, Bewertungen und Notizen wieder da`() = runBlocking {
        lesson(20)
        val before = Installation().apply {
            learnTo(12)
            val ids = db.shots().all().associate { it.fileName to it.id }
            library.setNote(ids.getValue("bild3.jpg"), "Ablativ!")
            library.setText(ids.getValue("bild4.jpg"), "von Hand verbessert")
            db.shots().keepApart(listOf(KeptApart(ids.getValue("bild1.jpg"), ids.getValue("bild2.jpg"))))
            assertTrue(backup.save())
        }

        val after = Installation()
        after.sorter.run()
        after.learn.resume(null)

        val old = before.learn.view.first()!!
        val new = after.learn.view.first()!!
        assertEquals(old.shot!!.fileName, new.shot!!.fileName)
        assertEquals(old.next?.shot?.fileName, new.next?.shot?.fileName)
        assertEquals(old.counts, new.counts)
        val shots = after.db.shots().all().associateBy { it.fileName }
        for (shot in before.db.shots().all()) assertEquals(shot.fileName, shot.quiz, shots[shot.fileName]?.quiz)
        assertEquals("Ablativ!", shots["bild3.jpg"]?.note)
        assertEquals("von Hand verbessert", shots["bild4.jpg"]?.text)
        assertEquals(1, after.db.shots().keptApart().size)
    }

    @Test
    fun `seitdem hinzugekommene Bilder stehen hinter der gesicherten Reihe`() = runBlocking {
        lesson(5)
        Installation().apply {
            learnTo(4)
            backup.save()
        }
        lesson(3, from = 6)
        val after = Installation().apply { sorter.run() }
        val row = after.db.shots().all().sortedBy { it.position }.map { it.fileName }
        assertEquals((1..5).map { "bild$it.jpg" }, row.take(5))
        assertEquals(8, after.db.shots().all().map { it.position }.distinct().size)
    }

    @Test
    fun `die eigene Sicherung überschreibt keinen neueren Lernstand`() = runBlocking {
        lesson(20)
        val app = Installation()
        app.learnTo(5)
        app.backup.save()
        now += 60_000
        app.learnTo(9)
        app.sorter.run()
        assertEquals("bild9.jpg", app.learn.view.first()!!.shot!!.fileName)
    }

    @Test
    fun `kommen die Bilder erst später aufs neue Handy, wird dann eingespielt`() = runBlocking {
        lesson(10)
        Installation().apply {
            learnTo(7)
            backup.save()
        }
        val away = File(storage.root, "altes Handy")
        assertTrue(screenshots.renameTo(away))

        val fresh = Installation()
        fresh.sorter.run()
        fresh.backup.saveIfOld()
        assertTrue(away.renameTo(screenshots))
        fresh.sorter.run()
        fresh.learn.resume(null)
        assertEquals("bild7.jpg", fresh.learn.view.first()!!.shot!!.fileName)
    }

    @Test
    fun `eine fremde Sicherung wird vor dem ersten Überschreiben aufgehoben`() = runBlocking {
        lesson(10)
        Installation().apply {
            learnTo(7)
            backup.save()
        }
        screenshots.deleteRecursively()
        now += 1000
        image("Griechisch/neu.jpg", "ganz anderes Bild")
        image("Griechisch/neu2.jpg", "noch eins")
        val fresh = Installation()
        fresh.sorter.run()
        fresh.learn.switchTo(Language.GREEK)
        fresh.learn.rate(5)
        fresh.backup.saveIfOld()
        assertTrue(File(file.parentFile, "duofly-sicherung-alt.json").readText().contains("bild7.jpg"))
        assertTrue(file.readText().contains("neu.jpg"))
    }

    @Test
    fun `zusätzliche Ordner werden vor dem Abgleich wieder eingetragen`() = runBlocking {
        val card = File(storage.root, "karte")
        File(card, "Latein").mkdirs()
        for (i in 1..4) File(card, "Latein/bild$i.jpg").writeText("sententia $i")
        Installation().apply {
            db.state().saveApp(AppState(extraFolders = listOf(card.path)))
            learnTo(3)
            backup.save()
        }
        val after = Installation()
        after.sorter.run()
        after.learn.resume(null)
        assertEquals("bild3.jpg", after.learn.view.first()!!.shot!!.fileName)
    }

    @Test
    fun `aussortierte Bilder bleiben aussortiert`() = runBlocking {
        image("notiz.jpg", "kein Duolingo")
        lesson(2)
        Installation().apply {
            sorter.sync()
            library.ignore(db.shots().byStatus(ShotStatus.NEW).map { it.id })
            learn.switchTo(Language.LATIN)
            learn.rate(4)
            backup.save()
        }
        val after = Installation()
        after.sorter.run(sortNew = false)
        assertEquals(ShotStatus.IGNORED, after.db.shots().all().single { it.fileName == "notiz.jpg" }.status)
    }

    @Test
    fun `eine beschädigte Sicherung stört nicht`() = runBlocking {
        lesson(3)
        file.parentFile!!.mkdirs()
        file.writeText("{ \"savedAt\": 99999999999999, \"shots\": [ {")
        val app = Installation()
        assertTrue(app.sorter.run())
        assertEquals(3, app.db.shots().all().size)
        assertNull(app.db.shots().all().first().quiz.rating)
        assertFalse(app.db.state().app()!!.lastBackupAt > 0)
    }

    @Test
    fun `Gruppen, Rollengröße und abgewählte Ordner kommen aus der Sicherung zurück`() = runBlocking {
        lesson(4)
        Installation().apply {
            sorter.run()
            val ids = db.shots().all().associate { it.fileName to it.id }
            library.group(listOf(ids.getValue("bild2.jpg"), ids.getValue("bild3.jpg")))
            learn.switchTo(Language.LATIN)
            learn.setLearnRollSize(9)
            library.changeSettings { it.copy(skippedFolders = listOf("/x/DCIM/Screenshots")) }
            assertTrue(backup.save())
        }
        val after = Installation().apply { sorter.run() }
        val shots = after.db.shots().all().associateBy { it.fileName }
        assertEquals(shots.getValue("bild2.jpg").id, shots.getValue("bild3.jpg").groupId)
        assertNull(shots.getValue("bild1.jpg").groupId)
        val state = after.db.state().app()!!
        assertEquals(9, state.learnRollSize)
        assertEquals(listOf("/x/DCIM/Screenshots"), state.skippedFolders)
    }

    @Test
    fun `Bewertungen aus einer Sicherung von Version 1 1 bestimmen Fragentopf und Sperren`() = runBlocking {
        lesson(3)
        file.parentFile!!.mkdirs()
        fun saved(i: Int, rating: Int) = """{"name":"bild$i.jpg","size":${File(screenshots, "Latein/bild$i.jpg").length()},"status":"ACTIVE",""" +
            """"language":"la","position":$i,"memory":{"rating":$rating,"stage":1,"dueStep":4,"dueAt":null,"ratedAt":7}}"""
        file.writeText(
            """{"savedAt":99,"language":"la","bookmarks":[{"language":"la","shot":1,"isReview":false,"position":2,"step":8,"mode":"ALL"}],""" +
                """"shots":[${saved(1, 10)},${saved(2, 4)},${saved(3, 9)}]}""",
        )
        val app = Installation()
        app.sorter.run()
        app.learn.resume(null)
        val quiz = app.db.shots().all().associate { it.fileName to it.quiz }
        assertTrue(quiz.getValue("bild1.jpg").isReady)
        assertEquals(7L, quiz.getValue("bild1.jpg").ratedAt)
        assertEquals(9, quiz.getValue("bild3.jpg").rating)
        assertEquals("bild2.jpg", app.learn.view.first()!!.shot!!.fileName)
    }
}
