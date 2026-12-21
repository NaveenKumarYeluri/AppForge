package dev.appforge.patches.youtube.ad

import com.android.tools.smali.dexlib2.Opcode
import dev.appforge.patcher.fingerprint.MethodFingerprint

/**
 * Fingerprints for the ad surfaces the Hide Ads patch can modify.
 *
 * Strings used here are YouTube's own diagnostic/analytics markers rather than
 * patch fingerprints copied from another project. The general ad filter,
 * fullscreen dialog, Shorts OS-name and guide-endpoint hooks are located from
 * the component pipeline / request builder shape in [HideAdsPatch] so they can
 * tolerate obfuscation changes between YouTube releases.
 */
object HideAdsFingerprints {

    /** Ad-break scheduler: builds the player's in-stream ad slot schedule. */
    val videoAdTriggerFingerprint = MethodFingerprint.build {
        name("videoAdTrigger")
        returnType("V")
        parameters("Ljava/util/List;")
        strings("markFillRequested", "requestEnterSlot")
        opcodes(Opcode.CONST_STRING)
        alternatives(
            listOf(
                MethodFingerprint.build {
                    name("videoAdTrigger#fill")
                    returnType("V")
                    strings("markFillRequested", "requestEnterSlot")
                }
            )
        )
    }

    /**
     * Player-bytes ad layout builder. Returning from this method early stops
     * the ad layout from being constructed (and avoids downloading the ad
     * media) while the player continues with the main video.
     */
    val playerBytesAdLayoutFingerprint = MethodFingerprint.build {
        name("playerBytesAdLayout")
        returnType("V")
        strings("Bootstrapped layout construction resulted in non PlayerBytesLayout. PlayerAds count: ")
        customFilter { method, _ ->
            method.parameterTypes.size == 1 &&
                method.parameterTypes[0].startsWith("L")
        }
        alternatives(
            listOf(
                MethodFingerprint.build {
                    name("playerBytesAdLayout#short")
                    returnType("V")
                    strings("Bootstrapped layout construction resulted in non PlayerBytesLayout.")
                    customFilter { method, _ ->
                        method.parameterTypes.size == 1 &&
                            method.parameterTypes[0].startsWith("L")
                    }
                }
            )
        )
    }
}
