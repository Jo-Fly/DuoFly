package io.github.jofly.duofly.files

import android.util.Log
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
import kotlinx.coroutines.CancellationException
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

    sealed interface Counted : SortProgress {
        val done: Int
        val total: Int

        /** Geschätzt nach dem bisherigen Tempo; null, solange es dafür zu früh ist. */
        val minutesLeft: Int?
        val left: Int get() = total - done
    }

    /** Neue Bilder werden erkannt und einsortiert. */
    data class Sorting(override val done: Int, override val total: Int, override val minutesLeft: Int? = null) : Counted

    /** Bilder, die schon in Sprachordnern lagen, bekommen ihren Text für Suche und Duplikate. */
    data class Reading(override val done: Int, override val total: Int, override val minutesLeft: Int? = null) : Counted

    /** Bilder werden mit denen kurz davor verglichen, ob sie als Gruppe zusammengehören. */
    data class Grouping(override val done: Int, override val total: Int, override val minutesLeft: Int? = null) : Counted
}

/** Hält Ordner und Datenbank auf demselben Stand und sortiert neue Duolingo-Screenshots ein. */
class Sorter(
    private val db: DuoDatabase,
    private val folders: ScreenshotFolders,
    private val library: Library,
    private val reader: ShotReader,
    private val backup: Backup? = null,
    private val grouper: Grouper? = null,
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
            val startedAt = clock()
            backup?.restoreFolders()
            sync()
            backup?.restore()
            library.purge()
            if (sortNew) sortNew(minAge, keepGoing)
            readMissingTexts(keepGoing)
            if (sortNew) findGroups(keepGoing)
            library.exclusively { library.flushGallery() }
            db.withTransaction {
                val state = db.state().app() ?: AppState()
                // Der Beginn zählt: Was während des Einsortierens dazukam, hat dieser Rundgang nicht gesehen.
                db.state().saveApp(state.copy(lastScanAt = startedAt))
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
        val scan = folders.scan(library.folderChoice())
        val known = shots.files()
        val knownPaths = known.mapTo(HashSet()) { it.path }
        val foundPaths = scan.images.associateBy { it.file.path }

        val gone = known.filter { it.path !in foundPaths && scan.misses(it.path) }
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
            library.mendGroups()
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
                status = when {
                    image.isInTrash -> ShotStatus.TRASHED
                    language != null -> ShotStatus.ACTIVE
                    shot.status == ShotStatus.TRASHED -> ShotStatus.UNSURE
                    else -> shot.status
                },
                position = if (changesLanguage) shots.lastPosition(language!!) + 1 else shot.position,
                trashedAt = if (image.isInTrash) clock() else null,
            ),
        )
    }

    private suspend fun forget(file: ShotFile) {
        when (file.status) {
            // Bewertung und Notiz bleiben, falls das Bild wieder auftaucht (etwa von der SD-Karte).
            ShotStatus.ACTIVE -> shots.byId(file.id)?.let {
                shots.update(it.copy(status = ShotStatus.MISSING, trashedAt = clock()))
            }
            ShotStatus.MISSING -> Unit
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
                        image.isInTrash -> ShotStatus.TRASHED
                        language != null -> ShotStatus.ACTIVE
                        hints.saysOtherApp && !image.isInDuolingoFolder -> ShotStatus.IGNORED
                        else -> ShotStatus.NEW
                    },
                    language = language,
                    position = position ?: 0,
                    takenAt = hints.takenAt ?: image.modifiedAt,
                    modifiedAt = image.modifiedAt,
                    sizeBytes = image.sizeBytes,
                    trashedAt = if (image.isInTrash) clock() else null,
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
        val startedAt = clock()
        var done = 0
        var failures = 0
        while (keepGoing()) {
            val batch = shots.nextNew(clock() - minAge, BATCH)
            if (batch.isEmpty()) return
            for (shot in batch) {
                if (!keepGoing()) return
                // Neu gezählt, weil während eines langen Durchlaufs weitere Screenshots dazukommen.
                val total = done + shots.countNew()
                _progress.value = SortProgress.Sorting(done, total, minutesLeft(startedAt, done, total))
                failures = if (sortOne(shot)) 0 else failures + 1
                if (failures == GIVE_UP) return
                done++
            }
        }
    }

    /** @return false, wenn die Erkennung an dem Bild gescheitert ist */
    private suspend fun sortOne(shot: Shot): Boolean {
        val hints = FileNameHints.parse(shot.fileName)
        val isInDuolingoFolder = "duolingo" in shot.file.parentFile?.name.orEmpty().lowercase()
        val neighbour = shots.neighbourLanguage(shot.takenAt, shot.takenAt - SESSION, shot.takenAt + SESSION)
        val attempt = tryToRead(shot, hints.saysDuolingo || isInDuolingoFolder, neighbour, null)
        val reading = attempt.getOrNull()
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
                // Lieber von Hand zuordnen lassen, als ein Bild stillschweigend liegen zu lassen.
                attempt.isFailure -> shots.update(read.copy(status = ShotStatus.UNSURE, guess = neighbour))
                !isMine -> shots.update(current.copy(status = ShotStatus.IGNORED))
                language == null -> shots.update(read.copy(status = ShotStatus.UNSURE, guess = reading?.guess))
                else -> try {
                    library.place(read, language)
                } catch (e: IOException) {
                    shots.update(read.copy(status = ShotStatus.UNSURE, guess = language))
                }
            }
        }
        return attempt.isSuccess
    }

    private suspend fun readMissingTexts(keepGoing: () -> Boolean) {
        val startedAt = clock()
        var done = 0
        var failures = 0
        while (keepGoing()) {
            val batch = shots.nextUnread(BATCH)
            if (batch.isEmpty()) return
            for (shot in batch) {
                if (!keepGoing()) return
                val total = done + shots.countUnread()
                _progress.value = SortProgress.Reading(done, total, minutesLeft(startedAt, done, total))
                failures = if (readText(shot)) 0 else failures + 1
                if (failures == GIVE_UP) return
                done++
            }
        }
    }

    private suspend fun findGroups(keepGoing: () -> Boolean) {
        if (grouper == null) return
        val startedAt = clock()
        var done = 0
        while (keepGoing()) {
            val batch = grouper.next(BATCH)
            if (batch.isEmpty()) return
            val total = done + grouper.left()
            for (shot in batch) {
                if (!keepGoing()) return
                _progress.value = SortProgress.Grouping(done, total, minutesLeft(startedAt, done, total))
                grouper.compare(shot)
                done++
            }
        }
    }

    private fun minutesLeft(startedAt: Long, done: Int, total: Int): Int? =
        if (done < 10) null else ((clock() - startedAt) / done * (total - done) / 60_000).toInt()

    /** Liest den Text eines Bildes neu, zum Beispiel nach dem Zuschneiden. */
    suspend fun readText(id: Long) {
        shots.byId(id)?.let { readText(it) }
    }

    private suspend fun readText(shot: Shot): Boolean {
        val attempt = tryToRead(shot, isKnownDuolingo = true, neighbour = null, language = shot.language)
        val found = attempt.getOrNull()?.text.orEmpty()
        // Beim Vervollständigen ist der alte Text immer noch besser als keiner.
        val text = if (found.isEmpty() && shot.readAgain) shot.text.orEmpty() else found
        shots.setText(shot.id, text, TextKey.of(text))
        return attempt.isSuccess
    }

    /** Ein einzelnes Bild, an dem die Erkennung scheitert, darf den Durchlauf nicht abbrechen. */
    private suspend fun tryToRead(
        shot: Shot,
        isKnownDuolingo: Boolean,
        neighbour: Language?,
        language: Language?,
    ): Result<Reading?> = try {
        Result.success(reader.read(shot.file, isKnownDuolingo, neighbour, language))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("DuoFly", "Nicht lesbar: ${shot.fileName}", e)
        Result.failure(e)
    } catch (e: OutOfMemoryError) {
        Log.w("DuoFly", "Zu groß: ${shot.fileName}", e)
        Result.failure(e)
    }

    private companion object {
        const val BATCH = 20

        /** Scheitern so viele Bilder nacheinander, liegt es an der Erkennung (etwa voller Speicher), nicht am Bild. */
        const val GIVE_UP = 3

        /** Screenshots innerhalb von zehn Minuten gehören meist zur selben Übungsrunde. */
        const val SESSION = 10 * 60 * 1000L
    }
}
