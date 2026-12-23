package io.github.jofly.duofly.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import io.github.jofly.duofly.learn.JQEngine

/**
 * Das dauerhafte Lesezeichen einer Sprache. Es wird bei jedem Bildwechsel sofort gespeichert, damit
 * man nach dem Verlassen der App (oder einem Absturz) genau dort weitermacht.
 */
@Entity(tableName = "bookmarks")
data class Bookmark(
    @PrimaryKey val language: Language,
    /** Der gerade gezeigte Eintrag, bei einer Gruppe ihr erstes Bild. */
    val currentItem: Long? = null,
    /** Welches Bild der Gruppe zu sehen ist, ab 0. */
    @ColumnInfo(defaultValue = "0") val picture: Int = 0,
    /** Schon gezogen, damit das nächste Bild beim Wischen sofort da ist. */
    val nextItem: Long? = null,
    /** Zuletzt gezeigte Einträge, die nicht gleich noch einmal kommen sollen. */
    @ColumnInfo(defaultValue = "") val noAsk: List<Long> = emptyList(),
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
    /** Übliche Screenshot-Ordner, aus denen nichts Neues eingelesen werden soll. */
    @ColumnInfo(defaultValue = "") val skippedFolders: List<String> = emptyList(),
    @ColumnInfo(defaultValue = "6") val learnRollSize: Int = JQEngine.LEARN_ROLL_SIZE,
    val lastScanAt: Long = 0,
    val lastBackupAt: Long = 0,
)
