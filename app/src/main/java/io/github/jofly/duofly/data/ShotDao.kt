package io.github.jofly.duofly.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import io.github.jofly.duofly.learn.QuizItem
import kotlinx.coroutines.flow.Flow

private const val TO_READ = "status = 'ACTIVE' AND (text IS NULL OR (readAgain = 1 AND textIsEdited = 0))"

/** Ein Eintrag im Fragentopf: ein einzelnes Bild oder das erste einer Gruppe. */
private const val IS_ENTRY = "status = 'ACTIVE' AND groupId IS NULL"

private const val COUNTS = "language, COUNT(*) AS total, SUM(isReady = 0) AS unAsked, SUM(isReady = 0 AND onLearnRoll = 1) AS learnRoll, " +
    "SUM(isReady = 0 AND onLearnRoll = 0 AND rating IS NULL) AS fresh"

private const val TO_COMPARE = "s.groupChecked = 0 AND s.groupId IS NULL AND s.status IN ('ACTIVE', 'UNSURE', 'IGNORED') " +
    "AND EXISTS (SELECT 1 FROM shots p WHERE p.status = 'ACTIVE' AND p.id != s.id AND p.takenAt BETWEEN s.takenAt - :window AND s.takenAt)"

/**
 * Bis Version 1.0 fehlte im Text manchmal ein Teil der Frage. Zu erkennen ist das daran, dass es nur eine
 * Zeile gibt oder der Satz viel kürzer ist als seine Übersetzung.
 */
internal const val MARK_INCOMPLETE_TEXTS =
    "UPDATE shots SET readAgain = 1 WHERE textIsEdited = 0 AND text != '' " +
        "AND (instr(text, char(10)) = 0 OR instr(text, char(10)) * 3 < length(text))"

@Dao
interface ShotDao {

    // --- Einzelne Bilder ---

    @Query("SELECT * FROM shots WHERE id = :id")
    suspend fun byId(id: Long): Shot?

    @Query("SELECT * FROM shots WHERE id = :id")
    fun observe(id: Long): Flow<Shot?>

    @Query("SELECT * FROM shots WHERE id IN (:ids)")
    suspend fun byIds(ids: List<Long>): List<Shot>

    @Query("SELECT * FROM shots WHERE path = :path")
    suspend fun byPath(path: String): Shot?

    @Insert
    suspend fun insert(shot: Shot): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(shots: List<Shot>)

    @Update
    suspend fun update(shot: Shot)

    @Query("DELETE FROM shots WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT COALESCE(MAX(position), 0) FROM shots WHERE language = :language")
    suspend fun lastPosition(language: Language): Long

    @Query("SELECT EXISTS(SELECT 1 FROM shots WHERE language = :language AND status = 'ACTIVE' AND position = :position)")
    suspend fun isPositionTaken(language: Language, position: Long): Boolean

    // --- Fragentopf und Lernrolle ---

    /** Alle Einträge einer Sprache; von einer Gruppe nur das erste Bild. */
    @Query("SELECT id, rating, isReady, onLearnRoll, tasksBlocked FROM shots WHERE language = :language AND $IS_ENTRY ORDER BY position")
    suspend fun quizItemVector(language: Language): List<QuizItem>

    @Query(
        "UPDATE shots SET rating = :rating, isReady = :isReady, onLearnRoll = :onLearnRoll, tasksBlocked = :tasksBlocked " +
            "WHERE id = :id",
    )
    suspend fun setQuizItem(id: Long, rating: Int?, isReady: Boolean, onLearnRoll: Boolean, tasksBlocked: Int)

    @Transaction
    suspend fun setQuizItems(items: List<QuizItem>) =
        items.forEach { setQuizItem(it.id, it.rating, it.isReady, it.onLearnRoll, it.tasksBlocked) }

    @Query("UPDATE shots SET ratedAt = :ratedAt WHERE id = :id")
    suspend fun setRatedAt(id: Long, ratedAt: Long)

    @Query("UPDATE shots SET rating = NULL, ratedAt = NULL, isReady = 0, tasksBlocked = 0 WHERE id = :id")
    suspend fun clearRating(id: Long)

    @Query("UPDATE shots SET seenAt = :now WHERE id = :id")
    suspend fun markSeen(id: Long, now: Long)

