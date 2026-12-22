package io.github.jofly.duofly.recognize

/**
 * Zerlegt einen Duolingo-Screenshot in Bedienelemente und Lerninhalt.
 *
 * Von oben nach unten: Statusleiste, Fortschritt, Überschrift, Übung, farbiger Kasten mit der
 * Rückmeldung, Knopf. Beim Fotografieren mitten in einer Animation kann die Rückmeldung auch noch
 * unter dem Knopf hervorschauen.
 */
internal class ScreenLayout private constructor(
    val headline: UiText.Match?,
    /** Was in der Überschrift in Anführungszeichen steht („Was bedeutet „…“?“); es gehört zur Übung. */
    val quoted: Line?,
    /** Sprache, in der Duolingo eingestellt ist. */
    val interfaceLanguage: String?,
    /** Rote Rückmeldung: Die eigene Antwort war falsch, die richtige steht im Kasten. */
    val wasWrong: Boolean,
    /** Die Rückmeldung enthält ausdrücklich eine Übersetzung („Bedeutung:“). */
    val showsMeaning: Boolean,
    /** Wie sicher es sich überhaupt um Duolingo handelt; ab [SURE] besteht kein Zweifel. */
    val duolingoScore: Int,
    /** Senkrechter Bereich der Übung zwischen Überschrift und Rückmeldung. */
    val exerciseTop: Int,
    val exerciseBottom: Int,
    /** Bereich der Rückmeldung; leer, wenn die Übung noch nicht geprüft wurde. */
    val feedbackTop: Int,
    val feedbackBottom: Int,
    /** Zeilen mit Titel, Knöpfen und Symbolen; auf ihrer Höhe steht kein Lerntext. */
    val controlRows: List<Box>,
    val exercise: List<Line>,
    val solution: List<Line>,
) {
    companion object {
        const val SURE = 4

        fun of(page: Page, allLines: List<Line>): ScreenLayout {
            val dp = page.dp
            val lines = allLines.sortedBy { it.box.top }
            val votes = HashMap<String, Int>()
            fun vote(match: UiText.Match?, weight: Int) {
                val language = match?.language ?: return
                votes[language] = (votes[language] ?: 0) + weight
            }

            // Überschrift: die erste bekannte Wendung im oberen Teil, am linken Rand.
            val headlineIndex = lines.indexOfFirst {
                it.box.top > 45 * dp && it.box.bottom < page.height * 0.32f && it.box.left < 36 * dp &&
                    UiText.badge(it.text) == null && UiText.headline(it.text) != null
            }
            val headlineLines = if (headlineIndex >= 0) wrappedHeadline(lines, headlineIndex, dp) else emptyList()
            val headline = headlineLines.firstOrNull()?.let { UiText.headline(it.text) }
            vote(headline, 2)

            // Der Hauptknopf unten verrät mit seiner Farbe, ob die Antwort falsch war.
            val buttons = lines.filter { it.box.centerY > page.height * 0.6f && UiText.button(it.text) != null }
            buttons.forEach { vote(UiText.button(it.text), 1) }
            val mainButton = buttons.maxByOrNull { it.box.top }
            val buttonColor = mainButton?.let { page.color((page.width * 0.09f).toInt(), it.box.centerY) }

            val top = headlineLines.lastOrNull()?.box?.bottom ?: (88 * dp).toInt()
            val feedbackTop = feedbackTop(page, maxOf(top, (page.height * 0.3f).toInt()))
            val navigation = (page.height * 0.957f).toInt()
            val exerciseBottom = listOfNotNull(feedbackTop, buttons.minOfOrNull { it.box.top }, navigation).min()

            val exercise = lines
                .filter { it !in headlineLines && it.box.centerY in top until exerciseBottom }
                .filterNot(::isControl)
                .mapNotNull(::withoutIcons)

            var showsMeaning = false
            val solution = ArrayList<Line>()
            val controlRows = (headlineLines + buttons).mapTo(ArrayList()) { it.box }
            if (feedbackTop != null) {
                val margin = headlineLines.firstOrNull()?.box?.left ?: (17 * dp).toInt()
                val feedback = lines.filter { it.box.centerY > feedbackTop && it !in buttons && !isControl(it) }
                feedback.forEachIndexed { index, line ->
                    val (label, _) = UiText.splitAtLabel(line.text)
                    vote(label, 1)
                    if (label != null && UiText.isMeaning(line.text)) showsMeaning = true
                    val rest = if (label != null) line.afterColon() else line.takeUnless { isTitle(it, index, margin, dp) }
                    if (rest == null) controlRows += line.box
                    rest?.let(::withoutIcons)?.let(solution::add)
                }
            }

            val badges = lines.count { it.box.centerY < page.height * 0.2f && UiText.badge(it.text) != null }
            val hasCombo = lines.any { it.box.bottom < 60 * dp && UiText.isCombo(it.text) }
            val hasBanner = feedbackTop != null &&
                BANNER_COLORS.any { Page.distance(it, page.color(page.edgeX, feedbackTop + (8 * dp).toInt())) <= 14 }
            val hasColoredButton = buttonColor != null && (isRed(buttonColor) || isGreen(buttonColor))
            val headlineScore = if (headline == null) 0 else if (headline.isDistinctive) SURE else 2
            val score = headlineScore + (if (hasBanner) 3 else 0) + (if (hasCombo) 2 else 0) +
                (if (hasColoredButton) 2 else 0) + badges + (if (mainButton != null) 1 else 0)

            return ScreenLayout(
                headline = headline,
                quoted = quoted(headlineLines.flatMap { it.words }),
                interfaceLanguage = votes.maxByOrNull { it.value }?.key,
                wasWrong = buttonColor != null && isRed(buttonColor),
                showsMeaning = showsMeaning,
                duolingoScore = score,
                exerciseTop = top,
                exerciseBottom = exerciseBottom,
                feedbackTop = feedbackTop ?: navigation,
                feedbackBottom = navigation,
                controlRows = controlRows,
                exercise = exercise,
                solution = solution,
            )
        }

        /** Grün, Rot (hell) und der Kasten des dunklen Designs. */
        private val BANNER_COLORS = listOf(0xD7FFB8, 0xFFDFE0, 0x202F36)

        private fun isRed(c: Int): Boolean {
            val (r, g, b) = channels(c)
            return r > g + 80 && r > b + 60
        }

        private fun isGreen(c: Int): Boolean {
            val (r, g, b) = channels(c)
            return g > r + 40 && g > b + 80
        }

        private fun channels(c: Int) = Triple(c shr 16 and 255, c shr 8 and 255, c and 255)

        /** Lange Überschriften laufen über zwei Zeilen in derselben, größeren Schrift. */
        private fun wrappedHeadline(lines: List<Line>, index: Int, dp: Float): List<Line> {
            val first = lines[index]
            val second = lines.drop(index + 1).firstOrNull { it.box.top >= first.box.centerY }
                ?.takeIf {
                    it.box.top - first.box.bottom < 9 * dp && it.box.height >= first.box.height * 0.85f &&
                        kotlin.math.abs(it.box.left - first.box.left) < 6 * dp
                }
            return listOfNotNull(first, second)
        }

        // „“ unten liest die Texterkennung gern als zwei Kommas.
        private val OPENING = Regex("^(?:[„“”\"«»]|,,|'')(?=.)")
        private val CLOSING = Regex("(?:[“”\"«»]|'').{0,2}$")

        private fun quoted(words: List<Word>): Line? {
            val start = words.indexOfFirst { OPENING.containsMatchIn(it.text) }
            if (start < 0) return null
            val rest = words.drop(start).mapIndexed { i, word -> if (i == 0) word.copy(text = word.text.replace(OPENING, "")) else word }
            val end = rest.indexOfFirst { CLOSING.containsMatchIn(it.text) }.takeIf { it >= 0 } ?: rest.lastIndex
            val inside = rest.take(end + 1).mapIndexed { i, word ->
                if (i == end) word.copy(text = word.text.replace(CLOSING, "")) else word
            }.filter { word -> word.text.any { it.isLetterOrDigit() } }
            return if (inside.isEmpty()) null else Line(inside)
        }

        /** Oberkante des Kastens: Dort wechselt am linken Rand dauerhaft die Hintergrundfarbe. */
        private fun feedbackTop(page: Page, from: Int): Int? {
            val needed = (page.height * 0.03f).toInt()
            var run = 0
            for (y in from until (page.height * 0.97f).toInt()) {
                if (page.looksLikeBackground(page.edgeX, y, tolerance = 9)) run = 0 else run++
                if (run == needed) return y - needed + 1
            }
            return null
        }

        private fun isControl(line: Line): Boolean =
            UiText.badge(line.text) != null || UiText.button(line.text) != null ||
                (UiText.isAllCaps(line.text) && line.confidence >= 0.7f && line.text.count { it.isLetter() } >= 6)

        /** „Perfekt!“, „Leider falsch“: steht rechts neben einem runden Symbol, das oft als „O“ gelesen wird. */
        private fun isTitle(line: Line, index: Int, margin: Int, dp: Float): Boolean {
            if (line.box.left > margin + 18 * dp) return true
            if (index > 0) return false
            val first = line.words.first()
            val startsWithIcon = first.text.length <= 2 && first.confidence < 0.5f || first.text.first() in "O0©Q@"
            return startsWithIcon && line.words.size <= 5
        }

        /** Das Lautsprecher-Symbol und Bildteile werden als einzelne Zeichen mit geringer Sicherheit gelesen. */
        internal fun withoutIcons(line: Line): Line? {
            val words = line.words.dropWhile { word ->
                val letters = word.text.count { it.isLetter() }
                letters == 0 || (letters == 1 && word.confidence < 0.5f)
            }
            if (words.isEmpty() || words.sumOf { w -> w.text.count { it.isLetter() } } < 1) return null
            return Line(words)
        }

        private fun Line.afterColon(): Line? {
            val index = words.indexOfFirst { ':' in it.text }
            return words.drop(index + 1).takeIf { index >= 0 && it.isNotEmpty() }?.let(::Line)
        }
    }
}
