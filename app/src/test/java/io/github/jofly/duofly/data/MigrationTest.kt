package io.github.jofly.duofly.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Ein Update darf an Bildern, Bewertungen und Lesezeichen nichts verlieren. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    /** Legt die Datenbank genauso an, wie Version 1.0 es getan hat. */
    private fun createVersion1(): SQLiteDatabase {
        val schema = JSONObject(File("schemas/${DuoDatabase::class.java.name}/1.json").readText()).getJSONObject("database")
        val file = context.getDatabasePath("duofly.db").apply { parentFile!!.mkdirs() }
        return SQLiteDatabase.openOrCreateDatabase(file, null).apply {
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: continue
                for (k in 0 until indices.length()) {
                    execSQL(indices.getJSONObject(k).getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) execSQL(setup.getString(i))
            version = 1
        }
    }

    private fun SQLiteDatabase.shot(id: Int, text: String?, isEdited: Boolean = false) = execSQL(
        "INSERT INTO shots (id, path, status, language, position, takenAt, modifiedAt, sizeBytes, text, textIsEdited, searchText, " +
            "note, rating, stage, ratedAt) VALUES (?, ?, 'ACTIVE', 'la', ?, 1, 1, 1, ?, ?, '', 'Notiz', 7, 2, 5)",
        arrayOf<Any?>(id, "/bild$id.jpg", id, text, if (isEdited) 1 else 0),
    )

    @Test
    fun `von 1 auf 2 bleibt alles erhalten, unvollständige Texte werden vorgemerkt`() = runBlocking {
        createVersion1().use { old ->
            old.shot(1, "pueri in foro ludunt\nDie Jungen spielen auf dem Forum")
            old.shot(2, "ludunt")
            old.shot(3, "ita\nWohnst du in einem großen Haus?")
            old.shot(4, "von Hand", isEdited = true)
            old.shot(5, null)
            old.execSQL(
                "INSERT INTO bookmarks (language, shotId, isReview, position, step, reviewsInARow, mode, updatedAt) " +
                    "VALUES ('la', 3, 0, 3, 40, 0, 'ALL', 9)",
            )
        }
        val db = DuoDatabase.open(context)
        val shots = db.shots().all().associateBy { it.id }
        assertEquals(5, shots.size)
        assertEquals(setOf(2L, 3L), shots.values.filter { it.readAgain }.map { it.id }.toSet())
        val second = shots.getValue(2)
        assertEquals("ludunt", second.text)
        assertEquals("Notiz", second.note)
        assertEquals(7, second.memory?.rating)
        assertNull(shots.getValue(5).text)
        assertEquals(3L, db.state().bookmark(Language.LATIN)?.shotId)
        assertEquals("zuerst, was noch gar keinen Text hat", listOf(5L, 2L, 3L), db.shots().nextUnread(10).map { it.id })
        assertEquals(3, db.shots().countUnread())
        db.close()
    }
}