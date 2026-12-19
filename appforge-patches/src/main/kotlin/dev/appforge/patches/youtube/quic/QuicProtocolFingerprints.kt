package dev.appforge.patches.youtube.quic

import dev.appforge.patcher.fingerprint.MethodFingerprint

/** Fingerprints for Cronet's QUIC enable methods. */
object QuicProtocolFingerprints {

    val cronetEngineBuilderFingerprint = MethodFingerprint.build {
        name("cronetEnableQuic")
        parameters("Z")
        customFilter { method, _ ->
            method.definingClass == "Lorg/chromium/net/CronetEngine\$Builder;" &&
                method.name == "enableQuic"
        }
    }

    val experimentalCronetEngineBuilderFingerprint = MethodFingerprint.build {
        name("experimentalCronetEnableQuic")
        parameters("Z")
        customFilter { method, _ ->
            method.definingClass ==
                "Lorg/chromium/net/ExperimentalCronetEngine\$Builder;" &&
                method.name == "enableQuic"
        }
    }
}
