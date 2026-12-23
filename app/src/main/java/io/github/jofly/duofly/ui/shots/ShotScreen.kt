package io.github.jofly.duofly.ui.shots

import android.text.format.Formatter
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.jofly.duofly.data.QuizState
import io.github.jofly.duofly.data.Shot
import io.github.jofly.duofly.data.ShotStatus
import io.github.jofly.duofly.ui.ButtonIcon
import io.github.jofly.duofly.ui.Icons
import io.github.jofly.duofly.ui.LanguageSheet
import io.github.jofly.duofly.ui.NameDialog
import io.github.jofly.duofly.ui.PageBar
import io.github.jofly.duofly.ui.ShotActions
import io.github.jofly.duofly.ui.learn.ratingLabel
import io.github.jofly.duofly.ui.rememberImage
import io.github.jofly.duofly.ui.rememberThumbnail
import io.github.jofly.duofly.ui.theme.ratingColors
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

/** Ein Bild mit allem, was man daran ändern kann. */
@Composable
fun ShotScreen(
    model: ShotViewModel,
    actions: ShotActions,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onLearn: () -> Unit,
    onOpen: (Long) -> Unit,
) {
    val shot by model.shot.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { model.save() }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
            val now = shot
            PageBar(now?.file?.nameWithoutExtension.orEmpty(), onBack, now?.language?.label)
            if (now != null) BoxWithConstraints {
                val picture: @Composable (Modifier) -> Unit = { Picture(now, it) }
                val details: @Composable (Modifier) -> Unit = { Details(now, model, actions, onBack, onEdit, onLearn, onOpen, it) }
                if (maxWidth > maxHeight * 1.2f) {
                    Row {
                        Box(Modifier.weight(0.42f).fillMaxHeight().verticalScroll(rememberScrollState())) { picture(Modifier) }
                        details(Modifier.weight(0.58f).verticalScroll(rememberScrollState()))
                    }
                } else {
                    val compact = maxHeight * 0.44f
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        picture(Modifier.heightIn(max = compact))
                        details(Modifier)
                    }
                }
            }
        }
    }
}

/** Tippen zeigt das Bild in voller Breite, nochmal tippen wieder klein. */
@Composable
private fun Picture(shot: Shot, compact: Modifier) {
    var isLarge by rememberSaveable { mutableStateOf(false) }
    var ratio by remember(shot.path) { mutableFloatStateOf(0.46f) }
    Box(Modifier.fillMaxWidth().animateContentSize().padding(horizontal = 16.dp, vertical = 8.dp), Alignment.Center) {
        AsyncImage(
            model = rememberImage(shot),
            contentDescription = shot.text?.ifEmpty { null } ?: shot.fileName,
            modifier = (if (isLarge) Modifier.fillMaxWidth() else compact)
                .aspectRatio(ratio)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .clickable(onClickLabel = if (isLarge) "Verkleinern" else "Vergrößern") { isLarge = !isLarge },
            contentScale = ContentScale.Fit,
            onSuccess = { result ->
                val size = result.painter.intrinsicSize
                if (size.isSpecified && size.height > 0) ratio = (size.width / size.height).coerceIn(0.2f, 3f)
            },
        )
    }
}

@Composable
private fun Details(
    shot: Shot,
    model: ShotViewModel,
    actions: ShotActions,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onLearn: () -> Unit,
    onOpen: (Long) -> Unit,
    modifier: Modifier,
) {
    val scope = rememberCoroutineScope()
    var isRenaming by remember { mutableStateOf(false) }
    var isMoving by remember { mutableStateOf(false) }
    Column(modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(16.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (shot.status == ShotStatus.ACTIVE) Button(
                onClick = {
                    scope.launch {
                        model.learnFromHere()
                        onLearn()
                    }
                },
                shapes = ButtonDefaults.shapes(),
            ) { Text("Jetzt lernen") }
            FilledTonalButton({ onEdit(shot.id) }, shapes = ButtonDefaults.shapes()) {
                ButtonIcon(Icons.Edit)
                Text("Bearbeiten")
            }
            FilledTonalButton({ isRenaming = true }, shapes = ButtonDefaults.shapes()) {
                ButtonIcon(Icons.Rename)
                Text("Umbenennen")
            }
            FilledTonalButton({ isMoving = true }, shapes = ButtonDefaults.shapes()) {
                ButtonIcon(Icons.Languages)
                Text("Andere Sprache")
            }
            FilledTonalButton(
                onClick = { actions.trash(listOf(shot.id), onConfirm = onBack) },
                shapes = ButtonDefaults.shapes(),
            ) {
                ButtonIcon(Icons.Trash)
                Text("Löschen …")
            }
        }
        val keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
        OutlinedTextField(
            model.note, { model.note = it }, Modifier.fillMaxWidth(),
            label = { Text("Notiz") },
            supportingText = { Text("Steht beim Lernen unten auf dem Bild.") },
            minLines = 2, keyboardOptions = keyboard, shape = MaterialTheme.shapes.large,
        )
        OutlinedTextField(
            model.text, { model.text = it }, Modifier.fillMaxWidth(),
            label = { Text("Text im Bild") },
            supportingText = { Text("Zum Suchen und für doppelte Bilder. Erste Zeile: der Satz, darunter die Übersetzung.") },
            minLines = 2, keyboardOptions = keyboard, shape = MaterialTheme.shapes.large,
        )
        Group(shot, model, actions, onOpen)
        Rating(shot, model, actions)
        FileFacts(shot)
    }

    if (isRenaming) NameDialog(
        title = "Bild umbenennen",
        initial = shot.file.nameWithoutExtension,
        onConfirm = { actions.rename(shot.id, it) },
        onDismiss = { isRenaming = false },
    )
    if (isMoving) LanguageSheet("Wohin gehört das Bild?", shot.language, { actions.moveTo(listOf(shot.id), it) }) {
        isMoving = false
    }
}

