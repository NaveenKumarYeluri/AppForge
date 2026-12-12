package dev.appforge.manager.util

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.android.apksig.ApkVerifier
import java.io.File
import java.security.MessageDigest
import java.security.cert.X509Certificate

/**
 * Compares the signing identity of a patched APK with the installed app.
 *
 * Android silently refuses an update when the two APKs are signed by different
 * keys ("App not installed"), which is confusing after reinstalling the Manager
 * or after installing a test build. The Manager uses this comparison to warn
 * before launching the installer and to offer a clean uninstall.
 */
object ApkSignatures {

    /** SHA-256 of the APK's first signer certificate, or `null` if unsigned/invalid. */
    fun apkSignerSha256(apk: File): String? = runCatching {
        val result = ApkVerifier.Builder(apk).build().verify()
        val certificate = result.signerCertificates.firstOrNull() ?: return null
        digest(certificate)
    }.getOrNull()

    /** SHA-256 of the installed package's first signer certificate. */
    fun installedSignerSha256(context: Context, packageName: String): String? = runCatching {
        val manager = context.packageManager
        val certificate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            manager.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                .signingInfo?.apkContentsSigners?.firstOrNull()
        } else {
            @Suppress("DEPRECATION")
            manager.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
                .signatures?.firstOrNull()
        } ?: return null

        val factory = java.security.cert.CertificateFactory.getInstance("X.509")
        factory.generateCertificate(certificate.toByteArray().inputStream()) as? X509Certificate
            ?: return null
    }.getOrNull()?.let { digest(it) }

    /**
     * @return `true` when an installed copy exists and is signed by a different
     *         key, `false` when it matches or is not installed, and `null` when
     *         either certificate could not be read.
     */
    fun mismatch(context: Context, packageName: String, apk: File): Boolean? {
        val installed = installedSignerSha256(context, packageName) ?: return false
        val patched = apkSignerSha256(apk) ?: return null
        return installed != patched
    }

    private fun digest(certificate: X509Certificate): String =
        MessageDigest.getInstance("SHA-256")
            .digest(certificate.encoded)
            .joinToString("") { byte -> "%02x".format(byte) }
}