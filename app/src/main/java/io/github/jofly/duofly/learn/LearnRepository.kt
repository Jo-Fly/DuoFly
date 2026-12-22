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
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Ein Bild auf dem Lernweg. Der [key] bleibt gleich, wenn es vom nächsten zum aktuellen und dann zum
 * vorigen Bild wird; dasselbe Bild kann später mit anderem Schlüssel als Wiederholung auftauchen.
 */
data class Page(val key: Long, val shot: Shot, val isReview: Boolean)

/** Alles, was der Lernbildschirm anzeigt. */
data class LearnView(
    val language: Language,
    val previous: Page?,
    val current: Page?,
    /** Steht schon fest, damit es beim Wischen sofort da ist. */
    val next: Page?,
    val mode: LearnMode,
    /** Das wievielte Bild der Reihe gerade dran ist (bei Wiederholungen: wo es danach weitergeht). */
    val rank: Int,
    val total: Int,
    val weak: Int,
    val step: Long,
) {
    val shot: Shot? get() = current?.shot
    val isReview: Boolean get() = current?.isReview == true
}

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

    /** Schon ausgewürfelte Nachbarn des aktuellen Bildes; gelten, solange das Lesezeichen gleich bleibt. */
    private var plannedNext: Plan? = null
    private var plannedPrevious: Plan? = null
    private var lastKey = 0L

    private class Plan(val mark: Bookmark, val stop: Stop, val shot: Shot) {
        val page get() = Page(stop.key, shot, stop.isReview)
    }

    val language: Flow<Language?> = states.observeApp().map { it?.language }.distinctUntilChanged()

    val view: Flow<LearnView?> = language.flatMapLatest { language ->
        if (language == null) return@flatMapLatest flowOf(null)
        states.observeBookmark(language).flatMapLatest { stored ->
            val mark = stored ?: Bookmark(language)
            combine(
                shots.observeRank(language, mark.position),
                shots.observeTotal(language),
                shots.observeWeakTotal(language, Scheduler.HALF_KNOWN),
            ) { rank, total, weak -> Triple(rank, total, weak) }
                .mapNotNull { (rank, total, weak) -> viewAt(mark, rank, total, weak) }
        }
    }.distinctUntilChanged()

    /** @return null, wenn es inzwischen schon weitergegangen ist; dann folgt gleich ein neuerer Stand. */
    private suspend fun viewAt(mark: Bookmark, rank: Int, total: Int, weak: Int): LearnView? = lock.withLock {
        db.withTransaction {
            if ((states.bookmark(mark.language) ?: Bookmark(mark.language)) != mark) return@withTransaction null
            seedTrail(mark)
            val stop = trail.current?.takeIf { it.shotId == mark.shotId }
            val current = stop?.let { learnable(it.shotId, mark.language) }?.let { Page(stop.key, it, mark.isReview) }
            LearnView(
                language = mark.language,
                previous = earlier(mark),
                current = current,
                next = later(mark),
                mode = mark.mode,
                rank = rank,
                total = total,
                weak = weak,
                step = mark.step,
            )
        }
    }

    /** Beim Start: zurück in die zuletzt gelernte Sprache, sonst in die mit den meisten Bildern. */
    suspend fun resume(fallback: Language?) = lock.withLock {
        val last = states.app()?.language ?: fallback ?: return@withLock
        open(last)
    }

    suspend fun switchTo(language: Language) = lock.withLock { open(language) }

    private suspend fun open(language: Language) {
        // Dieselbe Sprache noch einmal zu öffnen, darf den Rückweg nicht vergessen.
        if (states.app()?.language != language) trail.clear()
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
        if (learnable(mark.shotId, mark.language) != null) {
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
        val page = later(mark) ?: return when (mark.mode) {
            LearnMode.ALL -> Advance.END_OF_ROW
            LearnMode.WEAK -> Advance.NO_WEAK_LEFT
        }
        val isKnownWay = trail.moveTo(page.key)
        if (!isKnownWay) plannedNext?.let { trail.push(it.stop) }
        show(mark, page.shot, page.isReview, newStep = !isKnownWay)
        return Advance.MOVED
    }

    /** @return false, wenn es kein früheres Bild gibt. */
    suspend fun previous(): Boolean = lock.withLock {
        withMark { mark ->
            seedTrail(mark)
            val page = earlier(mark) ?: return@withMark false
            if (!trail.moveTo(page.key)) plannedPrevious?.let { trail.prepend(it.stop) }
            show(mark, page.shot, page.isReview, newStep = false)
            true
        } ?: false
    }

    private suspend fun later(mark: Bookmark): Page? = onTrail(trail.later(), mark) ?: planNext(mark)?.page

    private suspend fun earlier(mark: Bookmark): Page? = onTrail(trail.earlier(), mark) ?: planPrevious(mark)?.page

    private suspend fun onTrail(stops: List<Stop>, mark: Bookmark): Page? {
        for (stop in stops) learnable(stop.shotId, mark.language)?.let { return Page(stop.key, it, stop.isReview) }
        return null
    }

    private suspend fun planPrevious(mark: Bookmark): Plan? {
        plannedPrevious?.refresh(mark)?.let { return it }
        val shot = when {
            mark.mode == LearnMode.WEAK -> null
            mark.isReview -> rowShot(mark)
            else -> shots.before(mark.language, mark.position)
        }
        return shot?.let { planFor(mark, it, isReview = false) }.also { plannedPrevious = it }
    }

    private suspend fun planNext(mark: Bookmark): Plan? {
        plannedNext?.refresh(mark)?.let { return it }
        return when (mark.mode) {
            LearnMode.ALL -> planRow(mark)
            LearnMode.WEAK -> planWeak(mark)
        }.also { plannedNext = it }
    }

    private suspend fun Plan.refresh(mark: Bookmark): Plan? {
        if (this.mark != mark) return null
        return learnable(stop.shotId, mark.language)?.let { Plan(mark, stop, it) }
    }

    private fun planFor(mark: Bookmark, shot: Shot, isReview: Boolean) =
        Plan(mark, Stop(++lastKey, shot.id, isReview, shot.memory), shot)

    private suspend fun planRow(mark: Bookmark): Plan? {
        val fresh = shots.after(mark.language, mark.position)
        val due = shots.due(
            mark.language, listOfNotNull(mark.shotId), mark.step + 1, clock(), Scheduler.URGENT_CHOICE,
        )
        val wantsReview = due.isNotEmpty() && (fresh == null || scheduler.prefersReview(mark.reviewsInARow))
        val review = if (wantsReview) scheduler.pickAmongMostUrgent(due) else null
        return when {
            review != null && review.id != fresh?.id -> planFor(mark, review, isReview = true)
            fresh != null -> planFor(mark, fresh, isReview = false)
            else -> null
        }
    }

    private suspend fun planWeak(mark: Bookmark): Plan? {
        suspend fun weakWithout(exclude: List<Long>) =
            shots.weak(mark.language, exclude, Scheduler.HALF_KNOWN, Scheduler.URGENT_CHOICE)

        val current = listOfNotNull(mark.shotId)
        val candidates = weakWithout(current + trail.recentIds(2)).ifEmpty { weakWithout(current) }
        return scheduler.pickAmongMostUrgent(candidates)?.let { planFor(mark, it, isReview = true) }
    }

    /**
     * Bewertet das gezeigte Bild und geht weiter.
     *
     * @param key das Bild, das der Mensch gerade sieht; ist inzwischen ein anderes dran, passiert nichts
     */
    suspend fun rate(rating: Int, key: Long? = null): Rated? = lock.withLock {
        withMark { mark ->
            seedTrail(mark)
            val stop = trail.current?.takeIf { it.shotId == mark.shotId } ?: return@withMark null
            if (key != null && key != stop.key) return@withMark null
            val shot = learnable(stop.shotId, mark.language) ?: return@withMark null
            // Geht man zurück und korrigiert eine Bewertung, zählt der Stand vor der ersten.
            val memory = scheduler.rate(rating, stop.memoryBefore, mark.step, clock())
            shots.update(shot.copy(memory = memory))
            Rated(shot.id, memory, mark.step, advance(mark))
        }
    }

    /** Was eine Bewertung bewirken würde, für die Vorschau auf der Bewertungsleiste. */
    suspend fun preview(rating: Int): Pair<Memory, Long>? = lock.withLock {
        withMark { mark ->
            val stop = trail.current?.takeIf { it.shotId == mark.shotId } ?: return@withMark null
            scheduler.expect(rating, stop.memoryBefore, mark.step, clock()) to mark.step
        }
    }

    /** Setzt das Lesezeichen auf ein bestimmtes Bild der Reihe. */
    suspend fun jumpTo(shotId: Long): Boolean = lock.withLock {
        val shot = shots.byId(shotId) ?: return@withLock false
        val language = shot.language?.takeIf { shot.isLearnable(it) } ?: return@withLock false
        if (states.app()?.language != language) open(language)
        withMark { mark ->
            seedTrail(mark)
            trail.push(Stop(++lastKey, shot.id, isReview = false, memoryBefore = shot.memory))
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

    private suspend fun learnable(id: Long?, language: Language): Shot? =
        id?.let { shots.byId(it) }?.takeIf { it.isLearnable(language) }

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
        val shot = learnable(mark.shotId, mark.language) ?: return
        trail.push(Stop(++lastKey, shot.id, mark.isReview, shot.memory))
    }

    private fun Shot.isLearnable(language: Language) = status == ShotStatus.ACTIVE && this.language == language
}

/** Ein gezeigtes Bild und sein Lernstand, bevor es an dieser Stelle bewertet wurde. */
internal class Stop(val key: Long, val shotId: Long, val isReview: Boolean, val memoryBefore: Memory?)

/** Rückweg wie im Browser: zurück, wieder vor, und bei einem neuen Bild fällt der alte Vorwärtsweg weg. */
internal class Trail(private val limit: Int = 300) {
    private val stops = ArrayList<Stop>()
    private var index = -1

    val current: Stop? get() = stops.getOrNull(index)

    /** Frühere Stationen, die jüngste zuerst. */
    fun earlier(): List<Stop> = stops.subList(0, index.coerceAtLeast(0)).asReversed()

    /** Stationen, von denen man zurückgegangen ist, die nächste zuerst. */
    fun later(): List<Stop> = stops.subList(index + 1, stops.size)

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

    fun prepend(stop: Stop) {
        stops.add(0, stop)
        index = 0
    }

    fun recentIds(count: Int): List<Long> = stops.subList(0, index + 1).takeLast(count).map { it.shotId }

    fun clear() {
        stops.clear()
        index = -1
    }
}
