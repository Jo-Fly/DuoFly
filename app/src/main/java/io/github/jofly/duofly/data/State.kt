package io.github.jofly.duofly.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class LearnMode {
    /** Alle Bilder der Reihe nach, dazwischen Wiederholungen. */
    ALL,

    /** Nur Bilder, die zuletzt schlecht gewusst wurden. */
    WEAK,
}

/**
 * Das dauerhafte Lesezeichen einer Sprache. Es wird bei jedem Bildwechsel sofort gespeichert, damit
 * man nach dem Verlassen der App (oder einem Absturz) genau dort weitermacht.
 */
@Entity(tableName = "bookmarks")
data class Bookmark(
    @PrimaryKey val language: Language,
    /** Das gerade gezeigte Bild; bei einer Wiederholung liegt es nicht an [position]. */
    val shotId: Long? = null,
    val isReview: Boolean = false,
    /** Platz in der Lernreihe, an dem es nach Wiederholungen weitergeht. */
    val position: Long = 0,
    /** Wie viele Bilder in dieser Sprache schon gezeigt wurden; Taktgeber für Wiederholungen. */
    val step: Long = 0,
    val reviewsInARow: Int = 0,
    val mode: LearnMode = LearnMode.ALL,
    val updatedAt: Long = 0,
)

/** Eine einzige Zeile mit allem, was für die ganze App gilt. */
@Entity(tableName = "app_state")
data class AppState(
    @PrimaryKey val id: Int = 0,
    /** In dieser Sprache wurde zuletzt gelernt; hier startet die App. */
    val language: Language? = null,
    val autoSort: Boolean = true,
    /** Weitere Ordner neben den üblichen Screenshot-Ordnern. */
    val extraFolders: List<String> = emptyList(),
    val lastScanAt: Long = 0,
    val lastBackupAt: Long = 0,
)
