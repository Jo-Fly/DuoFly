package io.github.jofly.duofly.ui.learn

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.center
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import kotlin.math.abs
import kotlin.math.max
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Wo eine Karte liegt: links aus dem Bild, obenauf oder wartend darunter. */
private enum class Place { PREVIOUS, CURRENT, NEXT }

/**
 * Drei Karten: Das nächste Bild liegt schon unter dem aktuellen, das vorige wartet links.
 *
 * Eine Karte kennt nur ihren Platz. Wechselt der, gleitet sie von dort, wo sie gerade ist, an den neuen.
 * Darum kann man beliebig schnell weiterwischen oder bewerten, ohne dass etwas springt oder neu lädt.
 *
 * Wischen nach links oder rechts und Tippen an den Rand blättern, Doppeltippen und zwei Finger vergrößern,
 * Wischen nach unten wirft die Karte weg.
 *
 * @param next schaltet weiter; false, wenn es nicht ging (dann gleitet die Karte zurück)
 * @param onThrow nimmt die weggeworfene Karte aus dem Stapel; null, wenn das gerade nicht geht
 * @param onPull wie weit die Karte schon nach unten gezogen ist, 0 bis 1; ab 1 fliegt sie beim Loslassen
 * @param card zeichnet eine Karte; der Modifier gehört an ihr äußerstes Element
 */
@Composable
fun CardStack(
    previousKey: Long?,
    currentKey: Long?,
    nextKey: Long?,
    next: suspend () -> Boolean,
    previous: suspend () -> Boolean,
    modifier: Modifier = Modifier,
    onThrow: (suspend () -> Boolean)? = null,
    onPull: (Float) -> Unit = {},
    card: @Composable (key: Long, isCurrent: Boolean, isZoomed: Boolean, modifier: Modifier) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val stack = remember { StackState(scope, spec) }
    SideEffect {
        stack.next = next
        stack.previous = previous
        stack.onThrow = onThrow
        stack.onPull = onPull
        stack.show(previousKey, currentKey, nextKey)
    }
    Box(
        modifier
            .clipToBounds()
            .onSizeChanged { stack.stage = it }
            .pointerInput(stack) { detectCardGestures(stack, scope) },
        contentAlignment = Alignment.Center,
    ) {
        // Von unten nach oben gezeichnet.
        val places = listOf(nextKey to Place.NEXT, currentKey to Place.CURRENT, previousKey to Place.PREVIOUS)
            .mapNotNull { (cardKey, place) -> cardKey?.let { it to place } }
        // Der Schlüssel muss direkt in der Schleife stehen, ohne if davor: Nur dann zieht eine Karte mit all
        // ihrem Zustand um, wenn sie den Platz wechselt, statt weggeworfen und neu gebaut zu werden.
        for ((cardKey, place) in places) key(cardKey) {
            val state = remember { stack.card(cardKey, place) }
            LaunchedEffect(place) { state.moveTo(place) }
            val shade = MaterialTheme.colorScheme.surfaceDim
            card(
                cardKey,
                place == Place.CURRENT,
                state.zoom.isZoomed,
                Modifier
                    .onSizeChanged { state.zoom.card = it }
                    .graphicsLayer {
                        val depth = state.depth.value.coerceIn(0f, 1f)
                        val shrink = 1f - SHRINK * depth
                        scaleX = shrink * state.zoom.scale
                        scaleY = shrink * state.zoom.scale
                        // Die wartende Karte schaut rechts ein Stück hervor: Da kommt noch etwas.
                        translationX = state.x.value * stack.stage.width * TRAVEL + PEEK.toPx() * depth + state.zoom.offset.x
                        translationY = state.zoom.offset.y + state.y.value * stack.stage.height
                    }
                    .shade(shade) { state.depth.value.coerceIn(0f, 1f) * 0.5f },
            )
        }
    }
}

private const val SHRINK = 0.07f
private const val TRAVEL = 1.08f
private val PEEK: Dp = 18.dp

private fun Modifier.shade(color: Color, alpha: () -> Float) = drawWithContent {
    drawContent()
    val strength = alpha()
    if (strength > 0.01f) drawRect(color, alpha = strength)
}

/** Ein Wert, der dem Finger folgt oder ans Ziel gleitet; ein neues Ziel übernimmt das laufende Tempo. */
private class Glide(initial: Float, private val scope: CoroutineScope, private val spec: AnimationSpec<Float>) {
    var value by mutableFloatStateOf(initial)
        private set
    var target = initial
        private set
    private var speed = 0f
    private var job: Job? = null

    suspend fun join() {
        job?.join()
    }

