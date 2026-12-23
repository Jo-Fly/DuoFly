package io.github.jofly.duofly.ui.learn

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.jofly.duofly.background.SortService
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.data.Shot
import io.github.jofly.duofly.files.SortProgress
import io.github.jofly.duofly.learn.LearnView
import io.github.jofly.duofly.learn.Page
import io.github.jofly.duofly.ui.EmptyPage
import io.github.jofly.duofly.ui.IconAction
import io.github.jofly.duofly.ui.Icons
import io.github.jofly.duofly.ui.LanguageBadge
import io.github.jofly.duofly.ui.LanguageSheet
import io.github.jofly.duofly.ui.ShotActions
import io.github.jofly.duofly.ui.grouped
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
    val help: () -> Unit,
)

/** Schlüssel der Schlusskarte, wenn der Fragentopf leer ist; echte Bilder haben größere. */
private const val END = -1L

@Composable
fun LearnScreen(model: LearnViewModel, actions: ShotActions, links: LearnLinks) {
    val state by model.state.collectAsStateWithLifecycle()
    val progress by model.progress.collectAsStateWithLifecycle()
    val inbox by model.inbox.collectAsStateWithLifecycle()
    var showsLearnRoll by remember { mutableStateOf(false) }
    var isChoosingLanguage by remember { mutableStateOf(false) }

    val view = (state as? LearnState.Ready)?.view
    val hasImages = view != null && view.counts.total > 0
    val current = view?.current

    val counts: @Composable () -> Unit = {
        if (view != null && hasImages) CountsButton(view.counts, { showsLearnRoll = true })
    }
    val bar: @Composable (Boolean) -> Unit = { isRoomy ->
        LearnBar(model, view, inbox, actions, links, isRoomy, onMove = { isChoosingLanguage = true })
    }
    val stage: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier) {
            when {
                state == LearnState.Loading -> Unit
                view != null && hasImages -> Stack(view, model, actions, links)
                else -> NothingYet(view?.language, progress, inbox, model::searchAgain, links)
            }
        }
    }
    val sorting: @Composable () -> Unit = {
        (progress as? SortProgress.Counted)?.takeIf { it.total > 3 && hasImages }?.let { SortStrip(it, links.settings) }
    }
    val panel: @Composable (Modifier) -> Unit = { modifier ->
        if (hasImages) RatingBar(
            last = current?.item?.quiz?.rating,
            isEnabled = current != null,
            onRate = { rating -> current?.let { model.rate(rating, it.key) } },
            modifier = modifier,
        ) { Scale(current, links.help) }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        BoxWithConstraints(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
            val maxWidthHere = maxWidth
            val sideWidth = maxWidth * 0.46f
            if (maxWidth > maxHeight) {
                Row {
                    stage(Modifier.weight(1f).fillMaxHeight())
                    Column(Modifier.width(sideWidth).fillMaxHeight().padding(end = 8.dp)) {
                        bar(sideWidth >= 300.dp)
                        Box(Modifier.align(Alignment.CenterHorizontally)) { counts() }
                        sorting()
                        Spacer(Modifier.weight(1f))
                        panel(Modifier.padding(16.dp))
                    }
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    bar(maxWidthHere >= 340.dp)
                    counts()
                    sorting()
                    stage(Modifier.weight(1f).fillMaxWidth())
                    panel(Modifier.widthIn(max = 600.dp).padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp))
                }
            }
        }
    }

    if (showsLearnRoll && view != null) {
        LearnRollSheet(view, model, onHelp = links.help) { showsLearnRoll = false }
    }
    if (isChoosingLanguage && current != null) {
        val title = if (current.isGroup) "Wohin gehört die Gruppe?" else "Wohin gehört das Bild?"
        LanguageSheet(title, except = current.shot.language, { actions.moveTo(listOf(current.shot.id), it) }) {
            isChoosingLanguage = false
        }
    }
}

