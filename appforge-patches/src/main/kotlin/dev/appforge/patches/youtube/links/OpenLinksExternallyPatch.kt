package dev.appforge.patches.youtube.links

import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchException
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.YouTubePatches
import dev.appforge.patches.youtube.settings.AppForgeSettingsPatch
import dev.appforge.patches.youtube.settings.SettingsRuntime

/**
 * Prevents YouTube from binding AndroidX Custom Tabs for external links while
 * the in-app toggle is enabled, so links open in the default browser instead.
 * Ported from ReVanced's "Open links externally" patch.
 */
@PatchMetadata(
    name = "Open links externally",
    description = "Open links in the default browser instead of YouTube's in-app Custom Tab.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    dependencies = [AppForgeSettingsPatch::class],
    enabled = true
)
class OpenLinksExternallyPatch : BytecodePatch() {
    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        val helper = ImmutableMethodReference(
            SettingsRuntime.HELPER_CLASS,
            "openLinksExternally",
            listOf("Ljava/lang/String;"),
            "Ljava/lang/String;"
        )
        var patched = 0
        for (classDef in context.classes.toList()) {
            for (method in classDef.methods.toList()) {
                val instructions = method.implementation?.instructions?.toList() ?: continue
                val matches = mutableListOf<Pair<Int, Int>>()
                for ((index, instruction) in instructions.withIndex()) {
                    if (instruction.opcode != Opcode.CONST_STRING &&
                        instruction.opcode != Opcode.CONST_STRING_JUMBO
                    ) {
                        continue
                    }
                    val reference = (instruction as? ReferenceInstruction)?.reference
                        as? StringReference ?: continue
                    if (reference.string != CUSTOM_TABS_SERVICE) continue
                    val register = (instruction as? OneRegisterInstruction)?.registerA ?: continue
                    matches += index to register
                }
                if (matches.isEmpty()) continue
                val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
                for ((index, register) in matches.sortedByDescending { it.first }) {
                    mutable.insertInstruction(
                        index + 1,
                        SettingsRuntime.singleRegisterInvoke(register, helper)
                    )
                    mutable.insertInstruction(
                        index + 2,
                        BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, register)
                    )
                    patched++
                }
            }
        }
        if (patched == 0) {
            throw PatchException("Could not locate Custom Tabs service references")
        }
        SettingsRuntime.markApplied(context, SETTING_KEY)
    }

    companion object {
        const val SETTING_KEY = "open_links_externally"
        private const val CUSTOM_TABS_SERVICE =
            "android.support.customtabs.action.CustomTabsService"
    }
}
