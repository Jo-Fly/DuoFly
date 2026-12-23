package io.github.jofly.duofly.ui

import io.github.jofly.duofly.AppContainer
import io.github.jofly.duofly.Question
import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.data.Shot
import io.github.jofly.duofly.files.Library
import io.github.jofly.duofly.files.Outcome
import kotlinx.coroutines.launch

/**
 * Was man mit Bildern tun kann, so wie die Oberfläche es braucht: läuft auch nach einem Bildschirmwechsel zu
 * Ende und meldet, was passiert ist, möglichst mit „Rückgängig“.
 *
 * Zwei Arten sind streng getrennt: Was Bilddateien löscht, fragt immer vorher. Was nur den Lernstand in der
 * Datenbank ändert, geht sofort und sagt das auch.
 */
class ShotActions(private val app: AppContainer) {
    private val library = app.library
    private val shots = app.db.shots()

    // --- Bilddateien löschen: immer mit Rückfrage ---

    /** @param onConfirm läuft, sobald zugestimmt wurde, etwa um die Auswahl zu leeren */
    fun trash(ids: List<Long>, onConfirm: () -> Unit = {}) {
        if (ids.isEmpty()) return
        app.scope.launch {
            val group = if (ids.size == 1) library.wholeGroups(ids) else ids
            fun answer(chosen: List<Long>): () -> Unit = {
                onConfirm()
                act(chosen, { "${images(it)} im Papierkorb" }) { library.trash(chosen) }
            }
            val isGroup = group.size > ids.size
            app.questions.ask(
                Question(
                    title = if (isGroup) "Bild löschen?" else "${images(ids.size)} löschen?",
                    text = (if (isGroup) "Es gehört zu einer Gruppe aus ${group.size} Bildern. " else "") + goesToTrash(ids.size),
                    confirm = if (isGroup) "Nur dieses Bild" else "In den Papierkorb",
                    other = if (isGroup) "Alle ${group.size} Bilder" to answer(group) else null,
                    onConfirm = answer(ids),
                ),
            )
        }
    }

    fun deleteForever(ids: List<Long>, onConfirm: () -> Unit = {}) {
        if (ids.isEmpty()) return
        app.questions.ask(
            Question("${images(ids.size)} endgültig löschen?", "Das lässt sich nicht rückgängig machen.", "Endgültig löschen") {
                onConfirm()
                report(ids, { "${images(it)} endgültig gelöscht" }) { library.deleteForever(ids) }
            },
        )
    }

    fun keepOnly(keepId: Long, others: List<Long>) = keepFirstOfEach(listOf(listOf(keepId) + others))

    fun keepFirstOfEach(groups: List<List<Long>>) {
        val spare = groups.sumOf { it.size - 1 }
        app.questions.ask(
            Question(
                title = "${images(spare)} löschen?",
                text = "Von jedem Satz bleibt ein Bild, mit der letzten Bewertung und allen Notizen. " + goesToTrash(spare),
                confirm = "In den Papierkorb",
            ) { act(groups.flatten(), { "${images(it)} im Papierkorb" }) { library.keepFirstOfEach(groups) } },
        )
    }

    private fun goesToTrash(count: Int) = if (count == 1) {
        "Die Bilddatei kommt in den Papierkorb der App und wird nach ${Library.TRASH_DAYS} Tagen endgültig gelöscht."
    } else {
        "Die Bilddateien kommen in den Papierkorb der App und werden nach ${Library.TRASH_DAYS} Tagen endgültig gelöscht."
    }

    // --- Bilddateien verschieben und umbenennen ---

    fun moveTo(ids: List<Long>, language: Language) =
        act(ids, { "${images(it)} in den Ordner ${language.label} verschoben" }) { library.assign(ids, language) }

    fun ignore(ids: List<Long>) = act(ids, { "${images(it)} aussortiert" }) { library.ignore(ids) }

    fun restore(ids: List<Long>) = report(ids, { "${images(it)} wiederhergestellt" }) { library.restore(ids) }

    fun rename(id: Long, name: String) =
        act(listOf(id), { "Umbenannt" }) { if (library.rename(id, name)) Outcome(listOf(id), 0) else Outcome(emptyList(), 1) }

    fun renameAll(ids: List<Long>, base: String) = act(ids, { "${images(it)} umbenannt" }) { library.renameAll(ids, base) }

    // --- Nur Lernstand ---

    fun resetRating(shot: Shot) {
        app.scope.launch {
            val item = shots.byId(shot.groupId ?: shot.id) ?: return@launch
            shots.clearRating(item.id)
            app.learn.repair()
            app.messages.show("Bewertung gelöscht, Bild bleibt", UNDO) {
                with(item.quiz) { shots.setQuizItem(item.id, rating, isReady, onLearnRoll, tasksBlocked) }
                item.quiz.ratedAt?.let { shots.setRatedAt(item.id, it) }
                app.learn.repair()
            }
        }
    }

    fun throwOffLearnRoll(key: Long) {
        app.scope.launch {
            val thrown = app.learn.throwOffLearnRoll(key) ?: return@launch
            val what = if (thrown.pictures > 1) "Gruppe" else "Karte"
            app.messages.show("$what von der Lernrolle geworfen, Dateien bleiben", UNDO) { app.learn.jumpTo(thrown.itemId) }
        }
    }

    fun group(ids: List<Long>) = act(ids, { "Als Gruppe zusammengefasst" }) { library.group(ids) }

    fun ungroup(id: Long) = act(listOf(id), { "Aus der Gruppe gelöst" }) {
        library.ungroup(id)
        Outcome(listOf(id), 0)
    }

    // --- Hilfen ---

    private fun act(ids: List<Long>, text: (Int) -> String, action: suspend () -> Outcome) {
        app.scope.launch {
            askForPatience(ids)
            val before = library.wholeGroups(ids).chunked(500).flatMap { shots.byIds(it) }
            val outcome = action()
            app.learn.repair()
            tell(outcome, text) {
                library.putBack(before)
                app.learn.repair()
            }
        }
    }

    private fun report(ids: List<Long>, text: (Int) -> String, action: suspend () -> Outcome) {
        app.scope.launch {
            askForPatience(ids)
            val outcome = action()
            app.learn.repair()
            tell(outcome, text, undo = null)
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
