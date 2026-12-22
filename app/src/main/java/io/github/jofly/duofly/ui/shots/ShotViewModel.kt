package io.github.jofly.duofly.ui.shots

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.jofly.duofly.AppContainer
import io.github.jofly.duofly.data.Shot
import io.github.jofly.duofly.learn.Scheduler
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Ein einzelnes Bild mit seinem Text und der eigenen Notiz. Eingaben werden von selbst gespeichert. */
@OptIn(FlowPreview::class)
class ShotViewModel(private val app: AppContainer, private val id: Long) : ViewModel() {
    var text by mutableStateOf("")
    var note by mutableStateOf("")

    /** Zuletzt gespeicherter Stand; was davon abweicht, hat der Mensch getippt. */
    private var savedText = ""
    private var savedNote = ""

    val shot: StateFlow<Shot?> = app.db.shots().observe(id).onEach { shot ->
        if (shot == null) return@onEach
        // Kommt der erkannte Text erst jetzt, darf er keine angefangene Eingabe überschreiben.
        if (text == savedText) text = shot.text.orEmpty()
        if (note == savedNote) note = shot.note
        savedText = shot.text.orEmpty()
        savedNote = shot.note
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        viewModelScope.launch { snapshotFlow { text to note }.debounce(700).collect { save() } }
    }

    fun save() {
        val newText = text.takeIf { it != savedText }
        val newNote = note.takeIf { it != savedNote }
        if (newText == null && newNote == null) return
        savedText = text
        savedNote = note
        app.scope.launch {
            newText?.let { app.library.setText(id, it) }
            newNote?.let { app.library.setNote(id, it) }
        }
    }

    override fun onCleared() = save()

    /** „in etwa 4 Tagen“; null, wenn das Bild nicht von selbst wiederkommt */
    suspend fun comesBack(shot: Shot): String? {
        val memory = shot.memory ?: return null
        val step = shot.language?.let { app.db.state().bookmark(it)?.step } ?: 0
        return Scheduler.describeReturn(memory, step, System.currentTimeMillis())
    }

    suspend fun learnFromHere() {
        app.learn.jumpTo(id)
    }
}
