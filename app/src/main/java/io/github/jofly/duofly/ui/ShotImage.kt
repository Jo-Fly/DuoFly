package io.github.jofly.duofly.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil3.request.ImageRequest
import coil3.size.Size
import io.github.jofly.duofly.data.Shot
import io.github.jofly.duofly.data.ShotTile
import java.io.File
import java.text.NumberFormat
import java.util.Locale

/** Das ganze Bild in voller Auflösung, damit es auch vergrößert scharf ist. */
@Composable
fun rememberImage(shot: Shot): ImageRequest = rememberRequest(shot.path, shot.modifiedAt, shot.sizeBytes, isThumbnail = false)

@Composable
fun rememberThumbnail(shot: Shot): ImageRequest = rememberRequest(shot.path, shot.modifiedAt, shot.sizeBytes, isThumbnail = true)

@Composable
fun rememberThumbnail(tile: ShotTile): ImageRequest = rememberRequest(tile.path, tile.modifiedAt, tile.sizeBytes, isThumbnail = true)

@Composable
private fun rememberRequest(path: String, modifiedAt: Long, sizeBytes: Long, isThumbnail: Boolean): ImageRequest {
    val context = LocalContext.current
    return remember(path, modifiedAt, sizeBytes, isThumbnail) {
        // Nach dem Bearbeiten behält die Datei Namen und Datum; die Größe verrät, dass sie neu ist.
        val key = "$path|$modifiedAt|$sizeBytes|" + if (isThumbnail) "klein" else "voll"
        ImageRequest.Builder(context).data(File(path)).memoryCacheKey(key)
            .apply { if (!isThumbnail) size(Size.ORIGINAL) }
            .build()
    }
}

private val numbers = NumberFormat.getIntegerInstance(Locale.GERMANY)

/** 1.234 */
fun Int.grouped(): String = numbers.format(this)

/** „1 Bild“, „1.234 Bilder“ */
fun images(count: Int): String = if (count == 1) "1 Bild" else "${count.grouped()} Bilder"
