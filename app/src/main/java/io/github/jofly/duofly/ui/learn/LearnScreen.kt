package io.github.jofly.duofly.ui.learn

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.jofly.duofly.background.SortService
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.data.LearnMode
import io.github.jofly.duofly.data.Shot
import io.github.jofly.duofly.files.SortProgress
import io.github.jofly.duofly.learn.Advance
import io.github.jofly.duofly.learn.LearnView
import io.github.jofly.duofly.learn.Memory
import io.github.jofly.duofly.learn.Page
import io.github.jofly.duofly.learn.Scheduler
import io.github.jofly.duofly.ui.EmptyPage
import io.github.jofly.duofly.ui.IconAction
import io.github.jofly.duofly.ui.Icons
import io.github.jofly.duofly.ui.LanguageBadge
import io.github.jofly.duofly.ui.LanguageSheet
import io.github.jofly.duofly.ui.ShotActions
import io.github.jofly.duofly.ui.images
import io.github.jofly.duofly.ui.rememberImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Wohin man vom Lernbildschirm aus kommt. */
class LearnLinks(
    val shots: () -> Unit,
    val search: () -> Unit,
    val shot: (Long) -> Unit,
    val edit: (Long) -> Unit,
    val inbox: () -> Unit,
    val duplicates: () -> Unit,
    val trash: () -> Unit,
    val settings: () -> Unit,
)

/** Schlüssel der Schlusskarte hinter dem letzten Bild; echte Bilder zählen ab 1. */
private const val END = -1L

@Composable
fun LearnScreen(model: LearnViewModel, actions: ShotActions, links: LearnLinks) {
    val state by model.state.collectAsStateWithLifecycle()
    val progress by model.progress.collectAsStateWithLifecycle()
    val inbox by model.inbox.collectAsStateWithLifecycle()
    var isChoosingPosition by remember { mutableStateOf(false) }
    var isChoosingLanguage by remember { mutableStateOf(false) }

    val ready = state as? LearnState.Ready
    val view = ready?.view
    val shot = view?.shot

    val position: @Composable () -> Unit = {
        if (view != null && view.total > 0) PositionButton(view, { isChoosingPosition = true })
    }
    val bar: @Composable (Boolean, @Composable () -> Unit) -> Unit = { isRoomy, middle ->
        LearnBar(
            model, view, inbox, links, isRoomy, middle,
            onMove = { isChoosingLanguage = true },
            onTrash = { shot?.let { actions.trash(listOf(it.id)) } },
        )
    }
    val stage: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier) {
            when (val now = state) {
                LearnState.Loading -> Unit
                LearnState.NoLanguage -> NothingYet(null, progress, inbox, model::searchAgain, links)
                is LearnState.Ready ->
                    if (now.view.total == 0) NothingYet(now.view.language, progress, inbox, model::searchAgain, links)
                    else Stack(now, model, links)
            }
            (progress as? SortProgress.Counted)?.takeIf { it.total > 3 && ready != null }?.let { SortStrip(it) }
        }
    }
    val panel: @Composable (Modifier) -> Unit = { modifier ->
        if (ready != null && ready.view.total > 0) RatingBar(
            last = shot?.memory?.rating,
            isEnabled = ready.end == null && shot != null,
            preview = model::preview,
            onRate = { rating -> ready.view.current?.let { model.rate(rating, it.key) } },
            modifier = modifier,
        ) { Scale(ready.view.current) }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        BoxWithConstraints(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
            val maxWidthHere = maxWidth
            val sideWidth = maxWidth * 0.46f
            if (maxWidth > maxHeight) {
                Row {
                    stage(Modifier.weight(1f).fillMaxHeight())
                    Column(Modifier.width(sideWidth).fillMaxHeight().padding(end = 8.dp)) {
                        // Hier ist es schmal, aber hoch: Die Bildnummer bekommt ihre eigene Zeile.
                        bar(sideWidth >= 300.dp) {}
                        Row(Modifier.align(Alignment.End).padding(end = 16.dp)) { position() }
                        Spacer(Modifier.weight(1f))
                        panel(Modifier.padding(16.dp))
                    }
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    bar(maxWidthHere >= 400.dp, position)
                    stage(Modifier.weight(1f).fillMaxWidth())
                    panel(Modifier.widthIn(max = 600.dp).padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp))
                }
            }
        }
    }

    if (isChoosingPosition && view != null) {
        PositionSheet(view, model::jumpToRank, model::setMode) { isChoosingPosition = false }
    }
    if (isChoosingLanguage && shot != null) {
        LanguageSheet("Wohin gehört das Bild?", except = shot.language, { actions.moveTo(listOf(shot.id), it) }) {
            isChoosingLanguage = false
        }
    }
}

