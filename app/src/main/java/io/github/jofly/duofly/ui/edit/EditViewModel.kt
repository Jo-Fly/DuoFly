package io.github.jofly.duofly.ui.edit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import io.github.jofly.duofly.AppContainer
import io.github.jofly.duofly.data.Shot
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Hält die Änderungen an einem Bild, bis sie gespeichert oder verworfen werden. */
class EditViewModel(private val app: AppContainer, private val context: Context, private val id: Long) : ViewModel() {
    var shot by mutableStateOf<Shot?>(null)
        private set
    var bitmap by mutableStateOf<ImageBitmap?>(null)
        private set
    var edit by mutableStateOf<ImageEdit?>(null)
        private set
    var isBroken by mutableStateOf(false)
        private set
    var isSaving by mutableStateOf(false)
        private set

    private val earlier = mutableStateListOf<ImageEdit>()
    val hasChanges: Boolean get() = earlier.isNotEmpty()

    init {
        viewModelScope.launch {
            shot = app.db.shots().byId(id)
            val loaded = shot?.let { load(it.file) }
            if (loaded == null) {
                isBroken = true
            } else {
                edit = ImageEdit(IntSize(loaded.width, loaded.height))
                bitmap = loaded.asImageBitmap()
            }
        }
    }

    fun change(new: ImageEdit) {
        val now = edit ?: return
        if (new == now) return
        earlier += now
        edit = new
    }

    fun undo() {
        if (earlier.isNotEmpty()) edit = earlier.removeAt(earlier.lastIndex)
    }

    fun save(asCopy: Boolean, onDone: () -> Unit) {
        val image = bitmap ?: return
        val wanted = edit ?: return
        val old = shot ?: return
        isSaving = true
        viewModelScope.launch {
            // Außerhalb dieses Bildschirms, damit ein Verlassen das Schreiben nicht abbricht.
            val isSaved = app.scope.async { write(image, wanted, old, asCopy) }.await()
            isSaving = false
            app.messages.show(
                when {
                    !isSaved -> "Das Bild ließ sich nicht speichern"
                    asCopy -> "Kopie gespeichert"
                    else -> "Bild ersetzt, das alte liegt im Papierkorb"
                },
            )
            if (isSaved) onDone()
        }
    }

    private suspend fun write(image: ImageBitmap, wanted: ImageEdit, old: Shot, asCopy: Boolean): Boolean = try {
        val result = withContext(Dispatchers.Default) { render(image, wanted) }.asAndroidBitmap()
        // PNG bleibt verlustfrei; alles andere wird JPEG, das jede App lesen kann.
        val isPng = old.file.extension.equals("png", ignoreCase = true)
        val extension = if (isPng) "png" else "jpg"
        val format = if (isPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        val write = { file: File ->
            file.outputStream().buffered().use { stream ->
                if (!result.compress(format, QUALITY, stream)) throw IOException("Bild ließ sich nicht schreiben")
            }
        }
        if (asCopy) app.library.addCopy(id, extension, write) != null else app.library.replaceImage(id, extension, write)
    } catch (e: OutOfMemoryError) {
        false
    }

    /** Lädt das Bild in voller Auflösung, sehr lange Scroll-Screenshots verkleinert. */
    private suspend fun load(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        withContext(Dispatchers.IO) { BitmapFactory.decodeFile(file.path, bounds) }
        val pixels = bounds.outWidth.toLong() * bounds.outHeight
        val size = if (pixels > MAX_PIXELS) Size(bounds.outWidth / 2, bounds.outHeight / 2) else Size.ORIGINAL
        val request = ImageRequest.Builder(context).data(file).size(size)
            .allowHardware(false).memoryCachePolicy(CachePolicy.DISABLED).build()
        return SingletonImageLoader.get(context).execute(request).image?.toBitmap()
    }

    private companion object {
        const val QUALITY = 95
        const val MAX_PIXELS = 24_000_000L
    }
}
