package io.github.jofly.duofly.ui.help

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jofly.duofly.files.Library
import io.github.jofly.duofly.learn.JQEngine
import io.github.jofly.duofly.ui.Icons
import io.github.jofly.duofly.ui.PageBar
import io.github.jofly.duofly.ui.learn.ratingLabel
import io.github.jofly.duofly.ui.theme.ratingColors

/** Erklärt, wie die App lernt und was die Zeichen bedeuten. */
@Composable
fun HelpScreen(onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = colors.surface) {
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing), horizontalAlignment = Alignment.CenterHorizontally) {
            PageBar("Hilfe", onBack)
            Column(
                Modifier.widthIn(max = 640.dp).verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp),
                Arrangement.spacedBy(28.dp),
            ) {
                Section("Fragentopf und Lernrolle") {
                    Body(
                        "Im Fragentopf liegen alle Karten einer Sprache, die noch nicht fertig sind. Daraus kommen ein paar auf die " +
                            "Lernrolle, deinen Kartenstapel auf der Hand.",
                    )
                    Body(
                        "Gezeigt wird nur, was auf der Lernrolle liegt, immer mit Zufall gezogen. Verlässt eine Karte die Lernrolle, " +
                            "rückt eine zufällige aus dem Fragentopf nach.",
                    )
                    Body(
                        "Oben in der Mitte steht, wie viele Karten auf der Lernrolle und im Fragentopf liegen und wie viele fertig sind. " +
                            "Tippe darauf, um die Lernrolle zu sehen und ihre Größe zu ändern.",
                    )
                }
                Section("Bewerten") {
                    Body("Bewerte, wie gut du die Karte wusstest. Eine Sperre heißt: Der Zufall überspringt die Karte einmal.")
                    for (rating in JQEngine.RATINGS) RatingRow(rating)
                    Body("Weiterblättern ohne Bewertung ändert nichts am Lernstand. Ist der Fragentopf leer, kannst du von vorn beginnen.")
                }
                Section("Gesten") {
                    Fact(Icons.Forward, "Nach links wischen oder rechts tippen", "Nächstes Bild")
                    Fact(Icons.Back, "Nach rechts wischen oder links tippen", "Voriges Bild")
                    Fact(Icons.Search, "Doppelt tippen oder zwei Finger", "Vergrößern; nochmal doppelt tippen zeigt wieder das ganze Bild")
                    Fact(Icons.OffRoll, "Nach unten wischen", "Karte von der Lernrolle werfen. Sie bleibt im Fragentopf, das Bild bleibt.")
                }
                Section("Gruppen") {
                    Body(
                        "Hast du kurz nach einer Übung etwas nachgeschlagen, gehören die Bilder zusammen: das graue Fenster mit " +
                            "Übersetzungen in Duolingo oder eine Seite aus einem Wörterbuch.",
                    )
                    Fact(
                        Icons.Group, "Farbiger Rahmen mit „Gruppe · Bild 1 von 3“",
                        "Die Bilder kommen direkt hintereinander und zählen als eine Karte. Eine Bewertung gilt für alle.",
                        colors.tertiary,
                    )
                    Body(
                        "Lag die App falsch, löst du ein Bild unter „Mehr“ aus der Gruppe oder fasst es mit dem vorigen zusammen. " +
                            "In der Übersicht kannst du mehrere Bilder auswählen und gruppieren.",
                    )
                }
                Section("Linie über den Bildern") {
                    LinearWavyProgressIndicator(progress = { 0.6f }, Modifier.fillMaxWidth().clearAndSetSemantics { }, waveSpeed = 0.dp)
                    Body(
                        "Sie zeigt, wie weit die App im Hintergrund ist: Screenshots einsortieren, Texte lesen oder Gruppen suchen. " +
                            "Du kannst dabei weiterlernen. Antippen führt in die Einstellungen, ebenso die Benachrichtigung.",
                    )
                }
                Section("Lernstand oder Bilddatei") {
                    Fact(
                        Icons.OffRoll, "Nur Lernstand",
                        "Bewerten, von der Lernrolle werfen, gruppieren, von vorn beginnen. Das steht nur in der Datenbank der App, " +
                            "geht sofort und ohne Rückfrage.",
                        colors.tertiary,
                    )
                    Fact(
                        Icons.Trash, "Ändert die Bilddatei",
                        "Im Menü rot. Vor dem Löschen fragt die App immer. Gelöschtes liegt ${Library.TRASH_DAYS} Tage im Papierkorb " +
                            "und lässt sich so lange zurückholen.",
                        colors.error,
                    )
                }
                Section("Ordner") {
                    Body(
                        "In den Einstellungen wählst du, wo die App nach neuen Screenshots sucht. Du kannst DCIM/Screenshots abwählen und " +
                            "einen eigenen Ordner hinzufügen. Schon einsortierte Bilder bleiben dabei erhalten.",
                    )
                    Body("Ist sich die App bei der Sprache nicht sicher, liegt das Bild im Eingang und du entscheidest.")
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLargeEmphasized)
        content()
    }
}

@Composable
private fun Body(text: String) = Text(text, style = MaterialTheme.typography.bodyLarge)

@Composable
private fun Fact(icon: ImageVector, title: String, text: String, tint: Color = MaterialTheme.colorScheme.primary) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(icon, contentDescription = null, Modifier.padding(top = 2.dp).size(24.dp), tint = tint)
        Column {
            Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RatingRow(rating: Int) {
    val ratings = MaterialTheme.ratingColors
    Row(Modifier.semantics(mergeDescendants = true) { }, Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Surface(Modifier.size(36.dp), shape = RoundedCornerShape(10.dp), color = ratings.vivid(rating), contentColor = ratings.onVivid) {
            Box(contentAlignment = Alignment.Center) { Text("$rating", style = MaterialTheme.typography.titleMediumEmphasized) }
        }
        Column {
            Text(JQEngine.describe(rating).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodyLarge)
            Text(ratingLabel(rating), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
