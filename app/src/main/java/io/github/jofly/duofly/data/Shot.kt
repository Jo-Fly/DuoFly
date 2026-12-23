package io.github.jofly.duofly.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.jofly.duofly.learn.JQEngine
import java.io.File

enum class ShotStatus {
    /** Im Screenshot-Ordner gefunden, aber noch nicht angesehen. */
    NEW,

    /** Einer Sprache zugeordnet; nimmt am Lernen teil. */
    ACTIVE,

    /** Die App ist sich nicht sicher; der Mensch entscheidet. */
    UNSURE,

    /** Kein Duolingo-Lernbild; bleibt unangetastet, wo es ist. */
    IGNORED,

    /** Im Papierkorb der App. */
    TRASHED,

    /** Die Datei ist außerhalb der App verschwunden. Bewertung und Notiz bleiben noch eine Weile. */
    MISSING,
}

/**
 * Lernstand eines Eintrags. Bei einer Gruppe steht er nur am ersten Bild; die Spalten heißen wie in JQuiz,
 * siehe [JQEngine].
 */
data class QuizState(
    val rating: Int? = null,
    val ratedAt: Long? = null,
    /** Fertig, also nicht mehr im Fragentopf. */
    @ColumnInfo(defaultValue = "0") val isReady: Boolean = false,
    @ColumnInfo(defaultValue = "0") val onLearnRoll: Boolean = false,
    /** Sperren: So oft wird der Eintrag beim Ziehen noch übersprungen. */
    @ColumnInfo(defaultValue = "0") val tasksBlocked: Int = 0,
)

/** Ein Screenshot samt allem, was die App über ihn weiß. */
@Entity(
    tableName = "shots",
    indices = [
        Index("path", unique = true),
        Index("language", "status", "position"),
        Index("status", "takenAt"),
        Index("groupId"),
    ],
)
data class Shot(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val path: String,
    val status: ShotStatus,
    val language: Language? = null,
    /** Platz in der Übersicht dieser Sprache; neue Bilder kommen ans Ende. */
    val position: Long = 0,
    val takenAt: Long,
    val modifiedAt: Long,
    val sizeBytes: Long,
    /** Erkannter Text ohne Bedienelemente; null, solange das Bild noch nicht gelesen wurde. */
    val text: String? = null,
    val textIsEdited: Boolean = false,
    /** [text] vereinfacht (klein, ohne Akzente und Satzzeichen) für Suche und Duplikate. */
    val searchText: String = "",
    val note: String = "",
    /** Vermutung der App bei [ShotStatus.UNSURE]. */
    val guess: Language? = null,
    @Embedded val quiz: QuizState = QuizState(),
    val seenAt: Long? = null,
    /** Wo die Datei lag, bevor die App sie verschoben hat. */
    val originalPath: String? = null,
    val trashedAt: Long? = null,
    /** Den Text hat eine ältere Fassung der App gelesen, vielleicht nicht vollständig. Bis zum Neulesen gilt er weiter. */
    @ColumnInfo(defaultValue = "0") val readAgain: Boolean = false,
    /** Gehört als weiteres Bild zu diesem ersten Bild einer Gruppe; null bei einzelnen und ersten Bildern. */
    val groupId: Long? = null,
    /** Schon verglichen, ob es zu einem Bild davor gehört, oder von Hand entschieden. */
    @ColumnInfo(defaultValue = "0") val groupChecked: Boolean = false,
) {
    val file: File get() = File(path)
    val fileName: String get() = file.name
}

/** Schlanke Fassung für Raster mit tausenden Bildern. */
data class ShotTile(
    val id: Long,
    val path: String,
    val modifiedAt: Long,
    val sizeBytes: Long,
    val position: Long,
    val rating: Int?,
    val note: String,
    val text: String?,
    val groupId: Long?,
    val isReady: Boolean,
    val onLearnRoll: Boolean,
)

/** Was Raster und Suche von einem zugeordneten Bild brauchen. */
data class SearchRow(@Embedded val shot: ShotTile, val language: Language, val searchText: String)

/** Datei und Zustand eines Bildes für den Abgleich mit den Ordnern. */
data class ShotFile(
    val id: Long,
    val path: String,
    val status: ShotStatus,
    val language: Language?,
    val sizeBytes: Long,
    val modifiedAt: Long,
)

/** Zahlen einer Sprache; eine Gruppe zählt als ein Eintrag. */
data class QuizCounts(
    val language: Language,
    val total: Int,
    /** Größe des Fragentopfs, die Lernrolle eingeschlossen. */
    val unAsked: Int,
    val learnRoll: Int,
    /** Noch nie bewertet und nicht auf der Lernrolle. */
    val fresh: Int,
) {
    val ready: Int get() = total - unAsked
}

data class StatusCount(val status: ShotStatus, val count: Int)

/** Was der Vergleich auf doppelte Texte braucht. */
data class TextEntry(val id: Long, val searchText: String)

/** Zwei Bilder, die trotz ähnlichem Text bewusst beide behalten werden. */
@Entity(tableName = "kept_apart", primaryKeys = ["firstId", "secondId"])
data class KeptApart(val firstId: Long, val secondId: Long)
