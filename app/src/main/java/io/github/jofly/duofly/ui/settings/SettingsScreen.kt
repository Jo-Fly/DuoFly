package io.github.jofly.duofly.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.jofly.duofly.AppContainer
import io.github.jofly.duofly.BuildConfig
import io.github.jofly.duofly.background.SortService
import io.github.jofly.duofly.data.AppState
import io.github.jofly.duofly.data.ShotStatus
import io.github.jofly.duofly.files.SortProgress
import io.github.jofly.duofly.ui.IconAction
import io.github.jofly.duofly.ui.Icons
import io.github.jofly.duofly.ui.PageBar
import io.github.jofly.duofly.ui.images
import io.github.jofly.duofly.ui.learn.LearnRollSize
import java.io.File
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val app: AppContainer) : ViewModel() {
    val state: StateFlow<AppState> = app.db.state().observeApp().map { it ?: AppState() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppState())
    val ignored: StateFlow<Int> = app.db.shots().observeStatusCounts()
        .map { counts -> counts.find { it.status == ShotStatus.IGNORED }?.count ?: 0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val progress: StateFlow<SortProgress> = app.sorter.progress

    /** Ordner, die die App ohne Zutun kennt. */
    fun usualFolders(): List<File> = app.folders.usual()

    fun setFolderUsed(folder: File, isUsed: Boolean) {
        app.scope.launch {
            app.library.setFolderSkipped(folder.path, isSkipped = !isUsed)
            if (isUsed) app.refresh()
        }
    }

    fun setLearnRollSize(size: Int) {
        app.scope.launch { app.learn.setLearnRollSize(size) }
    }

    fun shortPath(file: File): String {
        val storage = app.folders.storage
        return when {
            file == storage -> "Ganzer Gerätespeicher"
            file.startsWith(storage) -> file.toRelativeString(storage)
            else -> ("SD-Karte/" + file.path.removePrefix("/storage/").substringAfter('/', "")).trimEnd('/')
        }
    }

    fun setAutoSort(isOn: Boolean) {
        app.scope.launch {
            app.library.changeSettings { it.copy(autoSort = isOn) }
            app.refresh()
        }
    }

    fun sortNow() = app.sortNow()

    fun addFolder(tree: Uri) {
        app.scope.launch {
            val folder = app.folders.ofDocument(tree.authority, DocumentsContract.getTreeDocumentId(tree))
            if (folder == null || folder.listFiles() == null) {
                app.messages.show("Diesen Ordner kann die App nicht lesen")
            } else {
                app.library.addFolder(folder.path)
                app.refresh()
            }
        }
    }

    fun removeFolder(path: String) {
        app.scope.launch {
            app.library.removeFolder(path)
            app.messages.show("Ordner entfernt. Seine Bilder bleiben, wo sie sind.", "Rückgängig") {
                app.library.addFolder(path)
                app.refresh()
            }
        }
    }

    fun backUpNow() {
        app.scope.launch {
            app.messages.show(if (app.backup.save()) "Gesichert" else "Die Sicherung ließ sich nicht schreiben")
        }
    }
}

@Composable
fun SettingsScreen(model: SettingsViewModel, onBack: () -> Unit, onIgnored: () -> Unit, onHelp: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val ignored by model.ignored.collectAsStateWithLifecycle()
    val progress by model.progress.collectAsStateWithLifecycle()
    var showsLicences by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(PickFolder()) { it?.let(model::addFolder) }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
            PageBar("Einstellungen", onBack)
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(20.dp)) {
                Group("Lernen") {
                    entry(Icons.Help, "Hilfe", "Fragentopf, Lernrolle, Bewertung, Gesten, Gruppen", onClick = onHelp)
                }
                Surface(shape = MaterialTheme.shapes.large, color = rowColor) {
                    LearnRollSize(state.learnRollSize, model::setLearnRollSize, Modifier.padding(16.dp))
                }
                Group("Einsortieren") {
                    toggle(
                        "Neue Screenshots von selbst einsortieren", "Auch wenn die App zu ist, wenige Minuten nach der Aufnahme",
                        state.autoSort, model::setAutoSort,
                    )
                    entry(
                        Icons.Search, "Jetzt suchen",
                        when (val now = progress) {
                            is SortProgress.Counted -> "${SortService.title(now)}: ${SortService.describe(now)}"
                            SortProgress.Searching -> "Ordner werden durchgesehen"
                            SortProgress.Idle -> state.lastScanAt.takeIf { it > 0 }?.let { "Zuletzt ${ago(it)}" }
                        },
                        onClick = model::sortNow,
                    )
                    entry(Icons.Exclude, "Nicht einsortiert", notDuolingo(ignored), onClick = onIgnored)
                }
                Group("Ordner") {
                    for (folder in model.usualFolders()) {
                        val isUsed = folder.path !in state.skippedFolders
                        toggle(
                            model.shortPath(folder),
                            if (isUsed) "Neue Screenshots werden hier gesucht" else "Abgewählt. Schon einsortierte Bilder bleiben.",
                            isUsed,
                        ) { model.setFolderUsed(folder, it) }
                    }
                    for (folder in state.extraFolders) entry(
                        Icons.Folder, model.shortPath(File(folder)), "Von dir hinzugefügt",
                        trailing = { IconAction(Icons.Close, "Ordner entfernen", { model.removeFolder(folder) }) },
                    )
                    entry(Icons.Add, "Ordner hinzufügen", "Zum Beispiel für alte Screenshots") {
                        try {
                            picker.launch(null)
                        } catch (e: ActivityNotFoundException) {
                            // Auf diesem Gerät gibt es keine Ordnerauswahl; die üblichen Ordner gehen trotzdem.
                        }
                    }
                }
                Group("Sicherung") {
                    entry(
                        Icons.Save, "Jetzt sichern",
                        (state.lastBackupAt.takeIf { it > 0 }?.let { "Zuletzt ${ago(it)}. " }.orEmpty()) +
                            "Lernstand, Bewertungen und Notizen liegen in Documents/DuoFly und kommen nach einer Neuinstallation von selbst zurück.",
                        onClick = model::backUpNow,
                    )
                }
                Group("Über DuoFly") {
                    entry(Icons.Lock, "Alles bleibt auf deinem Handy", "Die App hat keinen Zugang zum Internet.")
                    entry(Icons.Note, "Verwendete Software", "Version ${BuildConfig.VERSION_NAME}") { showsLicences = true }
                }
            }
        }
    }
    if (showsLicences) Licences { showsLicences = false }
}

