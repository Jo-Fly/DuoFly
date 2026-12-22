package io.github.jofly.duofly.files

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jofly.duofly.data.DuoDatabase
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.data.Shot
import io.github.jofly.duofly.data.ShotStatus
import io.github.jofly.duofly.learn.LearnRepository
import io.github.jofly.duofly.learn.Memory
import io.github.jofly.duofly.recognize.Reading
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class SorterTest {
    @get:Rule
    val storage = TemporaryFolder()

    private lateinit var db: DuoDatabase
    private lateinit var library: Library
    private lateinit var sorter: Sorter
    private val announced = ArrayList<String>()
    private var now = 1_800_000_000_000L
    private val screenshots get() = File(storage.root, "DCIM/Screenshots")

    /** Attrappe: Der Dateiinhalt sagt, was die Erkennung liefern würde. */
    private val reader = ShotReader { file, isKnownDuolingo, neighbour, language ->
        val words = file.readText().split(' ')
        val found = Language.ofCode(words[0])
        when {
            language != null -> Reading(Reading.Origin.DUOLINGO, language, null, words.drop(1).joinToString(" "))
            found != null -> Reading(Reading.Origin.DUOLINGO, found, null, words.drop(1).joinToString(" "))
            words[0] == "kaputt" -> throw IllegalStateException("Erkennung gescheitert")
            words[0] == "unklar" -> Reading(Reading.Origin.DUOLINGO, null, neighbour, "")
            words[0] == "langsam" -> Reading(Reading.Origin.DUOLINGO, Language.LATIN, null, "").also { now += 60_000 }
            else -> Reading(if (isKnownDuolingo) Reading.Origin.DUOLINGO else Reading.Origin.SOMETHING_ELSE, null, null, "")
        }
    }

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), DuoDatabase::class.java).build()
        val folders = ScreenshotFolders(storage.root)
        library = Library(db, folders, { files -> announced += files.map { it.name } }, { now })
        sorter = Sorter(db, folders, library, reader, clock = { now })
        screenshots.mkdirs()
    }

    @After
    fun tearDown() = db.close()

    private fun image(path: String, content: String) = File(screenshots, path).apply {
        parentFile!!.mkdirs()
        writeText(content)
        setLastModified(now - 3_600_000)
    }

    private suspend fun shot(name: String): Shot = db.shots().all().single { it.fileName == name }

    @Test
    fun `sortiert neue Screenshots in Sprachordner und lässt andere liegen`() = runBlocking {
        image("Screenshot_20261201_100000_Duolingo.jpg", "la pueri in foro ludunt")
        image("Screenshot_20261201_100100_Duolingo.jpg", "el καλημέρα")
        image("Screenshot_20261201_100200_Chrome.jpg", "la sollte nie gelesen werden")
        image("Screenshot_20261201_100300.png", "irgendwas")
        image("Screenshot_20261201_100130_Duolingo.jpg", "unklar")

        assertTrue(sorter.run())

        assertTrue(File(screenshots, "Latein/Screenshot_20261201_100000_Duolingo.jpg").exists())
        assertTrue(File(screenshots, "Griechisch/Screenshot_20261201_100100_Duolingo.jpg").exists())
        assertTrue(File(screenshots, "Screenshot_20261201_100200_Chrome.jpg").exists())
        val latin = shot("Screenshot_20261201_100000_Duolingo.jpg")
        assertEquals(ShotStatus.ACTIVE, latin.status)
        assertEquals("pueri in foro ludunt", latin.searchText)
        assertEquals(ShotStatus.IGNORED, shot("Screenshot_20261201_100200_Chrome.jpg").status)
        assertEquals(ShotStatus.IGNORED, shot("Screenshot_20261201_100300.png").status)
        val unsure = shot("Screenshot_20261201_100130_Duolingo.jpg")
        assertEquals(ShotStatus.UNSURE, unsure.status)
        assertEquals("Vermutung vom zeitlich nächsten Bild", Language.GREEK, unsure.guess)
        assertTrue("Galerie erfährt alten und neuen Ort", announced.count { it == latin.fileName } >= 1)
        assertEquals(SortProgress.Idle, sorter.progress.value)
    }

    @Test
    fun `ordnet nach Aufnahmezeit und hängt Neues hinten an`() = runBlocking {
        image("Screenshot_20261203_100000_Duolingo.jpg", "cs tři")
        image("Screenshot_20261201_100000_Duolingo.jpg", "cs jedna")
        sorter.run()
        image("Screenshot_20261101_100000_Duolingo.jpg", "cs nachgereicht")
        sorter.run()
        val row = db.shots().all().filter { it.language == Language.CZECH }.sortedBy { it.position }.map { it.text }
        assertEquals(listOf("jedna", "tři", "nachgereicht"), row)
    }

    @Test
    fun `ein Bild, an dem die Erkennung scheitert, landet im Eingang und hält die anderen nicht auf`() = runBlocking {
        image("Screenshot_20260101-120000_Duolingo.png", "kaputt")
        image("Screenshot_20260101-120100_Duolingo.png", "fr le chat")
        sorter.run()
        assertEquals(ShotStatus.UNSURE, shot("Screenshot_20260101-120000_Duolingo.png").status)
        assertEquals(Language.FRENCH, shot("Screenshot_20260101-120100_Duolingo.png").language)
    }

    @Test
    fun `geht die Erkennung gar nicht, bleiben die übrigen Bilder für später liegen`() = runBlocking {
        repeat(8) { image("Screenshot_20260101-12000${it}_Duolingo.png", "kaputt") }
        sorter.run()
        assertEquals(3, db.shots().byStatus(ShotStatus.UNSURE).size)
        assertEquals(5, db.shots().countNew())
    }

    @Test
    fun `was während des Einsortierens dazukommt, gilt nicht als schon gesehen`() = runBlocking {
        image("Screenshot_20261201_100000_Duolingo.jpg", "langsam")
        val startedAt = now
        sorter.run()
        assertEquals(startedAt + 60_000, now)
        assertEquals(startedAt, db.state().app()?.lastScanAt)
    }

    @Test
    fun `vorhandene Sprachordner werden übernommen und nachträglich gelesen`() = runBlocking {
        image("Latin/b.jpg", "x secunda")
        image("Latin/a.jpg", "x prima")
        sorter.run()
        assertEquals("prima", shot("a.jpg").text)
        assertEquals(Language.LATIN, shot("b.jpg").language)
        assertTrue("bleibt im vorhandenen Ordner", File(screenshots, "Latin/a.jpg").exists())
    }

    @Test
    fun `frische Bilder bleiben noch kurz liegen`() = runBlocking {
        image("Screenshot_20261201_100000_Duolingo.jpg", "la nunc").setLastModified(now - 5_000)
        sorter.run(minAge = 60_000)
        assertEquals(ShotStatus.NEW, shot("Screenshot_20261201_100000_Duolingo.jpg").status)
        now += 60_000
        sorter.run(minAge = 60_000)
        assertEquals(ShotStatus.ACTIVE, shot("Screenshot_20261201_100000_Duolingo.jpg").status)
    }

    @Test
    fun `unterbrochenes Sortieren geht später weiter`() = runBlocking {
        repeat(5) { image("Screenshot_2026120${it + 1}_100000_Duolingo.jpg", "fr numéro $it") }
        var budget = 2
        sorter.run(keepGoing = { budget-- > 0 })
        assertTrue(db.shots().countNew() in 3..4)
        sorter.run()
        assertEquals(0, db.shots().countNew())
        assertEquals(5, db.shots().all().count { it.language == Language.FRENCH })
    }

    @Test
    fun `Bewertung bleibt, wenn die Datei außerhalb der App verschoben wird`() = runBlocking {
        image("Latein/a.jpg", "x prima")
        sorter.run()
        val memory = Memory(3, 1, dueStep = 9, dueAt = null, ratedAt = now)
        db.shots().update(shot("a.jpg").copy(memory = memory, note = "wichtig"))

        val griechisch = File(screenshots, "Griechisch").apply { mkdirs() }
        assertTrue(File(screenshots, "Latein/a.jpg").renameTo(File(griechisch, "a.jpg")))
        sorter.run()

        val moved = shot("a.jpg")
        assertEquals(Language.GREEK, moved.language)
        assertEquals("wichtig", moved.note)
        assertEquals(memory, moved.memory)
        assertEquals(1, db.shots().all().size)
    }

    @Test
    fun `verschwundene Bilder verlassen die Reihe und kommen mit Bewertung wieder`() = runBlocking {
        val file = image("Latein/a.jpg", "x prima")
        sorter.run()
        db.shots().update(shot("a.jpg").copy(memory = Memory(8, 5, null, now, now)))
        val content = file.readText()
        file.delete()
        sorter.run()
        assertEquals(ShotStatus.MISSING, shot("a.jpg").status)
        image("Latein/a.jpg", content)
        sorter.run()
        assertEquals(ShotStatus.ACTIVE, shot("a.jpg").status)
        assertEquals(8, shot("a.jpg").memory?.rating)
    }

    @Test
    fun `ein nicht erreichbarer Ordner gilt nicht als gelöscht`() = runBlocking {
        val card = File(storage.root, "karte").apply { mkdirs() }
        File(card, "Latein").mkdirs()
        File(card, "Latein/a.jpg").writeText("x prima")
        db.state().saveApp(io.github.jofly.duofly.data.AppState(extraFolders = listOf(card.path)))
        sorter.run()
        assertEquals(ShotStatus.ACTIVE, shot("a.jpg").status)
        val away = File(storage.root, "weg")
        assertTrue(card.renameTo(away))
        sorter.run()
        assertEquals(ShotStatus.ACTIVE, shot("a.jpg").status)
    }

    @Test
    fun `Papierkorb und zurück behält Platz und Bewertung`() = runBlocking {
        image("Latein/a.jpg", "x prima")
        image("Latein/b.jpg", "x secunda")
        sorter.run()
        val before = shot("a.jpg").copy(memory = Memory(2, 0, 4, null, now)).also { db.shots().update(it) }
        assertEquals(1, library.trash(listOf(before.id)).done.size)
        val trashed = shot("a.jpg")
        assertEquals(ShotStatus.TRASHED, trashed.status)
        assertFalse(File(screenshots, "Latein/a.jpg").exists())
        sorter.run()
        assertEquals("Der Abgleich lässt den Papierkorb in Ruhe", ShotStatus.TRASHED, shot("a.jpg").status)
        library.restore(listOf(before.id))
        assertEquals(before, shot("a.jpg"))
        assertTrue(File(screenshots, "Latein/a.jpg").exists())
    }

    @Test
    fun `ein entfernter Ordner nimmt seine Bilder aus der Reihe und bringt sie mit Bewertung zurück`() = runBlocking {
        val extra = File(storage.root, "Alt/Latein").apply { mkdirs() }
        File(extra, "a.png").apply { writeText("la salve"); setLastModified(now - 3_600_000) }
        image("Latein/b.png", "la vale")
        library.addFolder(File(storage.root, "Alt").path)
        sorter.run()
        assertEquals(2, db.shots().byStatus(ShotStatus.ACTIVE).size)
        db.shots().update(shot("a.png").copy(memory = Memory(3, 0, 5, null, now)))

        library.removeFolder(File(storage.root, "Alt").path)
        sorter.run()
        assertEquals(listOf("b.png"), db.shots().byStatus(ShotStatus.ACTIVE).map { it.fileName })
        assertTrue(File(extra, "a.png").exists())

        library.addFolder(File(storage.root, "Alt").path)
        sorter.run()
        assertEquals(ShotStatus.ACTIVE, shot("a.png").status)
        assertEquals(3, shot("a.png").memory?.rating)
    }

    @Test
    fun `alter Papierkorb wird geleert`() = runBlocking {
        image("Latein/a.jpg", "x prima")
        sorter.run()
        library.trash(listOf(shot("a.jpg").id))
        now += 29L * 24 * 60 * 60 * 1000
        sorter.run()
        assertEquals(1, db.shots().all().size)
        now += 2L * 24 * 60 * 60 * 1000
        sorter.run()
        assertTrue(db.shots().all().isEmpty())
        assertEquals(0, File(screenshots, ScreenshotFolders.TRASH).listFiles()!!.size)
    }

    @Test
    fun `was von einer früheren Installation im Papierkorb liegt, taucht dort auf und wird später geleert`() = runBlocking {
        image("${ScreenshotFolders.TRASH}/a.jpg", "la vetus")
        sorter.run()
        assertEquals(ShotStatus.TRASHED, shot("a.jpg").status)
        assertEquals(now, shot("a.jpg").trashedAt)
        now += 31L * 24 * 60 * 60 * 1000
        sorter.run()
        assertTrue(db.shots().all().isEmpty())
        assertEquals(0, File(screenshots, ScreenshotFolders.TRASH).listFiles()!!.size)
    }

    @Test
    fun `bricht die App zwischen Datei und Eintrag ab, findet der Abgleich das Bild mit Bewertung wieder`() = runBlocking {
        val file = image("Latein/a.jpg", "x prima")
        sorter.run()
        val before = shot("a.jpg").copy(memory = Memory(3, 0, 5, null, now)).also { db.shots().update(it) }
        val trash = File(screenshots, ScreenshotFolders.TRASH).apply { mkdirs() }
        assertTrue(file.renameTo(File(trash, "a.jpg")))
        sorter.run()
        assertEquals(ShotStatus.TRASHED, shot("a.jpg").status)
        assertEquals(before.memory, shot("a.jpg").memory)

        assertTrue(File(trash, "a.jpg").renameTo(file))
        sorter.run()
        assertEquals(before, shot("a.jpg"))
    }

    @Test
    fun `viele Bilder auf einmal wegwerfen und zurückholen`() = runBlocking {
        repeat(60) { image("Latein/bild$it.jpg", "x satz ${it / 3}") }
        sorter.run()
        val before = db.shots().all()
        val groups = before.groupBy { it.text }.values.map { group -> group.map { it.id } }
        assertEquals(40, library.keepFirstOfEach(groups).done.size)
        assertEquals(groups.map { it.first() }.toSet(), db.shots().byStatus(ShotStatus.ACTIVE).map { it.id }.toSet())
        assertEquals(60, library.putBack(before).done.size)
        assertEquals(before, db.shots().all())
    }

    @Test
    fun `Umziehen in eine andere Sprache rechnet die Rückkehr um`() = runBlocking {
        image("Latein/a.jpg", "x prima")
        sorter.run()
        val learn = LearnRepository(db)
        learn.switchTo(Language.LATIN)
        val state = db.state()
        state.saveBookmark(state.bookmark(Language.LATIN)!!.copy(step = 100))
        db.shots().update(shot("a.jpg").copy(memory = Memory(3, 1, dueStep = 107, dueAt = null, ratedAt = now)))
        library.assign(listOf(shot("a.jpg").id), Language.ITALIAN)
        val moved = shot("a.jpg")
        assertEquals(Language.ITALIAN, moved.language)
        assertEquals(7L, moved.memory?.dueStep)
        assertTrue(File(screenshots, "Italienisch/a.jpg").exists())
    }

    @Test
    fun `aussortierte Bilder kommen zurück in den Screenshot-Ordner und bleiben dort`() = runBlocking {
        image("Screenshot_20261201_100000_Duolingo.jpg", "la pluit")
        sorter.run()
        library.ignore(listOf(shot("Screenshot_20261201_100000_Duolingo.jpg").id))
        assertTrue(File(screenshots, "Screenshot_20261201_100000_Duolingo.jpg").exists())
        sorter.run()
        assertEquals(ShotStatus.IGNORED, shot("Screenshot_20261201_100000_Duolingo.jpg").status)
    }

    @Test
    fun `ersetztes Bild liegt noch im Papierkorb, Bewertung und Datum bleiben`() = runBlocking {
        val original = image("Latein/a.jpg", "x prima")
        val modified = original.lastModified()
        sorter.run()
        val memory = Memory(4, 1, 5, null, now)
        db.shots().update(shot("a.jpg").copy(memory = memory))
        val id = shot("a.jpg").id
        assertTrue(library.replaceImage(id, "jpg") { it.writeText("zugeschnitten") })
        val edited = db.shots().byId(id)!!
        assertEquals("zugeschnitten", edited.file.readText())
        assertEquals(modified, edited.file.lastModified())
        assertEquals(memory, edited.memory)
        val old = db.shots().byStatus(ShotStatus.TRASHED).single()
        assertEquals("x prima", old.file.readText())
        assertNull(old.memory)
        sorter.run()
        assertEquals("Der Abgleich hält das neue Bild nicht für ein fremdes", 2, db.shots().all().size)
    }

    @Test
    fun `ein zurückgeholtes Original teilt sich keinen Platz mit der bearbeiteten Fassung`() = runBlocking {
        image("Latein/a.jpg", "x prima")
        image("Latein/b.jpg", "x secunda")
        sorter.run()
        library.replaceImage(shot("a.jpg").id, "jpg") { it.writeText("zugeschnitten") }
        library.restore(db.shots().byStatus(ShotStatus.TRASHED).map { it.id })
        val row = db.shots().all().sortedBy { it.position }
        assertEquals(listOf(1L, 2L, 3L), row.map { it.position })
        assertEquals("x prima", row.last().file.readText())
    }

    @Test
    fun `Rückgängig stellt Sprache, Platz und Datei wieder her`() = runBlocking {
        image("Latein/a.jpg", "x prima")
        image("Latein/b.jpg", "x secunda")
        sorter.run()
        val before = db.shots().all()
        val ids = before.map { it.id }
        library.assign(ids, Language.GREEK)
        library.putBack(before)
        assertEquals(before, db.shots().all())
        library.trash(ids)
        library.putBack(before)
        assertEquals(before, db.shots().all())
        assertTrue(File(screenshots, "Latein/a.jpg").exists())
    }

    @Test
    fun `mehrere Bilder bekommen fortlaufende Namen`() = runBlocking {
        repeat(11) { image("Latein/Screenshot_202612${it + 10}_100000_Duolingo.jpg", "x $it") }
        sorter.run()
        val ids = db.shots().all().sortedBy { it.position }.map { it.id }
        assertEquals(11, library.renameAll(ids, "Lektion 4").done.size)
        assertEquals("Lektion 4 01.jpg", db.shots().byId(ids.first())!!.fileName)
        assertEquals("Lektion 4 11.jpg", db.shots().byId(ids.last())!!.fileName)
    }

    @Test
    fun `scheitert das Schreiben, bleibt das Original unberührt`() = runBlocking {
        image("Latein/a.jpg", "x prima")
        sorter.run()
        val ok = library.replaceImage(shot("a.jpg").id, "jpg") { throw java.io.IOException("Speicher voll") }
        assertFalse(ok)
        assertEquals("x prima", File(screenshots, "Latein/a.jpg").readText())
        assertEquals(1, db.shots().all().size)
    }

    @Test
    fun `Kopie landet am Ende der Reihe`() = runBlocking {
        image("Latein/a.jpg", "x prima")
        image("Latein/b.jpg", "x secunda")
        sorter.run()
        val id = library.addCopy(shot("a.jpg").id, "jpg") { it.writeText("bemalt") }
        assertNotNull(id)
        val copy = db.shots().byId(id!!)!!
        assertEquals("a bearbeitet.jpg", copy.fileName)
        assertTrue(copy.position > shot("b.jpg").position)
        // Absichtlich angelegt, also nicht doppelt.
        val texts = db.shots().observeTexts(Language.LATIN).first()
        assertTrue(DuplicateFinder.find(texts, db.shots().keptApart()).isEmpty())
        assertEquals("prima", copy.text)
    }

    @Test
    fun `von Duplikaten bleiben letzte Bewertung und alle Notizen`() = runBlocking {
        image("Latein/a.jpg", "x idem")
        image("Latein/b.jpg", "x idem")
        sorter.run()
        db.shots().update(shot("a.jpg").copy(note = "Endung!", memory = Memory(9, 6, null, now, now - 10)))
        db.shots().update(shot("b.jpg").copy(note = "Dativ", memory = Memory(2, 0, 3, null, now)))
        library.keepFirstOfEach(listOf(listOf(shot("a.jpg").id, shot("b.jpg").id)))
        assertEquals("Endung!\nDativ", shot("a.jpg").note)
        assertEquals(2, shot("a.jpg").memory?.rating)
        assertEquals(ShotStatus.TRASHED, shot("b.jpg").status)
    }

    @Test
    fun `Umbenennen behält Endung und weicht vorhandenen Namen aus`() = runBlocking {
        image("Latein/a.jpg", "x prima")
        image("Latein/Ablativ.jpg", "x secunda")
        sorter.run()
        val id = shot("a.jpg").id
        assertTrue(library.rename(id, "Ablativ"))
        assertEquals("Ablativ (2).jpg", db.shots().byId(id)!!.fileName)
        assertFalse(library.rename(id, "   "))
    }

    @Test
    fun `von Hand verbesserter Text wird nicht überschrieben`() = runBlocking {
        image("Latein/a.jpg", "x falsch gelesen")
        sorter.run()
        val id = shot("a.jpg").id
        library.setText(id, "Richtig gelesen!\n\n Correctly read ")
        sorter.readText(id)
        val shot = db.shots().byId(id)!!
        assertEquals("Richtig gelesen!\nCorrectly read", shot.text)
        assertEquals("richtig gelesen\ncorrectly read", shot.searchText)
    }

    @Test
    fun `liest unvollständige Texte einmal neu und behält den alten, wenn das nicht klappt`() = runBlocking {
        image("Latein/a.jpg", "la pueri in foro ludunt")
        image("Latein/b.jpg", "la")
        image("Latein/c.jpg", "la ganz anders")
        sorter.run()
        suspend fun old(name: String, text: String, isEdited: Boolean = false) =
            db.shots().update(shot(name).copy(text = text, searchText = text, textIsEdited = isEdited, readAgain = true))
        old("a.jpg", "ludunt")
        old("b.jpg", "alt")
        old("c.jpg", "von Hand", isEdited = true)

        sorter.run()

        assertEquals("pueri in foro ludunt", shot("a.jpg").searchText)
        assertEquals("alt", shot("b.jpg").text)
        assertEquals("von Hand", shot("c.jpg").text)
        assertEquals("danach ist nichts mehr zu lesen", 0, db.shots().countUnread())
    }
}