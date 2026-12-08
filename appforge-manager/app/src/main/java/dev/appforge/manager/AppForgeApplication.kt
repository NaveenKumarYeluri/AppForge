package dev.appforge.manager

import android.app.Application
import dev.appforge.manager.patch.PatchRepository

class AppForgeApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Load a verified downloaded patch bundle before the UI asks for patches.
        PatchRepository.refresh(this)
    }
}