private fun notDuolingo(count: Int) =
    if (count == 0) "Kein Bild" else "${images(count)}, ${if (count == 1) "das" else "die"} nicht nach Duolingo ${if (count == 1) "aussieht" else "aussehen"}"

/** „vor 5 Minuten“; selbst formuliert, weil die App auch auf einem englisch eingestellten Handy Deutsch spricht. */
internal fun ago(time: Long, now: Long = System.currentTimeMillis()): String {
    fun ago(count: Long, one: String, many: String) = if (count == 1L) "vor einer $one" else "vor $count $many"
    val minutes = (now - time) / 60_000
    return when {
        minutes < 1 -> "gerade eben"
        minutes < 60 -> ago(minutes, "Minute", "Minuten")
        minutes < 24 * 60 -> ago(minutes / 60, "Stunde", "Stunden")
        minutes < 48 * 60 -> "gestern"
        else -> "vor ${minutes / (24 * 60)} Tagen"
    }
}

/** Altes Android versteckt den Gerätespeicher sonst hinter einem Menüpunkt. */
private class PickFolder : ActivityResultContracts.OpenDocumentTree() {
    override fun createIntent(context: Context, input: Uri?): Intent =
        super.createIntent(context, input).putExtra("android.content.extra.SHOW_ADVANCED", true)
}

// --- Bausteine ---

/** Zeilen heben sich vom Grund ab: im Hellen heller, im Dunkeln ebenfalls heller. */
private val rowColor: Color
    @Composable get() = with(MaterialTheme.colorScheme) { if (isSystemInDarkTheme()) surfaceContainer else surfaceContainerLowest }

private class Row(val content: @Composable (index: Int, count: Int) -> Unit)

private class Rows {
    val all = ArrayList<Row>()

    fun toggle(title: String, text: String, isOn: Boolean, onChange: (Boolean) -> Unit) {
        all += Row { index, count ->
            SegmentedListItem(
                checked = isOn,
                onCheckedChange = onChange,
                shapes = ListItemDefaults.segmentedShapes(index, count),
                // Den Zustand zeigt schon der Schalter, die Zeile selbst soll nicht die Farbe wechseln.
                colors = ListItemDefaults.segmentedColors(
                    selectedContainerColor = rowColor,
                    selectedContentColor = MaterialTheme.colorScheme.onSurface,
                    selectedSupportingContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    containerColor = rowColor,
                ),
                trailingContent = { Switch(isOn, onCheckedChange = null) },
                supportingContent = { Text(text) },
            ) { Text(title) }
        }
    }

    fun entry(
        icon: ImageVector,
        title: String,
        text: String?,
        trailing: (@Composable () -> Unit)? = null,
        onClick: (() -> Unit)? = null,
    ) {
        all += Row { index, count ->
            val shapes = ListItemDefaults.segmentedShapes(index, count)
            val colors = ListItemDefaults.segmentedColors(containerColor = rowColor)
            val leading: @Composable () -> Unit = { Icon(icon, contentDescription = null, Modifier.size(24.dp)) }
            val supporting: (@Composable () -> Unit)? = text?.let { { Text(it) } }
            if (onClick == null) {
                SegmentedListItem(shapes, leadingContent = leading, trailingContent = trailing, supportingContent = supporting, colors = colors) { Text(title) }
            } else {
                SegmentedListItem(onClick, shapes, leadingContent = leading, trailingContent = trailing, supportingContent = supporting, colors = colors) { Text(title) }
            }
        }
    }
}

/** @param fill keine Composable-Funktion: Ändert sich ein Wert darin, soll die ganze Gruppe neu entstehen */
@Composable
private fun Group(title: String, fill: Rows.() -> Unit) {
    val rows = Rows().apply(fill)
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        Text(
            title, Modifier.padding(start = 16.dp, bottom = 6.dp),
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
        )
        rows.all.forEachIndexed { index, row -> row.content(index, rows.all.size) }
    }
}

private val SOFTWARE = listOf(
    "Tesseract OCR und Sprachdaten rus, ukr, ell" to "Apache-Lizenz 2.0",
    "Tesseract4Android" to "Apache-Lizenz 2.0",
    "Leptonica" to "BSD-2-Klausel-Lizenz",
    "ML Kit Texterkennung (Google)" to "ML Kit Terms of Service",
    "AndroidX und Jetpack Compose" to "Apache-Lizenz 2.0",
    "Kotlin, Coroutines, Serialization" to "Apache-Lizenz 2.0",
    "Coil" to "Apache-Lizenz 2.0",
)

@Composable
private fun Licences(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Verwendete Software") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                for ((name, licence) in SOFTWARE) Column {
                    Text(name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    Text(licence, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = { TextButton(onDismiss, shapes = ButtonDefaults.shapes()) { Text("Schließen") } },
    )
}
