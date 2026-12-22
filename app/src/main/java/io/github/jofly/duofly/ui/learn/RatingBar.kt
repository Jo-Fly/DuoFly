package io.github.jofly.duofly.ui.learn

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.jofly.duofly.learn.Scheduler
import io.github.jofly.duofly.ui.theme.ratingColors

private val LABELS = listOf(
    "gar nicht", "fast gar nicht", "kaum", "nur wenig", "halb", "gerade so", "ganz gut", "gut", "sicher", "sehr gut",
)

/** „wusste ich kaum“ */
fun ratingLabel(rating: Int): String = "wusste ich " + LABELS[rating - 1]

/**
 * Zehn Stufen von „gar nicht“ bis „sehr gut“. Tippen genügt; wer den Finger liegen lässt, sieht vorher,
 * was die Stufe bedeutet und wann das Bild wiederkommt, und kann noch schieben oder nach oben abbrechen.
 *
 * @param last frühere Bewertung dieses Bildes, wird markiert
 * @param idle Zeile über der Leiste, solange niemand sie berührt
 */
@Composable
fun RatingBar(
    last: Int?,
    isEnabled: Boolean,
    preview: suspend (Int) -> String?,
    onRate: (Int) -> Unit,
    modifier: Modifier = Modifier,
    idle: @Composable () -> Unit,
) {
    var pressed by remember { mutableStateOf<Int?>(null) }
    var comesBack by remember { mutableStateOf<String?>(null) }
    val haptics = LocalHapticFeedback.current
    val rate by rememberUpdatedState(onRate)
    LaunchedEffect(pressed) { comesBack = pressed?.let { preview(it) } }

    Column(modifier.alpha(if (isEnabled) 1f else 0.4f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 24.dp), contentAlignment = Alignment.CenterStart) {
            val now = pressed
            if (now == null) idle() else Explanation(now, comesBack)
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(BAR_HEIGHT)
                .pointerInput(isEnabled) {
                    if (!isEnabled) return@pointerInput
                    val leeway = 56.dp.toPx()
                    fun ratingAt(x: Float) = (x / size.width * 10).toInt().coerceIn(0, 9) + 1
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        pressed = ratingAt(down.position.x)
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        while (true) {
                            val change = awaitPointerEvent().changes.first()
                            change.consume()
                            if (!change.pressed) break
                            val isOnBar = change.position.y in -leeway..size.height + leeway
                            val now = if (isOnBar) ratingAt(change.position.x) else null
                            if (now != pressed) {
                                pressed = now
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                        }
                        pressed?.let {
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            rate(it)
                        }
                        pressed = null
                    }
                },
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            for (rating in Scheduler.RATINGS) Segment(rating, pressed, isLast = rating == last, isEnabled) { rate(rating) }
        }
    }
}

private val BAR_HEIGHT = 68.dp

@Composable
private fun RowScope.Segment(
    rating: Int,
    pressed: Int?,
    isLast: Boolean,
    isEnabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.ratingColors
    val isPressed = rating == pressed
    val isFilled = pressed != null && rating <= pressed
    val spatial = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val weight by animateFloatAsState(if (isPressed) 1.45f else 1f, spatial, label = "Breite")
    // Die Stufen steigen an wie bei einer Empfangsanzeige; die berührte wächst dem Finger entgegen.
    val height by animateDpAsState(
        if (isPressed) BAR_HEIGHT else 34.dp + 3.dp * (rating - 1),
        MaterialTheme.motionScheme.fastSpatialSpec(), label = "Höhe",
    )
    val effects = MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    val container by animateColorAsState(if (isFilled) colors.vivid(rating) else colors.calm(rating), effects, label = "Fläche")
    val content by animateColorAsState(if (isFilled) colors.onVivid else colors.onCalm(rating), effects, label = "Zahl")
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier
            .weight(weight.coerceAtLeast(0.2f))
            .height(height)
            .background(container, shape)
            .then(if (isLast) Modifier.border(2.5.dp, content, shape) else Modifier)
            .clearAndSetSemantics {
                contentDescription = "$rating von 10, ${ratingLabel(rating)}"
                role = Role.Button
                selected = isLast
                if (isEnabled) onClick { onClick(); true }
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Text(
            "$rating",
            Modifier.padding(bottom = 8.dp),
            color = content,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun Explanation(rating: Int, comesBack: String?) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            ratingLabel(rating).replaceFirstChar { it.uppercase() },
            style = MaterialTheme.typography.titleSmallEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Text(
            comesBack?.let { "kommt $it wieder" }.orEmpty(),
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
