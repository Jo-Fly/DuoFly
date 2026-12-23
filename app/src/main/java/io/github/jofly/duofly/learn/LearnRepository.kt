package io.github.jofly.duofly.learn

import androidx.room.withTransaction
import io.github.jofly.duofly.data.AppState
import io.github.jofly.duofly.data.Bookmark
import io.github.jofly.duofly.data.DuoDatabase
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.data.QuizCounts
import io.github.jofly.duofly.data.Shot
import io.github.jofly.duofly.data.ShotStatus
import kotlin.random.Random
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Ein Bild auf dem Lernweg. Der [key] bleibt gleich, wenn es vom nächsten zum aktuellen und dann zum
 * vorigen Bild wird; dasselbe Bild kann später mit anderem Schlüssel noch einmal auftauchen.
 */
data class Page(
    val key: Long,
    val shot: Shot,
    /** Das (erste) Bild des Eintrags; bei ihm steht der Lernstand der ganzen Gruppe. */
    val item: Shot,
    /** Das wievielte Bild der Gruppe das ist, ab 0. */
    val picture: Int,
    /** Wie viele Bilder zu diesem Eintrag gehören; 1 bei einem einzelnen Bild. */
    val pictures: Int,
) {
    val isGroup: Boolean get() = pictures > 1
}

/** Alles, was der Lernbildschirm anzeigt. */
data class LearnView(
    val language: Language,
    val previous: Page?,
    val current: Page?,
    /** Steht schon fest, damit es beim Wischen sofort da ist. */
    val next: Page?,
    val counts: QuizCounts,
    val learnRollSize: Int,
) {
    val shot: Shot? get() = current?.shot

    /** Der Fragentopf ist leer: alles mit 10 bewertet. */
    val isFinished: Boolean get() = counts.total > 0 && counts.unAsked == 0
}

enum class Advance {
    MOVED,

    /** Der Fragentopf ist leer. */
    FINISHED,
}

data class Rated(val itemId: Long, val rating: Int, val advance: Advance)

/** @property language wo der Eintrag liegt, falls man vor dem Rückgängigmachen die Sprache wechselt */
data class Thrown(val itemId: Long, val pictures: Int, val language: Language)