    @Query("SELECT * FROM shots WHERE language = :language AND $IS_ENTRY AND onLearnRoll = 1 AND isReady = 0 ORDER BY position")
    fun observeLearnRoll(language: Language): Flow<List<Shot>>

    @Query("SELECT $COUNTS FROM shots WHERE $IS_ENTRY AND language IS NOT NULL GROUP BY language")
    fun observeQuizCounts(): Flow<List<QuizCounts>>

    // --- Gruppen ---

    /** Alle Bilder einer Gruppe, das erste zuerst; bei einem einzelnen Bild nur dieses. */
    @Query(
        "SELECT * FROM shots WHERE (id = :first OR groupId = :first) AND status = 'ACTIVE' " +
            "ORDER BY groupId IS NOT NULL, takenAt, id",
    )
    suspend fun pictures(first: Long): List<Shot>

    @Query(
        "SELECT * FROM shots WHERE status = 'ACTIVE' AND (id = :id OR groupId = :id OR id = (SELECT groupId FROM shots WHERE id = :id) " +
            "OR groupId = (SELECT groupId FROM shots WHERE id = :id)) ORDER BY groupId IS NOT NULL, takenAt, id",
    )
    fun observeGroupOf(id: Long): Flow<List<Shot>>

    /** Diese Bilder und alle, die mit ihnen in einer Gruppe sind. */
    @Query(
        "SELECT * FROM shots WHERE id IN (:ids) OR groupId IN (:ids) OR id IN (SELECT groupId FROM shots WHERE id IN (:ids)) " +
            "OR groupId IN (SELECT groupId FROM shots WHERE id IN (:ids))",
    )
    suspend fun withGroups(ids: List<Long>): List<Shot>

    @Query("UPDATE shots SET groupId = :first WHERE groupId = :old")
    suspend fun moveGroup(old: Long, first: Long)

    /** Weitere Bilder, deren erstes Bild gelöscht oder in eine andere Sprache verschoben wurde. */
    @Query(
        "SELECT s.* FROM shots s LEFT JOIN shots f ON f.id = s.groupId WHERE s.groupId IS NOT NULL AND s.status = 'ACTIVE' " +
            "AND (f.id IS NULL OR f.status != 'ACTIVE' OR f.language != s.language OR f.groupId IS NOT NULL) " +
            "ORDER BY s.takenAt, s.id",
    )
    suspend fun orphans(): List<Shot>

    /** Bilder, die noch nicht mit denen kurz davor verglichen wurden. */
    @Query("SELECT * FROM shots s WHERE $TO_COMPARE ORDER BY takenAt, id LIMIT :limit")
    suspend fun nextToCompare(window: Long, limit: Int): List<Shot>

    @Query("SELECT COUNT(*) FROM shots s WHERE $TO_COMPARE")
    suspend fun countToCompare(window: Long): Int

    /** Zugeordnete Bilder aus den Minuten davor, das nächste zuerst. */
    @Query(
        "SELECT * FROM shots WHERE status = 'ACTIVE' AND id != :id AND takenAt BETWEEN :from AND :to " +
            "ORDER BY takenAt DESC, id DESC LIMIT 12",
    )
    suspend fun shortlyBefore(id: Long, from: Long, to: Long): List<Shot>

    @Query("UPDATE shots SET groupId = :first WHERE id = :id AND id != :first")
    suspend fun setGroup(id: Long, first: Long)

    @Query("UPDATE shots SET groupChecked = 1 WHERE id = :id")
    suspend fun setGroupChecked(id: Long)

    // --- Übersicht ---

    /** Alle Bilder einer Sprache samt Suchtext; Gruppen stehen beieinander und teilen sich den Lernstand. */
    @Query(
        "SELECT s.id, s.path, s.modifiedAt, s.sizeBytes, s.position, COALESCE(f.rating, s.rating) AS rating, s.note, s.text, " +
            "s.groupId, COALESCE(f.isReady, s.isReady) AS isReady, COALESCE(f.onLearnRoll, s.onLearnRoll) AS onLearnRoll, " +
            "s.language, s.searchText FROM shots s LEFT JOIN shots f ON f.id = s.groupId " +
            "WHERE s.language = :language AND s.status = 'ACTIVE' " +
            "ORDER BY COALESCE(f.position, s.position), s.groupId IS NOT NULL, s.takenAt, s.id",
    )
    fun observeSearchRows(language: Language): Flow<List<SearchRow>>

