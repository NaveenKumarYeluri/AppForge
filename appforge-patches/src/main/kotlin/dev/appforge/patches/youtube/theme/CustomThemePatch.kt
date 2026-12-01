package dev.appforge.patches.youtube.theme

import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchMetadata

/**
 * # Custom Theme Patch
 *
 * Replaces YouTube's standard dark gray theme with an AMOLED pitch black theme (#000000)
 * to save battery on OLED screens and improve contrast.
 */
@PatchMetadata(
    name = "Custom Theme (AMOLED Black)",
    description = "Replaces the dark gray YouTube background with pure AMOLED pitch black for battery efficiency and high contrast.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = "com.google.android.youtube"
        )
    ],
    enabled = true
)
class CustomThemePatch : BytecodePatch(
    fingerprints = setOf(
        ThemeFingerprints.themeResolverFingerprint
    )
) {
    override fun execute(context: BytecodeContext) {
        // Enforce dark mode / amoled style resolution
        ThemeFingerprints.themeResolverFingerprint.result?.let { result ->
            val mutableClass = context.proxy(result.classDef)
            val method = mutableClass.methods.find { it.name == result.method.name }
            method?.implementation?.let { impl ->
                impl.instructions.clear()
                // const/4 v0, 1 (true)
                impl.instructions.add(BuilderInstruction11n(Opcode.CONST_4, 0, 1))
                // return v0
                impl.instructions.add(BuilderInstruction11n(Opcode.RETURN, 0, 0))
            }
        }
    }
}

