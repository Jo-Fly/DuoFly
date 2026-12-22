package io.github.jofly.duofly.files

import java.io.File
import java.io.IOException

/** Verschiebt und benennt Dateien, ohne je eine andere zu überschreiben. */
object FileMover {

    /** @return die Datei am neuen Ort; ihr Änderungsdatum bleibt erhalten. */
    @Throws(IOException::class)
    fun move(file: File, folder: File, name: String = file.name): File {
        if (!file.isFile) throw IOException("${file.name} gibt es nicht mehr")
        if (file.parentFile == folder && file.name == name) return file
        if (!folder.isDirectory && !folder.mkdirs() && !folder.isDirectory) {
            throw IOException("Ordner ${folder.name} konnte nicht angelegt werden")
        }
        val target = freeName(folder, name, except = file)
        val modified = file.lastModified()
        if (!file.renameTo(target)) copyThenDelete(file, target)
        if (target.lastModified() != modified) target.setLastModified(modified)
        return target
    }

    /** Hängt „ (2)“, „ (3)“ … an, bis der Name frei ist. */
    fun freeName(folder: File, name: String, except: File? = null): File {
        val wanted = File(folder, name)
        // Nur Groß-/Kleinschreibung zu ändern, ist kein Zusammenstoß mit sich selbst.
        if (!wanted.exists() || (except != null && wanted.path.equals(except.path, ignoreCase = true))) return wanted
        val base = name.substringBeforeLast('.').replace(Regex(""" \(\d+\)$"""), "")
        val extension = name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        return generateSequence(2) { it + 1 }.map { File(folder, "$base ($it)$extension") }.first { !it.exists() }
    }

    /** Anderer Datenträger (SD-Karte): erst vollständig kopieren, dann das Original löschen. */
    private fun copyThenDelete(file: File, target: File) {
        val part = File(target.parentFile, ".${target.name}.part")
        try {
            file.copyTo(part, overwrite = true)
            if (part.length() != file.length() || !part.renameTo(target)) {
                throw IOException("${file.name} konnte nicht verschoben werden")
            }
        } finally {
            part.delete()
        }
        if (!file.delete()) {
            target.delete()
            throw IOException("${file.name} konnte nicht verschoben werden")
        }
    }

    /**
     * Macht aus einer Eingabe einen gültigen Dateinamen. Die Endung bleibt immer die alte, damit das
     * Bild lesbar bleibt.
     */
    fun cleanName(input: String, old: File): String? {
        val extension = "." + old.extension
        val base = input.trim().removeSuffix(extension)
            .replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim().trimStart('.')
            .take(MAX_LENGTH).trim()
        return if (base.isEmpty()) null else base + extension
    }

    private const val MAX_LENGTH = 120
}
