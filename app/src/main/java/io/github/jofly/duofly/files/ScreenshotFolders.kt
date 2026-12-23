package io.github.jofly.duofly.files

import io.github.jofly.duofly.data.Language
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Welche Ordner durchgesehen werden. */
data class FolderChoice(
    /** Selbst hinzugefügte. */
    val extra: List<String> = emptyList(),
    /** Übliche Screenshot-Ordner, aus denen nichts Neues kommen soll. */
    val skipped: List<String> = emptyList(),
)

/** Eine gefundene Bilddatei und was ihr Ordner über sie verrät. */
data class FoundImage(
    val file: File,
    val sizeBytes: Long,
    val modifiedAt: Long,
    /** Liegt schon im Ordner einer Sprache. */
    val language: Language?,
    /** Liegt in einem Ordner, der nach Duolingo benannt ist. */
    val isInDuolingoFolder: Boolean,
    /** Liegt im Papierkorb der App, etwa seit einer früheren Installation. */
    val isInTrash: Boolean = false,
)

/** Ergebnis eines Rundgangs durch die Ordner. */
class FolderScan(
    val images: List<FoundImage>,
    /** Ordner, die sich lesen ließen. Nur unter ihnen darf eine fehlende Datei als gelöscht gelten. */
    val readableFolders: List<File>,
)

/**
 * Kennt die Screenshot-Ordner der verschiedenen Hersteller und die Sprachordner darin.
 *
 * Aufbau: `Screenshots/` enthält neue Bilder, `Screenshots/Latein/`, `Screenshots/Griechisch/` … die
 * sortierten. Schon vorhandene Sprachordner mit anderem Namen („Latin“, „Duolingo Francais“) werden
 * weiterbenutzt.
 */
class ScreenshotFolders(val storage: File) {
    private val foreignNames = ConcurrentHashMap<Pair<File, Language>, File>()

    /** Übliche Orte; Samsung und Xiaomi nehmen DCIM, Google und die meisten anderen Pictures. */
    fun usual(): List<File> = USUAL.map { File(storage, it) }.filter { it.isDirectory }

    fun roots(choice: FolderChoice): List<File> =
        (usual() + choice.extra.map(::File).filter { it.isDirectory }).distinctBy { it.path }

    /** Ordner, in denen neue Screenshots gesucht werden. */
    fun watched(choice: FolderChoice): List<File> = roots(choice).filter { it.path !in choice.skipped }

    /** Der Ordner, in dem Neues angelegt wird, wenn ein Bild nicht schon in einem der Hauptordner liegt. */
    fun main(choice: FolderChoice): File = watched(choice).firstOrNull() ?: File(storage, USUAL.first())

    /** Aus abgewählten Ordnern kommen nur noch die Bilder, die dort schon in Sprachordnern liegen. */
    fun scan(choice: FolderChoice): FolderScan {
        val images = LinkedHashMap<String, FoundImage>()
        val readable = ArrayList<File>()

        fun add(file: File, language: Language?, isDuolingo: Boolean, isInTrash: Boolean = false) {
            val size = file.length()
            if (size > 0) images[file.path] =
                FoundImage(file, size, file.lastModified(), language, isDuolingo, isInTrash)
        }

        fun visit(folder: File, language: Language?, isDuolingo: Boolean, depth: Int, skipsLoose: Boolean = false) {
            val children = folder.listFiles() ?: return
            readable += folder
            for (child in children) {
                if (child.name == TRASH) {
                    child.listFiles()?.filter(::isImage)?.forEach { add(it, null, isDuolingo = true, isInTrash = true) }
                }
                if (child.name.startsWith(".")) continue
                if (child.isDirectory) {
                    val own = Language.ofFolder(child.name)
                    when {
                        depth >= MAX_DEPTH -> Unit
                        own != null -> visit(child, own, isDuolingo = true, depth + 1)
                        // Unterordner eines Sprachordners („Latein/Lektion 3“) gehören zur selben Sprache.
                        language != null -> visit(child, language, isDuolingo = true, depth + 1)
                        "duolingo" in child.name.lowercase() -> visit(child, null, isDuolingo = true, depth + 1)
                    }
                } else if (!skipsLoose && isImage(child)) {
                    add(child, language, isDuolingo)
                }
            }
        }
        for (root in roots(choice)) {
            visit(root, Language.ofFolder(root.name), "duolingo" in root.name.lowercase(), depth = 0, skipsLoose = root.path in choice.skipped)
        }
        return FolderScan(images.values.toList(), readable.distinctBy { it.path })
    }

    /** Der Ordner einer Sprache unterhalb von [root]; ein vorhandener passender wird weiterbenutzt. */
    fun languageFolder(root: File, language: Language): File {
        val usual = File(root, language.label)
        if (usual.isDirectory) return usual
        // Gemerkt, denn in [root] können tausende neue Bilder liegen; für jedes alle durchzusehen, dauert.
        foreignNames[root to language]?.takeIf { it.isDirectory }?.let { return it }
        val existing = root.listFiles()
            ?.find { it.isDirectory && !it.name.startsWith(".") && Language.ofFolder(it.name) == language }
            ?: return usual
        foreignNames[root to language] = existing
        return existing
    }

    /** Der Hauptordner, zu dem eine Datei gehört. */
    fun rootOf(file: File, choice: FolderChoice): File =
        roots(choice).filter { file.path.startsWith(it.path + File.separator) }.maxByOrNull { it.path.length }
            ?.takeIf { Language.ofFolder(it.name) == null }
            ?: main(choice)

    fun trashFolder(root: File): File = File(root, TRASH)

    /**
     * Übersetzt einen Ordner aus der Android-Auswahl („primary:DCIM/Duo“) in einen Dateipfad.
     *
     * @return null, wenn er nicht auf dem Gerät oder seiner SD-Karte liegt
     */
    fun ofDocument(authority: String?, documentId: String): File? {
        if (authority != LOCAL_FILES || ":" !in documentId) return null
        val path = documentId.substringAfter(":")
        val volume = when (val name = documentId.substringBefore(":")) {
            "primary" -> storage
            "home" -> File(storage, "Documents")
            else -> File("/storage", name)
        }
        return if (path.isEmpty()) volume else File(volume, path)
    }

    companion object {
        const val TRASH = ".DuoFly-Papierkorb"
        private const val MAX_DEPTH = 3
        private const val LOCAL_FILES = "com.android.externalstorage.documents"
        private val USUAL = listOf(
            "DCIM/Screenshots", "Pictures/Screenshots", "Screenshots", "Pictures/Screenshot", "DCIM/Screenshot",
        )
        private val IMAGE_TYPES = setOf("jpg", "jpeg", "png", "webp", "heic", "heif")

        fun isImage(file: File): Boolean =
            file.extension.lowercase() in IMAGE_TYPES && !file.name.startsWith(".")
    }
}
