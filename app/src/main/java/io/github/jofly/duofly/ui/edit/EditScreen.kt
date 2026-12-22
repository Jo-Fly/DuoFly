package io.github.jofly.duofly.ui.edit

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jofly.duofly.ui.ButtonIcon
import io.github.jofly.duofly.ui.ConfirmDialog
import io.github.jofly.duofly.ui.EmptyPage
import io.github.jofly.duofly.ui.IconAction
import io.github.jofly.duofly.ui.Icons

/** @param pen ohne Stift wird zugeschnitten und gedreht */
private enum class Tool(val pen: Pen?) {
    MARKER(Pen.MARKER), LINE(Pen.LINE), FREE(Pen.FREE), CROP(null);

    val label get() = pen?.label ?: "Zuschneiden"
}

/** Tinte, die auf hellen und dunklen Screenshots zu sehen ist; mit Weiß lassen sich Wörter abdecken. */
private val INKS = listOf(
    "Gelb" to Color(0xFFFFC21A), "Rot" to Color(0xFFE5383B), "Grün" to Color(0xFF22A34A),
    "Blau" to Color(0xFF2779D9), "Schwarz" to Color(0xFF1C1C1E), "Weiß" to Color.White,
)

/** Markieren, Zuschneiden und Drehen; gespeichert wird als Kopie oder anstelle des Originals. */
@Composable
fun EditScreen(model: EditViewModel, onDone: () -> Unit) {
    var tool by rememberSaveable { mutableStateOf(Tool.MARKER) }
    // Jeder Stift behält seine Farbe: Marker gelb, die anderen rot.
    var inks by rememberSaveable { mutableStateOf(listOf(0, 1, 1)) }
    var isSaving by remember { mutableStateOf(false) }
    var isLeaving by remember { mutableStateOf(false) }
    BackHandler(model.hasChanges) { isLeaving = true }

    val picture: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest), Alignment.Center) {
            val bitmap = model.bitmap
            val edit = model.edit
            val pen = tool.pen
            when {
                model.isBroken -> EmptyPage("Das Bild lässt sich nicht öffnen", "Die Datei ist beschädigt oder gelöscht.")
                bitmap == null || edit == null || model.isSaving -> LoadingIndicator(Modifier.size(72.dp))
                pen == null -> CroppingCanvas(bitmap, edit, { model.change(edit.withTurnedCrop(it)) })
                else -> MarkingCanvas(
                    bitmap, edit, pen, INKS[inks[pen.ordinal]].second, { model.change(edit.copy(marks = edit.marks + it)) },
                )
            }
        }
    }
    val options: @Composable (Modifier) -> Unit = { modifier ->
        Options(
            tool, inks, modifier,
            onInk = { pen, ink -> inks = inks.mapIndexed { index, old -> if (index == pen.ordinal) ink else old } },
            onRotate = { model.edit?.let { model.change(it.rotated()) } },
            onWhole = model.edit?.takeIf { it.isCropped }?.let { edit -> { model.change(edit.uncropped()) } },
        )
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        BoxWithConstraints(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
            val isWide = maxWidth > maxHeight
            Column {
                TopRow(model, onClose = { if (model.hasChanges) isLeaving = true else onDone() }, onSave = { isSaving = true })
                if (isWide) Row(Modifier.weight(1f)) {
                    picture(Modifier.weight(1f).fillMaxSize())
                    Column(
                        Modifier.width(196.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        for (item in Tool.entries) ToolButton(item, tool, { tool = it }, Modifier.fillMaxWidth())
                        options(Modifier.padding(top = 8.dp))
                    }
                } else {
                    picture(Modifier.weight(1f).fillMaxWidth())
                    options(Modifier.align(Alignment.CenterHorizontally).padding(start = 12.dp, end = 12.dp, top = 8.dp))
                    Row(
                        Modifier.align(Alignment.CenterHorizontally).horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    ) { for (item in Tool.entries) ToolButton(item, tool, { tool = it }) }
                }
            }
        }
    }

    if (isLeaving) ConfirmDialog(
        "Änderungen verwerfen?", "Das Bild bleibt dann, wie es vorher war.", "Verwerfen", onDone, { isLeaving = false },
    )
    if (isSaving) SaveSheet(model, onDone) { isSaving = false }
}