/**
 * Führt durch die Bilder einer Sprache und hält jeden Schritt sofort in der Datenbank fest: das gezeigte
 * Bild, die Lernrolle und alle Sperren. Gerechnet wird in der [JQEngine].
 *
 * Nur der Rückweg durch zuletzt gezeigte Bilder lebt im Speicher.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LearnRepository(
    private val db: DuoDatabase,
    private val rand: Random = Random.Default,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val shots = db.shots()
    private val states = db.state()
    private val lock = Mutex()
    private val trail = Trail()
    private var lastKey = 0L

    /** Schlüssel für den schon gezogenen nächsten Eintrag, damit seine Karte beim Weitergehen dieselbe bleibt. */
    private var planned: Stop? = null

    val language: Flow<Language?> = states.observeApp().map { it?.language }.distinctUntilChanged()

    val view: Flow<LearnView?> = states.observeApp().map { it?.language to (it?.learnRollSize ?: JQEngine.LEARN_ROLL_SIZE) }
        .distinctUntilChanged()
        .flatMapLatest { (language, size) ->
            if (language == null) return@flatMapLatest flowOf(null)
            combine(states.observeBookmark(language), shots.observeQuizCounts()) { mark, counts ->
                (mark ?: Bookmark(language)) to (counts.find { it.language == language } ?: QuizCounts(language, 0, 0, 0, 0))
            }.mapNotNull { (mark, counts) -> viewAt(mark, counts, size) }
        }
        .distinctUntilChanged()

    /** @return null, wenn es inzwischen schon weitergegangen ist; dann folgt gleich ein neuerer Stand. */
    private suspend fun viewAt(mark: Bookmark, counts: QuizCounts, size: Int): LearnView? = lock.withLock {
        db.withTransaction {
            if ((states.bookmark(mark.language) ?: Bookmark(mark.language)) != mark) return@withTransaction null
            seedTrail(mark)
            val pictures = picturesOf(mark.currentItem, mark.language)
            val stop = trail.current?.takeIf { it.id == mark.currentItem && pictures.isNotEmpty() }
            val at = mark.picture.coerceIn(0, pictures.lastIndex.coerceAtLeast(0))
            LearnView(
                language = mark.language,
                previous = when {
                    stop == null -> trail.current?.takeIf { mark.currentItem == null }?.let { lastPage(it, mark.language) }
                    at > 0 -> page(stop, pictures, at - 1)
                    else -> trail.earlier().firstNotNullOfOrNull { lastPage(it, mark.language) }
                },
                current = stop?.let { page(it, pictures, at) },
                next = when {
                    stop != null && at < pictures.lastIndex -> page(stop, pictures, at + 1)
                    else -> trail.later().firstNotNullOfOrNull { firstPage(it, mark.language) }
                        ?: nextStop(mark)?.let { firstPage(it, mark.language) }
                },
                counts = counts,
                learnRollSize = size,
            )
        }
    }

    // --- Öffnen ---

    /** Beim Start: zurück in die zuletzt gelernte Sprache, sonst in die mit den meisten Bildern. */
    suspend fun resume(fallback: Language?) = lock.withLock {
        val last = states.app()?.language ?: fallback ?: return@withLock
        open(last)
    }

    suspend fun switchTo(language: Language) = lock.withLock { open(language) }

    private suspend fun open(language: Language) {
        // Dieselbe Sprache noch einmal zu öffnen, darf den Rückweg nicht vergessen.
        if (states.app()?.language != language) forgetWay()
        db.withTransaction {
            states.saveApp((states.app() ?: AppState()).copy(language = language))
            turn {
                engine.shortenLearnRoll(setOfNotNull(mark.currentItem, mark.nextItem))
                settle()
            }
        }
    }

    /**
     * Bringt Lesezeichen und Lernrolle in Ordnung, nachdem Bilder dazugekommen, gelöscht, verschoben oder
     * gruppiert worden sind.
     */
    suspend fun repair() = lock.withLock { turn { settle() } }

    // --- Weiter und zurück ---

    /** Zum nächsten Bild der Gruppe, sonst zum nächsten Eintrag. Am Lernstand ändert das nichts. */
    suspend fun next(): Advance = lock.withLock {
        turn {
            val pictures = picturesOf(mark.currentItem, mark.language)
            if (mark.picture < pictures.lastIndex) {
                show(mark.currentItem!!, mark.picture + 1)
                Advance.MOVED
            } else {
                advance(fill = true)
            }
        } ?: Advance.FINISHED
    }

    /** @return false, wenn es kein früheres Bild gibt. */
    suspend fun previous(): Boolean = lock.withLock {
        turn {
            if (mark.currentItem != null && mark.picture > 0) {
                show(mark.currentItem!!, mark.picture - 1)
                return@turn true
            }
            // Nach dem letzten Bild („fertig“) geht es zu dem zurück, das zuletzt zu sehen war.
            val way = if (mark.currentItem == null) listOfNotNull(trail.current) + trail.earlier() else trail.earlier()
            for (stop in way) {
                val pictures = picturesOf(stop.id, mark.language)
                if (pictures.isEmpty()) continue
                trail.moveTo(stop.key)
                show(stop.id, pictures.lastIndex)
                return@turn true
            }
            false
        } ?: false
    }

    // --- Lernstand ---

    /**
     * Bewertet den gezeigten Eintrag (bei einer Gruppe alle ihre Bilder zusammen) und geht weiter.
     *
     * @param key das Bild, das der Mensch gerade sieht; ist inzwischen ein anderes dran, passiert nichts
     */
    suspend fun rate(rating: Int, key: Long? = null): Rated? = lock.withLock {
        turn {
            val item = itemAt(key) ?: return@turn null
            engine.rate(item, rating)
            shots.setRatedAt(item.id, clock())
            Rated(item.id, rating, advance(fill = false))
        }
    }

    /** Wirft den gezeigten Eintrag von der Lernrolle; er bleibt im Fragentopf und kommt später wieder. */
    suspend fun throwOffLearnRoll(key: Long? = null): Thrown? = lock.withLock {
        turn {
            val item = itemAt(key) ?: return@turn null
            val pictures = picturesOf(item.id, mark.language).size
            engine.throwOffLearnRoll(item)
            advance(fill = false)
            Thrown(item.id, pictures, mark.language)
        }
    }

    /** Legt ein Bild (und seine Gruppe) auf die Lernrolle und zeigt es sofort. */
    suspend fun jumpTo(shotId: Long): Boolean = lock.withLock {
        val shot = shots.byId(shotId)?.takeIf { it.status == ShotStatus.ACTIVE } ?: return@withLock false
        val language = shot.language ?: return@withLock false
        if (states.app()?.language != language) open(language)
        turn {
            val item = engine.quizItem(shot.groupId ?: shot.id) ?: return@turn false
            engine.putOnLearnRoll(item)
            trail.push(Stop(++lastKey, item.id))
            show(item.id, picturesOf(item.id, language).indexOfFirst { it.id == shotId }.coerceAtLeast(0))
            engine.shortenLearnRoll(setOfNotNull(item.id, mark.nextItem))
            drawNext()
            true
        } ?: false
    }

    suspend fun setLearnRollSize(size: Int) = lock.withLock {
        db.withTransaction {
            val wanted = size.coerceIn(JQEngine.LEARN_ROLL_SIZES)
            states.saveApp((states.app() ?: AppState()).copy(learnRollSize = wanted))
            turn {
                engine.shortenLearnRoll(setOfNotNull(mark.currentItem, mark.nextItem))
                settle()
            }
        }
    }

    /**
     * Beginnt die Sprache von vorn: alles zurück in den Fragentopf.
     *
     * @return der Stand davor, für [putBack]
     */
    suspend fun resetUnAskedQuestions(): List<QuizItem>? = lock.withLock {
        turn {
            val before = shots.quizItemVector(mark.language)
            engine.resetUnAskedQuestions()
            forgetWay()
            mark = mark.copy(currentItem = null, picture = 0, nextItem = null)
            settle()
            before
        }
    }

    suspend fun putBack(before: List<QuizItem>) = lock.withLock {
        shots.setQuizItems(before)
        turn { settle() }
    }

    // --- Ein Zug ---

    /** Lesezeichen und Lernlogik, solange an ihnen gerechnet wird. */
    private class Turn(var mark: Bookmark, val engine: JQEngine)

    /** Lädt den Stand der gewählten Sprache, lässt [block] damit rechnen und speichert alles gemeinsam. */
    private suspend fun <T> turn(block: suspend Turn.() -> T): T? = db.withTransaction {
        val app = states.app()
        val language = app?.language ?: return@withTransaction null
        val stored = states.bookmark(language)
        val before = stored ?: Bookmark(language)
        val turn = Turn(before, JQEngine(shots.quizItemVector(language), app.learnRollSize, before.noAsk, rand))
        val result = turn.block()
        shots.setQuizItems(turn.engine.changed)
        val after = turn.mark.copy(noAsk = turn.engine.noAsk.toList())
        if (after != before || stored == null) states.saveBookmark(after.copy(updatedAt = clock()))
        result
    }

    /** Sorgt dafür, dass ein gültiges Bild gezeigt wird und das nächste feststeht. */
    private suspend fun Turn.settle() {
        val shown = mark.currentItem?.let { shots.byId(it) }
        val head = shown?.groupId
        if (head != null && engine.quizItem(head) != null) {
            // Das gezeigte Bild gehört inzwischen zu einer Gruppe.
            trail.replace(shown.id, head)
            mark = mark.copy(currentItem = head, picture = picturesOf(head, mark.language).indexOfFirst { it.id == shown.id })
        }
        engine.createLearnRoll()
        if (engine.quizItem(mark.currentItem) == null) {
            mark = mark.copy(currentItem = null, picture = 0)
            advance(fill = false)
        } else {
            mark = mark.copy(picture = mark.picture.coerceIn(0, picturesOf(mark.currentItem, mark.language).lastIndex))
            drawNext()
        }
    }

    /** @param fill die Lernrolle vorher auffüllen; nach einer Bewertung ist das schon geschehen */
    private suspend fun Turn.advance(fill: Boolean): Advance {
        for (stop in trail.later()) if (engine.quizItem(stop.id) != null) {
            trail.moveTo(stop.key)
            show(stop.id, 0)
            drawNext()
            return Advance.MOVED
        }
        if (fill) engine.createLearnRoll()
        drawNext()
        val stop = nextStop(mark)
        if (stop == null) {
            mark = mark.copy(currentItem = null, picture = 0, nextItem = null)
            return Advance.FINISHED
        }
        seedTrail(mark)
        trail.push(stop)
        planned = null
        show(stop.id, 0)
        mark = mark.copy(nextItem = null)
        drawNext()
        return Advance.MOVED
    }

    private suspend fun Turn.show(id: Long, picture: Int) {
        mark = mark.copy(currentItem = id, picture = picture)
        engine.setNoAsk(id)
        picturesOf(id, mark.language).getOrNull(picture)?.let { shots.markSeen(it.id, clock()) }
    }

    /** Zieht den nächsten Eintrag, falls keiner feststeht oder der alte nicht mehr auf der Lernrolle liegt. */
    private fun Turn.drawNext() {
        val roll = engine.learnRoll
        val isValid = roll.any { it.id == mark.nextItem } && (mark.nextItem != mark.currentItem || roll.size == 1)
        if (!isValid) mark = mark.copy(nextItem = engine.getRandomLearnRollQuizItem()?.id)
    }

    /** Der Eintrag, den der Mensch gerade sieht. */
    private suspend fun Turn.itemAt(key: Long?): QuizItem? {
        seedTrail(mark)
        val stop = trail.current?.takeIf { it.id == mark.currentItem } ?: return null
        if (key != null && key / PICTURES != stop.key) return null
        return engine.quizItem(stop.id)
    }

    // --- Hilfen ---

    private fun nextStop(mark: Bookmark): Stop? {
        val id = mark.nextItem ?: return null
        return planned?.takeIf { it.id == id } ?: Stop(++lastKey, id).also { planned = it }
    }

    /** Alle Bilder eines Eintrags; leer, wenn es ihn in dieser Sprache nicht (mehr) gibt. */
    private suspend fun picturesOf(id: Long?, language: Language): List<Shot> {
        val all = id?.let { shots.pictures(it) }.orEmpty()
        val isEntry = all.firstOrNull()?.let { it.id == id && it.groupId == null && it.language == language } == true
        return if (isEntry) all else emptyList()
    }

    private suspend fun firstPage(stop: Stop, language: Language): Page? =
        picturesOf(stop.id, language).takeIf { it.isNotEmpty() }?.let { page(stop, it, 0) }

    private suspend fun lastPage(stop: Stop, language: Language): Page? =
        picturesOf(stop.id, language).takeIf { it.isNotEmpty() }?.let { page(stop, it, it.lastIndex) }

    private fun page(stop: Stop, pictures: List<Shot>, at: Int) =
        Page(stop.key * PICTURES + at, pictures[at], pictures.first(), at, pictures.size)

    /** Nach einem Neustart kennt der Rückweg das gezeigte Bild noch nicht. */
    private fun seedTrail(mark: Bookmark) {
        val id = mark.currentItem ?: return
        if (trail.current?.id != id) trail.push(Stop(++lastKey, id))
    }

    private fun forgetWay() {
        trail.clear()
        planned = null
    }

    private companion object {
        /** Platz für die Nummer innerhalb der Gruppe im Schlüssel einer Karte. */
        const val PICTURES = 1000L
    }
}

