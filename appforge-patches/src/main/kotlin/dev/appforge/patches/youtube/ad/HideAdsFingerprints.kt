package dev.appforge.patches.youtube.ad

import com.android.tools.smali.dexlib2.Opcode
import dev.appforge.patcher.fingerprint.MethodFingerprint

/**
 * Fingerprints for the individual ad surfaces the Hide Ads patch can neutralise.
 *
 * Each surface is separate so the user can choose what to block. Anchors are
 * string constants plus a method shape; when a surface cannot be located on a
 * given YouTube version only that option is skipped.
 */
object HideAdsFingerprints {

    /** In-stream video ads / ad-slot fulfillment handler. */
    val videoAdFingerprint = MethodFingerprint.build {
        name("videoAdTrigger")
        returnType("V")
        parameters("Ljava/util/List;")
        strings("markFillRequested", "requestEnterSlot")
        opcodes(Opcode.CONST_STRING)
    }

    /** Void method that binds a promoted/sponsored feed card. */
    val feedAdFingerprint = MethodFingerprint.build {
        name("feedAdBinder")
        returnType("V")
        stringsAny("promoted_sparkles_text_ad", "ad_element", "sponsored")
        opcodes(Opcode.CONST_STRING, Opcode.INVOKE_VIRTUAL)
    }

    /** Void method that triggers an ad inside Shorts. */
    val shortsAdFingerprint = MethodFingerprint.build {
        name("shortsAdTrigger")
        returnType("V")
        stringsAny("shorts_ad", "shorts_ad_break")
        opcodes(Opcode.CONST_STRING, Opcode.INVOKE_VIRTUAL)
    }

    /** Void method that shows a banner/overlay ad above the player. */
    val overlayAdFingerprint = MethodFingerprint.build {
        name("overlayAdTrigger")
        returnType("V")
        stringsAny("banner_ad", "ad_banner", "ad_overlay")
        opcodes(Opcode.CONST_STRING, Opcode.INVOKE_VIRTUAL)
    }
}