    fun jump(to: Float) {
        job?.cancel()
        job = null
        speed = 0f
        target = to
        value = to
    }

    fun glide(to: Float, startSpeed: Float = speed) {
        if (target == to && (value == to || job?.isActive == true)) return
        job?.cancel()
        target = to
        job = scope.launch {
            animate(value, to, startSpeed, spec) { now, velocity ->
                value = now
                speed = velocity
            }
            speed = 0f
        }
    }
}

private class CardState(place: Place, scope: CoroutineScope, spec: AnimationSpec<Float>) {
    /** 0 = in der Mitte, -1 = links aus dem Bild */
    val x = Glide(restingX(place), scope, spec)

    /** 0 = in der Mitte, 1 = nach unten aus dem Bild */
    val y = Glide(0f, scope, spec)

    /** 0 = obenauf, 1 = wartet unter einer anderen */
    val depth = Glide(restingDepth(place), scope, spec)
    val zoom = ZoomState(scope, spec)

    /** Eine weggeworfene Karte fällt erst ganz aus dem Bild, bevor sie links auf das Zurückholen wartet. */
    suspend fun moveTo(place: Place) {
        if (place == Place.PREVIOUS && y.target > 1f) {
            y.join()
            x.jump(-1f)
            y.jump(0f)
        }
        settle(place)
    }

    fun settle(place: Place) {
        x.glide(restingX(place))
        depth.glide(restingDepth(place))
        y.glide(0f)
        if (place != Place.CURRENT) zoom.reset()
    }

    companion object {
        fun restingX(place: Place) = if (place == Place.PREVIOUS) -1f else 0f
        fun restingDepth(place: Place) = if (place == Place.NEXT) 1f else 0f
    }
}

@Stable
private class StackState(private val scope: CoroutineScope, private val spec: AnimationSpec<Float>) {
    private val cards = HashMap<Long, CardState>()
    private var previousKey: Long? = null
    private var currentKey: Long? = null
    private var nextKey: Long? = null

    /** Wie weit der Finger die Karten gerade verschoben hat, in Kartenwegen. */
    private var drag = 0f

    /** Losgelassen und unterwegs; bis das neue Bild da ist, zählt kein weiterer Wisch. */
    private var isTurning = false

    var stage by mutableStateOf(IntSize.Zero)
    var next: suspend () -> Boolean = { false }
    var previous: suspend () -> Boolean = { false }
    var onThrow: (suspend () -> Boolean)? = null
    var onPull: (Float) -> Unit = {}

    /** Wie weit der Finger die Karte nach unten gezogen hat, in Bühnenhöhen. */
    private var pull = 0f

    val zoom: ZoomState? get() = cards[currentKey]?.zoom?.also { it.stage = stage }

    fun card(key: Long, place: Place) = cards.getOrPut(key) { CardState(place, scope, spec) }

    fun show(previousKey: Long?, currentKey: Long?, nextKey: Long?) {
        if (currentKey != this.currentKey) isTurning = false
        this.previousKey = previousKey
        this.currentKey = currentKey
        this.nextKey = nextKey
        // Erst hier aufräumen: Wer noch unter den dreien ist, behält Vergrößerung und Bewegung.
        cards.keys.retainAll(setOfNotNull(previousKey, currentKey, nextKey))
    }

    /** Blättert ohne Wischen, etwa nach einem Tipp an den Rand. */
    fun page(isForward: Boolean) {
        if (isTurning || stage.width == 0) return
        drag = 0f
        when {
            isForward && cards[nextKey] != null -> {
                cards[currentKey]?.x?.glide(-1f)
                cards[nextKey]?.depth?.glide(0f)
                turn(next)
            }
            !isForward && cards[previousKey] != null -> {
                cards[previousKey]?.x?.glide(0f)
                cards[currentKey]?.depth?.glide(1f)
                turn(previous)
            }
        }
    }

    fun pullBy(pixels: Float) {
        val current = cards[currentKey] ?: return
        if (isTurning || stage.height == 0) return
        pull = (pull + pixels / stage.height).coerceAtLeast(0f)
        // Lässt sich nichts wegwerfen, gibt die Karte nur ein wenig nach.
        current.y.jump(if (onThrow != null) pull else pull / (1 + 8 * pull))
        onPull(if (onThrow != null) (pull / PULL).coerceAtMost(1f) else 0f)
    }

    /** @param velocity Bildpunkte je Sekunde */
    fun releasePull(velocity: Float) {
        val action = onThrow
        val isFar = pull >= PULL || pull > PULL / 3 && velocity / stage.height.coerceAtLeast(1) > FLING
        pull = 0f
        onPull(0f)
        if (isTurning) return
        if (action == null || !isFar) return settle()
        cards[currentKey]?.y?.glide(1.1f)
        cards[nextKey]?.depth?.glide(0f)
        turn(action)
    }

