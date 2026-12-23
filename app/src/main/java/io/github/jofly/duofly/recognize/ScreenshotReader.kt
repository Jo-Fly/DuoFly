package io.github.jofly.duofly.recognize

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.googlecode.tesseract.android.TessBaseAPI
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.files.LookReader
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.min
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Liest Screenshots auf dem Gerät selbst; kein Bild verlässt das Handy.
 *
 * Lateinische Schrift erkennt ML Kit, Kyrillisch und Griechisch übernimmt Tesseract. Beide sind nicht
 * für gleichzeitige Aufrufe gemacht, darum wird ein Bild nach dem anderen gelesen.
 */
class ScreenshotReader(private val context: Context) : LookReader {
    private val lock = Mutex()
    private val latin by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val tesseract = HashMap<ScriptModel, TessBaseAPI>()
    private val recognizer = Recognizer(::readScript)

    /** @return null, wenn die Datei kein lesbares Bild ist */
    suspend fun read(
        file: File,
        isKnownDuolingo: Boolean,
        neighbour: Language? = null,
        language: Language? = null,
    ): Reading? = lock.withLock {
        withContext(Dispatchers.Default) {
            val bitmap = decode(file) ?: return@withContext null
            try {
                val lines = latin.process(InputImage.fromBitmap(bitmap, 0)).await().toLines()
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                val page = Page(bitmap.width, bitmap.height, pixels)
                recognizer.recognize(page, lines, isKnownDuolingo, neighbour, language)
            } finally {
                bitmap.recycle()
            }
        }
    }

    override suspend fun look(file: File): Look? = withContext(Dispatchers.Default) {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, size)
        if (size.outWidth < MIN_SIDE || size.outHeight < MIN_SIDE) return@withContext null
        val options = BitmapFactory.Options().apply {
            inSampleSize = Integer.highestOneBit((size.outWidth / Look.WIDTH / 2).coerceAtLeast(1))
        }
        val bitmap = BitmapFactory.decodeFile(file.path, options) ?: return@withContext null
        val small = Bitmap.createScaledBitmap(bitmap, Look.WIDTH, Look.HEIGHT, true)
        val cells = IntArray(Look.WIDTH * Look.HEIGHT)
        small.getPixels(cells, 0, Look.WIDTH, 0, 0, Look.WIDTH, Look.HEIGHT)
        if (small !== bitmap) small.recycle()
        bitmap.recycle()
        Look(cells)
    }

    override suspend fun lines(file: File): List<String> = lock.withLock {
        withContext(Dispatchers.Default) {
            val bitmap = decode(file) ?: return@withContext emptyList()
            try {
                latin.process(InputImage.fromBitmap(bitmap, 0)).await().toLines()
                    .filter { it.confidence >= READABLE && it.box.bottom > bitmap.height * STATUS_BAR }.sortedBy { it.box.top }.map { it.text }
            } finally {
                bitmap.recycle()
            }
        }
    }

    /** Gibt den Speicher der Sprachmodelle frei; beim nächsten Bild werden sie neu geladen. */
    suspend fun release() = lock.withLock {
        tesseract.values.forEach { it.recycle() }
        tesseract.clear()
    }

    private fun decode(file: File): Bitmap? {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, size)
        if (size.outWidth < MIN_SIDE || size.outHeight < MIN_SIDE) return null
        var sample = 1
        while (min(size.outWidth, size.outHeight) / (sample * 2) >= GOOD_WIDTH) sample *= 2
        // Scroll-Screenshots können sehr hoch sein; mehr Bildpunkte bräuchten zu viel Speicher.
        while (size.outWidth.toLong() * size.outHeight / (sample * sample) > 2 * MAX_PIXELS) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeFile(file.path, options) ?: return null
        val factor = min(
            GOOD_WIDTH * 1.08 / min(bitmap.width, bitmap.height),
            sqrt(MAX_PIXELS.toDouble() / (bitmap.width.toLong() * bitmap.height)),
        )
        if (factor >= 0.95) return bitmap
        val scaled = Bitmap.createScaledBitmap(
            bitmap, (bitmap.width * factor).toInt(), (bitmap.height * factor).toInt(), true,
        )
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    private fun Text.toLines(): List<Line> = textBlocks.flatMap { it.lines }.mapNotNull { line ->
        line.elements
            .mapNotNull { word -> word.boundingBox?.let { Word(word.text, word.confidence, it.toBox()) } }
            .takeIf { it.isNotEmpty() }
            ?.let(::Line)
    }

    private fun Rect.toBox() = Box(left, top, right, bottom)

    private fun readScript(snippet: Snippet, model: ScriptModel): List<Word> {
        val api = tesseract.getOrPut(model) { open(model) }
        api.setImage(snippet.gray, snippet.width, snippet.height, 1, snippet.width)
        api.utF8Text
        val level = TessBaseAPI.PageIteratorLevel.RIL_WORD
        val words = ArrayList<Word>()
        val iterator = api.resultIterator ?: return words
        try {
            iterator.begin()
            do {
                val text = iterator.getUTF8Text(level)?.trim()
                if (text.isNullOrEmpty()) continue
                val (left, top, right, bottom) = iterator.getBoundingBox(level)
                words += Word(text, iterator.confidence(level) / 100f, snippet.toPage(Box(left, top, right, bottom)))
            } while (iterator.next(level))
        } finally {
            iterator.delete()
            api.clear()
        }
        return words
    }

    private fun open(model: ScriptModel): TessBaseAPI {
        // Tesseract liest nur echte Dateien, darum werden die mitgelieferten Sprachdaten einmal ausgepackt.
        val root = File(context.noBackupFilesDir, "tesseract")
        val data = File(root, "tessdata/${model.file}.traineddata")
        context.assets.open("tessdata/${model.file}.traineddata").use { input ->
            if (data.length() != input.available().toLong()) {
                data.parentFile?.mkdirs()
                val part = File(data.path + ".part")
                part.outputStream().use(input::copyTo)
                if (!part.renameTo(data)) throw IOException("Sprachdaten ${model.file} konnten nicht abgelegt werden")
            }
        }
        val api = TessBaseAPI()
        if (!api.init(root.path, model.file)) {
            api.recycle()
            data.delete()
            throw IOException("Sprachdaten ${model.file} sind beschädigt")
        }
        api.pageSegMode = TessBaseAPI.PageSegMode.PSM_SINGLE_LINE
        api.setVariable("user_defined_dpi", "300")
        return api
    }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { continuation.resume(it) }
        addOnFailureListener { continuation.resumeWithException(it) }
        addOnCanceledListener { continuation.cancel() }
    }

    private companion object {
        const val MIN_SIDE = 200
        const val READABLE = 0.4f

        /** Oben stehen Uhr und Akku, die gehören nicht zum Text. */
        const val STATUS_BAR = 0.05f
        const val GOOD_WIDTH = 1000
        const val MAX_PIXELS = 6_000_000L
    }
}
