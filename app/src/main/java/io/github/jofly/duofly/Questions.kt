package io.github.jofly.duofly

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Eine Rückfrage, bevor sich Bilddateien ändern.
 *
 * @property other zweite Möglichkeit, etwa „Ganze Gruppe“
 */
class Question(
    val title: String,
    val text: String,
    val confirm: String,
    val other: Pair<String, () -> Unit>? = null,
    val onConfirm: () -> Unit,
)

/** Rückfragen gehören zur ganzen App, damit vor dem Löschen wirklich überall gefragt wird. */
class Questions {
    private val _open = MutableStateFlow<Question?>(null)
    val open: StateFlow<Question?> = _open.asStateFlow()

    fun ask(question: Question) {
        _open.value = question
    }

    fun close() {
        _open.value = null
    }
}
