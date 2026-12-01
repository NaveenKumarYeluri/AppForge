package dev.appforge.patches.youtube.download

import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchMetadata

/**
 * # Download Button Patch
 *
 * Forces the download/offline button to remain visible and accessible in the video action bar.
 */
@PatchMetadata(
    name = "Download Button",
    description = "Enables the download button in the video controls and action bar for offline saving.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = "com.google.android.youtube"
        )
    ],
    enabled = true
)
class DownloadPatch : BytecodePatch(
    fingerprints = setOf(
        DownloadFingerprints.downloadButtonVisibilityFingerprint,
        DownloadFingerprints.downloadButtonActionFingerprint
    )
) {
    override fun execute(context: BytecodeContext) {
        // Force the download button visibility check to always return true (1)
        DownloadFingerprints.downloadButtonVisibilityFingerprint.result?.let { result ->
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

