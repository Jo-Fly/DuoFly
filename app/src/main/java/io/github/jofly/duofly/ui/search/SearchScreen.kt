package io.github.jofly.duofly.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.search.Hits
import io.github.jofly.duofly.search.Question
import io.github.jofly.duofly.search.SearchQuery
import io.github.jofly.duofly.search.ownName
import io.github.jofly.duofly.ui.EmptyPage
import io.github.jofly.duofly.ui.Icons
import io.github.jofly.duofly.ui.LanguageBadge
import io.github.jofly.duofly.ui.grouped
import io.github.jofly.duofly.ui.images
import io.github.jofly.duofly.ui.rememberThumbnail
import io.github.jofly.duofly.ui.shots.RatingMark
import kotlinx.coroutines.delay

/** Findet eine Frage nach Wörtern aus dem Bild, in allen Sprachen oder nur in einer. */
@Composable
fun SearchScreen(model: SearchViewModel, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val unread by model.unread.collectAsStateWithLifecycle()
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        val insets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
        Box(Modifier.windowInsetsPadding(insets), Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 720.dp).imePadding()) {
                SearchField(model.text, "Wörter aus der Frage", "Zurück", { model.text = it }, onBack)
                val now = state
                if (now == null) Loading() else {
                    if (now.languages.size > 1) LanguageChips(now, model.only) { model.only = it }
                    Results(now, unread, onEverywhere = { model.only = null }, onOpen)
                }
            }
        }
    }
}

/** Meist sind die Fragen sofort da; nur wenn es dauert, zeigt sich, dass etwas passiert. */
@Composable
private fun Loading() {
    val isSlow by produceState(false) {
        delay(500)
        value = true
    }
    if (isSlow) Box(Modifier.fillMaxSize(), Alignment.Center) { LoadingIndicator(Modifier.size(72.dp)) }
}

@Composable
private fun LanguageChips(state: SearchState, chosen: Language?, onChoose: (Language?) -> Unit) {
    // Trefferzahlen gibt es erst, wenn man etwas sucht.
    fun label(name: String, count: Int) = if (state.query.isEmpty) name else "$name ${count.grouped()}"
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(chosen == null, { onChoose(null) }, { Text(label("Alle Sprachen", state.hits.total)) })
        for (language in state.languages) FilterChip(
            selected = language == chosen,
            onClick = { onChoose(language.takeIf { it != chosen }) },
            label = { Text(label(language.label, state.hits.counts[language] ?: 0)) },
            leadingIcon = { LanguageBadge(language, FilterChipDefaults.IconSize) },
        )
    }
}

@Composable
private fun Results(state: SearchState, unread: Int, onEverywhere: () -> Unit, onOpen: (Long) -> Unit) {
    val hits = state.hits
    val page = Modifier.fillMaxSize()
    // In der gewählten Sprache steht es nicht, in einer anderen schon.
    val elsewhere = if (hits.isExact) 0 else hits.total
    val everywhere: @Composable () -> Unit = {
        if (state.only != null) FilledTonalButton(onEverywhere, shapes = ButtonDefaults.shapes()) {
            Text(if (elsewhere > 0) "In allen Sprachen: ${images(elsewhere)}" else "In allen Sprachen suchen")
        }
    }
    when {
        state.query.isEmpty -> EmptyPage(
            "Welche Frage suchst du?",
            "Ein paar Wörter genügen, aus dem Satz, der Übersetzung oder deiner Notiz.\n\n" +
                "Akzente und Großschreibung sind egal, und „spasibo“ findet auch „спасибо“.",
            page,
        )
        hits.questions.isEmpty() -> EmptyPage(
            "Nichts gefunden",
            (if (state.query.isSingleWord) "Dieses Wort steht" else "Diese Wörter stehen") + " in keinem Bild" +
                (state.only?.let { " in ${it.label}" } ?: "") + "." +
                (if (state.query.isSingleWord) "" else " Versuch es mit weniger Wörtern.") +
                if (unread > 0) "\n\n" + unreadHint(unread) else "",
            page,
        ) { everywhere() }
        else -> ResultList(state, unread, everywhere, onOpen)
    }
}

private fun unreadHint(count: Int) =
    if (count == 1) "Ein Bild wird gerade noch gelesen." else "${images(count)} werden noch gelesen. Danach findest du sie auch."

