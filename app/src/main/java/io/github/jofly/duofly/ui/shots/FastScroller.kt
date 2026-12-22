package io.github.jofly.duofly.ui.shots

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Darunter ist das Raster kurz genug zum Wischen. */
private const val MANY = 60
private val HANDLE = 56.dp

/**
 * Griff am rechten Rand, der mit einem Zug durch tausende Kacheln springt. Er erscheint beim Blättern
 * und verschwindet wieder; beim Ziehen zeigt er, bei welchem Bild man ist.
 */
@Composable
fun FastScroller(grid: LazyGridState, count: Int, modifier: Modifier = Modifier, label: (Int) -> String) {
    if (count < MANY) return
    var isHeld by remember { mutableStateOf(false) }
    var isShown by remember { mutableStateOf(false) }
    LaunchedEffect(grid.isScrollInProgress, isHeld) {
        if (grid.isScrollInProgress || isHeld) {
            isShown = true
        } else {
            delay(1_500)
            isShown = false
        }
    }
    val lastStart by remember(grid, count) {
        derivedStateOf { (count - grid.layoutInfo.visibleItemsInfo.size).coerceAtLeast(1) }
    }
    val scrolled by remember(grid) { derivedStateOf { (grid.firstVisibleItemIndex / lastStart.toFloat()).coerceIn(0f, 1f) } }
    var dragged by remember { mutableFloatStateOf(0f) }
    var room by remember { mutableIntStateOf(1) }
    val handle = with(LocalDensity.current) { HANDLE.roundToPx() }
    val alpha by animateFloatAsState(if (isShown) 1f else 0f, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "Griff")
    val width by animateDpAsState(if (isHeld) 14.dp else 7.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "Breite")

    Box(modifier.fillMaxHeight().padding(vertical = 8.dp).onSizeChanged { room = (it.height - handle).coerceAtLeast(1) }) {
        Row(
            Modifier
                .align(Alignment.TopEnd)
                .offset { IntOffset(0, ((if (isHeld) dragged else scrolled) * room).roundToInt()) }
                .alpha(alpha)
                .clearAndSetSemantics { },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedVisibility(
                isHeld,
                enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
                    scaleIn(MaterialTheme.motionScheme.fastSpatialSpec(), 0.6f, TransformOrigin(1f, 0.5f)),
                exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                    scaleOut(MaterialTheme.motionScheme.fastSpatialSpec(), 0.6f, TransformOrigin(1f, 0.5f)),
            ) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, shadowElevation = 4.dp) {
                    Text(
                        label((dragged * lastStart).roundToInt()),
                        Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.titleMediumEmphasized.copy(fontFeatureSettings = "tnum"),
                    )
                }
            }
            val drag = rememberDraggableState { delta ->
                dragged = (dragged + delta / room).coerceIn(0f, 1f)
                grid.requestScrollToItem((dragged * lastStart).roundToInt())
            }
            Box(
                Modifier
                    .width(36.dp)
                    .height(HANDLE)
                    .systemGestureExclusion()
                    .draggable(
                        drag, Orientation.Vertical, enabled = isShown, startDragImmediately = true,
                        onDragStarted = {
                            dragged = scrolled
                            isHeld = true
                        },
                        onDragStopped = { isHeld = false },
                    ),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Box(
                    Modifier.padding(end = 3.dp).width(width).height(HANDLE)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                )
            }
        }
    }
}
