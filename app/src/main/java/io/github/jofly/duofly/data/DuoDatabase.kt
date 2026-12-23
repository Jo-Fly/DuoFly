package io.github.jofly.duofly.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.DeleteColumn
import androidx.room.Query
import androidx.room.RenameColumn
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Upsert
import androidx.room.migration.AutoMigrationSpec
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.jofly.duofly.learn.JQEngine
import kotlinx.coroutines.flow.Flow

@Dao
interface StateDao {
    @Query("SELECT * FROM app_state WHERE id = 0")
    fun observeApp(): Flow<AppState?>

    @Query("SELECT * FROM app_state WHERE id = 0")
    suspend fun app(): AppState?

    @Upsert
    suspend fun saveApp(state: AppState)

    @Query("SELECT * FROM bookmarks WHERE language = :language")
    fun observeBookmark(language: Language): Flow<Bookmark?>

    @Query("SELECT * FROM bookmarks WHERE language = :language")
    suspend fun bookmark(language: Language): Bookmark?

    @Query("SELECT * FROM bookmarks")
    suspend fun bookmarks(): List<Bookmark>

    /** Das erste Bild einer Gruppe wurde durch ein anderes abgelöst. */
    @Query(
        "UPDATE bookmarks SET currentItem = CASE WHEN currentItem = :old THEN :new ELSE currentItem END, " +
            "nextItem = CASE WHEN nextItem = :old THEN :new ELSE nextItem END WHERE :old IN (currentItem, nextItem)",
    )
    suspend fun replaceItem(old: Long, new: Long)

    @Upsert
    suspend fun saveBookmark(bookmark: Bookmark)
}

class Converters {
    @TypeConverter
    fun languageToCode(language: Language?): String? = language?.code

    @TypeConverter
    fun codeToLanguage(code: String?): Language? = Language.ofCode(code)

    /** Pfade enthalten keine Zeilenumbrüche, darum genügt eine Zeile je Eintrag. */
    @TypeConverter
    fun listToText(list: List<String>): String = list.joinToString("\n")

    @TypeConverter
    fun textToList(text: String): List<String> = text.split("\n").filter { it.isNotEmpty() }

    @TypeConverter
    fun idsToText(ids: List<Long>): String = ids.joinToString(",")

    @TypeConverter
    fun textToIds(text: String): List<Long> = text.split(",").mapNotNull { it.toLongOrNull() }
}

@Database(
    entities = [Shot::class, KeptApart::class, Bookmark::class, AppState::class],
    version = 3,
    autoMigrations = [AutoMigration(from = 2, to = 3, spec = From2To3::class)],
)
@TypeConverters(Converters::class)
abstract class DuoDatabase : RoomDatabase() {
    abstract fun shots(): ShotDao
    abstract fun state(): StateDao

    companion object {
        fun open(context: Context): DuoDatabase =
            Room.databaseBuilder(context, DuoDatabase::class.java, "duofly.db").addMigrations(From1To2).build()
    }
}

/** 1.1.0 liest vollständigere Fragetexte; wo einer fehlen könnte, wird das Bild noch einmal gelesen. */
internal object From1To2 : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE shots ADD COLUMN readAgain INTEGER NOT NULL DEFAULT 0")
        db.execSQL(MARK_INCOMPLETE_TEXTS)
    }
}

/**
 * 1.2.0 lernt mit Fragentopf und Lernrolle statt mit Fälligkeiten. Die Bewertungen bleiben und bestimmen, wo
 * ein Bild landet; auf die Lernrolle kommen das Bild am Lesezeichen und die zuletzt schlecht gewussten.
 */
@DeleteColumn(tableName = "shots", columnName = "stage")
@DeleteColumn(tableName = "shots", columnName = "dueStep")
@DeleteColumn(tableName = "shots", columnName = "dueAt")
@DeleteColumn(tableName = "bookmarks", columnName = "isReview")
@DeleteColumn(tableName = "bookmarks", columnName = "position")
@DeleteColumn(tableName = "bookmarks", columnName = "step")
@DeleteColumn(tableName = "bookmarks", columnName = "reviewsInARow")
@DeleteColumn(tableName = "bookmarks", columnName = "mode")
@RenameColumn(tableName = "bookmarks", fromColumnName = "shotId", toColumnName = "currentItem")
class From2To3 : AutoMigrationSpec {
    override fun onPostMigrate(db: SupportSQLiteDatabase) {
        for (rating in JQEngine.RATINGS) {
            val isReady = if (rating == JQEngine.READY) 1 else 0
            db.execSQL("UPDATE shots SET isReady = $isReady, tasksBlocked = ${JQEngine.blocksAfter(rating)} WHERE rating = $rating")
        }
        db.execSQL("UPDATE shots SET onLearnRoll = 1, tasksBlocked = 0 WHERE isReady = 0 AND id IN (SELECT currentItem FROM bookmarks)")
        for (language in Language.entries) db.execSQL(
            "UPDATE shots SET onLearnRoll = 1 WHERE id IN (SELECT id FROM shots WHERE language = '${language.code}' " +
                "AND status = 'ACTIVE' AND rating <= ${JQEngine.STAYS_ON_ROLL} ORDER BY ratedAt DESC LIMIT ${JQEngine.LEARN_ROLL_SIZE - 1})",
        )
    }
}