@Composable
private fun LearnBar(
    model: LearnViewModel,
    view: LearnView?,
    inbox: Int,
    actions: ShotActions,
    links: LearnLinks,
    isRoomy: Boolean,
    onMove: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(64.dp).padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            if (view != null) LanguagePill(view.language, model::counts, model::switchTo)
        }
        IconAction(Icons.Search, "Suchen", links.search, isEnabled = view != null)
        if (isRoomy) IconAction(Icons.Grid, "Alle Bilder", links.shots, isEnabled = view != null)
        val page = view?.current
        val previous = view?.previous
        val forLearning = if (page == null) null else MenuGroup(
            "Nur Lernstand, Bild bleibt",
            listOfNotNull(
                MenuEntry(Icons.OffRoll, "Von der Lernrolle werfen") { actions.throwOffLearnRoll(page.key) },
                if (page.item.quiz.rating != null) MenuEntry(Icons.Undo, "Bewertung löschen") { actions.resetRating(page.item) } else null,
                if (previous != null && previous.item.id != page.item.id && !page.isGroup) {
                    MenuEntry(Icons.Group, "Mit vorigem Bild gruppieren") { actions.group(listOf(previous.shot.id, page.shot.id)) }
                } else null,
                if (page.isGroup) MenuEntry(Icons.Group, "Aus der Gruppe lösen") { actions.ungroup(page.shot.id) } else null,
                MenuEntry(Icons.Note, "Text und Notiz") { links.shot(page.shot.id) },
            ),
        )
        val forFile = if (page == null) null else MenuGroup(
            "Ändert die Bilddatei",
            listOf(
                MenuEntry(Icons.Edit, "Bild bearbeiten") { links.edit(page.shot.id) },
                MenuEntry(Icons.Languages, "Andere Sprache", onClick = onMove),
                MenuEntry(Icons.Trash, "Löschen …") { actions.trash(listOf(page.shot.id)) },
            ),
            changesFiles = true,
        )
        val general = MenuGroup(
            "Sammlung",
            listOfNotNull(
                // Auf schmalen Handys bliebe oben sonst kaum Platz für die Sprache.
                if (isRoomy || view == null) null else MenuEntry(Icons.Grid, "Alle Bilder", onClick = links.shots),
                MenuEntry(Icons.Inbox, "Eingang", count = inbox, onClick = links.inbox),
                MenuEntry(Icons.Copies, "Doppelte Bilder", onClick = links.duplicates),
                MenuEntry(Icons.Restore, "Papierkorb", onClick = links.trash),
                MenuEntry(Icons.Settings, "Einstellungen", onClick = links.settings),
                MenuEntry(Icons.Help, "Hilfe", onClick = links.help),
            ),
        )
        MoreMenu(listOfNotNull(forLearning, forFile, general), hasNews = inbox > 0)
    }
}

// --- Bilder ---

@Composable
private fun Stack(view: LearnView, model: LearnViewModel, actions: ShotActions, links: LearnLinks) {
    val pages = remember(view) { listOfNotNull(view.previous, view.current, view.next).associateBy { it.key } }
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(view.current)
    val throwOff: suspend () -> Boolean = {
        current?.let { actions.throwOffLearnRoll(it.key) }
        true
    }
    val spoken = remember(model) {
        listOf(
            CustomAccessibilityAction("Nächstes Bild") { scope.launch { model.next() }; true },
            CustomAccessibilityAction("Vorheriges Bild") { scope.launch { model.previous() }; true },
            CustomAccessibilityAction("Von der Lernrolle werfen") { scope.launch { throwOff() }; true },
        )
    }
    var pull by remember { mutableFloatStateOf(0f) }
    Box(Modifier.fillMaxSize()) {
        CardStack(
            previousKey = view.previous?.key,
            currentKey = view.current?.key ?: END,
            nextKey = if (view.current == null) null else view.next?.key ?: END,
            next = model::next,
            previous = model::previous,
            modifier = Modifier.fillMaxSize(),
            onThrow = if (view.current == null) null else throwOff,
            onPull = { pull = it },
        ) { key, isCurrent, isZoomed, modifier ->
            val page = pages[key]
            if (key == END) {
                EndCard(view, model, links, modifier.readAloudIf(isCurrent))
            } else if (page != null) {
                ShotCard(page, isCurrent, spoken, showsNote = !isZoomed, onNote = { links.shot(page.shot.id) }, modifier)
            }
        }
        ThrowHint(view.current?.isGroup == true, Modifier.align(Alignment.TopCenter)) { pull }
    }
}

