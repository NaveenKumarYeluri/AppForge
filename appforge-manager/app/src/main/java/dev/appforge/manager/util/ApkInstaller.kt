package dev.appforge.manager.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File

/**
 * Handles invoking Android's system package installer for the newly generated patched APK.
 */
object ApkInstaller {

    /**
     * Triggers the Android package installation dialog for the given APK file.
     */
    fun installApk(context: Context, apkFile: File) {
        if (!apkFile.exists()) {
            throw IllegalArgumentException("APK file does not exist at: ${apkFile.absolutePath}")
        }

        val apkUri: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
        } else {
            Uri.fromFile(apkFile)
        }

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
        }

        context.startActivity(intent)
    }

    /**
     * Opens the system uninstall dialog for [packageName].
     *
     * Used when the installed build was signed with a different key: Android
     * will not apply an update across signing identities, so the old copy has to
     * be removed first.
     */
    fun uninstallApk(context: Context, packageName: String) {
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

