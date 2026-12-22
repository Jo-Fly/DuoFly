package io.github.jofly.duofly.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import io.github.jofly.duofly.learn.Memory
import kotlinx.coroutines.flow.Flow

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

    // --- Lernreihe ---

    @Query(
        "SELECT * FROM shots WHERE language = :language AND status = 'ACTIVE' AND position > :position " +
            "ORDER BY position LIMIT 1",
    )
    suspend fun after(language: Language, position: Long): Shot?

    @Query(
        "SELECT * FROM shots WHERE language = :language AND status = 'ACTIVE' AND position < :position " +
            "ORDER BY position DESC LIMIT 1",
    )
    suspend fun before(language: Language, position: Long): Shot?

    @Query(
        "SELECT * FROM shots WHERE language = :language AND status = 'ACTIVE' " +
            "ORDER BY position LIMIT 1 OFFSET :index",
    )
    suspend fun atIndex(language: Language, index: Int): Shot?

    /** Das wievielte Bild der Reihe liegt an [position]? */
    @Query(
        "SELECT COUNT(*) FROM shots WHERE language = :language AND status = 'ACTIVE' AND position <= :position",
    )
    fun observeRank(language: Language, position: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM shots WHERE language = :language AND status = 'ACTIVE'")
    fun observeTotal(language: Language): Flow<Int>

    @Query("SELECT COUNT(*) FROM shots WHERE language = :language AND status = 'ACTIVE' AND rating <= :maxRating")
    fun observeWeakTotal(language: Language, maxRating: Int): Flow<Int>

    /** Fällige Wiederholungen, die wackligsten zuerst. */
    @Query(
        "SELECT * FROM shots WHERE language = :language AND status = 'ACTIVE' AND id NOT IN (:exclude) " +
            "AND (dueStep <= :step OR dueAt <= :now) ORDER BY stage, ratedAt LIMIT :limit",
    )
    suspend fun due(language: Language, exclude: List<Long>, step: Long, now: Long, limit: Int): List<Shot>

    /** Zuletzt schlecht gewusste Bilder; zuerst die, deren Rückkehr am ehesten ansteht. */
    @Query(
        "SELECT * FROM shots WHERE language = :language AND status = 'ACTIVE' AND id NOT IN (:exclude) " +
            "AND rating <= :maxRating ORDER BY COALESCE(dueStep, 9223372036854775807), dueAt, ratedAt LIMIT :limit",
    )
    suspend fun weak(language: Language, exclude: List<Long>, maxRating: Int, limit: Int): List<Shot>

    @Query("SELECT MIN(dueAt) FROM shots WHERE language = :language AND status = 'ACTIVE'")
    suspend fun nextDueAt(language: Language): Long?

    @Query("UPDATE shots SET seenAt = :now WHERE id = :id")
    suspend fun markSeen(id: Long, now: Long)

    @Query(
        "UPDATE shots SET rating = NULL, stage = NULL, dueStep = NULL, dueAt = NULL, ratedAt = NULL " +
            "WHERE id IN (:ids)",
    )
    suspend fun clearRatings(ids: List<Long>)

    @Query(
        "UPDATE shots SET rating = :rating, stage = :stage, dueStep = :dueStep, dueAt = :dueAt, ratedAt = :ratedAt " +
            "WHERE id = :id",
    )
    suspend fun setMemory(id: Long, rating: Int, stage: Int, dueStep: Long?, dueAt: Long?, ratedAt: Long)

    suspend fun restoreMemory(id: Long, memory: Memory) =
        setMemory(id, memory.rating, memory.stage, memory.dueStep, memory.dueAt, memory.ratedAt)

    /** Zahlen für die Sprachauswahl. Die fälligen Bilder hängen vom Zähler im Lesezeichen ab. */
    @Query(
        "SELECT s.language AS language, COUNT(*) AS total, " +
            "SUM(CASE WHEN s.rating IS NOT NULL THEN 1 ELSE 0 END) AS rated, " +
            "SUM(CASE WHEN s.rating <= :maxRating THEN 1 ELSE 0 END) AS weak, " +
            "SUM(CASE WHEN s.dueStep <= COALESCE(b.step, 0) OR s.dueAt <= :now THEN 1 ELSE 0 END) AS due " +
            "FROM shots s LEFT JOIN bookmarks b ON b.language = s.language " +
            "WHERE s.status = 'ACTIVE' AND s.language IS NOT NULL GROUP BY s.language",
    )
    fun observeLanguageCounts(maxRating: Int, now: Long): Flow<List<LanguageCount>>

    // --- Übersicht ---

    @Query(
        "SELECT id, path, modifiedAt, sizeBytes, position, rating, note, text FROM shots " +
            "WHERE language = :language AND status = 'ACTIVE' ORDER BY position",
    )
    fun observeTiles(language: Language): Flow<List<ShotTile>>

    /** Papierkorb und Aussortiertes, das Neueste zuerst. */
    @Query(
        "SELECT id, path, modifiedAt, sizeBytes, position, rating, note, text FROM shots " +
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

    /** Zugeordnete Bilder, deren Text noch fehlt (etwa aus schon vorhandenen Sprachordnern). */
    @Query("SELECT * FROM shots WHERE status = 'ACTIVE' AND text IS NULL ORDER BY id LIMIT :limit")
    suspend fun nextUnread(limit: Int): List<Shot>

    /** Trägt gelesenen Text ein, aber nie über einen von Hand verbesserten. */
    @Query("UPDATE shots SET text = :text, searchText = :searchText WHERE id = :id AND textIsEdited = 0")
    suspend fun setText(id: Long, text: String, searchText: String)

    @Query("SELECT COUNT(*) FROM shots WHERE status = 'NEW'")
    suspend fun countNew(): Int

    @Query("SELECT COUNT(*) FROM shots WHERE status = 'ACTIVE' AND text IS NULL")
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
        "SELECT id, searchText FROM shots WHERE language = :language AND status = 'ACTIVE' AND searchText != '' " +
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