@Composable
private fun LearnBar(
    model: LearnViewModel,
    view: LearnView?,
    inbox: Int,
    links: LearnLinks,
    isRoomy: Boolean,
    middle: @Composable () -> Unit,
    onMove: () -> Unit,
    onTrash: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(64.dp).padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            if (view != null) LanguagePill(view.language, model::counts, model::switchTo)
        }
        middle()
        IconAction(Icons.Search, "Suchen", links.search, isEnabled = view != null)
        if (isRoomy) IconAction(Icons.Grid, "Alle Bilder", links.shots, isEnabled = view != null)
        val shot = view?.shot
        val forImage = if (shot == null) null else "Dieses Bild" to listOf(
            MenuEntry(Icons.Edit, "Bearbeiten") { links.edit(shot.id) },
            MenuEntry(Icons.Note, "Text und Notiz") { links.shot(shot.id) },
            MenuEntry(Icons.Languages, "Andere Sprache", onClick = onMove),
            MenuEntry(Icons.Trash, "In den Papierkorb", onClick = onTrash),
        )
        val general = "Sammlung" to listOfNotNull(
            // Auf schmalen Handys bliebe oben sonst kaum Platz für die Sprache.
            if (isRoomy || view == null) null else MenuEntry(Icons.Grid, "Alle Bilder", onClick = links.shots),
            MenuEntry(Icons.Inbox, "Eingang", count = inbox, onClick = links.inbox),
            MenuEntry(Icons.Copies, "Doppelte Bilder", onClick = links.duplicates),
            MenuEntry(Icons.Restore, "Papierkorb", onClick = links.trash),
            MenuEntry(Icons.Settings, "Einstellungen", onClick = links.settings),
        )
        MoreMenu(listOfNotNull(forImage, general), hasNews = inbox > 0)
    }
}

// --- Bilder ---

@Composable
private fun Stack(ready: LearnState.Ready, model: LearnViewModel, links: LearnLinks) {
    val view = ready.view
    val pages = remember(view) { listOfNotNull(view.previous, view.current, view.next).associateBy { it.key } }
    val isAtEnd = ready.end != null
    val scope = rememberCoroutineScope()
    val turning = remember(model) {
        listOf(
            CustomAccessibilityAction("Nächstes Bild") { scope.launch { model.next() }; true },
            CustomAccessibilityAction("Vorheriges Bild") { scope.launch { model.previous() }; true },
        )
    }
    CardStack(
        previousKey = if (isAtEnd) view.current?.key else view.previous?.key,
        currentKey = if (isAtEnd) END else view.current?.key,
        nextKey = if (isAtEnd) view.next?.key else view.next?.key ?: END,
        next = model::next,
        previous = model::previous,
        modifier = Modifier.fillMaxSize(),
    ) { key, isCurrent, isZoomed, modifier ->
        val page = pages[key]
        if (key == END) {
            EndCard(ready, model, links, modifier.readAloudIf(isCurrent))
        } else if (page != null) {
            ShotCard(page, isCurrent, turning, showsNote = !isZoomed, onNote = { links.shot(page.shot.id) }, modifier)
        }
    }
}

/** Die Karten darunter und daneben soll der Screenreader nicht vorlesen. */
private fun Modifier.readAloudIf(isCurrent: Boolean) = if (isCurrent) this else clearAndSetSemantics { }

private val cardShape = RoundedCornerShape(24.dp)
private val stagePadding = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)