@Composable
private fun ResultList(state: SearchState, unread: Int, everywhere: @Composable () -> Unit, onOpen: (Long) -> Unit) {
    val hits = state.hits
    val list = rememberLazyListState()
    val keyboard = LocalSoftwareKeyboardController.current
    // Neue Suche, neue Liste: oben anfangen. Kommt man vom Bild zurück, bleibt die Stelle.
    val request = "${state.only?.code} ${state.text}"
    var shown by rememberSaveable { mutableStateOf(request) }
    SideEffect {
        if (shown != request) {
            shown = request
            list.requestScrollToItem(0)
        }
    }
    LaunchedEffect(list.isScrollInProgress) { if (list.isScrollInProgress) keyboard?.hide() }

    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(
        Modifier.fillMaxSize(),
        list,
        PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 16.dp + bottom),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (!hits.isExact) item("Hinweis") {
            Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
                Text(
                    "So steht das in keinem Bild" + (state.only?.let { " in ${it.label}" } ?: "") + ". Am ähnlichsten:",
                    style = MaterialTheme.typography.bodyLarge,
                )
                everywhere()
            }
        }
        itemsIndexed(hits.questions, key = { _, it -> it.shot.id }, contentType = { i, _ -> i == 0 }) { index, question ->
            val lines = rememberLines(question, state.query, hits.isExact)
            val showsLanguage = state.only == null
            if (index == 0 && hits.isExact) BestHit(question, lines, showsLanguage) { onOpen(question.shot.id) }
            else Hit(question, lines, showsLanguage, shapeOf(index, hits)) { onOpen(question.shot.id) }
        }
        if (unread > 0) item("Rest") {
            Text(
                unreadHint(unread), Modifier.padding(8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** Die Liste unter dem besten Treffer ist ein zusammenhängender Block mit großen Ecken außen. */
private fun shapeOf(index: Int, hits: Hits): Shape {
    val first = if (hits.isExact) 1 else 0
    val top = if (index == first) 20.dp else 6.dp
    val bottom = if (index == hits.questions.lastIndex) 20.dp else 6.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}

// --- Treffer ---

/** Was von einer Frage zu lesen ist, die gesuchten Wörter hervorgehoben. */
private class Lines(val sentence: AnnotatedString, val meaning: AnnotatedString?, val note: AnnotatedString?)

@Composable
private fun rememberLines(question: Question, query: SearchQuery, isExact: Boolean): Lines {
    val colors = MaterialTheme.colorScheme
    return remember(question.shot, query, isExact, colors) {
        val marker = SpanStyle(color = colors.onTertiaryContainer, background = colors.tertiaryContainer)
        val shot = question.shot
        fun mark(text: String): Pair<AnnotatedString, Boolean> {
            val places = query.marks(text, question.language, isExact)
            val marked = buildAnnotatedString {
                append(text)
                for (place in places) addStyle(marker, place.first, place.last + 1)
            }
            return marked to places.isNotEmpty()
        }
        val lines = shot.text.orEmpty().lines().filter { it.isNotBlank() }.map(::mark)
        // Ab der dritten Zeile steht nur Beiwerk; es lohnt den Platz, wenn das Gesuchte darin vorkommt.
        val more = lines.drop(1).filterIndexed { i, (_, isFound) -> i == 0 || isFound }.map { it.first }
        val extras = listOfNotNull(shot.note.ifEmpty { null }, shot.ownName).map(::mark)
        Lines(
            sentence = lines.firstOrNull()?.first ?: AnnotatedString(shot.path.substringAfterLast('/')),
            meaning = more.takeIf { it.isNotEmpty() }?.join(),
            note = extras.filter { it.second }.map { it.first }.takeIf { it.isNotEmpty() }?.join(),
        )
    }
}

private fun List<AnnotatedString>.join() = buildAnnotatedString {
    forEachIndexed { i, line ->
        if (i > 0) append('\n')
        append(line)
    }
}

/** Der beste Treffer: größer, damit man die Frage am Bild wiedererkennt. */
@Composable
private fun BestHit(question: Question, lines: Lines, showsLanguage: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(Modifier.padding(12.dp), Arrangement.spacedBy(16.dp)) {
            Thumbnail(question, 124.dp, 200.dp, RoundedCornerShape(18.dp))
            Column(Modifier.weight(1f).padding(vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
                Origin(question, showsLanguage)
                Words(lines, MaterialTheme.typography.titleLargeEmphasized, MaterialTheme.typography.bodyLarge, maxLines = 5)
            }
        }
    }
}

@Composable
private fun Hit(question: Question, lines: Lines, showsLanguage: Boolean, shape: Shape, onClick: () -> Unit) {
    Surface(onClick, Modifier.fillMaxWidth(), shape = shape, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.padding(8.dp), Arrangement.spacedBy(12.dp)) {
            Thumbnail(question, 72.dp, 88.dp, RoundedCornerShape(12.dp))
            Column(Modifier.weight(1f).padding(vertical = 2.dp), Arrangement.spacedBy(4.dp)) {
                Origin(question, showsLanguage)
                Words(lines, MaterialTheme.typography.titleSmallEmphasized, MaterialTheme.typography.bodyMedium, maxLines = 3)
            }
        }
    }
}

@Composable
private fun Thumbnail(question: Question, width: Dp, height: Dp, shape: Shape) {
    Box(Modifier.size(width, height).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        AsyncImage(
            model = rememberThumbnail(question.shot),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            // Oben stehen nur Uhrzeit und Fortschritt, der Satz etwas darunter.
            alignment = BiasAlignment(0f, -0.45f),
            contentScale = ContentScale.Crop,
        )
        question.shot.rating?.let { RatingMark(it, Modifier.align(Alignment.BottomStart)) }
    }
}

/** Sprache und Bildnummer. */
@Composable
private fun Origin(question: Question, showsLanguage: Boolean) {
    Row(Modifier.height(24.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        if (showsLanguage) LanguageBadge(question.language, 24.dp)
        Text(
            (if (showsLanguage) "${question.language.label} · " else "") + "Bild ${question.rank.grouped()}",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun Words(lines: Lines, sentence: TextStyle, meaning: TextStyle, maxLines: Int) {
    Text(lines.sentence, maxLines = maxLines, overflow = TextOverflow.Ellipsis, style = sentence)
    if (lines.meaning != null) Text(
        lines.meaning, color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = maxLines, overflow = TextOverflow.Ellipsis, style = meaning,
    )
    if (lines.note != null) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Note, contentDescription = "Notiz", Modifier.size(18.dp))
        Text(lines.note, maxLines = maxLines, overflow = TextOverflow.Ellipsis, style = meaning)
    }
}
