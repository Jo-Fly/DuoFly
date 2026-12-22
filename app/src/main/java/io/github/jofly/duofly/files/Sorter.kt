package io.github.jofly.duofly.files

import androidx.room.withTransaction
import io.github.jofly.duofly.data.AppState
import io.github.jofly.duofly.data.DuoDatabase
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.data.Shot
import io.github.jofly.duofly.data.ShotFile
import io.github.jofly.duofly.data.ShotStatus
import io.github.jofly.duofly.recognize.FileNameHints
import io.github.jofly.duofly.recognize.Reading
import io.github.jofly.duofly.recognize.TextKey
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex

/** Liest einen Screenshot; in Tests durch eine Attrappe ersetzt. */
fun interface ShotReader {
    suspend fun read(file: File, isKnownDuolingo: Boolean, neighbour: Language?, language: Language?): Reading?
}

sealed interface SortProgress {
    data object Idle : SortProgress

    /** Die Ordner werden mit der Datenbank abgeglichen. */
    data object Searching : SortProgress

    /** Neue Bilder werden erkannt und einsortiert. */
    data class Sorting(val done: Int, val total: Int) : SortProgress

    /** Bilder, die schon in Sprachordnern lagen, bekommen ihren Text für Suche und Duplikate. */
    data class Reading(val done: Int, val total: Int) : SortProgress
}