@Composable
private fun TopRow(model: EditViewModel, onClose: () -> Unit, onSave: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(64.dp).padding(start = 4.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconAction(Icons.Close, "Schließen", onClose)
        val style = MaterialTheme.typography.titleLargeEmphasized
        Text(
            "Bearbeiten", Modifier.weight(1f).padding(start = 4.dp),
            autoSize = TextAutoSize.StepBased(12.sp, style.fontSize), maxLines = 1, style = style,
        )
        IconAction(Icons.Undo, "Rückgängig", model::undo, isEnabled = model.hasChanges && !model.isSaving)
        Button(
            onClick = onSave,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.padding(start = 8.dp),
            enabled = model.hasChanges && !model.isSaving,
        ) { Text("Speichern") }
    }
}

@Composable
private fun ToolButton(item: Tool, chosen: Tool, onChoose: (Tool) -> Unit, modifier: Modifier = Modifier) {
    ToggleButton(
        checked = item == chosen,
        onCheckedChange = { onChoose(item) },
        modifier = modifier.semantics { role = Role.RadioButton },
        // Nebeneinander bilden die Knöpfe eine Gruppe, untereinander steht jeder für sich.
        shapes = when {
            modifier != Modifier -> ToggleButtonDefaults.shapesFor(ButtonDefaults.MinHeight)
            item == Tool.entries.first() -> ButtonGroupDefaults.connectedLeadingButtonShapes()
            item == Tool.entries.last() -> ButtonGroupDefaults.connectedTrailingButtonShapes()
            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
        },
    ) { Text(item.label, maxLines = 1) }
}

/** Farben für die Stifte, Drehen und Zurücksetzen beim Zuschneiden. */
@Composable
private fun Options(
    tool: Tool,
    inks: List<Int>,
    modifier: Modifier,
    onInk: (Pen, Int) -> Unit,
    onRotate: () -> Unit,
    onWhole: (() -> Unit)?,
) {
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    AnimatedContent(
        tool.pen, modifier.heightIn(min = 52.dp),
        transitionSpec = { fadeIn(effects) togetherWith fadeOut(effects) },
        contentAlignment = Alignment.Center,
        // Zwischen den Stiften bleibt die Reihe stehen, dann wandert nur der Ring um die Farbe.
        contentKey = { it == null }, label = "Werkzeuge",
    ) { shown ->
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (shown == null) {
                FilledTonalButton(onRotate, shapes = ButtonDefaults.shapes()) {
                    ButtonIcon(Icons.Rotate)
                    Text("Drehen")
                }
                if (onWhole != null) TextButton(onWhole, shapes = ButtonDefaults.shapes()) { Text("Ganzes Bild") }
            } else {
                INKS.forEachIndexed { index, (name, color) ->
                    Ink(name, color, isChosen = index == inks[shown.ordinal]) { onInk(shown, index) }
                }
            }
        }
    }
}

@Composable
private fun Ink(name: String, color: Color, isChosen: Boolean, onClick: () -> Unit) {
    val size by animateDpAsState(if (isChosen) 36.dp else 26.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "Farbe")
    Box(
        Modifier
            .size(48.dp)
            .clickable(role = Role.RadioButton, onClick = onClick, interactionSource = null, indication = null)
            .semantics {
                contentDescription = name
                selected = isChosen
            },
        Alignment.Center,
    ) {
        val rim = if (isChosen) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant
        Box(Modifier.size(size).background(color, CircleShape).border(if (isChosen) 3.dp else 1.dp, rim, CircleShape))
    }
}

@Composable
private fun SaveSheet(model: EditViewModel, onDone: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismiss) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            Arrangement.spacedBy(8.dp),
        ) {
            Text("Wie speichern?", Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.headlineSmallEmphasized)
            SaveOption(Icons.Check, "Original ersetzen", "Das alte Bild liegt noch 30 Tage im Papierkorb.") {
                onDismiss()
                model.save(asCopy = false, onDone)
            }
            val place = model.shot?.language?.let { " und kommt ans Ende von ${it.label}" }.orEmpty()
            SaveOption(Icons.Copies, "Als Kopie speichern", "Das Original bleibt, die Kopie liegt daneben$place.") {
                onDismiss()
                model.save(asCopy = true, onDone)
            }
        }
    }
}

@Composable
private fun SaveOption(icon: ImageVector, title: String, text: String, onClick: () -> Unit) {
    Surface(onClick, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column {
                Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
                Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
