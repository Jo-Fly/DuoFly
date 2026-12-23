package io.github.jofly.duofly.learn

import kotlin.random.Random

/**
 * Ein Eintrag im Fragentopf: ein Bild oder eine ganze Gruppe zusammengehöriger Bilder.
 *
 * @property id das (erste) Bild des Eintrags
 * @property isReady fertig: mit 10 bewertet und darum nicht mehr im Fragentopf
 * @property onLearnRoll liegt gerade auf der Lernrolle
 * @property tasksBlocked so oft wird der Eintrag beim Ziehen noch übersprungen („Sperren“)
 */
data class QuizItem(
    val id: Long,
    var rating: Int? = null,
    var isReady: Boolean = false,
    var onLearnRoll: Boolean = false,
    var tasksBlocked: Int = 0,
)

/**
 * Die Lernlogik von JQuiz (Danis-JQuiz, Klasse JQEngine), erweitert um Bewertungen von 1 bis 10. Die Namen
 * sind dieselben wie dort:
 *
 * - [quizItemVector]: alle Einträge einer Sprache
 * - [unAskedQuestions]: der Fragentopf, also alles, was noch nicht fertig ist
 * - [learnRoll]: die Lernrolle, ein kleiner Kartenstapel auf der Hand zum intensiveren Einprägen
 * - [noAsk]: die zuletzt gezeigten Einträge; sie kommen nicht gleich noch einmal
 *
 * Gezogen wird immer mit Zufall. Trifft der Zufall einen gesperrten Eintrag, verliert der eine Sperre und
 * es wird neu gezogen. Je mehr Sperren, desto später kommt ein Eintrag also im Schnitt an die Reihe.
 *
 * Die Klasse rechnet nur; gespeichert wird im [LearnRepository].
 */
