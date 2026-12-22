package io.github.jofly.duofly.ui.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.jofly.duofly.AppContainer
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.files.SortProgress
import io.github.jofly.duofly.search.Hits
import io.github.jofly.duofly.search.QuestionSearch
import io.github.jofly.duofly.search.SearchQuery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transform

class SearchState(
    val text: String,
    val query: SearchQuery,
    /** null heißt: in allen Sprachen gesucht */
    val only: Language?,
    /** Sprachen, in denen es Bilder gibt; die zuletzt gelernte zuerst. */
    val languages: List<Language>,
    val hits: Hits,
)

class SearchViewModel(private val app: AppContainer, private val saved: SavedStateHandle, firstText: String) : ViewModel() {

    // Beides übersteht auch, dass Android die App im Hintergrund beendet.
    private var _text by mutableStateOf(saved[TEXT] ?: firstText)
    private var _only by mutableStateOf(Language.ofCode(saved[ONLY]))

    var text: String
        get() = _text
        set(value) {
            _text = value
            saved[TEXT] = value
        }

    /** Nur in dieser Sprache suchen; null heißt in allen. */
    var only: Language?
        get() = _only
        set(value) {
            _only = value
            saved[ONLY] = value?.code
        }

    /** Während im Hintergrund einsortiert wird, ändert sich ständig etwas; dann genügt es ab und zu. */
    private val questions = combine(Language.entries.map(app.db.shots()::observeSearchRows)) { it.toList().flatten() }.conflate().transform {
        val questions = QuestionSearch(it)
        emit(questions)
        questions.prepare()
        delay(2_000)
    }

    private val learning = app.learn.view.map { it?.language }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<SearchState?> = combine(
        questions.flowOn(Dispatchers.Default), learning, snapshotFlow { text }, snapshotFlow { only }, ::Request,
    ).mapLatest(::find).flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private class Request(val questions: QuestionSearch, val learning: Language?, val text: String, val only: Language?)

    /** Tippt man weiter, bricht die angefangene Suche ab. */
    private suspend fun find(request: Request): SearchState = with(request) {
        val job = currentCoroutineContext()
        val query = SearchQuery(text)
        // Das letzte Bild einer Sprache kann inzwischen gelöscht sein.
        val language = only?.takeIf { it in questions.languages }
        SearchState(
            text, query, language,
            languages = questions.languages.sortedByDescending { it == learning },
            hits = questions.find(query, language) { job.ensureActive() },
        )
    }

    /** Bilder, deren Text noch zu lesen ist. */
    val unread: StateFlow<Int> = app.sorter.progress.map { (it as? SortProgress.Counted)?.left ?: 0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private companion object {
        const val TEXT = "text"
        const val ONLY = "sprache"
    }
}
