package io.github.jofly.duofly.ui.shots

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.jofly.duofly.AppContainer
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.data.LanguageCount
import io.github.jofly.duofly.data.ShotTile
import io.github.jofly.duofly.learn.Scheduler
import io.github.jofly.duofly.recognize.TextKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class ShotFilter(val label: String, val matches: (ShotTile) -> Boolean) {
    ALL("Alle", { true }),
    UNRATED("Nicht bewertet", { it.rating == null }),
    WEAK("Schwach", { it.rating != null && it.rating <= Scheduler.HALF_KNOWN }),
    GOOD("Gut", { it.rating != null && it.rating > Scheduler.HALF_KNOWN }),
    NOTED("Mit Notiz", { it.note.isNotEmpty() }),
}

class ShotsState(
    val language: Language,
    val isEmpty: Boolean,
    /** Wie viele der gesuchten Bilder jeder Filter übrig lässt. */
    val counts: Map<ShotFilter, Int>,
    val tiles: List<Tile>,
    /** Das Bild, bei dem man gerade lernt. */
    val markedId: Long?,
)

@OptIn(ExperimentalCoroutinesApi::class)
class ShotsViewModel(private val app: AppContainer) : ViewModel() {
    var search by mutableStateOf("")
    var filter by mutableStateOf(ShotFilter.ALL)

    private val shots = app.db.shots()
    private val keys = SearchKeys()
    private val view = app.learn.view.filterNotNull()

    val state: StateFlow<ShotsState?> = combine(
        view.map { it.language }.distinctUntilChanged().flatMapLatest { language ->
            shots.observeTiles(language).conflate().map { language to it }
        },
        view.map { it.shot?.id }.distinctUntilChanged(),
        snapshotFlow { search },
        snapshotFlow { filter },
    ) { (language, all), markedId, search, filter ->
        val words = TextKey.of(search).split(' ').filter { it.isNotEmpty() }
        val found = all.mapIndexed { index, tile -> Tile(tile, rank = index + 1) }
            .filter { words.isEmpty() || keys.of(it.shot).containsAll(words) }
        ShotsState(
            language,
            isEmpty = all.isEmpty(),
            counts = ShotFilter.entries.associateWith { f -> found.count { f.matches(it.shot) } },
            tiles = found.filter { filter.matches(it.shot) },
            markedId,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun String.containsAll(words: List<String>) = words.all { it in this }

    fun counts(): Flow<List<LanguageCount>> =
        shots.observeLanguageCounts(Scheduler.HALF_KNOWN, System.currentTimeMillis())

    fun switchTo(language: Language) {
        viewModelScope.launch { app.learn.switchTo(language) }
    }

    /** Vereinfachte Texte zum Suchen; für tausende Bilder nur neu berechnet, wo sich etwas geändert hat. */
    private class SearchKeys {
        private val known = HashMap<Long, Pair<ShotTile, String>>()

        fun of(tile: ShotTile): String {
            known[tile.id]?.let { (old, key) -> if (old == tile) return key }
            val name = tile.path.substringAfterLast('/').substringBeforeLast('.')
            val key = TextKey.of("${tile.text.orEmpty()} ${tile.note} $name").replace('\n', ' ')
            known[tile.id] = tile to key
            return key
        }
    }
}
