package io.github.jofly.duofly.learn

import androidx.room.withTransaction
import io.github.jofly.duofly.data.AppState
import io.github.jofly.duofly.data.Bookmark
import io.github.jofly.duofly.data.DuoDatabase
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.data.LearnMode
import io.github.jofly.duofly.data.Shot
import io.github.jofly.duofly.data.ShotStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Alles, was der Lernbildschirm anzeigt. */
data class LearnView(
    val language: Language,
    val shot: Shot?,
    val isReview: Boolean,
    val mode: LearnMode,
    /** Das wievielte Bild der Reihe gerade dran ist (bei Wiederholungen: wo es danach weitergeht). */
    val rank: Int,
    val total: Int,
    val weak: Int,
    val step: Long,
)

enum class Advance {
    MOVED,

    /** Die Reihe ist zu Ende und nichts ist fällig. */
    END_OF_ROW,

    /** Im Modus „Nur Schwache“ ist kein weiteres schwaches Bild übrig. */
    NO_WEAK_LEFT,
}

data class Rated(val shotId: Long, val memory: Memory, val step: Long, val advance: Advance)

/**
 * Führt durch die Bilder einer Sprache und hält das Lesezeichen fest.
 *
 * Jeder Schritt landet sofort in der Datenbank. Nur der Rückweg durch zuletzt gezeigte Bilder lebt im
 * Speicher; nach einem Neustart geht „zurück“ einfach in der Reihe zurück.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LearnRepository(
    private val db: DuoDatabase,
    private val scheduler: Scheduler = Scheduler(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val shots = db.shots()
    private val states = db.state()
    private val lock = Mutex()
    private val trail = Trail()
    private var planned: Plan? = null

    private class Plan(val mark: Bookmark, val shot: Shot, val isReview: Boolean)

    val language: Flow<Language?> = states.observeApp().map { it?.language }.distinctUntilChanged()

    val view: Flow<LearnView?> = language.flatMapLatest { language ->
        if (language == null) return@flatMapLatest flowOf(null)
        states.observeBookmark(language).flatMapLatest { stored ->
            val mark = stored ?: Bookmark(language)
            combine(
                mark.shotId?.let(shots::observe) ?: flowOf(null),
                shots.observeRank(language, mark.position),
                shots.observeTotal(language),
                shots.observeWeakTotal(language, Scheduler.HALF_KNOWN),
            ) { shot, rank, total, weak ->
                LearnView(
                    language = language,
                    shot = shot?.takeIf { it.isLearnable(language) },
                    isReview = mark.isReview,
                    mode = mark.mode,
                    rank = rank,
                    total = total,
                    weak = weak,
                    step = mark.step,
                )
            }
        }
    }.distinctUntilChanged()

    /** Beim Start: zurück in die zuletzt gelernte Sprache, sonst in die mit den meisten Bildern. */
    suspend fun resume(fallback: Language?) = lock.withLock {
        val last = states.app()?.language ?: fallback ?: return@withLock
        open(last)
    }

    suspend fun switchTo(language: Language) = lock.withLock { open(language) }

    private suspend fun open(language: Language) {
        trail.clear()
        db.withTransaction {
            states.saveApp((states.app() ?: AppState()).copy(language = language))
            ensureValid(states.bookmark(language) ?: Bookmark(language))
        }
    }

    /** Nach Löschen oder Verschieben zeigt das Lesezeichen ins Leere; dann rückt das nächste Bild nach. */
    suspend fun repair() = lock.withLock {
        withMark { ensureValid(it) }
    }

    private suspend fun ensureValid(mark: Bookmark) {
        val current = mark.shotId?.let { shots.byId(it) }
        if (current != null && current.isLearnable(mark.language)) {
            if (states.bookmark(mark.language) == null) states.saveBookmark(mark)
            return
        }
        val replacement = rowShot(mark) ?: shots.before(mark.language, mark.position)
        if (replacement == null) {
            states.saveBookmark(mark.copy(shotId = null, isReview = false))
        } else {
            show(mark, replacement, isReview = false, newStep = false)
        }
    }

    /** Wischt oder tippt man weiter: erst den eigenen Weg wieder vor, dann neu entscheiden. */
    suspend fun next(): Advance = lock.withLock {
        withMark { advance(it) } ?: Advance.END_OF_ROW
    }

    private suspend fun advance(mark: Bookmark): Advance {
        seedTrail(mark)
        while (true) {
            val stop = trail.forward() ?: break
            val shot = shots.byId(stop.shotId)?.takeIf { it.isLearnable(mark.language) } ?: continue
            show(mark, shot, stop.isReview, newStep = false)
            return Advance.MOVED
        }
        val plan = plan(mark) ?: return when (mark.mode) {
            LearnMode.ALL -> Advance.END_OF_ROW
            LearnMode.WEAK -> Advance.NO_WEAK_LEFT
        }
        trail.push(Stop(plan.shot.id, plan.isReview, plan.shot.memory))
        show(mark, plan.shot, plan.isReview, newStep = true)
        return Advance.MOVED
    }

    /** Das voraussichtlich nächste Bild, damit es schon geladen ist, wenn man weiterwischt. */
    suspend fun peekNext(): Shot? = lock.withLock {
        withMark { mark ->
            trail.upcoming()?.let { shots.byId(it.shotId) } ?: plan(mark)?.shot
        }
    }

    private suspend fun plan(mark: Bookmark): Plan? {
        planned?.let { old ->
            if (old.mark == mark && shots.byId(old.shot.id)?.isLearnable(mark.language) == true) return old
        }
        return when (mark.mode) {
            LearnMode.ALL -> planRow(mark)
            LearnMode.WEAK -> planWeak(mark)
        }.also { planned = it }
    }

    private suspend fun planRow(mark: Bookmark): Plan? {
        val fresh = shots.after(mark.language, mark.position)
        val due = shots.due(
            mark.language, listOfNotNull(mark.shotId), mark.step + 1, clock(), Scheduler.URGENT_CHOICE,
        )
        val wantsReview = due.isNotEmpty() && (fresh == null || scheduler.prefersReview(mark.reviewsInARow))
        val review = if (wantsReview) scheduler.pickAmongMostUrgent(due) else null
        return when {
            review != null && review.id != fresh?.id -> Plan(mark, review, isReview = true)
            fresh != null -> Plan(mark, fresh, isReview = false)
            else -> null
        }
    }

    private suspend fun planWeak(mark: Bookmark): Plan? {
        suspend fun weakWithout(exclude: List<Long>) =
            shots.weak(mark.language, exclude, Scheduler.HALF_KNOWN, Scheduler.URGENT_CHOICE)

        val current = listOfNotNull(mark.shotId)
        val candidates = weakWithout(current + trail.recentIds(2)).ifEmpty { weakWithout(current) }
        return scheduler.pickAmongMostUrgent(candidates)?.let { Plan(mark, it, isReview = true) }
    }

    /** @return false, wenn es kein früheres Bild gibt. */
    suspend fun previous(): Boolean = lock.withLock {
        withMark { mark ->
            seedTrail(mark)
            while (true) {
                val stop = trail.back() ?: break
                val shot = shots.byId(stop.shotId)?.takeIf { it.isLearnable(mark.language) } ?: continue
                show(mark, shot, stop.isReview, newStep = false)
                return@withMark true
            }
            if (mark.mode == LearnMode.WEAK) return@withMark false
            val shot = if (mark.isReview) rowShot(mark) else shots.before(mark.language, mark.position)
            if (shot == null) return@withMark false
            trail.prepend(Stop(shot.id, isReview = false, memoryBefore = shot.memory))
            show(mark, shot, isReview = false, newStep = false)
            true
        } ?: false
    }

    /** Bewertet das gezeigte Bild und geht weiter. */
    suspend fun rate(rating: Int): Rated? = lock.withLock {
        withMark { mark ->
            seedTrail(mark)
            val shot = mark.shotId?.let { shots.byId(it) }?.takeIf { it.isLearnable(mark.language) }
                ?: return@withMark null
            // Geht man zurück und korrigiert eine Bewertung, zählt der Stand vor der ersten.
            val stop = trail.current
            val before = if (stop?.shotId == shot.id) stop.memoryBefore else shot.memory
            val memory = scheduler.rate(rating, before, mark.step, clock())
            shots.update(shot.copy(memory = memory))
            Rated(shot.id, memory, mark.step, advance(mark))
        }
    }

    /** Setzt das Lesezeichen auf ein bestimmtes Bild der Reihe. */
    suspend fun jumpTo(shotId: Long): Boolean = lock.withLock {
        val shot = shots.byId(shotId) ?: return@withLock false
        val language = shot.language?.takeIf { shot.isLearnable(it) } ?: return@withLock false
        if (states.app()?.language != language) open(language)
        withMark { mark ->
            seedTrail(mark)
            trail.push(Stop(shot.id, isReview = false, memoryBefore = shot.memory))
            show(mark.copy(mode = LearnMode.ALL), shot, isReview = false, newStep = true)
            true
        } ?: false
    }

    suspend fun jumpToRank(rank: Int): Boolean {
        val language = states.app()?.language ?: return false
        val shot = shots.atIndex(language, (rank - 1).coerceAtLeast(0)) ?: return false
        return jumpTo(shot.id)
    }

    /** @return false, wenn es keine schwachen Bilder gibt; der Modus bleibt dann, wie er war. */
    suspend fun setMode(mode: LearnMode): Boolean = lock.withLock {
        withMark { mark ->
            if (mark.mode == mode) return@withMark true
            val changed = mark.copy(mode = mode, reviewsInARow = 0)
            val target = when (mode) {
                LearnMode.ALL -> rowShot(changed) ?: shots.before(changed.language, changed.position)
                LearnMode.WEAK -> planWeak(changed.copy(shotId = null))?.shot
            } ?: return@withMark false
            trail.clear()
            show(changed, target, isReview = mode == LearnMode.WEAK, newStep = false)
            true
        } ?: false
    }

    // --- Hilfen ---

    private suspend fun <T> withMark(block: suspend (Bookmark) -> T): T? = db.withTransaction {
        val language = states.app()?.language ?: return@withTransaction null
        block(states.bookmark(language) ?: Bookmark(language))
    }

    /** Das Bild, an dem die Reihe steht (oder das nächste, falls es gelöscht wurde). */
    private suspend fun rowShot(mark: Bookmark): Shot? = shots.after(mark.language, mark.position - 1)

    private suspend fun show(mark: Bookmark, shot: Shot, isReview: Boolean, newStep: Boolean) {
        val now = clock()
        states.saveBookmark(
            mark.copy(
                shotId = shot.id,
                isReview = isReview,
                position = if (isReview) mark.position else shot.position,
                step = if (newStep) mark.step + 1 else mark.step,
                reviewsInARow = if (isReview) mark.reviewsInARow + 1 else 0,
                updatedAt = now,
            ),
        )
        shots.markSeen(shot.id, now)
    }

    /** Nach einem Neustart oder wenn ein gelöschtes Bild ersetzt wurde, kennt der Rückweg das Bild noch nicht. */
    private suspend fun seedTrail(mark: Bookmark) {
        if (trail.current?.shotId == mark.shotId) return
        val shot = mark.shotId?.let { shots.byId(it) } ?: return
        trail.push(Stop(shot.id, mark.isReview, shot.memory))
    }

    private fun Shot.isLearnable(language: Language) = status == ShotStatus.ACTIVE && this.language == language
}

/** Ein gezeigtes Bild und sein Lernstand, bevor es an dieser Stelle bewertet wurde. */
internal class Stop(val shotId: Long, val isReview: Boolean, val memoryBefore: Memory?)

/** Rückweg wie im Browser: zurück, wieder vor, und bei einem neuen Bild fällt der alte Vorwärtsweg weg. */
internal class Trail(private val limit: Int = 300) {
    private val stops = ArrayList<Stop>()
    private var index = -1

    val current: Stop? get() = stops.getOrNull(index)

    fun upcoming(): Stop? = stops.getOrNull(index + 1)

    fun push(stop: Stop) {
        while (stops.lastIndex > index) stops.removeAt(stops.lastIndex)
        stops += stop
        if (stops.size > limit) stops.removeAt(0)
        index = stops.lastIndex
    }

    fun prepend(stop: Stop) {
        stops.add(0, stop)
        index = 0
    }

    fun back(): Stop? = if (index > 0) stops[--index] else null

    fun forward(): Stop? = if (index < stops.lastIndex) stops[++index] else null

    fun recentIds(count: Int): List<Long> = stops.subList(0, index + 1).takeLast(count).map { it.shotId }

    fun clear() {
        stops.clear()
        index = -1
    }
}
