package io.github.jofly.duofly.ui.shots

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.jofly.duofly.ui.IconAction
import io.github.jofly.duofly.ui.Icons
import io.github.jofly.duofly.ui.grouped

/** Kopfzeile, solange Bilder ausgewählt sind. */
@Composable
fun SelectionBar(count: Int, onClear: () -> Unit, onAll: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconAction(Icons.Close, "Auswahl aufheben", onClear)
        Text(
            "${count.grouped()} ausgewählt",
            Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleLargeEmphasized,
            maxLines = 1,
        )
        IconAction(Icons.SelectAll, "Alle auswählen", onAll)
    }
}

class SelectionAction(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/** Schwebende Leiste mit dem, was man mit der Auswahl tun kann. */
@Composable
fun SelectionToolbar(isVisible: Boolean, actions: List<SelectionAction>, modifier: Modifier = Modifier) {
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    AnimatedVisibility(
        isVisible, modifier,
        enter = slideInVertically(spatial) { it } + fadeIn(effects),
        exit = slideOutVertically(spatial) { it } + fadeOut(effects),
    ) {
        Surface(
            Modifier.padding(16.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            shadowElevation = 6.dp,
        ) {
            Row(Modifier.padding(6.dp)) {
                for (action in actions) Column(
                    Modifier
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = action.onClick)
                        .widthIn(min = 72.dp)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Icon(action.icon, contentDescription = null)
                    Text(action.label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }
    }
}
