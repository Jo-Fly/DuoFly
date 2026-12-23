package io.github.jofly.duofly.ui.shots

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.jofly.duofly.AppContainer
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.data.QuizCounts
import io.github.jofly.duofly.data.ShotTile
import io.github.jofly.duofly.learn.JQEngine
import io.github.jofly.duofly.search.QuestionSearch
import io.github.jofly.duofly.search.SearchQuery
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
    LEARN_ROLL("Lernrolle", { it.onLearnRoll && !it.isReady }),
    WEAK("1 bis 5", { it.rating != null && it.rating <= JQEngine.STAYS_ON_ROLL }),
    GOOD("6 bis 9", { it.rating != null && it.rating > JQEngine.STAYS_ON_ROLL && !it.isReady }),
    READY("Fertig", { it.isReady }),
    GROUPED("Nachgeschlagen", { it.groupId != null }),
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
    private val view = app.learn.view.filterNotNull()

    val state: StateFlow<ShotsState?> = combine(
        view.map { it.language }.distinctUntilChanged().flatMapLatest { language ->
            shots.observeSearchRows(language).conflate().map { language to QuestionSearch(it) }
        },
        view.map { it.shot?.id }.distinctUntilChanged(),
        snapshotFlow { search },
        snapshotFlow { filter },
    ) { (language, all), markedId, search, filter ->
        val found = all.filter(SearchQuery(search)).map { Tile(it.shot, it.rank) }
        ShotsState(
            language,
            isEmpty = all.languages.isEmpty(),
            counts = ShotFilter.entries.associateWith { f -> found.count { f.matches(it.shot) } },
            tiles = found.filter { filter.matches(it.shot) },
            markedId,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun counts(): Flow<List<QuizCounts>> =
        shots.observeQuizCounts()

    fun switchTo(language: Language) {
        viewModelScope.launch { app.learn.switchTo(language) }
    }
}