/** Hält Ordner und Datenbank auf demselben Stand und sortiert neue Duolingo-Screenshots ein. */
class Sorter(
    private val db: DuoDatabase,
    private val folders: ScreenshotFolders,
    private val library: Library,
    private val reader: ShotReader,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val shots = db.shots()
    private val running = Mutex()
    private val _progress = MutableStateFlow<SortProgress>(SortProgress.Idle)
    val progress: StateFlow<SortProgress> = _progress.asStateFlow()

    /**
     * Ein vollständiger Durchlauf. Läuft schon einer, passiert nichts.
     *
     * @param sortNew auch neue Bilder einsortieren, nicht nur abgleichen
     * @param minAge so alt (Millisekunden) muss ein Bild sein; frische will man vielleicht noch teilen
     * @param keepGoing wird vor jedem Bild gefragt; bei „nein“ geht es beim nächsten Mal hier weiter
     */
    suspend fun run(sortNew: Boolean = true, minAge: Long = 0, keepGoing: () -> Boolean = { true }): Boolean {
        if (!running.tryLock()) return false
        try {
            _progress.value = SortProgress.Searching
            sync()
            library.purge()
            if (sortNew) sortNew(minAge, keepGoing)
            readMissingTexts(keepGoing)
            library.exclusively { library.flushGallery() }
            db.withTransaction {
                val state = db.state().app() ?: AppState()
                db.state().saveApp(state.copy(lastScanAt = clock()))
            }
            return true
        } finally {
            _progress.value = SortProgress.Idle
            running.unlock()
        }
    }

    // --- Abgleich ---

    /** Übernimmt, was außerhalb der App passiert ist: neue, verschobene, geänderte, gelöschte Dateien. */
    suspend fun sync() = library.exclusively {
        val scan = folders.scan(library.extraFolders())
        val known = shots.files()
        val knownPaths = known.mapTo(HashSet()) { it.path }
        val foundPaths = scan.images.associateBy { it.file.path }

        val gone = known.filter { it.status != ShotStatus.TRASHED && it.path !in foundPaths && scan.misses(it.path) }
        val lost = gone.groupByTo(HashMap()) { it.fingerprint }
        val fresh = ArrayList<FoundImage>()
        val moved = ArrayList<Pair<ShotFile, FoundImage>>()
        for (image in scan.images) {
            if (image.file.path in knownPaths) continue
            // Gleicher Name und gleiche Größe wie ein verschwundenes Bild: Es wurde nur verschoben.
            val old = lost[image.fingerprint]?.removeLastOrNull()
            if (old != null) moved += old to image else fresh += image
        }

        db.withTransaction {
            for ((old, image) in moved) follow(old, image)
            val movedIds = moved.mapTo(HashSet()) { it.first.id }
            for (file in gone) if (file.id !in movedIds) forget(file)
            for (file in known) foundPaths[file.path]?.let { refresh(file, it) }
            add(fresh)
        }
    }

    private suspend fun follow(old: ShotFile, image: FoundImage) {
        val shot = shots.byId(old.id) ?: return
        val language = image.language ?: shot.language
        val changesLanguage = language != null && language != shot.language
        shots.update(
            shot.copy(
                path = image.file.path,
                language = language,
                status = if (language != null) ShotStatus.ACTIVE else shot.status,
                position = if (changesLanguage) shots.lastPosition(language!!) + 1 else shot.position,
                trashedAt = null,
            ),
        )
    }

    private suspend fun forget(file: ShotFile) {
        when (file.status) {
            // Bewertung und Notiz bleiben, falls das Bild wieder auftaucht (etwa von der SD-Karte).
            ShotStatus.ACTIVE -> shots.byId(file.id)?.let {
                shots.update(it.copy(status = ShotStatus.MISSING, trashedAt = clock()))
            }
            ShotStatus.MISSING, ShotStatus.TRASHED -> Unit
            else -> shots.delete(file.id)
        }
    }

    private suspend fun refresh(file: ShotFile, image: FoundImage) {
        if (file.status == ShotStatus.MISSING) {
            shots.byId(file.id)?.let { shots.update(it.copy(status = ShotStatus.ACTIVE, trashedAt = null)) }
        }
        if (file.sizeBytes != image.sizeBytes || file.modifiedAt != image.modifiedAt) {
            shots.setFileFacts(file.id, image.sizeBytes, image.modifiedAt)
        }
    }

    private suspend fun add(images: List<FoundImage>) {
        val positions = HashMap<Language, Long>()
        val rows = images
            .map { it to FileNameHints.parse(it.file.name) }
            .sortedWith(compareBy({ (image, hints) -> hints.takenAt ?: image.modifiedAt }, { it.first.file.name }))
            .map { (image, hints) ->
                val language = image.language
                val position = language?.let {
                    val next = (positions[it] ?: shots.lastPosition(it)) + 1
                    positions[it] = next
                    next
                }
                Shot(
                    path = image.file.path,
                    status = when {
                        language != null -> ShotStatus.ACTIVE
                        hints.saysOtherApp && !image.isInDuolingoFolder -> ShotStatus.IGNORED
                        else -> ShotStatus.NEW
                    },
                    language = language,
                    position = position ?: 0,
                    takenAt = hints.takenAt ?: image.modifiedAt,
                    modifiedAt = image.modifiedAt,
                    sizeBytes = image.sizeBytes,
                )
            }
        rows.chunked(200).forEach { shots.insertAll(it) }
    }

    /** Fehlt die Datei wirklich, oder ist nur ihr Ordner gerade nicht erreichbar? */
    private fun FolderScan.misses(path: String): Boolean =
        readableFolders.any { path.startsWith(it.path + File.separator) } && !File(path).exists()

    private val ShotFile.fingerprint get() = File(path).name to sizeBytes
    private val FoundImage.fingerprint get() = file.name to sizeBytes

    // --- Erkennen und einsortieren ---

    private suspend fun sortNew(minAge: Long, keepGoing: () -> Boolean) {
        val total = shots.countNew()
        var done = 0
        while (keepGoing()) {
            val batch = shots.nextNew(clock() - minAge, BATCH)
            if (batch.isEmpty()) return
            for (shot in batch) {
                if (!keepGoing()) return
                _progress.value = SortProgress.Sorting(done, maxOf(total, done + 1))
                sortOne(shot)
                done++
            }
        }
    }

    private suspend fun sortOne(shot: Shot) {
        val hints = FileNameHints.parse(shot.fileName)
        val isInDuolingoFolder = "duolingo" in shot.file.parentFile?.name.orEmpty().lowercase()
        val neighbour = shots.neighbourLanguage(shot.takenAt, shot.takenAt - SESSION, shot.takenAt + SESSION)
        val reading = readSafely(shot, hints.saysDuolingo || isInDuolingoFolder, neighbour, null)
        library.exclusively {
            // In der Zwischenzeit kann der Mensch das Bild selbst verschoben oder gelöscht haben.
            val current = shots.byId(shot.id)?.takeIf { it.status == ShotStatus.NEW && it.path == shot.path }
            if (current == null) return@exclusively
            if (!current.file.exists()) {
                shots.delete(current.id)
                return@exclusively
            }
            val read = current.copy(text = reading?.text, searchText = TextKey.of(reading?.text.orEmpty()))
            val language = reading?.language
            val isMine = reading?.origin == Reading.Origin.DUOLINGO ||
                (reading?.origin == Reading.Origin.MAYBE && reading.guess != null)
            when {
                !isMine -> shots.update(current.copy(status = ShotStatus.IGNORED))
                language == null -> shots.update(read.copy(status = ShotStatus.UNSURE, guess = reading?.guess))
                else -> try {
                    library.place(read, language)
                } catch (e: IOException) {
                    shots.update(read.copy(status = ShotStatus.UNSURE, guess = language))
                }
            }
        }
    }

    private suspend fun readMissingTexts(keepGoing: () -> Boolean) {
        val total = shots.countUnread()
        var done = 0
        while (keepGoing()) {
            val batch = shots.nextUnread(BATCH)
            if (batch.isEmpty()) return
            for (shot in batch) {
                if (!keepGoing()) return
                _progress.value = SortProgress.Reading(done, maxOf(total, done + 1))
                readText(shot)
                done++
            }
        }
    }

    /** Liest den Text eines Bildes neu, zum Beispiel nach dem Zuschneiden. */
    suspend fun readText(id: Long) {
        shots.byId(id)?.let { readText(it) }
    }

    private suspend fun readText(shot: Shot) {
        val text = readSafely(shot, isKnownDuolingo = true, neighbour = null, language = shot.language)?.text.orEmpty()
        shots.setText(shot.id, text, TextKey.of(text))
    }

    private suspend fun readSafely(shot: Shot, isKnownDuolingo: Boolean, neighbour: Language?, language: Language?) =
        try {
            reader.read(shot.file, isKnownDuolingo, neighbour, language)
        } catch (e: IOException) {
            null
        }

    private companion object {
        const val BATCH = 20

        /** Screenshots innerhalb von zehn Minuten gehören meist zur selben Übungsrunde. */
        const val SESSION = 10 * 60 * 1000L
    }
}