private fun state(quiz: QuizState): String = when {
    quiz.isReady -> "Fertig, nicht mehr im Fragentopf"
    else -> (if (quiz.onLearnRoll) "Auf der Lernrolle" else "Im Fragentopf") + when (quiz.tasksBlocked) {
        0 -> ""
        1 -> ", noch 1 Sperre"
        else -> ", noch ${quiz.tasksBlocked} Sperren"
    }
}

/** Die anderen Bilder, die mit diesem zusammen eine Karte sind. */
@Composable
private fun Group(shot: Shot, model: ShotViewModel, actions: ShotActions, onOpen: (Long) -> Unit) {
    val pictures by model.pictures.collectAsStateWithLifecycle()
    if (pictures.size < 2) return
    val colors = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.large, color = colors.tertiaryContainer) {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(10.dp)) {
            Text(
                "Gruppe aus ${pictures.size} Bildern", Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.titleSmallEmphasized,
            )
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(pictures, key = { _, it -> it.id }) { index, picture ->
                    val shape = RoundedCornerShape(12.dp)
                    AsyncImage(
                        model = rememberThumbnail(picture),
                        contentDescription = "Bild ${index + 1} von ${pictures.size}",
                        modifier = Modifier.width(76.dp).aspectRatio(0.56f).clip(shape)
                            .then(if (picture.id == shot.id) Modifier.border(3.dp, colors.tertiary, shape) else Modifier)
                            .clickable(enabled = picture.id != shot.id) { onOpen(picture.id) },
                        contentScale = ContentScale.Crop,
                    )
                }
            }
            TextButton(
                { actions.ungroup(shot.id) }, shapes = ButtonDefaults.shapes(), modifier = Modifier.padding(horizontal = 4.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = colors.onTertiaryContainer),
            ) { Text("Dieses Bild aus der Gruppe lösen") }
        }
    }
}

@Composable
private fun Rating(shot: Shot, model: ShotViewModel, actions: ShotActions) {
    val pictures by model.pictures.collectAsStateWithLifecycle()
    // Bei einer Gruppe steht der Lernstand am ersten Bild.
    val quiz = (pictures.firstOrNull() ?: shot).quiz
    val rating = quiz.rating ?: return
    val colors = MaterialTheme.ratingColors
    Surface(shape = MaterialTheme.shapes.large, color = colors.calm(rating), contentColor = colors.onCalm(rating)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text(
                    "${rating} von 10: ${ratingLabel(rating)}",
                    style = MaterialTheme.typography.titleSmallEmphasized,
                )
                Text(state(quiz), style = MaterialTheme.typography.bodyMedium)
            }
            TextButton(
                onClick = { actions.resetRating(shot) },
                shapes = ButtonDefaults.shapes(),
                colors = ButtonDefaults.textButtonColors(contentColor = colors.onCalm(rating)),
            ) { Text("Löschen") }
        }
    }
}

@Composable
private fun FileFacts(shot: Shot) {
    val context = LocalContext.current
    val date = remember(shot.takenAt) {
        DateFormat.getDateTimeInstance(DateFormat.LONG, DateFormat.SHORT, Locale.GERMANY).format(Date(shot.takenAt))
    }
    val folder = shot.file.parent.orEmpty().substringAfter("/emulated/0/")
    Text(
        listOf(shot.fileName, folder, "$date · ${Formatter.formatShortFileSize(context, shot.sizeBytes)}").joinToString("\n"),
        Modifier.padding(bottom = 24.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