/** Erscheint, während man die Karte nach unten zieht, und sagt, was beim Loslassen passiert. */
@Composable
private fun ThrowHint(isGroup: Boolean, modifier: Modifier, pull: () -> Float) {
    val isReady by remember { derivedStateOf { pull() >= 1f } }
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier.padding(top = 20.dp).graphicsLayer { alpha = (pull() * 1.5f).coerceIn(0f, 1f) }.clearAndSetSemantics { },
        shape = CircleShape,
        color = if (isReady) colors.tertiary else colors.tertiaryContainer,
    ) {
        Row(
            Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
        ) {
            Icon(Icons.OffRoll, contentDescription = null, Modifier.size(20.dp))
            Column {
                Text(
                    if (isReady) "Loslassen: runter von der Lernrolle" else "Weiter ziehen: von der Lernrolle werfen",
                    style = MaterialTheme.typography.labelLargeEmphasized,
                )
                Text(
                    if (isGroup) "Die Gruppe bleibt im Fragentopf, alle Dateien bleiben" else "Bleibt im Fragentopf, die Datei bleibt",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

/** Die Karten darunter und daneben soll der Screenreader nicht vorlesen. */
private fun Modifier.readAloudIf(isCurrent: Boolean) = if (isCurrent) this else clearAndSetSemantics { }

private val cardShape = RoundedCornerShape(24.dp)
private val stagePadding = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)

/** Rahmen und Band einer Gruppe liegen um das Bild herum, damit sie nichts davon verdecken. */
private val FRAME = 5.dp
private val BAND = 40.dp
private val framedShape = RoundedCornerShape(19.dp)

/** So groß wie möglich, dabei behält das Bild sein Seitenverhältnis. */
private fun Modifier.cardSize(ratio: Float, isFramed: Boolean) = layout { measurable, constraints ->
    val extraWidth = if (isFramed) (FRAME * 2).roundToPx() else 0
    val extraHeight = if (isFramed) (FRAME + BAND).roundToPx() else 0
    val width = minOf((constraints.maxWidth - extraWidth).toFloat(), (constraints.maxHeight - extraHeight) * ratio).coerceAtLeast(1f)
    val card = measurable.measure(Constraints.fixed(width.toInt() + extraWidth, (width / ratio).toInt() + extraHeight))
    layout(card.width, card.height) { card.place(0, 0) }
}

@Composable
private fun ShotCard(
    page: Page,
    isCurrent: Boolean,
    spoken: List<CustomAccessibilityAction>,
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
            .cardSize(ratio, isFramed = page.isGroup)
            .shadow(if (isCurrent) 6.dp else 2.dp, cardShape)
            .clip(cardShape)
            .background(if (page.isGroup) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceContainerHighest)
            .readAloudIf(isCurrent),
    ) {
        AsyncImage(
            model = rememberImage(shot),
            contentDescription = shot.text?.replace("\n", " ")?.ifEmpty { null } ?: shot.fileName,
            modifier = Modifier.fillMaxSize()
                .then(if (page.isGroup) Modifier.padding(start = FRAME, end = FRAME, top = BAND, bottom = FRAME).clip(framedShape) else Modifier)
                .semantics { customActions = spoken },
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
        if (page.isGroup) GroupBand(page.picture, page.pictures, Modifier.align(Alignment.TopCenter))
        if (shot.note.isNotEmpty() && showsNote) NoteBubble(shot.note, onNote, Modifier.align(Alignment.BottomCenter))
    }
}

/** Farbiges Band über dem Bild einer Gruppe: das wievielte von wie vielen. */
@Composable
private fun GroupBand(picture: Int, pictures: Int, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier.fillMaxWidth().height(BAND).padding(horizontal = 18.dp),
        Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        Text(
            "Gruppe · Bild ${picture + 1} von $pictures",
            color = colors.onTertiary, style = MaterialTheme.typography.labelMediumEmphasized, maxLines = 1,
        )
        if (pictures <= 12) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
            for (i in 0 until pictures) Box(
                Modifier.weight(1f).height(4.dp)
                    .background(colors.onTertiary.copy(alpha = if (i <= picture) 1f else 0.35f), CircleShape),
            )
        }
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

/** Zu sehen, wenn der Fragentopf leer ist. */
@Composable
private fun EndCard(view: LearnView, model: LearnViewModel, links: LearnLinks, modifier: Modifier) {
    Surface(
        Modifier.then(stagePadding).then(modifier).aspectRatio(0.56f),
        shape = cardShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        shadowElevation = 4.dp,
    ) {
        EmptyPage(
            title = "Herzlichen Glückwunsch!",
            text = "Der Fragentopf ist leer: Du hast in ${view.language.label} alles fertig " +
                "(${view.counts.total.grouped()} ${if (view.counts.total == 1) "Karte" else "Karten"}).",
            modifier = Modifier.fillMaxSize(),
            picture = { LanguageBadge(view.language, 88.dp) },
        ) {
            Button(model::startAgain, shapes = ButtonDefaults.shapes()) { Text("Von vorn beginnen") }
            FilledTonalButton(links.shots, shapes = ButtonDefaults.shapes()) { Text("Karte aussuchen") }
        }
    }
}

/** Zeile über der Bewertungsleiste, solange niemand sie berührt; Antippen erklärt die Stufen. */
@Composable
private fun Scale(page: Page?, onHelp: () -> Unit) {
    val rating = page?.item?.quiz?.rating
    val style = MaterialTheme.typography.labelMedium
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().clip(CircleShape).clickable(onClickLabel = "Bewertung erklären", role = Role.Button, onClick = onHelp)
            .heightIn(min = 32.dp).padding(horizontal = 4.dp),
        Arrangement.SpaceBetween, Alignment.CenterVertically,
    ) {
        Text("gar nicht", style = style, color = color)
        Row(Modifier.weight(1f).padding(horizontal = 8.dp), Arrangement.Center, Alignment.CenterVertically) {
            Text(
                when {
                    page?.isGroup == true && rating != null -> "Ganze Gruppe, zuletzt $rating"
                    page?.isGroup == true -> "Ganze Gruppe gewusst?"
                    rating != null -> "Zuletzt $rating"
                    else -> "Wie gut gewusst?"
                },
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            )
            Icon(
                Icons.Help, contentDescription = null,
                Modifier.padding(start = 6.dp).size(18.dp), tint = MaterialTheme.colorScheme.primary,
            )
        }
        Text("sehr gut", style = style, color = color)
    }
}

/**
 * Fortschritt, während im Hintergrund einsortiert wird, mit Beschriftung; Antippen führt in die
 * Einstellungen. Die Welle steht still: Bei tausenden Bildern liefe sie sonst stundenlang und kostete mehr
 * Strom als das Einsortieren.
 */
@Composable
private fun SortStrip(progress: SortProgress.Counted, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(12.dp))
            .clickable(onClickLabel = "Einstellungen öffnen", role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp).padding(horizontal = 8.dp, vertical = 4.dp),
        Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Text(
            "${SortService.title(progress)}: ${SortService.describe(progress)}",
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        LinearWavyProgressIndicator(
            progress = { progress.done / progress.total.coerceAtLeast(1).toFloat() },
            modifier = Modifier.fillMaxWidth().clearAndSetSemantics { },
            waveSpeed = 0.dp,
        )
    }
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
