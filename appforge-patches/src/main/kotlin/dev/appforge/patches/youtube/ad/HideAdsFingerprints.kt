package dev.appforge.patches.youtube.ad

import com.android.tools.smali.dexlib2.Opcode
import dev.appforge.patcher.fingerprint.MethodFingerprint

/**
 * Fingerprints for locating ad-serving and banner ad methods in YouTube.
 *
 * Each target is named (for diagnostics) and uses `stringsAny` so it survives
 * renames of individual constants. The primary fingerprint is specific; the
 * fallbacks trade precision for resilience when a version drops a string.
 */
object HideAdsFingerprints {

    /** Void method that kicks off in-stream ad playback. */
    val videoAdFingerprint = MethodFingerprint.build {
        name("videoAdTrigger")
        returnType("V")
        strings("ad_break")
        stringsAny("advancement_banner", "ad_banner", "ad_break_request")
        opcodes(Opcode.CONST_STRING, Opcode.INVOKE_VIRTUAL)
        alternatives(
            listOf(
                MethodFingerprint.build {
                    name("videoAdTrigger#fallback")
                    returnType("V")
                    stringsAny(
                        "ad_break", "ad_banner", "advancement_banner",
                        "ad_break_request", "ad_interstitial"
                    )
                    opcodes(Opcode.CONST_STRING, Opcode.INVOKE_VIRTUAL)
                }
            )
        )
    }

    /** Void method that binds a promoted/sponsored card into the feed. */
    val bannerAdFingerprint = MethodFingerprint.build {
        name("bannerAdBinder")
        returnType("V")
        strings("ad_element")
        stringsAny("promoted_sparkles_text_ad", "sponsored", "promoted_content")
        opcodes(Opcode.CONST_STRING, Opcode.INVOKE_VIRTUAL)
    }

    /** Boolean guard that reports whether the current playback is an ad. */
    val isAdPlaybackFingerprint = MethodFingerprint.build {
        name("isAdPlayback")
        returnType("Z")
        stringsAny("playback_is_ad", "is_ad_playing", "ad_playback")
        opcodes(Opcode.CONST_STRING, Opcode.RETURN)
    }
}
