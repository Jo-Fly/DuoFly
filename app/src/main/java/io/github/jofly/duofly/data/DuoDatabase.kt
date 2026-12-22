package io.github.jofly.duofly.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Upsert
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
}

@Database(
    entities = [Shot::class, KeptApart::class, Bookmark::class, AppState::class],
    version = 1,
)
@TypeConverters(Converters::class)
abstract class DuoDatabase : RoomDatabase() {
    abstract fun shots(): ShotDao
    abstract fun state(): StateDao

    companion object {
        fun open(context: Context): DuoDatabase =
            Room.databaseBuilder(context, DuoDatabase::class.java, "duofly.db").build()
    }
}
