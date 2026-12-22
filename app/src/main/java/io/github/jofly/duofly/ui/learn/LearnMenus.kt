package io.github.jofly.duofly.ui.learn

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.data.LanguageCount
import io.github.jofly.duofly.data.LearnMode
import io.github.jofly.duofly.learn.LearnView
import io.github.jofly.duofly.ui.Icons
import io.github.jofly.duofly.ui.LanguageBadge
import io.github.jofly.duofly.ui.grouped
import io.github.jofly.duofly.ui.images
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** Zeigt oben links die Sprache und klappt zur Auswahl aller neun auf. */
@Composable
fun LanguagePill(
    language: Language,
    counts: () -> Flow<List<LanguageCount>>,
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
            // Erst beim Aufklappen gezählt, damit „fällig“ zur jetzigen Uhrzeit stimmt.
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

private fun describe(count: LanguageCount?): String = when {
    count == null -> "noch keine Bilder"
    count.due > 0 -> "${images(count.total)}, ${count.due.grouped()} zu wiederholen"
    else -> images(count.total)
}

/** Position in der Reihe; Antippen öffnet den Sprung zu einer anderen Stelle. */
@Composable
fun PositionButton(view: LearnView, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val isWeak = view.mode == LearnMode.WEAK
    val weakLabel = if (view.weak == 1) "schwaches" else "schwache"
    val spoken = if (isWeak) "Übt ${view.weak} $weakLabel ${if (view.weak == 1) "Bild" else "Bilder"}" else "Bild ${view.rank} von ${view.total}"
    Surface(
        onClick = onClick,
        modifier = modifier.semantics { contentDescription = "$spoken, Stelle ändern" },
        shape = CircleShape,
        color = if (isWeak) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.heightIn(min = 48.dp).padding(horizontal = 14.dp), Arrangement.Center, Alignment.End) {
            Text(
                (if (isWeak) view.weak else view.rank).grouped(),
                style = MaterialTheme.typography.titleMediumEmphasized.copy(fontFeatureSettings = "tnum"),
                maxLines = 1,
            )
            Text(
                if (isWeak) weakLabel else "von ${view.total.grouped()}",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = if (isWeak) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/** Ein Eintrag im Menü „Mehr“. */
class MenuEntry(val icon: ImageVector, val label: String, val count: Int = 0, val onClick: () -> Unit)

/** @param groups zusammengehörige Einträge, jeweils mit Überschrift */
@Composable
fun MoreMenu(groups: List<Pair<String, List<MenuEntry>>>, hasNews: Boolean) {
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
                groups.forEachIndexed { index, (title, entries) ->
                    DropdownMenuGroup(shapes = MenuDefaults.groupShape(index, groups.size), modifier = Modifier.widthIn(min = 240.dp)) {
                        MenuDefaults.DropdownMenuGroupLabel { Text(title) }
                        entries.forEachIndexed { i, entry ->
                            DropdownMenuItem(
                                onClick = {
                                    isOpen = false
                                    entry.onClick()
                                },
                                text = { Text(entry.label) },
                                shape = MenuDefaults.itemShape(i, entries.size).shape,
                                leadingIcon = { Icon(entry.icon, contentDescription = null) },
                                trailingContent = if (entry.count > 0) ({ Badge { Text(entry.count.grouped()) } }) else null,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** „Wo weiter?“: Sprung zu einer Bildnummer und Umschalten auf schwache Bilder. */
@Composable
fun PositionSheet(view: LearnView, onJump: (Int) -> Unit, onMode: (LearnMode) -> Unit, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun close() = scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() }
    var target by remember { mutableIntStateOf(view.rank.coerceIn(1, view.total.coerceAtLeast(1))) }
    var typed by remember { mutableStateOf(TextFieldValue("$target")) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Wo weiter?", style = MaterialTheme.typography.headlineSmallEmphasized)
            OutlinedTextField(
                value = typed,
                onValueChange = { new ->
                    val digits = new.text.filter { it.isDigit() }.take(6)
                    typed = if (digits == new.text) new else TextFieldValue(digits, TextRange(digits.length))
                    digits.toIntOrNull()?.let { target = it.coerceIn(1, view.total) }
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Bild") },
                suffix = { Text("von ${view.total.grouped()}") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { onJump(target); close() }),
            )
            if (view.total > 1) Slider(
                value = target.toFloat(),
                onValueChange = {
                    target = it.roundToInt()
                    typed = TextFieldValue("$target")
                },
                valueRange = 1f..view.total.toFloat(),
            )
            Button({ onJump(target); close() }, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) {
                Text("Ab Bild ${target.grouped()} weiterlernen")
            }
            HorizontalDivider()
            val isWeak = view.mode == LearnMode.WEAK
            val canSwitch = isWeak || view.weak > 0
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .toggleable(isWeak, enabled = canSwitch, role = Role.Switch) {
                        onMode(if (it) LearnMode.WEAK else LearnMode.ALL)
                        close()
                    }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Nur schwache Bilder üben", style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        "${images(view.weak)} mit Bewertung 1 bis 5. Deine Stelle in der Reihe bleibt gemerkt.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(isWeak, onCheckedChange = null, enabled = canSwitch)
            }
        }
    }
}
