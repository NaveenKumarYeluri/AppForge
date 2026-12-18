package dev.appforge.manager.util

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import dev.appforge.manager.diagnostics.DiagnosticsLog
import java.io.File

/**
 * Installs APKs through a `PackageInstaller` session.
 *
 * On Android 12+ the session requests `USER_ACTION_NOT_REQUIRED`. When
 * AppForge Manager is the installer of record for the package (or is updating
 * itself) and the target app targets a recent API level, Android performs the
 * update without showing the install confirmation screen. If the system still
 * requires confirmation it sends `STATUS_PENDING_USER_ACTION`; that intent is
 * launched so the flow falls back to the normal prompt.
 *
 * On Android 11 and older there is no silent path for regular apps, so the
 * classic package-installer intent is used.
 */
object ApkInstaller {

    private const val ACTION_INSTALL_RESULT = "dev.appforge.manager.INSTALL_RESULT"
    private const val ACTION_CONFIRM_INSTALL = "android.content.pm.action.CONFIRM_INSTALL"
    private const val EXTRA_SESSION_ID = "android.content.pm.extra.SESSION_ID"

    /**
     * Triggers installation of [apkFile].
     *
     * @param expectedPackage Package name inside the APK, when known. Used to
     *                        request update ownership and silent replacement.
     */
    fun installApk(
        context: Context,
        apkFile: File,
        expectedPackage: String? = null
    ) {
        if (!apkFile.exists()) {
            throw IllegalArgumentException("APK file does not exist at: ${apkFile.absolutePath}")
        }

        val appContext = context.applicationContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (!appContext.packageManager.canRequestPackageInstalls()) {
                DiagnosticsLog.log(context, "INSTALL", "install permission missing; opening settings")
                openInstallPermissionSettings(appContext)
                return
            }
            installWithSessionFlow(appContext, apkFile, expectedPackage)
        } else {
            installWithIntent(appContext, apkFile)
        }
    }

    private fun openInstallPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private fun installWithSessionFlow(
        context: Context,
        apkFile: File,
        expectedPackage: String?
    ) {
        val mainHandler = Handler(Looper.getMainLooper())
        val action = "$ACTION_INSTALL_RESULT.${System.nanoTime()}"
        val packageName = expectedPackage ?: runCatching {
            context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)?.packageName
        }.getOrNull()
        val beforeStamp = packageStamp(context, packageName)
        var awaitingConfirmation = false

        val start = Runnable {
            lateinit var receiver: BroadcastReceiver
            var finished = false
            receiver = object : BroadcastReceiver() {
                override fun onReceive(receiverContext: Context, intent: Intent) {
                    val status = intent.getIntExtra(
                        PackageInstaller.EXTRA_STATUS,
                        PackageInstaller.STATUS_FAILURE
                    )
                    val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                    DiagnosticsLog.log(
                        context,
                        "INSTALL",
                        "session status=$status message=$message package=$packageName " +
                            "before=$beforeStamp awaitingConfirmation=$awaitingConfirmation"
                    )
                    when (status) {
                        PackageInstaller.STATUS_SUCCESS -> {
                            val afterStamp = packageStamp(context, packageName)
                            DiagnosticsLog.log(
                                context,
                                "INSTALL",
                                "success verification package=$packageName after=$afterStamp"
                            )
                            val text = when {
                                packageName == null ->
                                    if (awaitingConfirmation) "Installation complete" else "Updated silently"
                                beforeStamp != null && afterStamp == beforeStamp ->
                                    "Installation finished, but the installed app was not updated"
                                beforeStamp != null && afterStamp == null ->
                                    "Installation finished, but the app is not installed"
                                beforeStamp == null && afterStamp != null -> "Installed"
                                awaitingConfirmation -> "Updated"
                                else -> "Updated silently (no confirmation needed)"
                            }
                            Toast.makeText(
                                context,
                                text,
                                if (text == "Installation complete") Toast.LENGTH_SHORT
                                else Toast.LENGTH_LONG
                            ).show()
                        }
                        PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                            awaitingConfirmation = true
                            val confirm = extractConfirmIntent(intent)
                            if (confirm != null) {
                                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                runCatching { context.startActivity(confirm) }
                                    .onFailure { error ->
                                        DiagnosticsLog.log(
                                            context,
                                            "INSTALL",
                                            "could not show confirm activity: ${error.message}"
                                        )
                                        Toast.makeText(
                                            context,
                                            "Could not open the install confirmation",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                            } else {
                                DiagnosticsLog.log(
                                    context,
                                    "INSTALL",
                                    "pending user action without confirmation intent"
                                )
                                Toast.makeText(
                                    context,
                                    "Could not open the install confirmation",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                        PackageInstaller.STATUS_FAILURE_ABORTED -> {
                            Toast.makeText(context, "Installation canceled", Toast.LENGTH_SHORT).show()
                        }
                        else -> {
                            val text = message?.takeIf { it.isNotBlank() }
                                ?: "Install failed (code $status)"
                            Toast.makeText(context, text, Toast.LENGTH_LONG).show()
                        }
                    }
                    if (status != PackageInstaller.STATUS_PENDING_USER_ACTION) {
                        finished = true
                        runCatching { context.unregisterReceiver(this) }
                    }
                }
            }

            val filter = IntentFilter(action)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(receiver, filter)
            }

            Thread {
                val started = runCatching {
                    installWithSession(context, apkFile, packageName, action)
                }.onFailure { error ->
                    DiagnosticsLog.log(
                        context,
                        "INSTALL",
                        "session install failed: ${error.message}"
                    )
                }.getOrDefault(false)

                if (!started) {
                    mainHandler.post {
                        if (!finished) {
                            finished = true
                            runCatching { context.unregisterReceiver(receiver) }
                        }
                        installWithIntent(context, apkFile)
                    }
                }
            }.start()
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            start.run()
        } else {
            mainHandler.post(start)
        }
    }

    private fun packageStamp(context: Context, packageName: String?): String? {
        if (packageName.isNullOrBlank()) return null
        return runCatching {
            val info = context.packageManager.getPackageInfo(packageName, 0)
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            "$code:${info.lastUpdateTime}"
        }.getOrNull()
    }

    private fun installWithSession(
        context: Context,
        apkFile: File,
        packageName: String?,
        action: String
    ): Boolean {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(
            PackageInstaller.SessionParams.MODE_FULL_INSTALL
        )
        params.setSize(apkFile.length())
        if (!packageName.isNullOrBlank()) {
            params.setAppPackageName(packageName)
        }
        params.setOriginatingUid(Process.myUid())
        params.setInstallReason(PackageManager.INSTALL_REASON_USER)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            params.setRequireUserAction(
                PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            params.setDontKillApp(true)
            params.setRequestUpdateOwnership(true)
        }

        val sessionId = installer.createSession(params)
        var committed = false
        try {
            installer.openSession(sessionId).use { session ->
                apkFile.inputStream().buffered().use { input ->
                    session.openWrite("base.apk", 0, apkFile.length()).use { output ->
                        input.copyTo(output)
                        output.flush()
                        session.fsync(output)
                    }
                }
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    sessionId,
                    Intent(action).setPackage(context.packageName),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                )
                session.commit(pendingIntent.intentSender)
                committed = true
            }
            DiagnosticsLog.log(
                context,
                "INSTALL",
                "session committed package=${packageName ?: apkFile.name}"
            )
            return true
        } catch (error: Throwable) {
            if (!committed) {
                runCatching { installer.abandonSession(sessionId) }
            }
            throw error
        }
    }

    private fun extractConfirmIntent(intent: Intent): Intent? {
        val original = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_INTENT) as? Intent
        } ?: return null

        // Rebuild the confirmation intent to avoid Android 14+ unsafe launch
        // warnings when forwarding the system-provided intent.
        return if (original.action == ACTION_CONFIRM_INSTALL &&
            original.hasExtra(EXTRA_SESSION_ID)
        ) {
            val sessionId = original.extras?.getInt(EXTRA_SESSION_ID)
                ?: original.extras?.getLong(EXTRA_SESSION_ID)
            Intent(ACTION_CONFIRM_INSTALL).putExtra(EXTRA_SESSION_ID, sessionId)
        } else {
            original
        }
    }

    /**
     * Triggers the classic Android package installation dialog for the APK file.
     */
    private fun installWithIntent(context: Context, apkFile: File) {
        DiagnosticsLog.log(context, "INSTALL", "launching classic installer")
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
     * Returns `true` when the uninstall UI was launched. Android 9+ requires the
     * `REQUEST_DELETE_PACKAGES` permission for this to resolve; if the primary
     * intent fails we fall back to the legacy uninstall-package action and log
     * the failure instead of silently doing nothing.
     */
    fun uninstallApk(context: Context, packageName: String): Boolean {
        DiagnosticsLog.log(context, "INSTALL", "uninstall requested package=$packageName")
        val packageUri = Uri.fromParts("package", packageName, null)
        val intents = listOf(
            Intent(Intent.ACTION_DELETE, packageUri),
            Intent(Intent.ACTION_UNINSTALL_PACKAGE, packageUri).putExtra(Intent.EXTRA_RETURN_RESULT, false)
        )
        for (intent in intents) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                if (intent.resolveActivity(context.packageManager) == null) {
                    DiagnosticsLog.log(
                        context,
                        "INSTALL",
                        "uninstall action ${intent.action} unresolved"
                    )
                    continue
                }
                context.startActivity(intent)
                DiagnosticsLog.log(context, "INSTALL", "uninstall launched via ${intent.action}")
                return true
            } catch (error: Throwable) {
                DiagnosticsLog.log(
                    context,
                    "INSTALL",
                    "uninstall action ${intent.action} failed: ${error.message}"
                )
            }
        }
        Toast.makeText(
            context,
            "Could not open the system uninstaller for $packageName",
            Toast.LENGTH_LONG
        ).show()
        return false
    }
}
