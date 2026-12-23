package io.github.jofly.duofly.files

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jofly.duofly.data.DuoDatabase
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.data.QuizState
import io.github.jofly.duofly.data.Shot
import io.github.jofly.duofly.data.ShotStatus
import io.github.jofly.duofly.recognize.Look
import io.github.jofly.duofly.recognize.Reading
import java.io.File
import kotlin.random.Random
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
@Config(sdk = [36])
class GrouperTest {
    @get:Rule
    val storage = TemporaryFolder()
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), DuoDatabase::class.java).build()
    private val screenshots by lazy { File(storage.root, "DCIM/Screenshots").apply { mkdirs() } }
    private val library by lazy { Library(db, ScreenshotFolders(storage.root)) }

    /** Erste Zeile: „Sprache Aussehen“, danach der Text. Gleiches Aussehen heißt gleiche Übung. */
    private val looks = object : LookReader {
        override suspend fun look(file: File) = lookOf(file.readLines().first().split(' ')[1].hashCode())
        override suspend fun lines(file: File) = file.readLines().drop(1)
    }
    private val sorter by lazy {
        val reader = ShotReader { file, _, _, _ ->
            val language = Language.ofCode(file.readLines().first().split(' ')[0])
            if (language == null) Reading(Reading.Origin.SOMETHING_ELSE, null, null, "")
            else Reading(Reading.Origin.DUOLINGO, language, null, file.readLines().drop(1).joinToString("\n"))
        }
        Sorter(db, ScreenshotFolders(storage.root), library, reader, grouper = Grouper(db, library, looks))
    }

    @After
    fun close() = db.close()

    private fun lookOf(seed: Int): Look {
        val random = Random(seed)
        return Look(IntArray(Look.WIDTH * Look.HEIGHT) { if (it % Look.WIDTH == 0 || random.nextInt(3) > 0) -1 else random.nextInt(4) * 0x404040 })
    }

    private fun image(time: String, app: String, content: String) = "Screenshot_20261201_${time}_$app.jpg".also {
        File(screenshots, it).writeText(content)
    }

    private suspend fun shot(name: String): Shot = db.shots().all().single { it.fileName == name }

    @Test
    fun `das graue Fenster über derselben Übung gehört zum Bild davor`() = runBlocking {
        val first = image("100000", "Duolingo", "la a\npuella rosam amat\ndas Mädchen liebt die Rose")
        val popup = image("100010", "Duolingo", "la a\npuella amat\ndas Mädchen liebt die Rose")
        val other = image("100030", "Duolingo", "la b\ncanis dormit\nder Hund schläft")
        sorter.run()
        assertNull(shot(first).groupId)
        assertEquals(shot(first).id, shot(popup).groupId)
        assertNull(shot(other).groupId)
        assertEquals(2, db.shots().quizItemVector(Language.LATIN).size)
    }

    @Test
    fun `sieht es gleich aus, hat aber einen anderen Satz, bleibt es allein`() = runBlocking {
        image("100000", "Duolingo", "la a\npuella rosam amat\ndas Mädchen liebt die Rose")
        val other = image("100020", "Duolingo", "la a\ncanis hodie dormit\nheute schläft ein Hund")
        sorter.run()
        assertNull(shot(other).groupId)
    }

    @Test
    fun `eine Wörterbuchseite kommt zur Übung und in deren Ordner`() = runBlocking {
        val first = image("100000", "Duolingo", "en a\nwe walked along the harbour\nwir gingen am Hafen entlang")
        val book = image("100100", "Wörterbuch", "xx b\nÜbersetzungen DE/EN\nSubstantive\nharbour Hafen {m}\nharbour Zuflucht {f}")
        val second = image("100130", "Wörterbuch", "xx c\nÜbersetzungen DE/EN\nVerben\nto harbour hegen")
        val chat = image("100200", "Messenger", "xx d\nBis gleich am Bahnhof!\nJa, bis gleich")
        val late = image("110000", "Wörterbuch", "xx b\nÜbersetzungen DE/EN\nSubstantive\nharbour Hafen {m}")
        sorter.run()
        val head = shot(first).id
        assertEquals(head, shot(book).groupId)
        assertEquals("auch die nächste Seite", head, shot(second).groupId)
        assertTrue(File(screenshots, "Englisch/$book").exists())
        assertTrue("Text ist durchsuchbar", "zuflucht" in shot(book).searchText)
        assertEquals(ShotStatus.IGNORED, shot(chat).status)
        assertTrue(File(screenshots, chat).exists())
        assertEquals("zu lange danach", ShotStatus.IGNORED, shot(late).status)
        assertEquals(0, db.shots().countToCompare(Grouper.WINDOW))
    }

    private suspend fun groupOfThree(): List<Long> {
        val names = (1..3).map { image("10000$it", "Duolingo", "la a$it\nverbum numerus $it$it$it") }
        sorter.run()
        val ids = names.map { shot(it).id }
        library.group(ids)
        db.shots().setQuizItem(ids[0], 3, isReady = false, onLearnRoll = true, tasksBlocked = 2)
        return ids
    }

    private val state = QuizState(3, null, isReady = false, onLearnRoll = true, tasksBlocked = 2)

    @Test
    fun `wird das erste Bild gelöscht, übernimmt das zweite, und Rückgängig stellt alles her`() = runBlocking {
        val ids = groupOfThree()
        val before = db.shots().all()
        library.trash(listOf(ids[0]))
        val second = db.shots().byId(ids[1])!!
        assertNull(second.groupId)
        assertEquals(state, second.quiz)
        assertEquals(ids[1], db.shots().byId(ids[2])!!.groupId)
        library.putBack(before)
        assertEquals(before, db.shots().all())
    }

    @Test
    fun `lösen macht aus einem Bild wieder eine eigene Karte`() = runBlocking {
        val ids = groupOfThree()
        library.ungroup(ids[0])
        assertNull(db.shots().byId(ids[0])!!.groupId)
        assertEquals(state, db.shots().byId(ids[1])!!.quiz)
        assertEquals(ids[1], db.shots().byId(ids[2])!!.groupId)
        library.ungroup(ids[2])
        assertEquals(3, db.shots().quizItemVector(Language.LATIN).size)
        sorter.run()
        assertEquals("die App gruppiert nicht gegen den Willen neu", 3, db.shots().quizItemVector(Language.LATIN).size)
    }

    @Test
    fun `eine Gruppe zieht gemeinsam in eine andere Sprache um`() = runBlocking {
        val ids = groupOfThree()
        library.assign(listOf(ids[1]), Language.ITALIAN)
        val moved = db.shots().byIds(ids)
        assertTrue(moved.all { it.language == Language.ITALIAN && it.file.exists() })
        assertEquals(listOf(null, ids[0], ids[0]), ids.map { id -> moved.single { it.id == id }.groupId })
    }

    @Test
    fun `aus einem abgewählten Ordner kommt nichts Neues, Einsortiertes bleibt`() = runBlocking {
        val sorted = image("100000", "Duolingo", "la a\nprima")
        val junk = image("100100", "Browser", "xx b\nirgendwas")
        sorter.run()
        library.setFolderSkipped(screenshots.path, true)
        val new = image("100200", "Duolingo", "la c\nsecunda")
        sorter.run()
        assertEquals(listOf(sorted), db.shots().all().map { it.fileName })
        assertEquals(ShotStatus.ACTIVE, shot(sorted).status)
        assertTrue(File(screenshots, junk).exists() && File(screenshots, new).exists())
        library.setFolderSkipped(screenshots.path, false)
        sorter.run()
        assertEquals(3, db.shots().all().size)
        assertFalse(File(screenshots, new).exists())
    }
}
