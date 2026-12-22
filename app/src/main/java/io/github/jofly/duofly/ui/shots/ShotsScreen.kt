package io.github.jofly.duofly.ui.shots

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jofly.duofly.ui.EmptyPage
import io.github.jofly.duofly.ui.IconAction
import io.github.jofly.duofly.ui.Icons
import io.github.jofly.duofly.ui.LanguageBadge
import io.github.jofly.duofly.ui.LanguageSheet
import io.github.jofly.duofly.ui.NameDialog
import io.github.jofly.duofly.ui.ShotActions
import io.github.jofly.duofly.ui.grouped
import io.github.jofly.duofly.ui.images
import io.github.jofly.duofly.ui.learn.LanguagePill

private enum class Bar { NORMAL, SEARCH, SELECTION }

/** Alle Bilder einer Sprache zum Suchen, Filtern und Aufräumen. */
@Composable
fun ShotsScreen(model: ShotsViewModel, actions: ShotActions, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val selection = rememberSelection()
    var isSearching by rememberSaveable { mutableStateOf(false) }
    var isMoving by remember { mutableStateOf(false) }
    var isRenaming by remember { mutableStateOf(false) }
    val tiles = state?.tiles.orEmpty()

    fun endSearch() {
        isSearching = false
        model.search = ""
    }
    BackHandler(isSearching) { endSearch() }
    BackHandler(selection.isActive) { selection.clear() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        val insets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
        Box(Modifier.windowInsetsPadding(insets)) {
            Column {
                val effects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
                AnimatedContent(
                    when {
                        selection.isActive -> Bar.SELECTION
                        isSearching -> Bar.SEARCH
                        else -> Bar.NORMAL
                    },
                    transitionSpec = { fadeIn(effects) togetherWith fadeOut(effects) },
                    label = "Kopfzeile",
                ) { bar ->
                    when (bar) {
                        Bar.SELECTION -> SelectionBar(
                            selection.ids.size, selection::clear, { selection.ids = tiles.mapTo(HashSet()) { it.shot.id } },
                        )
                        Bar.SEARCH -> SearchBar(model.search, { model.search = it }, ::endSearch)
                        Bar.NORMAL -> Row(
                            Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconAction(Icons.Back, "Zurück", onBack)
                            Box(Modifier.weight(1f)) {
                                state?.let { LanguagePill(it.language, model::counts, model::switchTo) }
                            }
                            IconAction(Icons.Search, "Suchen", { isSearching = true })
                        }
                    }
                }
                state?.let { Filters(it, model.filter) { chosen -> model.filter = chosen } }
                state?.let { Tiles(it, selection, model, onOpen) }
            }
            SelectionToolbar(
                selection.isActive,
                listOf(
                    SelectionAction(Icons.Languages, "Sprache") { isMoving = true },
                    SelectionAction(Icons.Rename, "Umbenennen") { isRenaming = true },
                    SelectionAction(Icons.Trash, "Papierkorb") { actions.trash(selection.take(tiles)) },
                ),
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
            )
        }
    }

    val count = selection.ids.size
    if (isMoving) LanguageSheet("Wohin ${if (count == 1) "gehört das Bild" else "gehören die ${images(count)}"}?", state?.language, {
        actions.moveTo(selection.take(tiles), it)
    }) { isMoving = false }
    if (isRenaming) {
        val single = tiles.find { it.shot.id in selection }?.takeIf { count == 1 }?.shot
        NameDialog(
            title = if (count == 1) "Bild umbenennen" else "${images(count)} umbenennen",
            initial = single?.path?.substringAfterLast('/')?.substringBeforeLast('.').orEmpty(),
            hint = { name -> if (count > 1) "$name ${"1".padStart("$count".length, '0')} bis $name $count" else null },
            onConfirm = { name ->
                if (single != null) actions.rename(single.id, name) else actions.renameAll(selection.ids.inOrderOf(tiles), name)
                selection.clear()
            },
            onDismiss = { isRenaming = false },
        )
    }
}

private fun Set<Long>.inOrderOf(tiles: List<Tile>) = tiles.map { it.shot.id }.filter { it in this }

@Composable
private fun Tiles(state: ShotsState, selection: Selection, model: ShotsViewModel, onOpen: (Long) -> Unit) {
    val isWhole = model.search.isBlank() && model.filter == ShotFilter.ALL
    if (state.tiles.isEmpty()) {
        if (state.counts[ShotFilter.ALL] == 0) {
            EmptyPage(
                "Noch keine Bilder in ${state.language.label}",
                "Mach in Duolingo Screenshots, sie landen von selbst hier.",
                Modifier.fillMaxSize(),
                picture = { LanguageBadge(state.language, 88.dp) },
            )
        } else {
            EmptyPage(
                "Nichts gefunden",
                if (model.search.isBlank()) "In dieser Auswahl ist gerade kein Bild." else "Weder in den Sätzen noch in Notizen oder Dateinamen.",
                Modifier.fillMaxSize().imePadding(),
            )
        }
        return
    }
    key(state.language, isWhole) {
        // Das ganze Raster öffnet dort, wo man gerade lernt; Suchergebnisse beginnen oben.
        val start = if (isWhole) state.tiles.indexOfFirst { it.shot.id == state.markedId }.coerceAtLeast(0) else 0
        val grid = rememberLazyGridState(initialFirstVisibleItemIndex = start)
        var lastQuery by rememberSaveable { mutableStateOf(model.search + model.filter) }
        LaunchedEffect(model.search, model.filter) {
            if (model.search + model.filter != lastQuery) grid.scrollToItem(0)
            lastQuery = model.search + model.filter
        }
        TileGrid(state.tiles, selection, { onOpen(it.shot.id) }, Modifier.fillMaxSize(), grid, markedId = state.markedId)
    }
}

@Composable
private fun Filters(state: ShotsState, chosen: ShotFilter, onChoose: (ShotFilter) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (filter in ShotFilter.entries) {
            val count = state.counts[filter] ?: 0
            if (count > 0 || filter == ShotFilter.ALL || filter == chosen) FilterChip(
                selected = filter == chosen,
                onClick = { onChoose(if (filter == chosen) ShotFilter.ALL else filter) },
                label = { Text("${filter.label} ${count.grouped()}") },
            )
        }
    }
}

@Composable
private fun SearchBar(text: String, onChange: (String) -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { if (text.isEmpty()) focus.requestFocus() }
    TextField(
        value = text,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().height(64.dp).focusRequester(focus),
        placeholder = { Text("Satz oder Notiz suchen") },
        leadingIcon = { IconAction(Icons.Back, "Suche beenden", onClose) },
        trailingIcon = { if (text.isNotEmpty()) IconAction(Icons.Close, "Eingabe löschen", { onChange("") }) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}