    /** Papierkorb und Aussortiertes, das Neueste zuerst. */
    @Query(
        "SELECT id, path, modifiedAt, sizeBytes, position, rating, note, text, NULL AS groupId, isReady, onLearnRoll FROM shots " +
            "WHERE status = :status ORDER BY COALESCE(trashedAt, takenAt) DESC, id DESC",
    )
    fun observeTiles(status: ShotStatus): Flow<List<ShotTile>>

    @Query("SELECT * FROM shots WHERE status = :status ORDER BY takenAt, id")
    fun observeByStatus(status: ShotStatus): Flow<List<Shot>>

    @Query("SELECT status, COUNT(*) AS count FROM shots GROUP BY status")
    fun observeStatusCounts(): Flow<List<StatusCount>>

    // --- Abgleich und Erkennung ---

    @Query("SELECT * FROM shots")
    suspend fun all(): List<Shot>

    /** Nur was der Abgleich mit den Ordnern braucht, ohne die Texte tausender Bilder. */
    @Query("SELECT id, path, status, language, sizeBytes, modifiedAt FROM shots")
    suspend fun files(): List<ShotFile>

    @Query("UPDATE shots SET sizeBytes = :sizeBytes, modifiedAt = :modifiedAt WHERE id = :id")
    suspend fun setFileFacts(id: Long, sizeBytes: Long, modifiedAt: Long)

    /** Neue Bilder, die seit [before] nicht mehr verändert wurden, in der Reihenfolge ihrer Aufnahme. */
    @Query("SELECT * FROM shots WHERE status = 'NEW' AND modifiedAt <= :before ORDER BY takenAt, id LIMIT :limit")
    suspend fun nextNew(before: Long, limit: Int): List<Shot>

    /**
     * Zugeordnete Bilder, deren Text noch fehlt (etwa aus schon vorhandenen Sprachordnern), danach die mit
     * vielleicht unvollständigem Text.
     */
    @Query("SELECT * FROM shots WHERE $TO_READ ORDER BY text IS NOT NULL, id LIMIT :limit")
    suspend fun nextUnread(limit: Int): List<Shot>

    /** Trägt gelesenen Text ein, aber nie über einen von Hand verbesserten. */
    @Query("UPDATE shots SET text = :text, searchText = :searchText, readAgain = 0 WHERE id = :id AND textIsEdited = 0")
    suspend fun setText(id: Long, text: String, searchText: String)

    @Query(MARK_INCOMPLETE_TEXTS)
    suspend fun markIncompleteTexts()

    @Query("SELECT COUNT(*) FROM shots WHERE status = 'NEW'")
    suspend fun countNew(): Int

    @Query("SELECT COUNT(*) FROM shots WHERE $TO_READ")
    suspend fun countUnread(): Int

    @Query("SELECT * FROM shots WHERE status = :status")
    suspend fun byStatus(status: ShotStatus): List<Shot>

    /** Das zeitlich nächste zugeordnete Bild; Screenshots einer Lernsitzung gehören meist zusammen. */
    @Query(
        "SELECT language FROM shots WHERE status = 'ACTIVE' AND language IS NOT NULL " +
            "AND takenAt BETWEEN :from AND :to ORDER BY ABS(takenAt - :takenAt) LIMIT 1",
    )
    suspend fun neighbourLanguage(takenAt: Long, from: Long, to: Long): Language?

    // --- Duplikate ---

    @Query(
        "SELECT id, searchText FROM shots WHERE language = :language AND $IS_ENTRY AND searchText != '' " +
            "ORDER BY position",
    )
    fun observeTexts(language: Language): Flow<List<TextEntry>>

    @Query("SELECT * FROM kept_apart")
    suspend fun keptApart(): List<KeptApart>

    @Query("SELECT * FROM kept_apart")
    fun observeKeptApart(): Flow<List<KeptApart>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun keepApart(pairs: List<KeptApart>)

    @Delete
    suspend fun joinAgain(pairs: List<KeptApart>)
}
