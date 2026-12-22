package io.github.jofly.duofly.ui

import io.github.jofly.duofly.AppContainer
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.data.Shot
import io.github.jofly.duofly.files.Outcome
import kotlinx.coroutines.launch

/**
 * Dateiaktionen, wie die Oberfläche sie braucht: laufen auch nach einem Bildschirmwechsel zu Ende und
 * melden, was passiert ist, möglichst mit „Rückgängig“.
 */
class ShotActions(private val app: AppContainer) {
    private val library = app.library

    fun trash(ids: List<Long>) = act(ids, { "${images(it)} im Papierkorb" }) { library.trash(ids) }

    fun moveTo(ids: List<Long>, language: Language) =
        act(ids, { "${images(it)} nach ${language.label} verschoben" }) { library.assign(ids, language) }

    fun ignore(ids: List<Long>) = act(ids, { "${images(it)} aussortiert" }) { library.ignore(ids) }

    fun restore(ids: List<Long>) = report(ids, { "${images(it)} wiederhergestellt" }) { library.restore(ids) }

    fun deleteForever(ids: List<Long>) = report(ids, { "${images(it)} endgültig gelöscht" }) { library.deleteForever(ids) }

    fun rename(id: Long, name: String) =
        act(listOf(id), { "Umbenannt" }) { if (library.rename(id, name)) Outcome(listOf(id), 0) else Outcome(emptyList(), 1) }

    fun renameAll(ids: List<Long>, base: String) = act(ids, { "${images(it)} umbenannt" }) { library.renameAll(ids, base) }

    fun keepOnly(keepId: Long, others: List<Long>) =
        keepFirstOfEach(listOf(listOf(keepId) + others))

    fun keepFirstOfEach(groups: List<List<Long>>) =
        act(groups.flatten(), { "${images(it)} im Papierkorb" }) { library.keepFirstOfEach(groups) }

    fun resetRating(shot: Shot) {
        app.scope.launch {
            app.db.shots().clearRatings(listOf(shot.id))
            app.messages.show("Bewertung gelöscht", UNDO) { shot.memory?.let { app.db.shots().restoreMemory(shot.id, it) } }
        }
    }

    private fun act(ids: List<Long>, text: (Int) -> String, action: suspend () -> Outcome) {
        app.scope.launch {
            askForPatience(ids)
            val before = ids.chunked(500).flatMap { app.db.shots().byIds(it) }
            val outcome = action()
            tell(outcome, text) { library.putBack(before) }
        }
    }

    private fun report(ids: List<Long>, text: (Int) -> String, action: suspend () -> Outcome) {
        app.scope.launch {
            askForPatience(ids)
            tell(action(), text, undo = null)
        }
    }

    private fun askForPatience(ids: List<Long>) {
        if (ids.size > MANY) app.messages.show("Das dauert einen Moment …")
    }

    private fun tell(outcome: Outcome, text: (Int) -> String, undo: (suspend () -> Unit)?) {
        val done = outcome.done.size
        val failed = if (outcome.failed > 0) "${images(outcome.failed)} ließ${if (outcome.failed > 1) "en" else ""} sich nicht ändern" else null
        when {
            done == 0 && failed == null -> Unit
            done == 0 -> app.messages.show(failed!!)
            undo == null -> app.messages.show(listOfNotNull(text(done), failed).joinToString(", "))
            else -> app.messages.show(listOfNotNull(text(done), failed).joinToString(", "), UNDO, undo)
        }
    }

    private companion object {
        const val UNDO = "Rückgängig"
        const val MANY = 100
    }
}
