package io.github.jofly.duofly.ui.learn

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.data.QuizCounts
import io.github.jofly.duofly.data.Shot
import io.github.jofly.duofly.learn.JQEngine
import io.github.jofly.duofly.learn.LearnView
import io.github.jofly.duofly.ui.Icons
import io.github.jofly.duofly.ui.LanguageBadge
import io.github.jofly.duofly.ui.grouped
import io.github.jofly.duofly.ui.rememberThumbnail
import io.github.jofly.duofly.ui.shots.RatingMark
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** Zeigt oben links die Sprache und klappt zur Auswahl aller neun auf. */
@Composable
fun LanguagePill(
    language: Language,
    counts: () -> Flow<List<QuizCounts>>,
    onSwitch: (Language) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isOpen by remember { mutableStateOf(false) }
    Box(modifier) {
        Surface(
            onClick = { isOpen = true },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.semantics { contentDescription = "Sprache ${language.label}, zum Wechseln tippen" },
        ) {
            Row(
                Modifier.height(48.dp).padding(start = 4.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LanguageBadge(language, 40.dp)
                Text(
                    language.label,
                    Modifier.weight(1f, fill = false),
                    autoSize = TextAutoSize.StepBased(11.sp, MaterialTheme.typography.titleMediumEmphasized.fontSize),
                    maxLines = 1,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                )
                Icon(Icons.Expand, contentDescription = null, Modifier.size(20.dp))
            }
        }
        DropdownMenuPopup(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            val current by remember { counts() }.collectAsStateWithLifecycle(emptyList())
            val byLanguage = current.associateBy { it.language }
            val (filled, empty) = Language.entries.partition { it in byLanguage }
            DropdownMenuGroup(
                shapes = MenuDefaults.groupShape(0, 1),
                modifier = Modifier.widthIn(min = 260.dp).verticalScroll(rememberScrollState()),
            ) {
                val rows = filled + empty
                rows.forEachIndexed { index, item ->
                    SelectableDropdownMenuItem(
                        selected = item == language,
                        onClick = {
                            isOpen = false
                            onSwitch(item)
                        },
                        text = { Text(item.label) },
                        shapes = MenuDefaults.itemShape(index, rows.size),
                        leadingIcon = { LanguageBadge(item, 32.dp) },
                        selectedLeadingIcon = { LanguageBadge(item, 32.dp) },
                        supportingText = { Text(describe(byLanguage[item])) },
                        colors = MenuDefaults.selectableItemColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    )
                }
            }
        }
    }
}

private fun describe(count: QuizCounts?): String = when {
    count == null -> "noch keine Bilder"
    count.unAsked == 0 -> "alle ${count.total.grouped()} fertig"
    else -> "${count.unAsked.grouped()} im Fragentopf, ${count.ready.grouped()} fertig"
}

/** Wie viele Karten wo liegen; Antippen öffnet Lernrolle und Fragentopf. */
@Composable
fun CountsButton(counts: QuizCounts, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val spoken = "${counts.learnRoll} auf der Lernrolle, ${counts.unAsked} im Fragentopf, ${counts.ready} von ${counts.total} fertig"
    Surface(
        onClick = onClick,
        modifier = modifier.semantics { contentDescription = "$spoken. Lernrolle ansehen" },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            Modifier.heightIn(min = 48.dp).padding(horizontal = 18.dp).clearAndSetSemantics { },
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Count(counts.learnRoll.grouped(), "Lernrolle", MaterialTheme.colorScheme.tertiary)
            Count(counts.unAsked.grouped(), "Fragentopf", MaterialTheme.colorScheme.primary)
            Count("${counts.ready.grouped()} von ${counts.total.grouped()}", "fertig", MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun Count(value: String, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value, color = color, maxLines = 1,
            style = MaterialTheme.typography.titleMediumEmphasized.copy(fontFeatureSettings = "tnum"),
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/** Ein Eintrag im Menü „Mehr“. */
class MenuEntry(val icon: ImageVector, val label: String, val count: Int = 0, val onClick: () -> Unit)

/**
 * Zusammengehörige Einträge unter einer Überschrift.
 *
 * @property changesFiles hier geht es an die Bilddateien selbst; solche Einträge sind rot
 */
class MenuGroup(val title: String, val entries: List<MenuEntry>, val changesFiles: Boolean = false)

@Composable
fun MoreMenu(groups: List<MenuGroup>, hasNews: Boolean) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        IconButton({ isOpen = true }, shapes = IconButtonDefaults.shapes()) {
            BadgedBox(badge = { if (hasNews) Badge() }) { Icon(Icons.More, "Mehr") }
        }
        DropdownMenuPopup(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(MenuDefaults.GroupSpacing),
            ) {
                groups.forEachIndexed { index, group ->
                    val entries = group.entries
                    val warning = MaterialTheme.colorScheme.error
                    DropdownMenuGroup(shapes = MenuDefaults.groupShape(index, groups.size), modifier = Modifier.widthIn(min = 240.dp)) {
                        MenuDefaults.DropdownMenuGroupLabel {
                            Text(group.title, color = if (group.changesFiles) warning else Color.Unspecified)
                        }
                        entries.forEachIndexed { i, entry ->
                            DropdownMenuItem(
                                onClick = {
                                    isOpen = false
                                    entry.onClick()
                                },
                                text = { Text(entry.label) },
                                shape = MenuDefaults.itemShape(i, entries.size).shape,
                                leadingIcon = {
                                    Icon(entry.icon, contentDescription = null, tint = if (group.changesFiles) warning else LocalContentColor.current)
                                },
                                trailingContent = if (entry.count > 0) ({ Badge { Text(entry.count.grouped()) } }) else null,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Zeigt, was auf der Lernrolle liegt, und stellt ihre Größe ein. */
@Composable
fun LearnRollSheet(view: LearnView, model: LearnViewModel, onHelp: () -> Unit, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun close(then: () -> Unit = {}) {
        scope.launch { sheet.hide() }.invokeOnCompletion {
            onDismiss()
            then()
        }
    }
    val roll by remember(view.language) { model.learnRoll(view.language) }.collectAsStateWithLifecycle(emptyList())

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val side = Modifier.padding(horizontal = 24.dp)
            Text("Lernrolle", side, style = MaterialTheme.typography.headlineSmallEmphasized)
            Text(
                "Dein Kartenstapel auf der Hand: ${view.counts.learnRoll.grouped()} von ${view.counts.unAsked.grouped()} Karten aus " +
                    "dem Fragentopf. Nur aus ihr wird gezogen, immer mit Zufall.",
                side, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyRow(contentPadding = PaddingValues(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(roll, key = { it.id }) { shot ->
                    RollCard(shot, isCurrent = shot.id == view.current?.item?.id) { close { model.jumpTo(shot.id) } }
                }
            }
            LearnRollSize(view.learnRollSize, model::setLearnRollSize, side)
            Row(side, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton({ close(onHelp) }, shapes = ButtonDefaults.shapes()) { Text("So funktioniert es") }
                if (view.counts.ready > 0) TextButton({ close(model::startAgain) }, shapes = ButtonDefaults.shapes()) { Text("Von vorn beginnen") }
            }
        }
    }
}

@Composable
private fun RollCard(shot: Shot, isCurrent: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.width(84.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box {
            AsyncImage(
                model = rememberThumbnail(shot),
                contentDescription = "Diese Karte zeigen",
                modifier = Modifier.fillMaxWidth().aspectRatio(0.56f).clip(shape).background(colors.surfaceContainerHighest)
                    .then(if (isCurrent) Modifier.border(3.dp, colors.primary, shape) else Modifier)
                    .clickable(role = Role.Button, onClick = onClick),
                contentScale = ContentScale.Crop,
            )
            shot.quiz.rating?.let { RatingMark(it, Modifier.align(Alignment.BottomStart)) }
        }
        val blocks = shot.quiz.tasksBlocked
        Text(
            when {
                isCurrent -> "zu sehen"
                blocks == 0 -> "frei"
                blocks == 1 -> "1 Sperre"
                else -> "$blocks Sperren"
            },
            style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1,
        )
    }
}

/** Regler für die Größe der Lernrolle; auch in den Einstellungen. */
@Composable
fun LearnRollSize(size: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    var wanted by remember(size) { mutableIntStateOf(size) }
    Column(modifier) {
        Text("Größe der Lernrolle: $wanted", style = MaterialTheme.typography.titleMediumEmphasized)
        Slider(
            value = wanted.toFloat(),
            onValueChange = { wanted = it.roundToInt() },
            onValueChangeFinished = { onChange(wanted) },
            valueRange = JQEngine.LEARN_ROLL_SIZES.first.toFloat()..JQEngine.LEARN_ROLL_SIZES.last.toFloat(),
            modifier = Modifier.semantics { contentDescription = "Größe der Lernrolle" },
        )
        Text(
            "Klein: dieselben Karten kommen schnell wieder. Groß: mehr Abwechslung.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
