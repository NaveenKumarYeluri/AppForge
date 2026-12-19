package dev.appforge.patches.youtube.shorts

import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction
import dev.appforge.patcher.fingerprint.MethodFingerprint

/**
 * Fingerprint for the feature flag that remembers whether the user was last in
 * Shorts. Returning false stops YouTube from resuming the Shorts player at
 * startup. Ported from ReVanced's "Disable resuming Shorts on startup" patch.
 */
object ShortsStartupFingerprints {

    private const val USER_WAS_IN_SHORTS_FLAG = 45358360L

    val userWasInShortsConfigFingerprint = MethodFingerprint.build {
        name("userWasInShortsConfig")
        returnType("Z")
        accessFlags(AccessFlags.PUBLIC.value or AccessFlags.FINAL.value)
        customFilter { method, _ ->
            method.implementation?.instructions?.any { instruction ->
                instruction is WideLiteralInstruction &&
                    instruction.wideLiteral == USER_WAS_IN_SHORTS_FLAG
            } == true
        }
    }
}
