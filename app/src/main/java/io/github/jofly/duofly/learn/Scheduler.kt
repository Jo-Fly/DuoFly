package io.github.jofly.duofly.learn

import kotlin.math.roundToLong
import kotlin.random.Random
import kotlinx.serialization.Serializable

/**
 * Was die App über ein bewertetes Bild weiß.
 *
 * Genau eines der beiden Fälligkeitsfelder ist gesetzt: Wacklige Bilder kommen nach einer Anzahl
 * *angesehener Bilder* wieder ([dueStep]), sichere erst nach *Tagen* ([dueAt]).
 */
@Serializable
data class Memory(
    val rating: Int,
    val stage: Int,
    val dueStep: Long?,
    val dueAt: Long?,
    val ratedAt: Long,
)

/**
 * Bestimmt, wann ein bewertetes Bild wiederkommt.
 *
 * Die Idee stammt aus der „Lernrolle“ von Danis-JQuiz: Was man nicht wusste, bleibt in einem kleinen
 * Umlauf und wird in wachsenden Abständen gezeigt, bis es sitzt. Zusätzlich streut der Zufall jeden
 * Abstand, damit man sich nicht die Reihenfolge statt des Inhalts merkt.
 */
class Scheduler(private val random: Random = Random.Default) {

    fun rate(rating: Int, previous: Memory?, step: Long, now: Long): Memory =
        schedule(rating, previous, step, now, ::scatter)

    /** Dasselbe ohne Zufall, für die Vorschau. */
    fun expect(rating: Int, previous: Memory?, step: Long, now: Long): Memory =
        schedule(rating, previous, step, now) { value, _, _ -> value }

    private fun schedule(
        rating: Int,
        previous: Memory?,
        step: Long,
        now: Long,
        vary: (value: Double, from: Double, to: Double) -> Double,
    ): Memory {
        require(rating in RATINGS) { "Bewertung $rating liegt nicht zwischen 1 und 10" }
        val stage = nextStage(rating, previous, now)
        val isCountedInImages = stage < IMAGES.size
        val images = if (isCountedInImages) vary(IMAGES[stage].toDouble(), 0.6, 1.5).roundToLong() else 0
        val days = if (isCountedInImages) 0.0 else vary(DAYS[stage - IMAGES.size], 0.7, 1.4)
        return Memory(
            rating = rating,
            stage = stage,
            dueStep = if (isCountedInImages) step + images.coerceAtLeast(MIN_IMAGES_BETWEEN) else null,
            dueAt = if (isCountedInImages) null else now + (days * DAY_MILLIS).roundToLong(),
            ratedAt = now,
        )
    }

    private fun nextStage(rating: Int, previous: Memory?, now: Long): Int {
        val fresh = START_STAGE[rating - 1]
        if (previous == null) return fresh
        // Nicht oder nur halb gewusst: zurück in den kleinen Umlauf, nie weiter nach hinten.
        if (rating <= HALF_KNOWN) return minOf(fresh, previous.stage)
        val climbed = previous.stage + CLIMB[rating - HALF_KNOWN - 1]
        // Kurz nach dem letzten Mal ist „gewusst“ noch kein Beweis; nach einer Pause schon.
        val afterPause = now - previous.ratedAt >= PAUSE_MILLIS
        return (if (afterPause) maxOf(climbed, fresh) else climbed).coerceAtMost(LAST_STAGE)
    }

    private fun scatter(value: Double, from: Double, to: Double) = value * random.nextDouble(from, to)

    /**
     * Neues Bild oder Wiederholung? Meist gewinnt die fällige Wiederholung, aber nie so oft
     * hintereinander, dass man in der Reihe nicht mehr vorankommt.
     */
    fun prefersReview(reviewsInARow: Int): Boolean =
        reviewsInARow < MAX_REVIEWS_IN_A_ROW && random.nextDouble() < REVIEW_SHARE

    /** Wählt zufällig unter den dringendsten Wiederholungen, damit auch deren Reihenfolge wechselt. */
    fun <T> pickAmongMostUrgent(candidates: List<T>): T? = candidates.take(URGENT_CHOICE).randomOrNull(random)

    companion object {
        val RATINGS = 1..10
        const val HALF_KNOWN = 5
        const val URGENT_CHOICE = 4
        private const val MIN_IMAGES_BETWEEN = 3L
        private const val MAX_REVIEWS_IN_A_ROW = 3
        private const val REVIEW_SHARE = 0.7
        private const val DAY_MILLIS = 24 * 60 * 60 * 1000L
        private const val PAUSE_MILLIS = 16 * 60 * 60 * 1000L

        /** Stufen 0 bis 2: Rückkehr nach so vielen Bildern. */
        private val IMAGES = listOf(4, 11, 28)

        /** Ab Stufe 3: Rückkehr nach so vielen Tagen. */
        private val DAYS = listOf(1.0, 3.0, 7.0, 16.0, 35.0, 80.0, 180.0)
        private val LAST_STAGE = IMAGES.size + DAYS.size - 1

        /** Stufe nach der ersten Bewertung, für die Werte 1 bis 10. */
        private val START_STAGE = listOf(0, 0, 1, 1, 2, 3, 4, 5, 6, 7)

        /** So viele Stufen geht es bei einer Wiederholung hinauf, für die Werte 6 bis 10. */
        private val CLIMB = listOf(1, 1, 2, 2, 3)

        /** Kurze Vorschau für die Bewertungsleiste, etwa „nach etwa 4 Bildern“. */
        fun describeReturn(memory: Memory, step: Long, now: Long): String {
            memory.dueStep?.let { due ->
                val images = (due - step).coerceAtLeast(1)
                return if (images == 1L) "beim nächsten Bild" else "nach etwa $images Bildern"
            }
            val hours = ((memory.dueAt ?: now) - now).coerceAtLeast(0) / 3_600_000.0
            val days = (hours / 24).roundToLong()
            return when {
                hours < 36 -> "in etwa einem Tag"
                days < 14 -> "in etwa $days Tagen"
                days < 60 -> "in etwa ${(days / 7.0).roundToLong()} Wochen"
                else -> "in etwa ${(days / 30.0).roundToLong()} Monaten"
            }
        }
    }
}
