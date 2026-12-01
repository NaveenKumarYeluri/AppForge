package dev.appforge.patches.youtube.ad

import com.android.tools.smali.dexlib2.Opcode
import dev.appforge.patcher.fingerprint.MethodFingerprint

/**
 * Fingerprints for locating ad-serving and banner ad methods in YouTube.
 *
 * In YouTube, ads are injected into the playback pipeline and feed elements.
 * While obfuscation renames methods like `a()`, `b()`, the underlying strings,
 * parameters, and opcode call flows remain recognizable.
 */
object HideAdsFingerprints {

    /**
     * Matches the ad request or video ad layout trigger method.
     * Looks for references to ad-related constants and return type void.
     */
    val videoAdFingerprint = MethodFingerprint.build {
        returnType("V")
        strings("advancement_banner", "ad_break")
        opcodes(
            Opcode.CONST_STRING,
            Opcode.INVOKE_VIRTUAL
        )
    }

    /**
     * Matches the promotional banner ad item binding in YouTube feed / search results.
     */
    val bannerAdFingerprint = MethodFingerprint.build {
        returnType("V")
        strings("promoted_sparkles_text_ad", "ad_element")
        opcodes(
            Opcode.CONST_STRING,
            Opcode.INVOKE_VIRTUAL
        )
    }

    /**
     * Matches the boolean gate check `isAdPlayback()` or similar guard.
     * Often returns boolean ("Z") indicating whether the current playback state is an ad.
     */
    val isAdPlaybackFingerprint = MethodFingerprint.build {
        returnType("Z")
        strings("playback_is_ad")
        opcodes(
            Opcode.CONST_STRING,
            Opcode.RETURN
        )
    }
}

