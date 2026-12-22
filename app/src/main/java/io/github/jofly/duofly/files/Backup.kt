package io.github.jofly.duofly.files

import androidx.room.withTransaction
import io.github.jofly.duofly.data.AppState
import io.github.jofly.duofly.data.Bookmark
import io.github.jofly.duofly.data.DuoDatabase
import io.github.jofly.duofly.data.KeptApart
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.data.LearnMode
import io.github.jofly.duofly.data.Shot
import io.github.jofly.duofly.data.ShotStatus
import io.github.jofly.duofly.learn.Memory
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
 */
@OptIn(ExperimentalSerializationApi::class)
class Backup(
    private val db: DuoDatabase,
    val file: File,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val lock = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    /** Sichert, wenn die letzte Sicherung schon etwas her ist. */
    suspend fun saveIfOld() {
        val state = db.state().app() ?: return
        // Vor dem ersten Abgleich ist die Datenbank leer; das darf eine alte Sicherung nicht überschreiben.
        if (state.lastScanAt > 0 && clock() - state.lastBackupAt > PAUSE) save()
    }

    /** @return false, wenn sich die Datei nicht schreiben ließ */
    suspend fun save(): Boolean = lock.withLock {
        withContext(Dispatchers.IO) {
            val shots = db.shots().all().filter { it.status != ShotStatus.TRASHED && it.status != ShotStatus.NEW }
            val index = shots.withIndex().associate { (i, shot) -> shot.id to i }
            val state = db.state().app() ?: AppState()
            val content = Content(
                language = state.language?.code,
                autoSort = state.autoSort,
                extraFolders = state.extraFolders,
                bookmarks = db.state().bookmarks().map { it.toSaved(index) },
                shots = shots.map { it.toSaved() },
                keptApart = db.shots().keptApart().mapNotNull { pair ->
                    index[pair.firstId]?.let { a -> index[pair.secondId]?.let { b -> listOf(a, b) } }
                },
            )
            try {
                file.parentFile?.mkdirs()
                val part = File(file.path + ".part")
                part.outputStream().buffered().use { json.encodeToStream(content, it) }
                if (!part.renameTo(file) && !(file.delete() && part.renameTo(file))) throw IOException("Umbenennen")
            } catch (e: IOException) {
                return@withContext false
            }
            db.withTransaction {
                db.state().saveApp((db.state().app() ?: AppState()).copy(lastBackupAt = clock()))
            }
            true
        }
    }

    /**
     * Überträgt die Sicherung auf die Bilder, die der erste Abgleich gefunden hat.
     *
     * @return wie viele Bilder ihren Lernstand zurückbekommen haben
     */
    suspend fun restore(): Int = lock.withLock {
        withContext(Dispatchers.IO) {
            val content = read() ?: return@withContext 0
            db.withTransaction { apply(content) }
        }
    }

    private fun read(): Content? = try {
        if (file.isFile) file.inputStream().buffered().use { json.decodeFromStream<Content>(it) } else null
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
        val ids = HashMap<Int, Long>()
        for (row in shots.all()) {
            val match = waiting[row.fileName to row.sizeBytes]?.removeLastOrNull()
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
                extraFolders = (state.extraFolders + content.extraFolders).distinct(),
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
            memory = saved.memory,
            seenAt = saved.seenAt,
        )
    }

    @Serializable
    private class Content(
        val language: String? = null,
        val autoSort: Boolean = true,
        val extraFolders: List<String> = emptyList(),
        val bookmarks: List<SavedBookmark> = emptyList(),
        val shots: List<SavedShot> = emptyList(),
        /** Paare von Nummern aus [shots]. */
        val keptApart: List<List<Int>> = emptyList(),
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
        val memory: Memory? = null,
        val seenAt: Long? = null,
    )

    @Serializable
    private class SavedBookmark(
        val language: String,
        /** Nummer aus [Content.shots]. */
        val shot: Int? = null,
        val isReview: Boolean = false,
        val position: Long = 0,
        val step: Long = 0,
        val reviewsInARow: Int = 0,
        val mode: LearnMode = LearnMode.ALL,
        val updatedAt: Long = 0,
    ) {
        fun toBookmark(ids: Map<Int, Long>) = Language.ofCode(language)?.let {
            Bookmark(it, shot?.let(ids::get), isReview, position, step, reviewsInARow, mode, updatedAt)
        }
    }

    private fun Shot.toSaved() = SavedShot(
        fileName, sizeBytes, status, language?.code, position, text, textIsEdited, note, guess?.code, memory, seenAt,
    )

    private fun Bookmark.toSaved(index: Map<Long, Int>) =
        SavedBookmark(language.code, shotId?.let(index::get), isReview, position, step, reviewsInARow, mode, updatedAt)

    private companion object {
        const val PAUSE = 10 * 60 * 1000L
        val KEPT_VERDICTS = setOf(ShotStatus.IGNORED, ShotStatus.UNSURE)
    }
}