@Composable
private fun ShotCard(
    page: Page,
    isCurrent: Boolean,
    turning: List<CustomAccessibilityAction>,
    showsNote: Boolean,
    onNote: () -> Unit,
    modifier: Modifier,
) {
    val shot = page.shot
    var ratio by remember(shot.path) { mutableFloatStateOf(0.46f) }
    var isBroken by remember(shot.path, shot.sizeBytes) { mutableStateOf(false) }
    Box(
        Modifier
            .then(stagePadding)
            .then(modifier)
            .aspectRatio(ratio)
            .shadow(if (isCurrent) 6.dp else 2.dp, cardShape)
            .clip(cardShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .readAloudIf(isCurrent),
    ) {
        AsyncImage(
            model = rememberImage(shot),
            contentDescription = shot.text?.replace("\n", " ")?.ifEmpty { null } ?: shot.fileName,
            modifier = Modifier.fillMaxSize().semantics { customActions = turning },
            contentScale = ContentScale.Fit,
            onSuccess = { result ->
                val size = result.painter.intrinsicSize
                if (size.isSpecified && size.height > 0) ratio = (size.width / size.height).coerceIn(0.2f, 3f)
            },
            onError = { isBroken = true },
        )
        if (isBroken) Text(
            "${shot.fileName}\nlässt sich nicht öffnen",
            Modifier.align(Alignment.Center).padding(24.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (shot.note.isNotEmpty() && showsNote) NoteBubble(shot.note, onNote, Modifier.align(Alignment.BottomCenter))
    }
}

/** Die eigene Notiz liegt unten auf dem Bild, wo Duolingo nur den Weiter-Knopf hat. */
@Composable
private fun NoteBubble(note: String, onClick: () -> Unit, modifier: Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.padding(10.dp).fillMaxWidth().semantics { contentDescription = "Notiz: $note" },
        shape = RoundedCornerShape(topStart = 6.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 18.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shadowElevation = 3.dp,
    ) {
        Text(
            note,
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Liegt hinter dem letzten Bild der Reihe. */
@Composable
private fun EndCard(ready: LearnState.Ready, model: LearnViewModel, links: LearnLinks, modifier: Modifier) {
    val view = ready.view
    val isWeakMode = view.mode == LearnMode.WEAK
    val returns by produceState<String?>(null, view.shot?.memory, view.language) {
        val now = System.currentTimeMillis()
        value = model.nextDueAt(view.language)?.takeIf { it > now }?.let {
            Scheduler.describeReturn(Memory(rating = 1, stage = 0, dueStep = null, dueAt = it, ratedAt = now), 0, now)
        }
    }
    Surface(
        Modifier.then(stagePadding).then(modifier).aspectRatio(0.56f),
        shape = cardShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        shadowElevation = 4.dp,
    ) {
        EmptyPage(
            title = when {
                isWeakMode -> "Keine schwachen Bilder mehr"
                view.next != null -> "Es geht weiter"
                else -> "Einmal ganz durch"
            },
            text = when {
                isWeakMode -> "Alles, was wacklig war, sitzt jetzt besser. Weiter geht es dort, wo du in der Reihe warst."
                view.next != null -> "Neue Bilder sind dazugekommen."
                returns != null -> "Das war das letzte Bild. Das nächste zum Wiederholen kommt $returns."
                else -> "Das war das letzte Bild in ${view.language.label}."
            },
            modifier = Modifier.fillMaxSize(),
            picture = { LanguageBadge(view.language, 88.dp) },
        ) {
            when {
                isWeakMode -> Button({ model.setMode(LearnMode.ALL) }, shapes = ButtonDefaults.shapes()) { Text("Zurück zur Reihe") }
                view.weak > 0 -> Button({ model.setMode(LearnMode.WEAK) }, shapes = ButtonDefaults.shapes()) {
                    Text("${images(view.weak)} üben")
                }
            }
            if (!isWeakMode) {
                FilledTonalButton({ model.jumpToRank(1) }, shapes = ButtonDefaults.shapes()) { Text("Von vorn beginnen") }
                TextButton(links.shots, shapes = ButtonDefaults.shapes()) { Text("Stelle aussuchen") }
            }
        }
    }
}

/** Zeile über der Bewertungsleiste, solange niemand sie berührt. */
@Composable
private fun Scale(page: Page?) {
    val memory = page?.shot?.memory
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        val style = MaterialTheme.typography.labelMedium
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        Text("gar nicht", style = style, color = color)
        val isReview = page?.isReview == true
        Row(Modifier.weight(1f).padding(horizontal = 10.dp), Arrangement.Center, Alignment.CenterVertically) {
            if (isReview) Icon(
                Icons.Repeat, contentDescription = null,
                Modifier.padding(end = 6.dp).size(16.dp), tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                when {
                    isReview -> "Wiederholung" + memory?.let { ", zuletzt ${it.rating}" }.orEmpty()
                    memory != null -> "bewertet mit ${memory.rating}"
                    else -> "Wie gut gewusst?"
                },
                color = if (isReview) MaterialTheme.colorScheme.primary else color,
                // Bei großer Systemschrift lieber etwas kleiner als abgeschnitten.
                autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = MaterialTheme.typography.labelLarge.fontSize),
                maxLines = 1,
                style = if (isReview) MaterialTheme.typography.labelLarge else style,
            )
        }
        Text("sehr gut", style = style, color = color)
    }
}

/**
 * Schmaler Fortschritt über dem Bild, während im Hintergrund einsortiert wird. Die Welle steht still:
 * Bei tausenden Bildern liefe sie sonst stundenlang und kostete mehr Strom als das Einsortieren.
 */
@Composable
private fun SortStrip(progress: SortProgress.Counted) {
    LinearWavyProgressIndicator(
        progress = { progress.done / progress.total.coerceAtLeast(1).toFloat() },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .semantics { contentDescription = "Einsortiert: ${SortService.describe(progress)}" },
        waveSpeed = 0.dp,
    )
}

// --- Noch keine Bilder ---

@Composable
private fun NothingYet(language: Language?, progress: SortProgress, inbox: Int, onSearch: () -> Unit, links: LearnLinks) {
    // Kurz nach dem Start sucht die App schon, auch wenn es noch nicht gemeldet ist.
    var isSettled by remember { mutableStateOf(false) }
    LaunchedEffect(progress) {
        isSettled = false
        delay(700)
        isSettled = progress == SortProgress.Idle
    }
    val picture: @Composable () -> Unit = {
        if (!isSettled) LoadingIndicator(Modifier.size(96.dp)) else if (language != null) LanguageBadge(language, 96.dp)
    }
    val page = Modifier.fillMaxSize()
    when {
        progress is SortProgress.Counted -> EmptyPage(
            title = "Screenshots werden einsortiert",
            text = SortService.describe(progress) + ".\nDu kannst die App dabei verlassen.",
            modifier = page, picture = picture,
        )
        !isSettled -> EmptyPage("Deine Screenshots werden gesucht", "Einen Moment …", page, picture)
        inbox > 0 -> EmptyPage(
            title = "${images(inbox)} im Eingang",
            text = "Bei ${if (inbox == 1) "diesem Bild" else "diesen Bildern"} ist sich die App nicht sicher. Sag ihr, welche Sprache es ist.",
            modifier = page, picture = picture,
        ) { Button(links.inbox, shapes = ButtonDefaults.shapes()) { Text("Zum Eingang") } }
        language != null -> EmptyPage(
            title = "Noch keine Bilder in ${language.label}",
            text = "Mach in Duolingo Screenshots, sie landen von selbst hier.",
            modifier = page, picture = picture,
        ) { FilledTonalButton(onSearch, shapes = ButtonDefaults.shapes()) { Text("Nochmal suchen") } }
        else -> EmptyPage(
            title = "Noch keine Duolingo-Screenshots",
            text = "DuoFly schaut in die Screenshot-Ordner unter DCIM und Pictures. Liegen deine Bilder woanders, füge den Ordner hinzu.",
            modifier = page, picture = picture,
        ) {
            Button(links.settings, shapes = ButtonDefaults.shapes()) { Text("Ordner hinzufügen") }
            FilledTonalButton(onSearch, shapes = ButtonDefaults.shapes()) { Text("Nochmal suchen") }
        }
    }
}
