package io.github.jofly.duofly.ui.learn

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.jofly.duofly.AppContainer
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.data.QuizCounts
import io.github.jofly.duofly.data.Shot
import io.github.jofly.duofly.data.ShotStatus
import io.github.jofly.duofly.files.SortProgress
import io.github.jofly.duofly.learn.LearnView
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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

    data class Ready(val view: LearnView) : LearnState
}

class LearnViewModel(private val app: AppContainer) : ViewModel() {
    private val learn = app.learn
    private val shots = app.db.shots()

    val state: StateFlow<LearnState> = flow {
        // Zuerst zurück ans Lesezeichen, dann erst etwas zeigen.
        learn.resume(fallback = null)
        emitAll(learn.view.map { if (it == null) LearnState.NoLanguage else LearnState.Ready(it) })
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
                val view = (state as? LearnState.Ready)?.view ?: return@collect
                if ((view.current == null || view.next == null) && view.counts.unAsked > 0) learn.repair()
            }
        }
    }

    fun counts(): Flow<List<QuizCounts>> = shots.observeQuizCounts()

    fun learnRoll(language: Language): Flow<List<Shot>> = shots.observeLearnRoll(language)

    fun switchTo(language: Language) {
        viewModelScope.launch { learn.switchTo(language) }
    }

    /** @return false, wenn schon die Schlusskarte zu sehen ist */
    suspend fun next(): Boolean {
        val view = (state.value as? LearnState.Ready)?.view ?: return false
        if (view.current == null) return false
        learn.next()
        return true
    }

    suspend fun previous(): Boolean = learn.previous()

    fun rate(rating: Int, key: Long) {
        viewModelScope.launch { learn.rate(rating, key) }
    }

    fun jumpTo(id: Long) {
        viewModelScope.launch { learn.jumpTo(id) }
    }

    fun setLearnRollSize(size: Int) {
        app.scope.launch { learn.setLearnRollSize(size) }
    }

    fun startAgain() {
        app.scope.launch {
            val before = learn.resetUnAskedQuestions() ?: return@launch
            app.messages.show("Alles wieder im Fragentopf", "Rückgängig") { learn.putBack(before) }
        }
    }

    fun searchAgain() = app.refresh()
}
