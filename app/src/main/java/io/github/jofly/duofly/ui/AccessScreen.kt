package io.github.jofly.duofly.ui

import android.content.ActivityNotFoundException
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.files.StorageAccess

/** Erster Start: erklärt, warum die App an die Screenshots muss, und führt zur Freigabe. */
@Composable
fun AccessScreen(onGranted: () -> Unit) {
    val context = LocalContext.current
    var wasDenied by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.all { it }) onGranted() else wasDenied = true
    }
    Surface(Modifier.fillMaxSize()) {
        EmptyPage(
            title = "Deine Screenshots, nach Sprachen sortiert",
            text = when {
                StorageAccess.usesSettingsPage ->
                    "DuoFly liest deine Duolingo-Screenshots und legt sie in Ordner für jede Sprache. " +
                        "Dafür braucht es den Zugriff auf alle Dateien. Schalte ihn auf der nächsten Seite ein und komm zurück."
                wasDenied ->
                    "Ohne Zugriff auf den Speicher kann DuoFly keine Screenshots lesen. " +
                        "Erlaube ihn in den App-Einstellungen unter „Berechtigungen“."
                else ->
                    "DuoFly liest deine Duolingo-Screenshots und legt sie in Ordner für jede Sprache. " +
                        "Dafür braucht es Zugriff auf den Speicher."
            },
            modifier = Modifier.fillMaxSize().safeDrawingPadding(),
            picture = {
                Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
                    for (language in listOf(Language.GREEK, Language.LATIN, Language.RUSSIAN)) LanguageBadge(language, 80.dp)
                }
            },
        ) {
            Button(
                onClick = {
                    if (StorageAccess.usesSettingsPage || wasDenied) openSettings(context) else request.launch(StorageAccess.permissions)
                },
                modifier = Modifier.padding(top = 12.dp),
                shapes = ButtonDefaults.shapes(),
            ) { Text(if (StorageAccess.usesSettingsPage || wasDenied) "Zur Freigabe" else "Zugriff erlauben") }
            Row(
                Modifier.padding(top = 20.dp).widthIn(max = 420.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Lock, contentDescription = null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                Text(
                    "Alles bleibt auf deinem Handy. Die App hat keinen Zugang zum Internet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Nicht jeder Hersteller hat jede Einstellungsseite; die erste vorhandene gewinnt. */
private fun openSettings(context: Context) {
    for (page in StorageAccess.settingsPages(context)) {
        try {
            context.startActivity(page)
            return
        } catch (e: ActivityNotFoundException) {
            continue
        }
    }
}
