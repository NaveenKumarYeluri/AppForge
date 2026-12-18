package dev.appforge.patches.youtube.diag

import com.android.tools.smali.dexlib2.DexFileFactory
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.Opcodes
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchException
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.YouTubePatches
import dev.appforge.patches.youtube.settings.AppForgeSettingsPatch
import dev.appforge.patches.youtube.settings.SettingsRuntime
import java.io.File
import java.util.Base64

/**
 * Writes clone startup and Java-crash reports to `Download/AppForge/`.
 *
 * The Manager cannot read another app's logs on modern Android without ADB,
 * so this optional patch injects a tiny crash logger into the clone's
 * Application.onCreate. Those files can then be shared like any other download.
 */
@PatchMetadata(
    name = "Clone crash log",
    description = "Writes clone startup, lifecycle, crash and previous exit-reason logs to Download/AppForge/AppForge-clone-start.txt. Off by default.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    dependencies = [AppForgeSettingsPatch::class],
    enabled = true
)
class DiagnosticLoggingPatch : BytecodePatch() {

    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        SettingsRuntime.markApplied(context, SETTING_KEY)
        val helperDex = File.createTempFile("clone-diag", ".dex")
        try {
            helperDex.writeBytes(Base64.getDecoder().decode(CloneDiagDex.BASE64))
            val dex = DexFileFactory.loadDexFile(helperDex, Opcodes.getDefault())
            for (classDef in dex.classes) {
                if (context.findClassByType(classDef.type) == null) {
                    context.addClass(classDef)
                }
            }
        } finally {
            helperDex.delete()
        }

        val appClass = findApplicationClass(context)
            ?: throw PatchException("Could not locate the YouTube Application class")
        val mutableClass = context.proxy(appClass)
        val onCreate = (mutableClass.mutableDirectMethods + mutableClass.mutableVirtualMethods)
            .firstOrNull {
                it.name == "onCreate" &&
                    it.returnType == "V" &&
                    it.original.parameterTypes.isEmpty()
            } ?: throw PatchException("Application.onCreate() was not found")

        val implementation = onCreate.implementation
            ?: throw PatchException("Application.onCreate() has no body")
        val thisRegister = implementation.registerCount - 1
        onCreate.insertInstruction(
            0,
            BuilderInstruction3rc(
                Opcode.INVOKE_STATIC_RANGE,
                thisRegister,
                1,
                ImmutableMethodReference(
                    "Ldev/appforge/diag/CloneDiag;",
                    "install",
                    listOf("Landroid/content/Context;"),
                    "V"
                )
            )
        )
        onCreate.insertInstruction(
            1,
            BuilderInstruction35c(
                Opcode.INVOKE_STATIC,
                0,
                0, 0, 0, 0, 0,
                ImmutableMethodReference(
                    "Ldev/appforge/diag/CloneDiag;",
                    "logPlaybackHelperStatus",
                    emptyList(),
                    "V"
                )
            )
        )

        // MainActivity overrides finish(); log a stack trace before it closes so
        // the clone log shows which YouTube check decided to exit.
        val mainActivity = context.findClassByType(
            "Lcom/google/android/apps/youtube/app/watchwhile/MainActivity;"
        )
        if (mainActivity != null) {
            val mutableActivity = context.proxy(mainActivity)
            val finish = (mutableActivity.mutableDirectMethods +
                mutableActivity.mutableVirtualMethods)
                .firstOrNull {
                    it.name == "finish" &&
                        it.returnType == "V" &&
                        it.original.parameterTypes.isEmpty() &&
                        it.implementation != null
                }
            finish?.insertInstruction(
                0,
                BuilderInstruction35c(
                    Opcode.INVOKE_STATIC,
                    0,
                    0, 0, 0, 0, 0,
                    ImmutableMethodReference(
                        "Ldev/appforge/diag/CloneDiag;",
                        "logFinish",
                        emptyList(),
                        "V"
                    )
                )
            )
        }
    }

    companion object {
        const val SETTING_KEY = "clone_crash_log"
    }

    private fun findApplicationClass(context: BytecodeContext) =
        context.classes.firstOrNull { classDef ->
            classDef.methods.any {
                it.name == "onCreate" &&
                    it.returnType == "V" &&
                    it.parameterTypes.isEmpty()
            } && extendsApplication(context, classDef.type)
        }

    private fun extendsApplication(context: BytecodeContext, type: String): Boolean {
        var current: String? = type
        var depth = 0
        while (current != null && depth < 12) {
            if (current == "Landroid/app/Application;") return true
            val classDef = context.findClassByType(current) ?: return false
            current = classDef.superclass
            depth++
        }
        return false
    }
}