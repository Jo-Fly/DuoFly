package io.github.jofly.duofly.ui.inbox

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import io.github.jofly.duofly.AppContainer
import io.github.jofly.duofly.Question
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.data.Shot
import io.github.jofly.duofly.data.ShotStatus
import io.github.jofly.duofly.files.Library
import io.github.jofly.duofly.files.Outcome
import io.github.jofly.duofly.ui.ButtonIcon
import io.github.jofly.duofly.ui.EmptyPage
import io.github.jofly.duofly.ui.IconAction
import io.github.jofly.duofly.ui.Icons
import io.github.jofly.duofly.ui.LanguageGrid
import io.github.jofly.duofly.ui.PageBar
import io.github.jofly.duofly.ui.images
import io.github.jofly.duofly.ui.rememberImage
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Bilder, bei denen die App die Sprache nicht sicher erkannt hat. */
class InboxViewModel(private val app: AppContainer) : ViewModel() {
    private val library = app.library

    val shots: StateFlow<List<Shot>?> = app.db.shots().observeByStatus(ShotStatus.UNSURE)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Zuletzt entschiedene Bilder in ihrem alten Zustand; hier ist zu schnelles Tippen am wahrscheinlichsten. */
    var undoable by mutableStateOf<List<Shot>>(emptyList())
        private set

    fun assign(shot: Shot, language: Language) = decide(listOf(shot)) { library.assign(listOf(shot.id), language) }

    fun ignore(shot: Shot) = decide(listOf(shot)) { library.ignore(listOf(shot.id)) }

    fun trash(shot: Shot) = app.questions.ask(
        Question(
            "1 Bild löschen?",
            "Die Bilddatei kommt in den Papierkorb der App und wird nach ${Library.TRASH_DAYS} Tagen endgültig gelöscht.",
            "In den Papierkorb",
        ) { decide(listOf(shot)) { library.trash(listOf(shot.id)) } },
    )

    fun acceptGuesses() {
        val guessed = shots.value.orEmpty().filter { it.guess != null }
        decide(guessed) {
            val outcomes = guessed.groupBy { it.guess!! }.map { (language, all) -> library.assign(all.map { it.id }, language) }
            Outcome(outcomes.flatMap { it.done }, outcomes.sumOf { it.failed })
        }
    }

    fun undo() {
        val before = undoable
        undoable = emptyList()
        app.scope.launch { library.putBack(before) }
    }

    private fun decide(before: List<Shot>, action: suspend () -> Outcome) {
        app.scope.launch {
            val outcome = action()
            undoable = before.filter { it.id in outcome.done }
            if (outcome.failed > 0) app.messages.show("${images(outcome.failed)} ließ${if (outcome.failed > 1) "en" else ""} sich nicht verschieben")
        }
    }
}

/** Ein Bild nach dem anderen: Sprache antippen, das nächste erscheint. */
@Composable
fun InboxScreen(model: InboxViewModel, onBack: () -> Unit) {
    val shots by model.shots.collectAsStateWithLifecycle()
    val all = shots ?: return
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
            PageBar("Eingang", onBack, if (all.isEmpty()) null else "Noch ${images(all.size)}") {
                if (model.undoable.isNotEmpty()) IconAction(Icons.Undo, "Letzte Entscheidung zurücknehmen", model::undo)
            }
            val shot = all.firstOrNull()
            if (shot == null) {
                EmptyPage(
                    "Alles einsortiert",
                    "Ist sich die App bei einem Screenshot nicht sicher, findest du ihn hier.",
                    Modifier.fillMaxSize(),
                )
                return@Column
            }
            BoxWithConstraints {
                if (maxWidth > maxHeight) {
                    Row {
                        Picture(shot, Modifier.weight(0.45f).fillMaxHeight())
                        Question(shot, all, model, Modifier.weight(0.55f).verticalScroll(rememberScrollState()))
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Picture(shot, Modifier.weight(1f).fillMaxWidth())
                        Question(shot, all, model, Modifier.widthIn(max = 560.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Picture(shot: Shot, modifier: Modifier) {
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    AnimatedContent(
        shot, modifier,
        transitionSpec = {
            (slideInHorizontally(spatial) { it / 2 } + fadeIn(effects)) togetherWith
                (slideOutHorizontally(spatial) { -it } + fadeOut(effects))
        },
        contentAlignment = Alignment.Center,
        contentKey = { it.id }, label = "Bild",
    ) { shown ->
        var ratio by remember { mutableFloatStateOf(0.46f) }
        Box(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 8.dp), Alignment.Center) {
            AsyncImage(
                model = rememberImage(shown),
                contentDescription = shown.text?.ifEmpty { null } ?: shown.fileName,
                modifier = Modifier.aspectRatio(ratio).clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                onSuccess = { result ->
                    val size = result.painter.intrinsicSize
                    if (size.isSpecified && size.height > 0) ratio = (size.width / size.height).coerceIn(0.2f, 3f)
                },
            )
        }
    }
}

@Composable
private fun Question(shot: Shot, all: List<Shot>, model: InboxViewModel, modifier: Modifier) {
    Column(modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp)) {
        Text(
            shot.guess?.let { "Ist das ${it.label}?" } ?: "Welche Sprache ist das?",
            style = MaterialTheme.typography.titleLargeEmphasized,
        )
        LanguageGrid(guess = shot.guess, isCompact = true) { model.assign(shot, it) }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
            TextButton({ model.ignore(shot) }, shapes = ButtonDefaults.shapes()) {
                ButtonIcon(Icons.Exclude)
                Text("Gehört nicht dazu")
            }
            TextButton({ model.trash(shot) }, shapes = ButtonDefaults.shapes()) {
                ButtonIcon(Icons.Trash)
                Text("Löschen …")
            }
        }
        val guessed = all.count { it.guess != null }
        if (guessed > 1) FilledTonalButton(model::acceptGuesses, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) {
            Text("Alle $guessed Vermutungen übernehmen")
        }
    }
}
