package io.github.jofly.duofly.files

import androidx.room.withTransaction
import io.github.jofly.duofly.data.AppState
import io.github.jofly.duofly.data.Bookmark
import io.github.jofly.duofly.data.DuoDatabase
import io.github.jofly.duofly.data.KeptApart
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.data.QuizState
import io.github.jofly.duofly.data.Shot
import io.github.jofly.duofly.data.ShotStatus
import io.github.jofly.duofly.learn.JQEngine
import io.github.jofly.duofly.recognize.TextKey
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream

/**
 * Sichert Lernstand und Lesezeichen als Datei außerhalb der App.
 *
 * Die Datenbank liegt im geschützten Bereich der App und verschwindet beim Deinstallieren. Mit der
 * Sicherung sind Position, Bewertungen und Notizen nach einer Neuinstallation oder auf einem neuen Handy
 * wieder da. Zugeordnet wird über Name und Größe der Bilddateien.
 *
 * Eingespielt wird nur eine Sicherung, die jünger ist als alles, was diese Datenbank gesichert hat; die
 * eigene letzte Sicherung kann also nie neueren Lernstand überschreiben.
 */
@OptIn(ExperimentalSerializationApi::class)
class Backup(
    private val db: DuoDatabase,
    val file: File,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val lock = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    /** Sichert, wenn es Lernstand gibt und die letzte Sicherung schon etwas her ist. */
    suspend fun saveIfOld() {
        val state = db.state().app() ?: return
        val hasProgress = db.state().bookmarks().any { it.currentItem != null }
        if (hasProgress && clock() - state.lastBackupAt > PAUSE) save()
    }

    /** @return false, wenn sich die Datei nicht schreiben ließ */
    suspend fun save(): Boolean = lock.withLock {
        withContext(Dispatchers.IO) {
            val shots = db.shots().all().filter { it.status != ShotStatus.TRASHED && it.status != ShotStatus.NEW }
            val index = shots.withIndex().associate { (i, shot) -> shot.id to i }
            val state = db.state().app() ?: AppState()
            val savedAt = clock()
            val content = Content(
                savedAt = savedAt,
                language = state.language?.code,
                autoSort = state.autoSort,
                extraFolders = state.extraFolders,
                skippedFolders = state.skippedFolders,
                learnRollSize = state.learnRollSize,
                bookmarks = db.state().bookmarks().map { it.toSaved(index) },
                shots = shots.map { it.toSaved(index) },
                keptApart = db.shots().keptApart().mapNotNull { pair ->
                    index[pair.firstId]?.let { a -> index[pair.secondId]?.let { b -> listOf(a, b) } }
                },
                hasWholeTexts = shots.none { it.readAgain && !it.textIsEdited },
            )
            try {
                file.parentFile?.mkdirs()
                // Eine Sicherung, zu der noch keine Bilder da sind, nicht überschreiben, sondern aufheben.
                if (state.lastBackupAt == 0L && file.exists()) {
                    file.renameTo(File(file.parentFile, file.nameWithoutExtension + "-alt." + file.extension))
                }
                val part = File(file.path + ".part")
                part.outputStream().buffered().use { json.encodeToStream(content, it) }
                if (!part.renameTo(file) && !(file.delete() && part.renameTo(file))) throw IOException("Umbenennen")
            } catch (e: IOException) {
                return@withContext false
            }
            db.withTransaction {
                db.state().saveApp((db.state().app() ?: AppState()).copy(lastBackupAt = savedAt))
            }
            true
        }
    }

    /** Trägt vor dem Abgleich die Ordnerwahl ein, damit gleich die richtigen Bilder gefunden werden. */
    suspend fun restoreFolders() = lock.withLock {
        withContext(Dispatchers.IO) {
            val content = readIfNewer() ?: return@withContext
            db.withTransaction {
                val state = db.state().app() ?: AppState()
                db.state().saveApp(
                    state.copy(
                        extraFolders = (state.extraFolders + content.extraFolders).distinct(),
                        skippedFolders = (state.skippedFolders + content.skippedFolders).distinct(),
                    ),
                )
            }
        }
    }

    /**
     * Überträgt die Sicherung auf die Bilder, die der Abgleich gefunden hat. Passt keines, bleibt alles, wie
     * es ist, und es wird beim nächsten Abgleich wieder versucht.
     *
     * @return wie viele Bilder ihren Lernstand zurückbekommen haben
     */
    suspend fun restore(): Int = lock.withLock {
        withContext(Dispatchers.IO) {
            val content = readIfNewer() ?: return@withContext 0
            db.withTransaction { apply(content) }
        }
    }

    private suspend fun readIfNewer(): Content? {
        val known = db.state().app()?.lastBackupAt ?: 0
        // Das Datum der Datei ist schnell geprüft; genau ist nur die Angabe in ihr.
        if (!file.isFile || file.lastModified() < known) return null
        return read()?.takeIf { it.savedAt > known }
    }

    private fun read(): Content? = try {
        file.inputStream().buffered().use { json.decodeFromStream<Content>(it) }
    } catch (e: IOException) {
        null
    } catch (e: SerializationException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    private suspend fun apply(content: Content): Int {
        val shots = db.shots()
        val waiting = content.shots.withIndex().groupByTo(HashMap()) { (_, saved) -> saved.name to saved.size }
        val lastSaved = content.shots.groupBy { it.language }.mapValues { (_, all) -> all.maxOf { it.position } }
        val matches = shots.all().map { row -> row to waiting[row.fileName to row.sizeBytes]?.removeLastOrNull() }
        if (matches.all { it.second == null }) return 0
        val ids = HashMap<Int, Long>()
        for ((row, match) in matches) {
            val language = row.language?.code
            if (match == null) {
                // Seit der Sicherung hinzugekommen: hinter alles, was schon einen Platz hatte.
                val shift = lastSaved[language] ?: 0
                if (language != null && shift > 0) shots.update(row.copy(position = row.position + shift))
                continue
            }
            ids[match.index] = row.id
            shots.update(row.with(match.value, lastSaved[language] ?: 0))
        }
        for ((number, saved) in content.shots.withIndex()) {
            val first = saved.group?.let(ids::get) ?: continue
            ids[number]?.let { shots.setGroup(it, first) }
        }
        if (!content.hasWholeTexts) shots.markIncompleteTexts()
        for (saved in content.bookmarks) saved.toBookmark(ids)?.let { db.state().saveBookmark(it) }
        shots.keepApart(
            content.keptApart.mapNotNull { pair ->
                val (a, b) = pair.mapNotNull(ids::get).takeIf { it.size == 2 } ?: return@mapNotNull null
                KeptApart(minOf(a, b), maxOf(a, b))
            },
        )
        val state = db.state().app() ?: AppState()
        db.state().saveApp(
            state.copy(
                language = state.language ?: Language.ofCode(content.language),
                autoSort = content.autoSort,
                learnRollSize = content.learnRollSize,
                lastBackupAt = content.savedAt,
            ),
        )
        return ids.size
    }

    private fun Shot.with(saved: SavedShot, lastSaved: Long): Shot {
        val isSameLanguage = language != null && language.code == saved.language
        return copy(
            // Wo die Datei liegt, wiegt schwerer als die Sicherung; nur Unsortiertes behält sein Urteil.
            status = if (status == ShotStatus.NEW && saved.status in KEPT_VERDICTS) saved.status else status,
            position = if (isSameLanguage) saved.position else position + lastSaved,
            text = saved.text ?: text,
            textIsEdited = saved.textIsEdited,
            searchText = saved.text?.let(TextKey::of) ?: searchText,
            note = saved.note,
            guess = Language.ofCode(saved.guess),
            quiz = saved.quiz(),
            groupChecked = saved.groupChecked,
            seenAt = saved.seenAt,
        )
    }

    @Serializable
    private class Content(
        val savedAt: Long = 0,
        val language: String? = null,
        val autoSort: Boolean = true,
        val extraFolders: List<String> = emptyList(),
        val skippedFolders: List<String> = emptyList(),
        val learnRollSize: Int = JQEngine.LEARN_ROLL_SIZE,
        val bookmarks: List<SavedBookmark> = emptyList(),
        val shots: List<SavedShot> = emptyList(),
        /** Paare von Nummern aus [shots]. */
        val keptApart: List<List<Int>> = emptyList(),
        /** false bei Sicherungen von Version 1.0 oder solange noch Bilder neu zu lesen sind. */
        val hasWholeTexts: Boolean = false,
    )

    @Serializable
    private class SavedShot(
        val name: String,
        val size: Long,
        val status: ShotStatus,
        val language: String? = null,
        val position: Long = 0,
        val text: String? = null,
        val textIsEdited: Boolean = false,
        val note: String = "",
        val guess: String? = null,
        val rating: Int? = null,
        val ratedAt: Long? = null,
        val isReady: Boolean = false,
        val onLearnRoll: Boolean = false,
        val tasksBlocked: Int = 0,
        /** Nummer des ersten Bildes der Gruppe aus [Content.shots]. */
        val group: Int? = null,
        val groupChecked: Boolean = false,
        val seenAt: Long? = null,
        /** So stand die Bewertung in Sicherungen bis Version 1.1. */
        val memory: OldMemory? = null,
    ) {
        fun quiz(): QuizState = if (memory == null) {
            QuizState(rating, ratedAt, isReady, onLearnRoll, tasksBlocked)
        } else {
            QuizState(memory.rating, memory.ratedAt, memory.rating == JQEngine.READY, tasksBlocked = JQEngine.blocksAfter(memory.rating))
        }
    }

    @Serializable
    private class OldMemory(val rating: Int, val ratedAt: Long = 0)

    @Serializable
    private class SavedBookmark(
        val language: String,
        /** Der gezeigte Eintrag als Nummer aus [Content.shots]. */
        val shot: Int? = null,
        val picture: Int = 0,
        val next: Int? = null,
        val noAsk: List<Int> = emptyList(),
        val updatedAt: Long = 0,
    ) {
        fun toBookmark(ids: Map<Int, Long>) = Language.ofCode(language)?.let {
            Bookmark(it, shot?.let(ids::get), picture, next?.let(ids::get), noAsk.mapNotNull(ids::get), updatedAt)
        }
    }

    private fun Shot.toSaved(index: Map<Long, Int>) = SavedShot(
        fileName, sizeBytes, status, language?.code, position, text, textIsEdited, note, guess?.code,
        quiz.rating, quiz.ratedAt, quiz.isReady, quiz.onLearnRoll, quiz.tasksBlocked, groupId?.let(index::get), groupChecked, seenAt,
    )

    private fun Bookmark.toSaved(index: Map<Long, Int>) =
        SavedBookmark(
            language.code, currentItem?.let(index::get), picture, nextItem?.let(index::get), noAsk.mapNotNull(index::get), updatedAt,
        )

    private companion object {
        const val PAUSE = 10 * 60 * 1000L
        val KEPT_VERDICTS = setOf(ShotStatus.IGNORED, ShotStatus.UNSURE)
    }
}