/** Ein gezeigter Eintrag. */
internal data class Stop(val key: Long, val id: Long)

/** Rückweg wie im Browser: zurück, wieder vor, und bei einem neuen Bild fällt der alte Vorwärtsweg weg. */
internal class Trail(private val limit: Int = 300) {
    private val stops = ArrayList<Stop>()
    private var index = -1

    val current: Stop? get() = stops.getOrNull(index)

    /** Frühere Stationen, die jüngste zuerst. */
    fun earlier(): List<Stop> = stops.subList(0, index.coerceAtLeast(0)).reversed()

    /** Stationen, von denen man zurückgegangen ist, die nächste zuerst. */
    fun later(): List<Stop> = stops.subList(index + 1, stops.size).toList()

    /** @return false, wenn der Weg diese Station nicht enthält */
    fun moveTo(key: Long): Boolean {
        val target = stops.indexOfFirst { it.key == key }
        if (target >= 0) index = target
        return target >= 0
    }

    fun push(stop: Stop) {
        while (stops.lastIndex > index) stops.removeAt(stops.lastIndex)
        stops += stop
        if (stops.size > limit) stops.removeAt(0)
        index = stops.lastIndex
    }

    fun replace(old: Long, new: Long) {
        stops.replaceAll { if (it.id == old) it.copy(id = new) else it }
    }

    fun clear() {
        stops.clear()
        index = -1
    }
}
