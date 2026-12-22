package io.github.jofly.duofly.files

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat

/**
 * Zugriff auf den Screenshot-Ordner.
 *
 * Ab Android 11 dürfen Apps fremde Bilder nur mit „Zugriff auf alle Dateien“ ohne Einzelabfrage
 * verschieben; bei mehreren tausend Screenshots ist das der einzig brauchbare Weg.
 */
object StorageAccess {
    val usesSettingsPage: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    /** Klassische Berechtigungen für Android 7 bis 10. */
    val permissions = arrayOf(
        Manifest.permission.READ_EXTERNAL_STORAGE,
        Manifest.permission.WRITE_EXTERNAL_STORAGE,
    )

    fun isGranted(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            permissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
        }

    /** Die Seite mit dem Schalter „Zugriff auf alle Dateien“, möglichst gleich für diese App. */
    fun settingsPages(context: Context): List<Intent> {
        val app = Uri.fromParts("package", context.packageName, null)
        val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return listOf(details)
        return listOf(
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, app),
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
            details,
        )
    }
}
