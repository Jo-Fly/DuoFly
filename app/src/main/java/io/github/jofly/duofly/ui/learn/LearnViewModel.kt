package io.github.jofly.duofly.ui.learn

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.jofly.duofly.AppContainer
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.data.LanguageCount
import io.github.jofly.duofly.data.LearnMode
import io.github.jofly.duofly.data.ShotStatus
import io.github.jofly.duofly.files.SortProgress
import io.github.jofly.duofly.learn.Advance
import io.github.jofly.duofly.learn.LearnView
import io.github.jofly.duofly.learn.Scheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface LearnState {
    data object Loading : LearnState

    /** Es ist noch kein Bild einsortiert, also steht auch noch keine Sprache fest. */
    data object NoLanguage : LearnState

    /** @property end gesetzt, wenn man über das letzte Bild hinaus ist */
    data class Ready(val view: LearnView, val end: Advance?) : LearnState
}

class LearnViewModel(private val app: AppContainer) : ViewModel() {
    private val learn = app.learn
    private val shots = app.db.shots()

    private class End(val key: Long, val reason: Advance)

    /** Gilt nur für das Bild, bei dem es passiert ist; geht es weiter, ist es von selbst hinfällig. */
    private val end = MutableStateFlow<End?>(null)

    val state: StateFlow<LearnState> = flow {
        // Zuerst zurück ans Lesezeichen, dann erst etwas zeigen.
        learn.resume(fallback = null)
        emitAll(
            combine(learn.view, end) { view, end ->
                if (view == null) LearnState.NoLanguage
                else LearnState.Ready(view, end?.takeIf { it.key == view.current?.key }?.reason)
            },
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, LearnState.Loading)

    val progress: StateFlow<SortProgress> = app.sorter.progress

    /** Bilder, bei denen die App eine Entscheidung braucht. */
    val inbox: StateFlow<Int> = shots.observeStatusCounts()
        .map { counts -> counts.find { it.status == ShotStatus.UNSURE }?.count ?: 0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    init {
        viewModelScope.launch {
            // Beim allerersten Start: in der Sprache beginnen, die zuerst Bilder hat.
            if (state.first { it != LearnState.Loading } == LearnState.NoLanguage) {
                val counts = counts().first { it.isNotEmpty() }
                learn.resume(fallback = counts.maxBy { it.total }.language)
            }
        }
        viewModelScope.launch {
            // Das gezeigte Bild wurde gelöscht oder verschoben, oder eine leere Sprache füllt sich gerade.
            state.collect { state ->
                if (state is LearnState.Ready && state.view.current == null && state.view.total > 0) learn.repair()
            }
        }
    }

    fun counts(): Flow<List<LanguageCount>> =
        shots.observeLanguageCounts(Scheduler.HALF_KNOWN, System.currentTimeMillis())

    fun switchTo(language: Language) {
        viewModelScope.launch { learn.switchTo(language) }
    }

    /** @return false, wenn es nicht weiterging */
    suspend fun next(): Boolean {
        val key = (state.value as? LearnState.Ready)?.view?.current?.key ?: return false
        val advance = learn.next()
        if (advance != Advance.MOVED) end.value = End(key, advance)
        return true
    }

    suspend fun previous(): Boolean {
        if (end.value != null && (state.value as? LearnState.Ready)?.end != null) {
            end.value = null
            return true
        }
        return learn.previous()
    }

    fun rate(rating: Int, key: Long) {
        viewModelScope.launch {
            val rated = learn.rate(rating, key) ?: return@launch
            if (rated.advance != Advance.MOVED) end.value = End(key, rated.advance)
        }
    }

    /** „nach etwa 4 Bildern“ */
    suspend fun preview(rating: Int): String? =
        learn.preview(rating)?.let { (memory, step) -> Scheduler.describeReturn(memory, step, System.currentTimeMillis()) }

    fun jumpToRank(rank: Int) {
        viewModelScope.launch { learn.jumpToRank(rank) }
    }

    fun setMode(mode: LearnMode) {
        viewModelScope.launch {
            if (!learn.setMode(mode)) app.messages.show("Es gibt gerade keine schwachen Bilder")
        }
    }

    suspend fun nextDueAt(language: Language): Long? = shots.nextDueAt(language)

    fun searchAgain() = app.refresh()
}
