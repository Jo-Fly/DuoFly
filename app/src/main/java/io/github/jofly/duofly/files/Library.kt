package io.github.jofly.duofly.files

import androidx.room.withTransaction
import io.github.jofly.duofly.data.AppState
import io.github.jofly.duofly.data.DuoDatabase
import io.github.jofly.duofly.data.KeptApart
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.data.QuizState
import io.github.jofly.duofly.data.Shot
import io.github.jofly.duofly.data.ShotStatus
import io.github.jofly.duofly.recognize.TextKey
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Wie eine Dateiaktion ausging; bei mehreren Bildern können einzelne scheitern. */
data class Outcome(val done: List<Long>, val failed: Int) {
    companion object {
        val NOTHING = Outcome(emptyList(), 0)
    }
}

/**
 * Alle Dateiaktionen. Datei und Datenbank ändern sich immer gemeinsam: zuerst die Datei, dann der
 * Eintrag. Bricht die App dazwischen ab, findet der nächste Abgleich das Bild am neuen Ort wieder.
 */
class Library(
    private val db: DuoDatabase,
    private val folders: ScreenshotFolders,
    /** Meldet geänderte Dateien der Galerie. */
    private val announce: (List<File>) -> Unit = {},
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val shots = db.shots()
    private val lock = Mutex()

    /** Führt [block] aus, während keine andere Dateiaktion läuft. */
    suspend fun <T> exclusively(block: suspend () -> T): T = lock.withLock { withContext(Dispatchers.IO) { block() } }

    suspend fun folderChoice(): FolderChoice =
        db.state().app()?.let { FolderChoice(it.extraFolders, it.skippedFolders) } ?: FolderChoice()

    suspend fun changeSettings(change: (AppState) -> AppState) = db.withTransaction {
        db.state().saveApp(change(db.state().app() ?: AppState()))
    }

    suspend fun addFolder(path: String) = changeSettings { it.copy(extraFolders = (it.extraFolders + path).distinct()) }

    /**
     * Nimmt einen zusätzlichen Ordner wieder heraus. Die Dateien bleiben, wo sie sind; ihre Bewertungen
     * sind noch da, falls der Ordner zurückkommt.
     */
    suspend fun removeFolder(path: String) = exclusively {
        changeSettings { it.copy(extraFolders = it.extraFolders - path) }
        val roots = folders.roots(folderChoice())
        fun isUnder(file: String, folder: String) = file.startsWith(folder + File.separator)
        for (file in shots.files()) {
            if (!isUnder(file.path, path) || roots.any { isUnder(file.path, it.path) }) continue
            when (file.status) {
                ShotStatus.TRASHED, ShotStatus.MISSING -> Unit
                ShotStatus.ACTIVE -> shots.byId(file.id)?.let {
                    shots.update(it.copy(status = ShotStatus.MISSING, trashedAt = clock()))
                }
                else -> shots.delete(file.id)
            }
        }
    }

    /**
     * Wählt einen der üblichen Screenshot-Ordner ab oder wieder an. Schon einsortierte Bilder bleiben in beiden
     * Fällen da; vergessen wird nur, was lose im Ordner liegt und nie zu einer Sprache kam. Dateien ändern sich nicht.
     */
    suspend fun setFolderSkipped(path: String, isSkipped: Boolean) = exclusively {
        changeSettings { it.copy(skippedFolders = if (isSkipped) (it.skippedFolders + path).distinct() else it.skippedFolders - path) }
        if (!isSkipped) return@exclusively
        val loose = shots.files().filter { File(it.path).parent == path && it.status in UNSORTED }
        for (bundle in loose.chunked(500)) db.withTransaction { bundle.forEach { shots.delete(it.id) } }
    }

    // --- Sprache ---

    /** Verschiebt Bilder in den Ordner einer Sprache und hängt sie an deren Lernreihe an. */
    suspend fun assign(ids: List<Long>, language: Language): Outcome =
        // Eine Gruppe zieht gemeinsam um, ihr erstes Bild zuerst.
        forEachShot(wholeGroups(ids)) { shot ->
            if (shot.status == ShotStatus.ACTIVE && shot.language == language) return@forEachShot
            place(shot, language)
        }

    /** Nur innerhalb von [exclusively] aufrufen. */
    internal suspend fun place(shot: Shot, language: Language) {
        val folder = folders.languageFolder(folders.rootOf(shot.file, folderChoice()), language)
        val target = FileMover.move(shot.file, folder)
        db.withTransaction {
            shots.update(
                shot.copy(
                    path = target.path,
                    status = ShotStatus.ACTIVE,
                    language = language,
                    position = shots.lastPosition(language) + 1,
                    guess = null,
                    trashedAt = null,
                    originalPath = shot.originalPath ?: shot.path.takeIf { it != target.path },
                    // Auf die Lernrolle der neuen Sprache kommt das Bild erst, wenn es dort gezogen wird.
                    quiz = shot.quiz.copy(onLearnRoll = shot.quiz.onLearnRoll && shot.language == language),
                ),
            )
        }
        tellGallery(shot.file, target)
    }

    /** „Gehört nicht dazu“: Das Bild wandert zurück in den Screenshot-Ordner und wird nicht mehr sortiert. */
    suspend fun ignore(ids: List<Long>): Outcome = forEachShot(ids) { shot ->
        val target = if (shot.status == ShotStatus.ACTIVE) {
            FileMover.move(shot.file, folders.rootOf(shot.file, folderChoice()))
        } else {
            shot.file
        }
        shots.update(shot.copy(path = target.path, status = ShotStatus.IGNORED, language = null, guess = null, groupId = null, groupChecked = true, quiz = QuizState()))
        tellGallery(shot.file, target)
    }

    // --- Gruppen ---

    /** Diese Bilder und die übrigen ihrer Gruppen, jeweils das erste Bild einer Gruppe zuerst. */
    suspend fun wholeGroups(ids: List<Long>): List<Long> {
        val order = ids.withIndex().associate { (index, id) -> id to index }
        val all = ids.chunked(200).flatMap { shots.withGroups(it) }.distinctBy { it.id }
        val rank = all.groupBy { it.groupId ?: it.id }.mapValues { (_, group) -> group.minOf { order[it.id] ?: Int.MAX_VALUE } }
        return all.sortedWith(compareBy({ rank[it.groupId ?: it.id] }, { it.groupId != null }, { it.takenAt }, { it.id })).map { it.id }
    }

    /** Fasst Bilder zu einem Eintrag zusammen; das zuerst aufgenommene steht vorn. */
    suspend fun group(ids: List<Long>): Outcome {
        val chosen = ids.chunked(200).flatMap { shots.byIds(it) }.filter { it.status == ShotStatus.ACTIVE }
            .sortedWith(compareBy({ it.takenAt }, { it.id }))
        val first = chosen.firstOrNull() ?: return Outcome.NOTHING
        val head = first.groupId ?: first.id
        return forEachShot(chosen.map { it.id } - head) { join(it, head) }
    }

    /** Macht aus einem Bild einer Gruppe wieder einen eigenen Eintrag. Lag das erste vorn, rückt das zweite nach. */
    suspend fun ungroup(id: Long) = exclusively {
        db.withTransaction {
            val shot = shots.byId(id) ?: return@withTransaction
            val language = shot.language ?: return@withTransaction
            val rest = shots.pictures(shot.groupId ?: shot.id).filter { it.id != id }
            val alone = shot.copy(groupId = null, groupChecked = true, position = shots.lastPosition(language) + 1)
            if (shot.groupId != null) {
                shots.update(alone)
            } else if (rest.isNotEmpty()) {
                val second = rest.first()
                shots.update(second.copy(groupId = null, groupChecked = true, position = shot.position, quiz = shot.quiz))
                shots.moveGroup(shot.id, second.id)
                shots.update(alone.copy(quiz = QuizState()))
            }
        }
    }

    /**
     * Hängt ein Bild an die Gruppe von [first] an und verschiebt es dafür nötigenfalls in deren Sprache.
     *
     * @param text ersetzt den gelesenen Text, etwa bei einer Wörterbuchseite
     */
    internal suspend fun join(shot: Shot, first: Long, text: String? = null) = db.withTransaction {
        val head = shots.byId(first)?.takeIf { it.status == ShotStatus.ACTIVE && it.groupId == null } ?: return@withTransaction
        val language = head.language ?: return@withTransaction
        if (shot.id == head.id) return@withTransaction
        if (shot.status != ShotStatus.ACTIVE || shot.language != language) place(shot, language)
        val placed = shots.byId(shot.id) ?: return@withTransaction
        shots.update(
            placed.copy(
                groupId = head.id, groupChecked = true, quiz = QuizState(),
                text = text ?: placed.text, searchText = text?.let(TextKey::of) ?: placed.searchText,
            ),
        )
        shots.moveGroup(placed.id, head.id)
        val isOnRoll = head.quiz.onLearnRoll || placed.quiz.onLearnRoll
        val quiz = if (head.quiz.rating == null) placed.quiz else head.quiz
        shots.update(head.copy(quiz = quiz.copy(onLearnRoll = isOnRoll && !quiz.isReady)))
    }

    /** Ist das erste Bild einer Gruppe weg, übernimmt das nächste seinen Platz und den Lernstand. */
    internal suspend fun mendGroups() = db.withTransaction {
        for ((key, rest) in shots.orphans().groupBy { it.groupId to it.language }) {
            val (old, language) = key
            val head = old?.let { shots.byId(it) }
            if (head?.groupId != null && head.language == language && head.status == ShotStatus.ACTIVE) {
                shots.moveGroup(head.id, head.groupId)
                continue
            }
            val inherits = head != null && head.language == language && head.status != ShotStatus.ACTIVE
            val first = rest.first()
            val position = if (inherits) head!!.position else first.position
            shots.update(first.copy(groupId = null, position = position, quiz = if (inherits) head!!.quiz else QuizState()))
            rest.drop(1).forEach { shots.update(it.copy(groupId = first.id)) }
            if (inherits) db.state().replaceItem(head!!.id, first.id)
        }
    }

    // --- Papierkorb ---

    suspend fun trash(ids: List<Long>): Outcome = forEachShot(ids) { shot ->
        if (shot.status == ShotStatus.TRASHED) return@forEachShot
        val target = FileMover.move(shot.file, folders.trashFolder(folders.rootOf(shot.file, folderChoice())))
        shots.update(shot.copy(path = target.path, status = ShotStatus.TRASHED, trashedAt = clock()))
        tellGallery(shot.file, target)
    }

    /** Holt Bilder an ihren alten Platz in der Lernreihe zurück. */
    suspend fun restore(ids: List<Long>): Outcome = forEachShot(ids) { shot ->
        if (shot.status != ShotStatus.TRASHED) return@forEachShot
        val root = folders.rootOf(shot.file, folderChoice())
        val folder = shot.language?.let { folders.languageFolder(root, it) } ?: root
        val target = FileMover.move(shot.file, folder)
        val status = if (shot.language != null) ShotStatus.ACTIVE else ShotStatus.UNSURE
        db.withTransaction {
            // Wurde das Bild inzwischen durch eine bearbeitete Fassung ersetzt, gehört der Platz schon ihr.
            val isTaken = shot.language != null && shots.isPositionTaken(shot.language, shot.position)
            val position = if (isTaken) shots.lastPosition(shot.language!!) + 1 else shot.position
            shots.update(shot.copy(path = target.path, status = status, position = position, trashedAt = null))
        }
        tellGallery(shot.file, target)
    }

    /** Macht eine Aktion rückgängig: Datei, Sprache und Platz wie in [before]. */
    suspend fun putBack(before: List<Shot>): Outcome {
        val old = before.associateBy { it.id }
        return forEachShot(before.map { it.id }) { shot ->
            val wanted = old.getValue(shot.id)
            val folder = wanted.file.parentFile ?: throw IOException("Kein Ordner")
            val target = FileMover.move(shot.file, folder, wanted.fileName)
            shots.update(wanted.copy(path = target.path))
            tellGallery(shot.file, target)
        }
    }

    suspend fun deleteForever(ids: List<Long>): Outcome = forEachShot(ids) { shot ->
        if (shot.file.exists() && !shot.file.delete()) throw IOException("${shot.fileName} ließ sich nicht löschen")
        shots.delete(shot.id)
        tellGallery(shot.file)
    }

    /** Leert, was länger als [TRASH_DAYS] Tage im Papierkorb liegt oder lange verschwunden ist. */
    suspend fun purge() {
        val now = clock()
        val oldTrash = shots.byStatus(ShotStatus.TRASHED).filter { (it.trashedAt ?: now) < now - TRASH_DAYS * DAY }
        if (oldTrash.isNotEmpty()) deleteForever(oldTrash.map { it.id })
        shots.byStatus(ShotStatus.MISSING).filter { (it.trashedAt ?: now) < now - MISSING_DAYS * DAY }
            .forEach { shots.delete(it.id) }
    }

    // --- Bearbeiten ---

    /** @return false, wenn der Name leer war oder die Datei sich nicht umbenennen ließ */
    suspend fun rename(id: Long, input: String): Boolean = forEachShot(listOf(id)) { shot ->
        val name = FileMover.cleanName(input, shot.file) ?: throw IOException("Leerer Name")
        val folder = shot.file.parentFile ?: throw IOException("Kein Ordner")
        val target = FileMover.move(shot.file, folder, name)
        shots.update(shot.copy(path = target.path))
        tellGallery(shot.file, target)
    }.failed == 0

    /** Benennt mehrere Bilder nach einem Muster: „Verben 01“, „Verben 02“ … in der Reihenfolge von [ids]. */
    suspend fun renameAll(ids: List<Long>, base: String): Outcome {
        val digits = ids.size.toString().length
        val number = ids.withIndex().associate { (index, id) -> id to (index + 1).toString().padStart(digits, '0') }
        return forEachShot(ids) { shot ->
            val name = FileMover.cleanName("$base ${number[shot.id]}", shot.file) ?: throw IOException("Leerer Name")
            val target = FileMover.move(shot.file, shot.file.parentFile ?: throw IOException("Kein Ordner"), name)
            shots.update(shot.copy(path = target.path))
            tellGallery(shot.file, target)
        }
    }

    suspend fun setNote(id: Long, note: String) = exclusively {
        db.withTransaction { shots.byId(id)?.let { shots.update(it.copy(note = note.trim())) } }
    }

    suspend fun setText(id: Long, text: String) = exclusively {
        val clean = text.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
        db.withTransaction {
            shots.byId(id)?.let { shots.update(it.copy(text = clean, searchText = TextKey.of(clean), textIsEdited = true)) }
        }
    }

    /**
     * Ersetzt ein Bild durch eine bearbeitete Fassung. Das alte Bild bleibt noch 30 Tage im Papierkorb.
     *
     * @param write schreibt das neue Bild in die übergebene Datei
     */
    suspend fun replaceImage(id: Long, extension: String, write: (File) -> Unit): Boolean =
        forEachShot(listOf(id)) { shot ->
            val folder = shot.file.parentFile ?: throw IOException("Kein Ordner")
            val part = File(folder, ".duofly-neu.part")
            try {
                write(part)
                val modified = shot.file.lastModified()
                val trash = folders.trashFolder(folders.rootOf(shot.file, folderChoice()))
                val old = FileMover.move(shot.file, trash)
                val name = shot.file.nameWithoutExtension + "." + extension
                val target = try {
                    FileMover.move(part, folder, name)
                } catch (e: IOException) {
                    FileMover.move(old, folder, shot.fileName)
                    throw e
                }
                target.setLastModified(modified)
                db.withTransaction {
                    shots.update(shot.copy(path = target.path, sizeBytes = target.length(), modifiedAt = modified))
                    shots.insert(
                        shot.copy(id = 0, path = old.path, status = ShotStatus.TRASHED, trashedAt = clock(), quiz = QuizState(), groupId = null),
                    )
                }
                tellGallery(shot.file, target)
            } finally {
                part.delete()
            }
        }.failed == 0

    /**
     * Legt eine bearbeitete Fassung als eigenes Bild ans Ende derselben Lernreihe. Sie trägt denselben
     * Text wie das Original, gilt aber nicht als doppelt: Man hat sie ja absichtlich angelegt.
     */
    suspend fun addCopy(id: Long, extension: String, write: (File) -> Unit): Long? = exclusively {
        val shot = shots.byId(id) ?: return@exclusively null
        val folder = shot.file.parentFile ?: return@exclusively null
        val part = File(folder, ".duofly-neu.part")
        try {
            write(part)
            val target = FileMover.move(part, folder, shot.file.nameWithoutExtension + " bearbeitet." + extension)
            val newId = db.withTransaction {
                shots.insert(
                    shot.copy(
                        id = 0, path = target.path, position = shot.language?.let { shots.lastPosition(it) + 1 } ?: 0,
                        modifiedAt = target.lastModified(), sizeBytes = target.length(), quiz = QuizState(), seenAt = null,
                        originalPath = null, groupId = null, groupChecked = true,
                    ),
                ).also { shots.keepApart(listOf(KeptApart(id, it))) }
            }
            tellGallery(target)
            newId
        } catch (e: IOException) {
            null
        } finally {
            part.delete()
        }
    }

    /**
     * Behält aus jeder Gruppe gleicher Bilder das erste und wirft die anderen in den Papierkorb. Was man
     * über die anderen schon wusste, geht nicht verloren: letzte Bewertung und Notiz ziehen um.
     */
    suspend fun keepFirstOfEach(groups: List<List<Long>>): Outcome {
        val spare = ArrayList<Long>()
        exclusively {
            for (bundle in groups.chunked(BUNDLE)) db.withTransaction {
                for (ids in bundle) {
                    val known = ids.chunked(500).flatMap { shots.byIds(it) }.associateBy { it.id }
                    val kept = known[ids.first()] ?: continue
                    val all = ids.mapNotNull(known::get)
                    val notes = all.map { it.note }.filter { it.isNotEmpty() }.distinct()
                    val latest = all.map { it.quiz }.filter { it.rating != null }.maxByOrNull { it.ratedAt ?: 0 } ?: kept.quiz
                    val isOnRoll = !latest.isReady && all.any { it.quiz.onLearnRoll }
                    shots.update(kept.copy(quiz = latest.copy(onLearnRoll = isOnRoll), note = notes.joinToString("\n")))
                    // Nachgeschlagenes hängt danach an dem Bild, das bleibt.
                    for (id in ids - kept.id) shots.moveGroup(id, kept.groupId ?: kept.id)
                    spare += ids - kept.id
                }
            }
        }
        return trash(spare)
    }

    // --- Hilfen ---

    private suspend fun forEachShot(ids: List<Long>, action: suspend (Shot) -> Unit): Outcome = exclusively {
        val done = ArrayList<Long>()
        var failed = 0
        // Nach jedem Speichern rechnen alle offenen Ansichten neu; in Bündeln gehen hunderte Bilder schnell.
        for (bundle in ids.chunked(BUNDLE)) db.withTransaction {
            for (id in bundle) {
                val shot = shots.byId(id) ?: continue
                try {
                    action(shot)
                    done += id
                } catch (e: IOException) {
                    failed++
                } catch (e: SecurityException) {
                    failed++
                }
            }
        }
        mendGroups()
        flushGallery()
        Outcome(done, failed)
    }

    private val changed = ArrayList<File>()

    private fun tellGallery(vararg files: File) {
        changed += files.distinctBy { it.path }.filterNot { ScreenshotFolders.TRASH in it.path }
        if (changed.size >= 50) flushGallery()
    }

    internal fun flushGallery() {
        if (changed.isNotEmpty()) announce(changed.toList())
        changed.clear()
    }

    companion object {
        const val TRASH_DAYS = 30L
        private val UNSORTED = setOf(ShotStatus.NEW, ShotStatus.UNSURE, ShotStatus.IGNORED)
        private const val BUNDLE = 25
        private const val MISSING_DAYS = 90L
        private const val DAY = 24 * 60 * 60 * 1000L
    }
}
