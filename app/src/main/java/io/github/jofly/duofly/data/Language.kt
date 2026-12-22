package io.github.jofly.duofly.data

import java.text.Normalizer
import java.util.Locale

/**
 * Die neun Lernsprachen.
 *
 * [letter] ist das Abzeichen der Sprache in der App: ein Buchstabe, den unter diesen neun Sprachen
 * nur diese eine benutzt. [hue] ist der Farbton (OKLCH, in Grad), in den sich die Oberfläche färbt,
 * damit man auf einen Blick sieht, in welcher Sprache man gerade lernt.
 */
enum class Language(
    val code: String,
    val label: String,
    val letter: String,
    val hue: Float,
    vararg folderNames: String,
) {
    ENGLISH("en", "Englisch", "W", 265f, "english"),
    RUSSIAN("ru", "Russisch", "Ы", 15f, "russian", "русский"),
    UKRAINIAN("uk", "Ukrainisch", "Ї", 90f, "ukrainian", "українська"),
    GREEK("el", "Griechisch", "Ω", 225f, "greek", "neugriechisch", "ελληνικά"),
    LATIN("la", "Latein", "Æ", 50f, "latin", "lateinisch", "latina"),
    CZECH("cs", "Tschechisch", "Ř", 335f, "czech", "čeština"),
    FRENCH("fr", "Französisch", "Ç", 295f, "franzoesisch", "french", "français"),
    ITALIAN("it", "Italienisch", "Ò", 145f, "italian", "italiano"),
    SPANISH("es", "Spanisch", "Ñ", 185f, "spanish", "español"),
    ;

    private val folderKeys = (folderNames.toList() + label).map(::folderKey).toSet()

    companion object {
        fun ofCode(code: String?): Language? = entries.find { it.code == code }

        /**
         * Erkennt vorhandene Sprachordner auch dann, wenn sie anders heißen als die der App,
         * zum Beispiel „latin“, „Duolingo Latein“ oder „Francais“.
         */
        fun ofFolder(name: String): Language? {
            val words = name.split(' ', '_', '-', '.').filterNot { folderKey(it) in FILLER_WORDS }
            val key = folderKey(words.joinToString(""))
            return entries.find { key in it.folderKeys }
        }
    }
}

// Außerhalb der Enum, denn deren Begleitobjekt gibt es noch nicht, während die Sprachen entstehen.
private val FILLER_WORDS = setOf("", "duolingo", "duo", "duofly", "screenshot", "screenshots", "bilder")

private fun folderKey(name: String): String =
    Normalizer.normalize(name.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

