package io.github.jofly.duofly.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.ui.theme.badgeColors

/** Jede Sprache hat neben Buchstabe und Farbe eine eigene Form; so erkennt man sie auch ohne Farbe. */
private val Language.shape: RoundedPolygon
    get() = when (this) {
        Language.ENGLISH -> MaterialShapes.Cookie4Sided
        Language.RUSSIAN -> MaterialShapes.Sunny
        Language.UKRAINIAN -> MaterialShapes.Cookie12Sided
        Language.GREEK -> MaterialShapes.Pentagon
        Language.LATIN -> MaterialShapes.Cookie9Sided
        Language.CZECH -> MaterialShapes.Gem
        Language.FRENCH -> MaterialShapes.Clover4Leaf
        Language.ITALIAN -> MaterialShapes.Cookie6Sided
        Language.SPANISH -> MaterialShapes.Clover8Leaf
    }

/** Abzeichen einer Sprache. Wechselt die Sprache an derselben Stelle, verformt sich das alte ins neue. */
@Composable
fun LanguageBadge(language: Language, size: Dp, modifier: Modifier = Modifier) {
    var from by remember { mutableStateOf(language) }
    val progress = remember(language) { Animatable(if (from == language) 1f else 0f) }
    val morph = remember(from, language) { Morph(from.shape, language.shape) }
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(language) {
        if (from != language) {
            progress.animateTo(1f, spec)
            from = language
        }
    }
    val colors = MaterialTheme.badgeColors(language)
    val path = remember { Path() }
    Box(
        modifier
            .size(size)
            .clearAndSetSemantics { }
            .drawBehind {
                morph.toPath(progress.value, path, 0)
                path.transform(Matrix().apply { scale(this@drawBehind.size.width, this@drawBehind.size.height) })
                drawPath(path, colors.container)
            },
        contentAlignment = Alignment.Center,
    ) {
        val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        AnimatedContent(language, transitionSpec = { fadeIn(effects) togetherWith fadeOut(effects) }, label = "Buchstabe") {
            // Feste Größe: Der Buchstabe ist ein Zeichen, kein Text, und darf nicht aus der Form wachsen.
            val fontSize = with(LocalDensity.current) { (size * 0.5f).toSp() }
            Text(
                it.letter,
                color = colors.letter,
                style = TextStyle(
                    fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = fontSize, lineHeight = 1.em,
                ),
            )
        }
    }
}
