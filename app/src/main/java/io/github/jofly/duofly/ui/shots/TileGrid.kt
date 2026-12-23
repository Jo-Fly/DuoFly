package io.github.jofly.duofly.ui.shots

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.jofly.duofly.data.ShotTile
import io.github.jofly.duofly.ui.Icons
import io.github.jofly.duofly.ui.grouped
import io.github.jofly.duofly.ui.rememberThumbnail
import io.github.jofly.duofly.ui.theme.ratingColors

/** Eine Kachel im Raster; [rank] ist die Bildnummer in der Lernreihe. */
data class Tile(val shot: ShotTile, val rank: Int? = null)

/** Ausgewählte Bilder; übersteht auch das Drehen des Geräts. */
@Stable
class Selection(initial: Set<Long> = emptySet()) {
    var ids by mutableStateOf(initial)

    /** Solange der Finger über das Raster zieht, zählt das Loslassen nicht als Antippen. */
    internal var isDragging = false

    val isActive: Boolean get() = ids.isNotEmpty()

    operator fun contains(id: Long) = id in ids

    fun toggle(id: Long) {
        ids = if (id in ids) ids - id else ids + id
    }

    fun clear() {
        ids = emptySet()
    }

    /** Leert die Auswahl und liefert sie in der Reihenfolge von [tiles]. */
    fun take(tiles: List<Tile>): List<Long> {
        val chosen = ids
        clear()
        return tiles.map { it.shot.id }.filter { it in chosen }
    }
}

private val selectionSaver = Saver<Selection, LongArray>({ it.ids.toLongArray() }, { Selection(it.toSet()) })

@Composable
fun rememberSelection(): Selection = rememberSaveable(saver = selectionSaver) { Selection() }

/**
 * Raster für tausende Bilder: Lange drücken wählt aus, dabei weiterziehen wählt ganze Bereiche. Der
 * Griff am rechten Rand springt schnell an jede Stelle.
 *
 * @param markedId Bild mit dem Lesezeichen
 */