    /** Der zweite Finger ist dazugekommen: doch kein Wischen, sondern Vergrößern. */
    fun cancelDrag() {
        drag = 0f
        pull = 0f
        onPull(0f)
        if (!isTurning) settle()
    }

    fun dragBy(pixels: Float) {
        val current = cards[currentKey] ?: return
        if (isTurning || stage.width == 0) return
        drag += pixels / (stage.width * TRAVEL)
        val left = cards[previousKey]
        val below = cards[nextKey]
        when {
            drag > 0 && left != null -> {
                current.x.jump(0f)
                below?.depth?.jump(1f)
                left.x.jump((drag - 1).coerceAtMost(0f))
                current.depth.jump(drag.coerceAtMost(1f))
            }
            drag < 0 && below != null -> {
                left?.x?.jump(-1f)
                current.depth.jump(0f)
                current.x.jump(drag)
                below.depth.jump((1 + drag).coerceAtLeast(0f))
            }
            // Kein Nachbar: Die Karte gibt nur ein wenig nach.
            else -> current.x.jump(drag / (1 + 5 * abs(drag)))
        }
    }

    /** @param velocity Bildpunkte je Sekunde */
    fun release(velocity: Float) {
        if (isTurning || stage.width == 0) return
        val speed = velocity / (stage.width * TRAVEL)
        val aim = drag + speed * 0.15f
        val isForward = drag < 0 && aim < -THRESHOLD && cards[nextKey] != null
        val isBack = drag > 0 && aim > THRESHOLD && cards[previousKey] != null
        drag = 0f
        when {
            isForward -> {
                cards[currentKey]?.x?.glide(-1f, speed)
                cards[nextKey]?.depth?.glide(0f)
                turn(next)
            }
            isBack -> {
                cards[previousKey]?.x?.glide(0f, speed)
                cards[currentKey]?.depth?.glide(1f)
                turn(previous)
            }
            else -> settle()
        }
    }

    private fun turn(action: suspend () -> Boolean) {
        isTurning = true
        val from = currentKey
        scope.launch {
            // Kommt keine neue Karte, darf der Stapel nicht für immer auf sie warten.
            if (action()) delay(PATIENCE)
            if (isTurning && currentKey == from) {
                isTurning = false
                settle()
            }
        }
    }

    private fun settle() {
        cards[previousKey]?.settle(Place.PREVIOUS)
        cards[currentKey]?.let { state ->
            state.x.glide(0f)
            state.depth.glide(0f)
            state.y.glide(0f)
        }
        cards[nextKey]?.settle(Place.NEXT)
    }

    private companion object {
        const val THRESHOLD = 0.24f

        /** So weit muss man nach unten ziehen, in Bühnenhöhen; mit Schwung genügt ein Drittel davon. */
        const val PULL = 0.22f
        const val FLING = 0.9f
        const val PATIENCE = 800L
    }
}

/** Vergrößerung des aktuellen Bildes. Punkte sind relativ zur Mitte der Bühne. */
@Stable
private class ZoomState(private val scope: CoroutineScope, private val spec: AnimationSpec<Float>) {
    var scale by mutableFloatStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set
    var stage = IntSize.Zero
    var card = IntSize.Zero
    private var job: Job? = null

    val isZoomed: Boolean get() = scale > 1.02f

    fun stop() {
        job?.cancel()
    }

    fun transform(at: Offset, pan: Offset, factor: Float) {
        stop()
        val wanted = (scale * factor).coerceIn(0.85f, MAX_SCALE)
        offset = limit(at - (at - offset) * (wanted / scale) + pan, wanted)
        scale = wanted
    }

    fun release(velocity: Velocity) {
        if (scale < 1.05f) return reset()
        job = scope.launch {
            var last = Offset.Zero
            AnimationState(Offset.VectorConverter, Offset.Zero, Offset(velocity.x, velocity.y))
                .animateDecay(exponentialDecay(frictionMultiplier = 1.6f)) {
                    offset = limit(offset + value - last, scale)
                    last = value
                }
        }
    }

    /** Doppeltipp: heran an die getippte Stelle oder zurück zum ganzen Bild. */
    fun toggle(at: Offset) {
        if (isZoomed) return reset()
        val wanted = max(2f, stage.width / card.width.coerceAtLeast(1).toFloat() * 1.15f)
        animateTo(wanted, limit(at - (at - offset) * (wanted / scale), wanted))
    }

