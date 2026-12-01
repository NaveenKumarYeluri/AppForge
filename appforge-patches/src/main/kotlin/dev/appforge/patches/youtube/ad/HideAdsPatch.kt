package dev.appforge.patches.youtube.ad

import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchMetadata

/**
 * # Hide Ads Patch
 *
 * Removes in-stream video ads, banner ads, and sponsored feed elements from YouTube.
 *
 * ## How it works:
 * 1. Fingerprint locates the ad playback trigger methods.
 * 2. Modifies the method implementation to neutralize ad triggers:
 *    - For void methods triggering ads, injects an early `return-void` at instruction 0.
 *    - For boolean methods like `isAdPlayback()`, replaces the return register value with `0` (false).
 */
@PatchMetadata(
    name = "Hide Ads",
    description = "Removes in-stream video ads and sponsored banner elements from YouTube feeds and video player.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = "com.google.android.youtube"
        )
    ],
    enabled = true
)
class HideAdsPatch : BytecodePatch(
    fingerprints = setOf(
        HideAdsFingerprints.videoAdFingerprint,
        HideAdsFingerprints.bannerAdFingerprint,
        HideAdsFingerprints.isAdPlaybackFingerprint
    )
) {
    override fun execute(context: BytecodeContext) {
        // 1. Neutralize Video Ad initialization by inserting return-void
        HideAdsFingerprints.videoAdFingerprint.result?.let { result ->
            val mutableClass = context.proxy(result.classDef)
            val method = mutableClass.methods.find { it.name == result.method.name }
            method?.implementation?.let { impl ->
                // Insert return-void at the start of the method
                impl.instructions.add(0, BuilderInstruction10x(Opcode.RETURN_VOID))
            }
        }

        // 2. Neutralize Banner Ad initialization by inserting return-void
        HideAdsFingerprints.bannerAdFingerprint.result?.let { result ->
            val mutableClass = context.proxy(result.classDef)
            val method = mutableClass.methods.find { it.name == result.method.name }
            method?.implementation?.let { impl ->
                impl.instructions.add(0, BuilderInstruction10x(Opcode.RETURN_VOID))
            }
        }

        // 3. Force isAdPlayback check to return false (0)
        HideAdsFingerprints.isAdPlaybackFingerprint.result?.let { result ->
            val mutableClass = context.proxy(result.classDef)
            val method = mutableClass.methods.find { it.name == result.method.name }
            method?.implementation?.let { impl ->
                impl.instructions.clear()
                // const/4 v0, 0
                impl.instructions.add(BuilderInstruction11n(Opcode.CONST_4, 0, 0))
                // return v0
                impl.instructions.add(BuilderInstruction11n(Opcode.RETURN, 0, 0))
            }
        }
    }
}

