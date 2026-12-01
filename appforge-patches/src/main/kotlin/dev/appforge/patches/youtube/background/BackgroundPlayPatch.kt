package dev.appforge.patches.youtube.background

import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchMetadata

/**
 * # Background Playback Patch
 *
 * Enables audio playback to continue when YouTube is minimized or the device screen is locked.
 *
 * ## How it works:
 * 1. Locates the background playback authorization method.
 * 2. Overrides the return value to always return `true` (`1`), bypassing premium checks.
 * 3. Neutralizes the screen-off playback cessation trigger by inserting `return-void`.
 */
@PatchMetadata(
    name = "Background Playback",
    description = "Enables uninterrupted video audio playback in the background and with the screen turned off.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = "com.google.android.youtube"
        )
    ],
    enabled = true
)
class BackgroundPlayPatch : BytecodePatch(
    fingerprints = setOf(
        BackgroundPlayFingerprints.backgroundPlaybackPolicyFingerprint,
        BackgroundPlayFingerprints.screenOffHandlerFingerprint
    )
) {
    override fun execute(context: BytecodeContext) {
        // 1. Force background policy check to return true (1)
        BackgroundPlayFingerprints.backgroundPlaybackPolicyFingerprint.result?.let { result ->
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

        // 2. Disable screen-off playback termination
        BackgroundPlayFingerprints.screenOffHandlerFingerprint.result?.let { result ->
            val mutableClass = context.proxy(result.classDef)
            val method = mutableClass.methods.find { it.name == result.method.name }
            method?.implementation?.let { impl ->
                impl.instructions.add(0, BuilderInstruction10x(Opcode.RETURN_VOID))
            }
        }
    }
}

