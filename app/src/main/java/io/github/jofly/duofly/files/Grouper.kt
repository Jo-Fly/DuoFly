package io.github.jofly.duofly.files

import android.util.Log
import io.github.jofly.duofly.data.DuoDatabase
import io.github.jofly.duofly.data.Shot
import io.github.jofly.duofly.data.ShotStatus
import io.github.jofly.duofly.recognize.Look
import io.github.jofly.duofly.recognize.WordPage
import java.io.File
import kotlinx.coroutines.CancellationException

/** Sieht sich Bilder für den Vergleich an; in Tests durch eine Attrappe ersetzt. */
interface LookReader {
    suspend fun look(file: File): Look?

    /** Alles Gelesene, Zeile für Zeile, ohne Rücksicht auf Duolingo. */
    suspend fun lines(file: File): List<String>
}

/**
 * Findet Bilder, die zu der Übung kurz davor gehören, und macht aus ihnen eine Gruppe:
 *
 * - dieselbe Übung noch einmal, mit dem grauen Fenster, das beim Antippen eines Wortes aufgeht
 * - eine Seite aus einem Wörterbuch oder Übersetzer
 *
 * Verglichen wird nur mit Bildern, die höchstens [WINDOW] vorher entstanden sind.
 */
class Grouper(private val db: DuoDatabase, private val library: Library, private val reader: LookReader) {
    private val shots = db.shots()

    /** Zuletzt angesehene Bilder; ein Bild wird meist mit dem direkt davor verglichen. */
    private val looks = object : LinkedHashMap<String, Look?>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, Look?>) = size > 24
    }

    suspend fun next(limit: Int): List<Shot> = shots.nextToCompare(WINDOW, limit)

    suspend fun left(): Int = shots.countToCompare(WINDOW)

    suspend fun compare(shot: Shot) {
        try {
            val before = shots.shortlyBefore(shot.id, shot.takenAt - WINDOW, shot.takenAt)
                // Bei gleicher Sekunde entscheidet die Reihenfolge, sonst fänden sich beide gegenseitig.
                .filter { it.takenAt < shot.takenAt || it.id < shot.id }
            val match = findExercise(shot, before)?.let { it to null } ?: findWord(shot, before)
            if (match != null) library.exclusively {
                // In der Zwischenzeit kann der Mensch das Bild selbst verschoben oder gelöscht haben.
                val current = shots.byId(shot.id)?.takeIf { it.path == shot.path && it.status == shot.status && it.groupId == null }
                if (current != null) library.join(current, match.first.groupId ?: match.first.id, match.second)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("DuoFly", "Nicht vergleichbar: ${shot.fileName}", e)
        }
        shots.setGroupChecked(shot.id)
    }

    private suspend fun findExercise(shot: Shot, before: List<Shot>): Shot? {
        if (shot.status == ShotStatus.IGNORED) return null
        val candidates = before.take(NEAREST).filter { shot.status == ShotStatus.UNSURE || it.language == shot.language }
            .map { it to sharedWords(shot, it) }
            .filter { (_, shared) -> shared == null || shared >= WORTH_A_LOOK }
        if (candidates.isEmpty()) return null
        val look = look(shot) ?: return null
        return candidates.firstOrNull { (other, shared) -> look(other)?.let { look.showsSameExercise(it, shared) } == true }?.first
    }

    private suspend fun findWord(shot: Shot, before: List<Shot>): Pair<Shot, String>? {
        if (shot.status == ShotStatus.ACTIVE || before.isEmpty()) return null
        val lines = reader.lines(shot.file)
        val isPlain = look(shot)?.isPlain == true
        // Lieber zu dem Bild, in dem das nachgeschlagene Wort vorkommt, sonst zum letzten davor.
        val exercises = before.distinctBy { it.groupId ?: it.id }.take(NEAREST)
            .mapNotNull { shots.byId(it.groupId ?: it.id) }
        val best = exercises.maxByOrNull { WordPage.sharedWord(lines, it.text.orEmpty())?.second ?: 0 } ?: return null
        if (!WordPage.explains(lines, best.text.orEmpty(), isPlain)) return null
        return best to lines.joinToString("\n")
    }

    /** Welcher Anteil der Wörter von [shot] auch in [other] steht; null, wenn eins der beiden keinen Text hat. */
    private fun sharedWords(shot: Shot, other: Shot): Float? {
        val mine = shot.searchText.split(' ', '\n').filterTo(HashSet()) { it.length > 1 }
        val theirs = other.searchText.split(' ', '\n').filterTo(HashSet()) { it.length > 1 }
        if (mine.isEmpty() || theirs.isEmpty()) return null
        return mine.count { it in theirs }.toFloat() / minOf(mine.size, theirs.size)
    }

    private suspend fun look(shot: Shot): Look? {
        val key = "${shot.path}:${shot.modifiedAt}"
        if (key !in looks) looks[key] = reader.look(shot.file)
        return looks[key]
    }

    companion object {
        /** So lange nach einer Übung kann noch etwas dazugehören. */
        const val WINDOW = 5 * 60 * 1000L
        private const val NEAREST = 4
        private const val WORTH_A_LOOK = 0.5f
    }
}
