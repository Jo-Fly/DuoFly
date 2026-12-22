package io.github.jofly.duofly.background

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.jofly.duofly.container
import kotlinx.coroutines.launch

/** Beim Neustart des Handys vergisst Android den Auftrag zum Einsortieren; hier wird er neu angemeldet. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.container
        val result = goAsync()
        app.scope.launch {
            try {
                app.watchForNewImages()
            } finally {
                result.finish()
            }
        }
    }
}