    fun reset() {
        if (scale != 1f || offset != Offset.Zero) animateTo(1f, Offset.Zero)
    }

    private fun animateTo(wantedScale: Float, wantedOffset: Offset) {
        stop()
        val startScale = scale
        val startOffset = offset
        job = scope.launch {
            // Ohne Nachschwingen: Beim Vergrößern würde ein Überschießen den Rand hervorblitzen lassen.
            animate(0f, 1f, 0f, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)) { t, _ ->
                scale = startScale + (wantedScale - startScale) * t
                offset = startOffset + (wantedOffset - startOffset) * t
            }
        }
    }

    private fun limit(offset: Offset, scale: Float): Offset {
        val roomX = max(0f, (card.width * scale - stage.width) / 2)
        val roomY = max(0f, (card.height * scale - stage.height) / 2)
        return Offset(offset.x.coerceIn(-roomX, roomX), offset.y.coerceIn(-roomY, roomY))
    }

    private companion object {
        const val MAX_SCALE = 6f
    }
}

private enum class Gesture { UNDECIDED, SWIPE, PULL, ZOOM, OTHER }

/** So breit sind die Ränder links und rechts, an denen ein einzelner Tipp blättert. */
private const val EDGE = 0.3f

private suspend fun PointerInputScope.detectCardGestures(stack: StackState, scope: CoroutineScope) {
    var lastTapAt = 0L
    var lastTap = Offset.Zero
    var waitingTap: Job? = null
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        // Ein zweiter Tipp macht aus dem ersten einen Doppeltipp, dann wird nicht geblättert.
        val hadWaitingTap = waitingTap?.isActive == true
        waitingTap?.cancel()
        val tracker = VelocityTracker().apply { addPointerInputChange(down) }
        val middle = size.center.toOffset()
        val zoom = stack.zoom
        zoom?.stop()
        var gesture = Gesture.UNDECIDED
        var path = Offset.Zero
        while (true) {
            val event = awaitPointerEvent()
            val first = event.changes.first()
            tracker.addPointerInputChange(first)
            if (event.changes.none { it.pressed }) {
                if (gesture == Gesture.UNDECIDED && !first.isConsumed && first.uptimeMillis - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis) {
                    val isDouble = (hadWaitingTap || first.uptimeMillis - lastTapAt < viewConfiguration.doubleTapTimeoutMillis + 60) &&
                        (first.position - lastTap).getDistance() < viewConfiguration.touchSlop * 6
                    if (isDouble) zoom?.toggle(first.position - middle)
                    lastTapAt = if (isDouble) 0 else first.uptimeMillis
                    lastTap = first.position
                    val side = first.position.x / size.width
                    if (!isDouble && zoom?.isZoomed != true && (side < EDGE || side > 1 - EDGE)) waitingTap = scope.launch {
                        delay(viewConfiguration.doubleTapTimeoutMillis)
                        stack.page(isForward = side > 0.5f)
                    }
                }
                break
            }
            val pan = event.calculatePan()
            path += pan
            val fingers = event.changes.count { it.pressed }
            if (fingers > 1 && gesture != Gesture.ZOOM) {
                // Zwei Finger setzen selten gleichzeitig auf; der erste ist oft schon ein Stück gerutscht.
                if (gesture == Gesture.SWIPE || gesture == Gesture.PULL) stack.cancelDrag()
                gesture = Gesture.ZOOM
            } else if (gesture == Gesture.UNDECIDED) {
                gesture = when {
                    path.getDistance() < viewConfiguration.touchSlop -> Gesture.UNDECIDED
                    zoom?.isZoomed == true -> Gesture.ZOOM
                    abs(path.x) > abs(path.y) -> Gesture.SWIPE
                    path.y > 0 -> Gesture.PULL
                    else -> Gesture.OTHER
                }
            }
            when (gesture) {
                Gesture.SWIPE -> stack.dragBy(pan.x)
                Gesture.PULL -> stack.pullBy(pan.y)
                Gesture.ZOOM -> zoom?.transform(event.calculateCentroid(useCurrent = false) - middle, pan, event.calculateZoom())
                else -> Unit
            }
            if (gesture != Gesture.UNDECIDED && gesture != Gesture.OTHER) event.changes.forEach { it.consume() }
        }
        when (gesture) {
            Gesture.SWIPE -> stack.release(tracker.calculateVelocity().x)
            Gesture.PULL -> stack.releasePull(tracker.calculateVelocity().y)
            Gesture.ZOOM -> zoom?.release(tracker.calculateVelocity())
            else -> Unit
        }
    }
}