class JQEngine(
    private val quizItemVector: List<QuizItem>,
    private val learnRollSize: Int = LEARN_ROLL_SIZE,
    noAsk: List<Long> = emptyList(),
    private val rand: Random = Random.Default,
) {
    private val before = quizItemVector.map { it.copy() }

    val unAskedQuestions: List<QuizItem> get() = quizItemVector.filter { !it.isReady }
    val learnRoll: List<QuizItem> get() = quizItemVector.filter { !it.isReady && it.onLearnRoll }
    val noAsk = ArrayDeque(noAsk)

    /** Einträge, die sich seit dem Laden geändert haben. */
    val changed: List<QuizItem> get() = quizItemVector.filterIndexed { i, item -> item != before[i] }

    fun quizItem(id: Long?): QuizItem? = quizItemVector.find { it.id == id }

    /**
     * Füllt die Lernrolle zufällig aus dem Fragentopf auf. Sind dort nur noch gesperrte Einträge übrig, kostet
     * der Versuch eine Sperre und der Platz bleibt bis zum nächsten Mal frei.
     *
     * @param except gerade erst von der Rolle geflogen, soll nicht sofort zurück
     */
    fun createLearnRoll(except: Long? = null) {
        var size = learnRoll.size
        val pot = quizItemVector.filterTo(ArrayList()) { !it.isReady && !it.onLearnRoll }
        while (size < learnRollSize && pot.isNotEmpty()) {
            val choice = if (size == 0 && pot.size == 1) pot else pot.filter { it.id != except }
            if (choice.isEmpty()) return
            val item = drawFrom(choice, mayWait = size > 0) ?: return
            item.onLearnRoll = true
            pot.remove(item)
            size++
        }
    }

    /** Zieht mit Zufall den nächsten Eintrag von der Lernrolle; null, wenn sie leer ist. */
    fun getRandomLearnRollQuizItem(): QuizItem? {
        val roll = learnRoll
        val choice = roll.filter { it.id !in noAsk }
            .ifEmpty { roll.filter { it.id != noAsk.lastOrNull() } }
            .ifEmpty { roll }
        return if (choice.isEmpty()) null else drawFrom(choice, mayWait = false)
    }

    private fun drawFrom(items: List<QuizItem>, mayWait: Boolean): QuizItem? {
        while (true) {
            val item = items.random(rand)
            if (item.tasksBlocked == 0) return item
            item.tasksBlocked--
            if (mayWait && items.all { it.tasksBlocked > 0 || it === item }) return null
        }
    }

    /** Merkt sich, dass der Eintrag gerade gezeigt wird. */
    fun setNoAsk(id: Long) {
        noAsk.remove(id)
        noAsk.addLast(id)
        while (noAsk.size > tasksBlocked(learnRollSize)) noAsk.removeFirst()
    }

    /** Wendet eine Bewertung an und füllt den frei gewordenen Platz auf der Lernrolle. */
    fun rate(item: QuizItem, rating: Int) {
        require(rating in RATINGS) { "Bewertung $rating liegt nicht zwischen 1 und 10" }
        item.rating = rating
        item.tasksBlocked = blocksAfter(rating)
        when {
            rating == READY -> setQuizItemReady(item)
            rating <= STAYS_ON_ROLL -> {
                item.isReady = false
                item.onLearnRoll = true
            }
            else -> {
                item.isReady = false
                item.onLearnRoll = false
            }
        }
        createLearnRoll(except = item.id)
    }

    /** Nimmt den Eintrag als erledigt aus Fragentopf und Lernrolle. */
    fun setQuizItemReady(item: QuizItem) {
        item.isReady = true
        item.onLearnRoll = false
        item.tasksBlocked = 0
    }

    /** „Von der Rolle werfen, aber ungelöst lassen“: Der Eintrag bleibt im Fragentopf. */
    fun throwOffLearnRoll(item: QuizItem) {
        item.onLearnRoll = false
        item.tasksBlocked = 0
        createLearnRoll(except = item.id)
    }

    /** Legt einen bestimmten Eintrag auf die Lernrolle, auch wenn er schon fertig oder gesperrt war. */
    fun putOnLearnRoll(item: QuizItem) {
        item.isReady = false
        item.onLearnRoll = true
        item.tasksBlocked = 0
    }

    /** Kürzt eine zu lange Lernrolle; was noch nie bewertet wurde, geht zuerst zurück in den Fragentopf. */
    fun shortenLearnRoll(keep: Set<Long>) {
        val tooMany = learnRoll.size - learnRollSize
        if (tooMany <= 0) return
        learnRoll.filter { it.id !in keep }.shuffled(rand).sortedByDescending { it.rating ?: 11 }.take(tooMany).forEach {
            it.onLearnRoll = false
            it.tasksBlocked = 0
        }
    }

    /** Beginnt von vorn: Alles kommt wieder in den Fragentopf. */
    fun resetUnAskedQuestions() {
        for (item in quizItemVector) {
            item.isReady = false
            item.onLearnRoll = false
            item.tasksBlocked = 0
        }
        createLearnRoll()
    }

    companion object {
        val RATINGS = 1..10

        /** Größe der Lernrolle, solange man nichts anderes einstellt (wie in JQSettings). */
        const val LEARN_ROLL_SIZE = 6
        val LEARN_ROLL_SIZES = 3..30

        /** Bis zu dieser Bewertung bleibt ein Eintrag auf der Lernrolle. */
        const val STAYS_ON_ROLL = 5

        /** Mit dieser Bewertung ist ein Eintrag fertig. */
        const val READY = 10

        /** So viele zuletzt gezeigte Einträge kommen nicht gleich noch einmal (TASKS_BLOCKED in JQSettings). */
        fun tasksBlocked(learnRollSize: Int): Int = (learnRollSize / 5).coerceAtLeast(1)

        /** 1 bis 5: keine bis vier Sperren auf der Lernrolle. 6 bis 9: keine bis drei vor der Rückkehr auf sie. */
        fun blocksAfter(rating: Int): Int = when (rating) {
            in 1..STAYS_ON_ROLL -> rating - 1
            READY -> 0
            else -> rating - STAYS_ON_ROLL - 1
        }

        /** Was eine Bewertung bewirkt, in einem Halbsatz. */
        fun describe(rating: Int): String {
            val blocks = when (val n = blocksAfter(rating)) {
                0 -> "keine Sperre"
                1 -> "1 Sperre"
                else -> "$n Sperren"
            }
            return when {
                rating == READY -> "fertig, raus aus dem Fragentopf"
                rating <= STAYS_ON_ROLL -> "bleibt auf der Lernrolle, $blocks"
                else -> "runter von der Lernrolle, $blocks"
            }
        }
    }
}
