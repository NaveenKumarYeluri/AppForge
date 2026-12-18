package dev.appforge.patches.youtube.settings

import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchException
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.YouTubePatches

/**
 * Injects the AppForge runtime settings helper and adds the settings entry to
 * YouTube's Settings screen.
 *
 * This patch is a dependency of every runtime-toggleable patch, so the settings
 * page is always present in builds that contain at least one such patch.
 */
@PatchMetadata(
    name = "AppForge Settings",
    description = "Adds an AppForge Settings page inside YouTube with runtime toggles for applied patches.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true,
    dependencies = [AppForgeSettingsManifestPatch::class]
)
class AppForgeSettingsPatch : BytecodePatch() {

    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        SettingsRuntime.injectInstall(context)
        hookSettingsActivity(context)
    }

    private fun hookSettingsActivity(context: BytecodeContext) {
        val settingsActivity = context.findClassByType(SETTINGS_ACTIVITY)
            ?: context.findClass { classDef ->
                classDef.type.endsWith("/settings/SettingsActivity;")
            }
            ?: throw PatchException("Could not locate YouTube SettingsActivity")

        var hooked = 0
        val panelMenu = settingsActivity.methods.firstOrNull { method ->
            method.name == "onCreatePanelMenu" &&
                method.parameterTypes == listOf("I", "Landroid/view/Menu;") &&
                method.implementation != null
        }
        if (panelMenu != null && injectMenuHook(context, settingsActivity, panelMenu, 2)) {
            hooked++
        }
        val optionsMenu = settingsActivity.methods.firstOrNull { method ->
            method.name == "onCreateOptionsMenu" &&
                method.parameterTypes == listOf("Landroid/view/Menu;") &&
                method.implementation != null
        }
        if (optionsMenu != null && injectMenuHook(context, settingsActivity, optionsMenu, 1)) {
            hooked++
        }
        if (hooked == 0) {
            throw PatchException("Could not hook YouTube SettingsActivity menu")
        }
    }

    /**
     * Inserts `AppForgeSettings.addSettingsMenu(this, menu)` right after the
     * super call in the activity's menu callback.
     *
     * @param menuOffset Number of registers after `this`'s call arguments; e.g.
     *                   for `(I, Menu)` this is the `this` register, then one
     *                   int argument, then the Menu argument.
     */
    private fun injectMenuHook(
        context: BytecodeContext,
        classDef: ClassDef,
        method: Method,
        argumentCount: Int
    ): Boolean {
        val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
        val impl = mutable.implementation ?: return false
        val instructions = impl.instructions.toList()
        val thisRegister = impl.registerCount - argumentCount - 1
        val menuRegister = impl.registerCount - 1
        if (thisRegister < 0 || thisRegister > 15 || menuRegister > 15) {
            throw PatchException(
                "SettingsActivity.${method.name} uses registers outside invoke-static range"
            )
        }

        var insertIndex = 0
        val superName = method.name
        for ((index, instruction) in instructions.withIndex()) {
            if (instruction.opcode != Opcode.INVOKE_SUPER &&
                instruction.opcode != Opcode.INVOKE_SUPER_RANGE
            ) {
                continue
            }
            val reference = (instruction as? ReferenceInstruction)?.reference as? MethodReference
                ?: continue
            if (reference.name == superName &&
                reference.parameterTypes == method.parameterTypes
            ) {
                insertIndex = index + 1
                break
            }
        }

        mutable.insertInstruction(
            insertIndex,
            BuilderInstruction35c(
                Opcode.INVOKE_STATIC,
                2,
                thisRegister,
                menuRegister,
                0, 0, 0,
                ImmutableMethodReference(
                    SettingsRuntime.HELPER_CLASS,
                    "addSettingsMenu",
                    listOf("Landroid/app/Activity;", "Landroid/view/Menu;"),
                    "V"
                )
            )
        )
        return true
    }

    companion object {
        private const val SETTINGS_ACTIVITY =
            "Lcom/google/android/apps/youtube/app/settings/SettingsActivity;"
    }
}
