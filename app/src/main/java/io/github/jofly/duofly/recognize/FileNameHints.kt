package io.github.jofly.duofly.recognize

import java.util.Calendar
import java.util.GregorianCalendar

/**
 * Was der Dateiname eines Screenshots verrät: wann er entstand und, je nach Hersteller, in welcher App.
 *
 * Samsung hängt den App-Namen an (`Screenshot_20261222_200212_Duolingo.jpg`), Xiaomi und Huawei den
 * Paketnamen (`…_com.duolingo.jpg`). Andere Geräte schreiben nur die Zeit oder eine Prüfsumme.
 */
data class FileNameHints(val takenAt: Long?, val app: String?, val saysDuolingo: Boolean) {

    /** Der Name nennt eindeutig eine andere App; das Bild muss dann gar nicht erst gelesen werden. */
    val saysOtherApp: Boolean get() = app != null && !saysDuolingo

    companion object {
        private val TIMESTAMP = Regex(
            """(20\d{2})[-_.]?(\d{2})[-_.]?(\d{2})[-_ T]?(?:at )?(\d{2})[-_.:]?(\d{2})[-_.:]?(\d{2})""" +
                """(?!\d{3,})(?:[-_.]\d{1,3}(?=\D|$))?""",
        )
        private val COPY_SUFFIX = Regex("""(\s*\(\d+\)|~\d+|\s*-\s*Kopie|\s*-\s*Copy)+$""", RegexOption.IGNORE_CASE)
        private val CHECKSUM = Regex("[0-9a-fA-F]{16,}")
        private val COUNTER = Regex("""\d{1,3}""")

        fun parse(fileName: String): FileNameHints {
            val base = fileName.substringBeforeLast('.').replace(COPY_SUFFIX, "")
            val stamp = TIMESTAMP.find(base)
            val takenAt = stamp?.let { toMillis(it.groupValues.drop(1).map(String::toInt)) }
            val isScreenshot = base.startsWith("Screenshot", ignoreCase = true)
            val rest = if (stamp != null && takenAt != null) base.substring(stamp.range.last + 1) else ""
            val app = rest.trimStart('_', '-', ' ').trim()
                .takeIf { isScreenshot && it.isNotEmpty() && !CHECKSUM.matches(it) && !COUNTER.matches(it) }
            return FileNameHints(takenAt, app, fileName.contains("duolingo", ignoreCase = true))
        }

        private fun toMillis(parts: List<Int>): Long? {
            val (year, month, day, hour, minute) = parts
            val second = parts[5]
            if (month !in 1..12 || day !in 1..31 || hour > 23 || minute > 59 || second > 59) return null
            return GregorianCalendar(year, month - 1, day, hour, minute, second)
                .apply { set(Calendar.MILLISECOND, 0) }
                .timeInMillis
        }
    }
}