@Composable
fun TileGrid(
    tiles: List<Tile>,
    selection: Selection,
    onTap: (Tile) -> Unit,
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
    contentPadding: PaddingValues = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 112.dp),
    markedId: Long? = null,
) {
    val drag = rememberRangeDrag(state, tiles, selection, contentPadding)
    Box(modifier) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(104.dp),
            modifier = Modifier.fillMaxSize().selectByDragging(drag, LocalHapticFeedback.current),
            state = state,
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(tiles, key = { it.shot.id }, contentType = { "Bild" }) { tile ->
                val isSelected by remember(tile.shot.id) { derivedStateOf { tile.shot.id in selection } }
                TileCard(
                    tile, isSelected, isMarked = tile.shot.id == markedId,
                    onClick = {
                        when {
                            selection.isDragging -> Unit
                            selection.isActive -> selection.toggle(tile.shot.id)
                            else -> onTap(tile)
                        }
                    },
                    onLongClick = { selection.toggle(tile.shot.id) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
        FastScroller(state, tiles.size, Modifier.align(Alignment.CenterEnd)) { index ->
            (tiles.getOrNull(index)?.rank ?: (index + 1)).grouped()
        }
    }
}

@Composable
private fun TileCard(
    tile: Tile,
    isSelected: Boolean,
    isMarked: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier,
) {
    val shot = tile.shot
    val caption = shot.text?.substringBefore('\n')?.ifEmpty { null } ?: shot.path.substringAfterLast('/')
    val scale by animateFloatAsState(
        if (isSelected) 0.92f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "Auswahl",
    )
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(16.dp))
            .background(if (isSelected) colors.primaryContainer else colors.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = listOfNotNull(
                    tile.rank?.let { "Bild ${it.grouped()}" }, caption, shot.rating?.let { "bewertet mit $it" },
                    if (shot.groupId != null) "gehört zum Bild davor" else null,
                    if (isMarked) "hier lernst du gerade" else null,
                ).joinToString(", ")
                selected = isSelected
                onLongClick("Auswählen") {
                    onLongClick()
                    true
                }
            },
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.84f)) {
            AsyncImage(
                model = rememberThumbnail(shot),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                // Oben stehen nur Uhrzeit und Fortschritt, der Satz etwas darunter.
                alignment = BiasAlignment(0f, -0.45f),
                contentScale = ContentScale.Crop,
            )
            shot.rating?.let { RatingMark(it, Modifier.align(Alignment.BottomStart)) }
            if (shot.note.isNotEmpty()) {
                Mark(colors.tertiaryContainer, colors.onTertiaryContainer, CircleShape, Modifier.align(Alignment.BottomEnd)) {
                    Icon(Icons.Note, contentDescription = null, Modifier.size(16.dp))
                }
            }
            if (shot.groupId != null) {
                // Gehört als weiteres Bild zu der Kachel davor.
                Mark(colors.tertiary, colors.onTertiary, CircleShape, Modifier.align(if (isSelected) Alignment.TopStart else Alignment.TopEnd)) {
                    Icon(Icons.Group, contentDescription = null, Modifier.size(16.dp))
                }
            }
            if (isMarked) {
                Mark(colors.primary, colors.onPrimary, CircleShape, Modifier.align(Alignment.TopStart)) {
                    Icon(Icons.Bookmark, contentDescription = null, Modifier.size(16.dp))
                }
            }
            if (isSelected) {
                Mark(colors.primary, colors.onPrimary, MaterialShapes.Cookie6Sided.toShape(), Modifier.align(Alignment.TopEnd)) {
                    Icon(Icons.Check, contentDescription = null, Modifier.size(18.dp))
                }
            }
        }
        Text(
            caption,
            Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            color = if (isSelected) colors.onPrimaryContainer else colors.onSurface,
            style = MaterialTheme.typography.labelMedium,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Bewertung als farbiger Punkt in der Ecke eines kleinen Bildes. */
@Composable
internal fun RatingMark(rating: Int, modifier: Modifier) {
    val ratings = MaterialTheme.ratingColors
    Mark(ratings.vivid(rating), ratings.onVivid, CircleShape, modifier.semantics { contentDescription = "bewertet mit $rating" }) {
        Text("$rating", Modifier.clearAndSetSemantics { }, style = MaterialTheme.typography.labelMediumEmphasized)
    }
}

@Composable
private fun Mark(container: Color, content: Color, shape: Shape, modifier: Modifier, child: @Composable () -> Unit) {
    Surface(modifier.padding(6.dp).size(26.dp), shape = shape, color = container, contentColor = content, shadowElevation = 1.dp) {
        Box(contentAlignment = Alignment.Center) { child() }
    }
}

/** Eine Auswahl, die mit langem Drücken beginnt und beim Weiterziehen wächst. */
private class RangeDrag(private val grid: LazyGridState, private val selection: Selection, private val left: Float) {
    var tiles: List<Tile> = emptyList()

    /** Bildpunkte je Sekunde, solange der Finger nah am oberen oder unteren Rand ist. */
    var scrollSpeed by mutableFloatStateOf(0f)
        private set
    private var first: Long? = null
    private var before = emptySet<Long>()
    private var finger = Offset.Zero

    fun start(position: Offset): Boolean {
        first = tileAt(position) ?: return false
        finger = position
        before = selection.ids
        selection.isDragging = true
        return extend()
    }

    /** @return true, wenn sich die Auswahl geändert hat */
    fun move(position: Offset, height: Int, edge: Float): Boolean {
        if (first == null) return false
        finger = position
        scrollSpeed = SPEED * when {
            position.y < edge -> position.y - edge
            position.y > height - edge -> position.y - height + edge
            else -> 0f
        }
        return extend()
    }

    fun extend(): Boolean {
        val from = tiles.indexOfFirst { it.shot.id == first }
        val to = tileAt(finger)?.let { id -> tiles.indexOfFirst { it.shot.id == id } } ?: return false
        if (from < 0 || to < 0) return false
        val range = tiles.subList(minOf(from, to), maxOf(from, to) + 1).mapTo(HashSet()) { it.shot.id }
        val wanted = if (first in before) before - range else before + range
        if (wanted == selection.ids) return false
        selection.ids = wanted
        return true
    }

    fun finish() {
        first = null
        scrollSpeed = 0f
        selection.isDragging = false
    }

    private fun tileAt(position: Offset): Long? {
        val info = grid.layoutInfo
        val x = position.x - left
        val y = position.y + info.viewportStartOffset
        return info.visibleItemsInfo.find { item ->
            x >= item.offset.x && x < item.offset.x + item.size.width &&
                y >= item.offset.y && y < item.offset.y + item.size.height
        }?.key as? Long
    }

    private companion object {
        const val SPEED = 14f
    }
}

@Composable
private fun rememberRangeDrag(
    grid: LazyGridState,
    tiles: List<Tile>,
    selection: Selection,
    padding: PaddingValues,
): RangeDrag {
    val haptics = LocalHapticFeedback.current
    val left = with(LocalDensity.current) { padding.calculateStartPadding(LocalLayoutDirection.current).toPx() }
    val drag = remember(grid, selection, left) { RangeDrag(grid, selection, left) }
    SideEffect { drag.tiles = tiles }
    val isScrolling by remember(drag) { derivedStateOf { drag.scrollSpeed != 0f } }
    LaunchedEffect(drag, isScrolling) {
        // Am Rand läuft das Raster unter dem ruhenden Finger weiter und nimmt neue Kacheln mit.
        var last = 0L
        while (isScrolling) withFrameNanos { now ->
            if (last != 0L) grid.dispatchRawDelta(drag.scrollSpeed * (now - last) / 1e9f)
            last = now
            if (drag.extend()) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }
    return drag
}

private fun Modifier.selectByDragging(drag: RangeDrag, haptics: HapticFeedback) = pointerInput(drag) {
    val edge = 72.dp.toPx()
    detectDragGesturesAfterLongPress(
        onDragStart = { if (drag.start(it)) haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
        onDrag = { change, _ ->
            if (drag.move(change.position, size.height, edge)) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        },
        onDragEnd = drag::finish,
        onDragCancel = drag::finish,
    )
}