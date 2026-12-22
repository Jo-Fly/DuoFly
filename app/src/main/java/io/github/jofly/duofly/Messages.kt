package io.github.jofly.duofly

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Eine kurze Meldung am unteren Rand, wahlweise mit einem Knopf wie „Rückgängig“. */
class Message(val text: String, val action: String? = null, val onAction: suspend () -> Unit = {})

/** Meldungen gehören zur ganzen App, damit „Rückgängig“ auch nach einem Bildschirmwechsel noch da ist. */
class Messages {
    private val _all = MutableSharedFlow<Message>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val all: Flow<Message> = _all.asSharedFlow()

    fun show(text: String, action: String? = null, onAction: suspend () -> Unit = {}) {
        _all.tryEmit(Message(text, action, onAction))
    }
}
