package io.github.jofly.duofly.files

import io.github.jofly.duofly.data.Language
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FilesTest {
    @Test
    fun `Ordner aus der Android-Auswahl werden zu Pfaden`() {
        val folders = ScreenshotFolders(File("/storage/emulated/0"))
        val local = "com.android.externalstorage.documents"
        assertEquals(File("/storage/emulated/0/DCIM/Duo"), folders.ofDocument(local, "primary:DCIM/Duo"))
        assertEquals(File("/storage/12AB-34CD/Bilder"), folders.ofDocument(local, "12AB-34CD:Bilder"))
        assertEquals(File("/storage/emulated/0/Documents/Duo"), folders.ofDocument(local, "home:Duo"))
        assertEquals(null, folders.ofDocument("com.google.android.apps.docs.storage", "acc=1;doc=2"))
    }

    @get:Rule
    val storage = TemporaryFolder()

    private fun image(path: String, content: String = "bild"): File =
        File(storage.root, path).apply {
            parentFile!!.mkdirs()
            writeText(content)
        }

    @Test
    fun `findet neue Bilder, Sprachordner und Duolingo-Ordner`() {
        image("DCIM/Screenshots/neu.jpg")
        image("DCIM/Screenshots/Latin/a.png")
        image("DCIM/Screenshots/Latein/Lektion 3/b.png")
        image("DCIM/Screenshots/Duolingo/c.jpg")
        image("DCIM/Screenshots/Duolingo/Greek/d.webp")
        image("DCIM/Screenshots/Rezepte/kuchen.jpg")
        image("DCIM/Screenshots/notiz.txt")
        image("DCIM/Screenshots/.DuoFly-Papierkorb/weg.jpg")
        image("DCIM/Camera/foto.jpg")

        val found = ScreenshotFolders(storage.root).scan(FolderChoice()).images.associateBy { it.file.name }

        assertEquals(setOf("neu.jpg", "a.png", "b.png", "c.jpg", "d.webp", "weg.jpg"), found.keys)
        assertNull(found.getValue("neu.jpg").language)
        assertEquals(Language.LATIN, found.getValue("a.png").language)
        assertEquals(Language.LATIN, found.getValue("b.png").language)
        assertEquals(Language.GREEK, found.getValue("d.webp").language)
        assertTrue(found.getValue("c.jpg").isInDuolingoFolder)
        assertEquals(listOf("weg.jpg"), found.values.filter { it.isInTrash }.map { it.file.name })
    }

    @Test
    fun `benutzt vorhandene Sprachordner weiter`() {
        val folders = ScreenshotFolders(storage.root)
        val root = File(storage.root, "DCIM/Screenshots").apply { mkdirs() }
        assertEquals("Griechisch", folders.languageFolder(root, Language.GREEK).name)
        File(root, "Duolingo Greek").mkdirs()
        assertEquals("Duolingo Greek", folders.languageFolder(root, Language.GREEK).name)
        File(root, "Griechisch").mkdirs()
        assertEquals("Griechisch", folders.languageFolder(root, Language.GREEK).name)
    }

    @Test
    fun `verschiebt, ohne etwas zu überschreiben`() {
        val first = image("a/bild.jpg", "eins").apply { setLastModified(1_600_000_000_000) }
        image("b/bild.jpg", "zwei")
        image("b/bild (2).jpg", "drei")
        val target = FileMover.move(first, File(storage.root, "b"))
        assertEquals("bild (3).jpg", target.name)
        assertEquals("eins", target.readText())
        assertEquals(1_600_000_000_000, target.lastModified())
        assertEquals("zwei", File(storage.root, "b/bild.jpg").readText())
    }

    @Test
    fun `macht aus Eingaben gültige Dateinamen`() {
        val old = File("Screenshot_1.jpg")
        assertEquals("Meine Notiz.jpg", FileMover.cleanName("  Meine   Notiz ", old))
        assertEquals("Meine Notiz.jpg", FileMover.cleanName("Meine Notiz.jpg", old))
        assertEquals("was ist das.jpg", FileMover.cleanName("was/ist:das?", old))
        assertEquals("versteckt.jpg", FileMover.cleanName("...versteckt", old))
        assertNull(FileMover.cleanName(" / ", old))
    }
}
