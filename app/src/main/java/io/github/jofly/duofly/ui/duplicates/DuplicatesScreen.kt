package io.github.jofly.duofly.ui.duplicates

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import io.github.jofly.duofly.AppContainer
import io.github.jofly.duofly.data.KeptApart
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.data.LanguageCount
import io.github.jofly.duofly.data.Shot
import io.github.jofly.duofly.files.DuplicateFinder
import io.github.jofly.duofly.learn.Scheduler
import io.github.jofly.duofly.ui.ConfirmDialog
import io.github.jofly.duofly.ui.EmptyPage
import io.github.jofly.duofly.ui.IconAction
import io.github.jofly.duofly.ui.Icons
import io.github.jofly.duofly.ui.LanguageBadge
import io.github.jofly.duofly.ui.ShotActions
import io.github.jofly.duofly.ui.grouped
import io.github.jofly.duofly.ui.images
import io.github.jofly.duofly.ui.learn.LanguagePill
import io.github.jofly.duofly.ui.rememberThumbnail
import io.github.jofly.duofly.ui.theme.ratingColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Bilder mit demselben (oder fast demselben) Satz. */
class Duplicates(val shots: List<Shot>, val isExact: Boolean)

class DuplicatesState(val language: Language, val groups: List<Duplicates>) {
    val exact = groups.filter { it.isExact }

    /** So viele Bilder sind genau gleich und könnten weg. */
    val spare = exact.sumOf { it.shots.size - 1 }
}

@OptIn(ExperimentalCoroutinesApi::class)
class DuplicatesViewModel(private val app: AppContainer) : ViewModel() {
    private val shots = app.db.shots()

    val state: StateFlow<DuplicatesState?> = app.learn.view.filterNotNull().map { it.language }.distinctUntilChanged()
        .flatMapLatest { language ->
            combine(shots.observeTexts(language).conflate(), shots.observeKeptApart(), DuplicateFinder::find)
                .distinctUntilChanged()
                .map { groups ->
                    val known = groups.flatMap { it.ids }.chunked(500).flatMap { shots.byIds(it) }.associateBy { it.id }
                    DuplicatesState(
                        language,
                        groups.map { group -> Duplicates(group.ids.mapNotNull(known::get), group.isExact) }
                            .filter { it.shots.size > 1 },
                    )
                }
        }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun counts(): Flow<List<LanguageCount>> =
        shots.observeLanguageCounts(Scheduler.HALF_KNOWN, System.currentTimeMillis())

    fun switchTo(language: Language) {
        viewModelScope.launch { app.learn.switchTo(language) }
    }

    /** Merkt sich, dass diese Bilder trotz ähnlichem Satz alle bleiben sollen. */
    fun keepAll(group: Duplicates) {
        val ids = group.shots.map { it.id }.sorted()
        val pairs = ids.flatMapIndexed { index, first -> ids.drop(index + 1).map { KeptApart(first, it) } }
        app.scope.launch {
            shots.keepApart(pairs)
            app.messages.show("Diese Bilder werden nicht mehr als doppelt gezeigt", "Rückgängig") { shots.joinAgain(pairs) }
        }
    }
}

@Composable
fun DuplicatesScreen(model: DuplicatesViewModel, actions: ShotActions, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    var isCleaning by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconAction(Icons.Back, "Zurück", onBack)
                Box(Modifier.weight(1f)) { state?.let { LanguagePill(it.language, model::counts, model::switchTo) } }
            }
            val now = state
            when {
                now == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { LoadingIndicator(Modifier.size(72.dp)) }
                now.groups.isEmpty() -> EmptyPage(
                    "Nichts doppelt",
                    "In ${now.language.label} kommt kein Satz zweimal vor.",
                    Modifier.fillMaxSize(),
                    picture = { LanguageBadge(now.language, 88.dp) },
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "Kopf") { Summary(now) { isCleaning = true } }
                    items(now.groups, key = { it.shots.first().id }) { group ->
                        Group(group, model, actions, onOpen, Modifier.animateItem())
                    }
                }
            }
        }
    }
    val now = state
    if (isCleaning && now != null) ConfirmDialog(
        title = "${images(now.spare)} aussortieren?",
        text = "Von jedem genau gleichen Satz bleibt das vorderste Bild, mit der letzten Bewertung und allen Notizen. " +
            "Die anderen liegen noch 30 Tage im Papierkorb.",
        confirm = "Aufräumen",
        onConfirm = { actions.keepFirstOfEach(now.exact.map { group -> group.shots.map { it.id } }) },
        onDismiss = { isCleaning = false },
    )
}

@Composable
private fun Summary(state: DuplicatesState, onClean: () -> Unit) {
    val similar = state.groups.size - state.exact.size
    Column(Modifier.padding(bottom = 4.dp), Arrangement.spacedBy(8.dp)) {
        Text("Doppelte Sätze", style = MaterialTheme.typography.headlineMediumEmphasized)
        Text(
            listOfNotNull(
                state.exact.size.takeIf { it > 0 }?.let { "${it.grouped()} genau gleich" },
                similar.takeIf { it > 0 }?.let { "${it.grouped()} fast gleich" },
            ).joinToString(", "),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.spare > 1) Button(onClean, shapes = ButtonDefaults.shapes()) {
            Text("Alle genau gleichen aufräumen (${state.spare.grouped()})")
        }
    }
}

@Composable
private fun Group(
    group: Duplicates,
    model: DuplicatesViewModel,
    actions: ShotActions,
    onOpen: (Long) -> Unit,
    modifier: Modifier,
) {
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(vertical = 16.dp), Arrangement.spacedBy(12.dp)) {
            Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(2.dp)) {
                Text(
                    if (group.isExact) "Genau gleich" else "Fast gleich",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (group.isExact) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                )
                Text(
                    group.shots.first().text?.substringBefore('\n').orEmpty(),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(group.shots, key = { it.id }) { shot ->
                    Candidate(shot, Modifier.width(148.dp), { onOpen(shot.id) }) {
                        actions.keepOnly(shot.id, group.shots.map { it.id } - shot.id)
                    }
                }
            }
            TextButton({ model.keepAll(group) }, shapes = ButtonDefaults.shapes(), modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(if (group.shots.size == 2) "Beide behalten" else "Alle behalten")
            }
        }
    }
}

@Composable
private fun Candidate(shot: Shot, modifier: Modifier, onOpen: () -> Unit, onKeep: () -> Unit) {
    Column(modifier, Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        Box {
            AsyncImage(
                model = rememberThumbnail(shot),
                contentDescription = "Bild ansehen",
                modifier = Modifier.fillMaxWidth().aspectRatio(0.5f).clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest).clickable(onClick = onOpen),
                contentScale = ContentScale.Crop,
            )
            shot.memory?.let { memory ->
                val ratings = MaterialTheme.ratingColors
                Surface(
                    Modifier.align(Alignment.BottomStart).padding(8.dp).size(28.dp),
                    shape = CircleShape, color = ratings.vivid(memory.rating), contentColor = ratings.onVivid,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("${memory.rating}", style = MaterialTheme.typography.labelMediumEmphasized)
                    }
                }
            }
        }
        FilledTonalButton(onKeep, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) { Text("Dieses behalten") }
    }
}
