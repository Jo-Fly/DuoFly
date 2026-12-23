package io.github.jofly.duofly.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.jofly.duofly.data.Language
import kotlinx.coroutines.launch

/** Kopfzeile aller Unterseiten. */
@Composable
fun PageBar(title: String, onBack: () -> Unit, subtitle: String? = null, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = {
            Text(title, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        subtitle = { if (subtitle != null) Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = { IconAction(Icons.Back, "Zurück", onBack) },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
    )
}

@Composable
fun IconAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isEnabled: Boolean = true,
) {
    IconButton(onClick, shapes = IconButtonDefaults.shapes(), modifier = modifier, enabled = isEnabled) { Icon(icon, label) }
}

/** Seite ohne Inhalt: sagt, was los ist, und was man tun kann. */
@Composable
fun EmptyPage(
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    picture: @Composable () -> Unit = {},
    actions: @Composable ColumnScope.() -> Unit = {},
) {
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        picture()
        Text(
            title,
            Modifier.padding(top = 8.dp).widthIn(max = 420.dp),
            style = MaterialTheme.typography.headlineSmallEmphasized,
            textAlign = TextAlign.Center,
        )
        Text(
            text,
            Modifier.widthIn(max = 420.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        actions()
    }
}

/**
 * Rückfrage, bevor sich Bilddateien ändern. Das rote Zeichen oben gibt es nur hier.
 *
 * @param other zweite Möglichkeit neben [confirm]
 */
@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    other: Pair<String, () -> Unit>? = null,
) {
    val danger = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError)
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Trash, contentDescription = null) },
        iconContentColor = MaterialTheme.colorScheme.error,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Ändert deine Bilddateien", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLargeEmphasized)
                Text(text)
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                Button({ onDismiss(); onConfirm() }, shapes = ButtonDefaults.shapes(), colors = danger) { Text(confirm) }
                if (other != null) Button({ onDismiss(); other.second() }, shapes = ButtonDefaults.shapes(), colors = danger) { Text(other.first) }
            }
        },
        dismissButton = { TextButton(onDismiss, shapes = ButtonDefaults.shapes()) { Text("Abbrechen") } },
    )
}

/**
 * Fragt nach einem Dateinamen (ohne Endung).
 *
 * @param hint Hinweis zur laufenden Eingabe, etwa wie mehrere Bilder nummeriert werden
 */
@Composable
fun NameDialog(
    title: String,
    initial: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    hint: (String) -> String? = { null },
) {
    var name by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun confirm() {
        if (name.text.isBlank()) return
        onDismiss()
        onConfirm(name.text.trim())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                name, { name = it }, Modifier.fillMaxWidth().focusRequester(focus),
                label = { Text("Name") },
                supportingText = hint(name.text.trim())?.let { { Text(it) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { confirm() }),
            )
        },
        confirmButton = {
            Button(::confirm, shapes = ButtonDefaults.shapes(), enabled = name.text.isNotBlank()) { Text("Umbenennen") }
        },
        dismissButton = { TextButton(onDismiss, shapes = ButtonDefaults.shapes()) { Text("Abbrechen") } },
    )
}

/** Auswahl einer der neun Sprachen von unten. */
@Composable
fun LanguageSheet(title: String, except: Language?, onPick: (Language) -> Unit, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
            Text(title, Modifier.padding(bottom = 16.dp), style = MaterialTheme.typography.headlineSmallEmphasized)
            LanguageGrid(except) { language ->
                scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() }
                onPick(language)
            }
        }
    }
}

/**
 * Drei mal drei Sprachen zum Antippen.
 *
 * @param except ist schon zugeordnet und darum nicht wählbar
 * @param guess Vermutung der App, wird hervorgehoben
 * @param isCompact niedrige Kacheln, wenn darüber noch ein Bild Platz braucht
 */
@Composable
fun LanguageGrid(except: Language? = null, guess: Language? = null, isCompact: Boolean = false, onPick: (Language) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in Language.entries.chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (language in row) {
                val isGuess = language == guess
                Surface(
                    onClick = { onPick(language) },
                    enabled = language != except,
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.large,
                    color = when {
                        isGuess -> MaterialTheme.colorScheme.primaryContainer
                        language == except -> MaterialTheme.colorScheme.surfaceContainerLow
                        else -> MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    contentColor = when {
                        isGuess -> MaterialTheme.colorScheme.onPrimaryContainer
                        language == except -> MaterialTheme.colorScheme.outline
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = if (isCompact) 6.dp else 10.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(if (isCompact) 1.dp else 4.dp),
                    ) {
                        LanguageBadge(language, if (isCompact) 26.dp else 36.dp)
                        Text(language.label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** Symbol vor Knopftext. */
@Composable
fun ButtonIcon(icon: ImageVector) {
    Icon(icon, contentDescription = null, Modifier.padding(end = 8.dp).size(20.dp))
}
