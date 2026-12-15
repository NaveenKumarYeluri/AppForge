package dev.appforge.manager

import android.app.Application
import android.os.Build
import dev.appforge.manager.diagnostics.DiagnosticsLog
import dev.appforge.manager.patch.PatchRepository

class AppForgeApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Load a verified downloaded patch bundle before the UI asks for patches.
        PatchRepository.refresh(this)
        logEnvironment()
    }

    private fun logEnvironment() {
        if (!DiagnosticsLog.isEnabled(this)) return
        DiagnosticsLog.log(
            this,
            "ENV",
            "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}), " +
                "${Build.MANUFACTURER} ${Build.MODEL}, bundle=${PatchRepository.bundleVersion() ?: "built-in"}"
        )
        val packages = listOf(
            "dev.appforge.manager",
            "com.google.android.youtube",
            "com.google.android.youtube.appforge",
            "app.revanced.android.gms",
            "com.google.android.gms",
            "com.android.vending"
        )
        for (pkg in packages) {
            runCatching {
                val info = packageManager.getPackageInfo(pkg, 0)
                DiagnosticsLog.log(
                    this,
                    "PKG",
                    "$pkg versionName=${info.versionName} versionCode=${info.longVersionCode}"
                )
            }.onFailure {
                DiagnosticsLog.log(this, "PKG", "$pkg not installed")
            }
        }
    }
}