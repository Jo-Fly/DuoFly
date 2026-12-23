package io.github.jofly.duofly

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import io.github.jofly.duofly.background.SortJob
import io.github.jofly.duofly.background.SortService
import io.github.jofly.duofly.data.DuoDatabase
import io.github.jofly.duofly.files.Backup
import io.github.jofly.duofly.files.Grouper
import io.github.jofly.duofly.files.Library
import io.github.jofly.duofly.files.ScreenshotFolders
import io.github.jofly.duofly.files.SortProgress
import io.github.jofly.duofly.files.Sorter
import io.github.jofly.duofly.files.StorageAccess
import io.github.jofly.duofly.learn.LearnRepository
import io.github.jofly.duofly.recognize.ScreenshotReader
import java.io.File
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Alles, was die App genau einmal braucht. Lebt so lange wie der Prozess. */
class AppContainer(private val context: Context) {
    val messages = Messages()
    val questions = Questions()

    /** Für Arbeit, die einen Bildschirmwechsel überdauern soll. Ein Fehler darin wird gemeldet statt abzustürzen. */
    val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, error ->
            Log.e("DuoFly", "Unerwarteter Fehler", error)
            messages.show("Das hat nicht geklappt: ${error.localizedMessage ?: error.javaClass.simpleName}")
        },
    )

    val db = DuoDatabase.open(context)
    private val storage = Environment.getExternalStorageDirectory()
    private val reader = ScreenshotReader(context)
    val folders = ScreenshotFolders(storage)
    val library = Library(db, folders, ::tellGallery)
    val backup = Backup(db, File(storage, "Documents/DuoFly/duofly-sicherung.json"))
    val sorter = Sorter(db, folders, library, reader::read, backup, Grouper(db, library, reader))
    val learn = LearnRepository(db)

    /** Beobachtet, ob die App zu sehen ist; nur dann wird von selbst sortiert. */
    fun start() {
        val app = ProcessLifecycleOwner.get().lifecycle
        app.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) = refresh()

                override fun onStop(owner: LifecycleOwner) {
                    scope.launch { backup.saveIfOld() }
                }
            },
        )
        scope.launch {
            sorter.progress.collect { progress ->
                val isLong = progress is SortProgress.Counted && progress.left > WORTH_A_SERVICE
                if (isLong && app.currentState.isAtLeast(Lifecycle.State.STARTED)) SortService.start(context)
            }
        }
    }

    /** Gleicht die Ordner ab und sortiert Neues ein. Läuft schon ein Durchgang, stoßen neue Bilder dazu. */
    fun refresh() {
        if (!StorageAccess.isGranted(context)) return
        scope.launch {
            watchForNewImages()
            sort(sortNew = db.state().app()?.autoSort ?: true)
        }
    }

    /** Bittet Android, bei neuen Bildern Bescheid zu geben, sofern das gewünscht und erlaubt ist. */
    suspend fun watchForNewImages() {
        val autoSort = db.state().app()?.autoSort ?: true
        SortJob.schedule(context, isWanted = autoSort && StorageAccess.isGranted(context))
    }

    /** Sortiert jetzt ein, auch wenn das automatische Einsortieren aus ist. */
    fun sortNow() {
        scope.launch { sort(sortNew = true) }
    }

    private suspend fun sort(sortNew: Boolean) {
        if (!sorter.run(sortNew, minAge = FRESH)) {
            sorter.sync()
            learn.repair()
            return
        }
        // Gerade erst entstandene Screenshots bleiben beim ersten Mal noch liegen.
        var tries = 3
        while (sortNew && tries-- > 0 && db.shots().countNew() > 0) {
            delay(FRESH)
            sorter.run(minAge = FRESH)
        }
        learn.repair()
        reader.release()
    }

    /** Für den Hintergrund: sortiert nur, wenn sich in den Screenshot-Ordnern etwas getan hat. */
    suspend fun sortIfChanged() {
        val state = db.state().app()
        if (!StorageAccess.isGranted(context) || state?.autoSort == false) return
        // Manche Geräte merken sich Änderungen an Ordnern nur auf die Sekunde genau.
        val lastScan = (state?.lastScanAt ?: 0) - 2_000
        val hasChanged = folders.watched(library.folderChoice()).any { it.lastModified() > lastScan }
        if (!hasChanged && db.shots().countNew() == 0) return
        sorter.run(minAge = FRESH_IN_BACKGROUND)
        if (db.shots().countNew() > 0) {
            delay(FRESH_IN_BACKGROUND)
            sorter.run(minAge = FRESH_IN_BACKGROUND)
        }
        learn.repair()
        reader.release()
    }

    private fun tellGallery(files: List<File>) {
        MediaScannerConnection.scanFile(context, files.map { it.path }.toTypedArray(), null, null)
    }

    companion object {
        /** So viele Bilder lohnen eine Benachrichtigung, damit es nach dem Verlassen der App weitergeht. */
        const val WORTH_A_SERVICE = 15

        /** Frische Screenshots will man vielleicht noch teilen; außerdem muss die Datei fertig sein. */
        private const val FRESH = 5_000L
        private const val FRESH_IN_BACKGROUND = 60_000L
    }
}
