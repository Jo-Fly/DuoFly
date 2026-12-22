package io.github.jofly.duofly.ui.shots

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ButtonDefaults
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.jofly.duofly.AppContainer
import io.github.jofly.duofly.data.ShotStatus
import io.github.jofly.duofly.ui.ConfirmDialog
import io.github.jofly.duofly.ui.EmptyPage
import io.github.jofly.duofly.ui.Icons
import io.github.jofly.duofly.ui.LanguageSheet
import io.github.jofly.duofly.ui.PageBar
import io.github.jofly.duofly.ui.ShotActions
import io.github.jofly.duofly.ui.images
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Bilder, die gerade nicht zum Lernen gehören: im Papierkorb oder aussortiert. */
class PileViewModel(app: AppContainer, status: ShotStatus) : ViewModel() {
    val tiles: StateFlow<List<Tile>?> = app.db.shots().observeTiles(status).conflate()
        .map { all -> all.map { Tile(it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
fun TrashScreen(model: PileViewModel, actions: ShotActions, onBack: () -> Unit) {
    val tiles by model.tiles.collectAsStateWithLifecycle()
    val selection = rememberSelection()
    var toDelete by remember { mutableStateOf<List<Long>?>(null) }
    val all = tiles ?: return
    Pile(
        "Papierkorb", "Wird nach 30 Tagen von selbst geleert", all, selection, onBack,
        bar = {
            if (all.isNotEmpty()) TextButton({ toDelete = all.map { it.shot.id } }, shapes = ButtonDefaults.shapes()) { Text("Leeren") }
        },
        toolbar = listOf(
            SelectionAction(Icons.Restore, "Zurückholen") { actions.restore(selection.take(all)) },
            SelectionAction(Icons.Trash, "Endgültig löschen") { toDelete = all.map { it.shot.id }.filter { it in selection } },
        ),
    ) { EmptyPage("Der Papierkorb ist leer", "Gelöschte Bilder kannst du hier 30 Tage lang zurückholen.", Modifier.fillMaxSize()) }

    toDelete?.let { ids ->
        ConfirmDialog(
            title = "${images(ids.size)} endgültig löschen?",
            text = "Das lässt sich nicht rückgängig machen.",
            confirm = "Löschen",
            onConfirm = {
                selection.clear()
                actions.deleteForever(ids)
            },
            onDismiss = { toDelete = null },
        )
    }
}

@Composable
fun IgnoredScreen(model: PileViewModel, actions: ShotActions, onBack: () -> Unit) {
    val tiles by model.tiles.collectAsStateWithLifecycle()
    val selection = rememberSelection()
    var isMoving by remember { mutableStateOf(false) }
    val all = tiles ?: return
    Pile(
        "Nicht einsortiert", "Sieht nicht nach Duolingo aus. Fehlt eins? Antippen.", all, selection, onBack,
        toolbar = listOf(
            SelectionAction(Icons.Languages, "Einsortieren") { isMoving = true },
            SelectionAction(Icons.Trash, "Papierkorb") { actions.trash(selection.take(all)) },
        ),
    ) {
        EmptyPage(
            "Hier ist nichts", "Screenshots aus anderen Apps bleiben, wo sie sind, und tauchen hier auf.", Modifier.fillMaxSize(),
        )
    }
    if (isMoving) LanguageSheet("In welche Sprache?", except = null, { actions.moveTo(selection.take(all), it) }) {
        isMoving = false
    }
}

@Composable
private fun Pile(
    title: String,
    subtitle: String,
    tiles: List<Tile>,
    selection: Selection,
    onBack: () -> Unit,
    toolbar: List<SelectionAction>,
    bar: @Composable RowScope.() -> Unit = {},
    empty: @Composable () -> Unit,
) {
    BackHandler(selection.isActive) { selection.clear() }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
            Column {
                if (selection.isActive) {
                    SelectionBar(selection.ids.size, selection::clear) { selection.ids = tiles.mapTo(HashSet()) { it.shot.id } }
                } else {
                    PageBar(title, onBack, subtitle.takeIf { tiles.isNotEmpty() }, bar)
                }
                // Hier gibt es nichts zu öffnen, also wählt schon einfaches Tippen aus.
                if (tiles.isEmpty()) empty() else TileGrid(tiles, selection, { selection.toggle(it.shot.id) }, Modifier.fillMaxSize())
            }
            SelectionToolbar(selection.isActive, toolbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
        }
    }
}
