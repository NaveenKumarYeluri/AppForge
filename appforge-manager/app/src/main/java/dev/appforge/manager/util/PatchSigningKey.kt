package dev.appforge.manager.util

import android.content.Context
import dev.appforge.patcher.apk.ApkSigner
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest

/**
 * Owns the persistent signing key used for **patched APKs**.
 *
 * Android treats an APK as an update of an installed app only when both are
 * signed with the same key. The patcher can generate a throwaway key per run,
 * which would force users to uninstall before every re-patch. Instead we create
 * one PKCS#12 keystore on first use and keep it in the app's private storage
 * (`filesDir`), so every patched build shares the same identity.
 *
 * The key never leaves the device — it is not the same key that signs the
 * AppForge Manager itself.
 */
object PatchSigningKey {

    /** Password used to protect the on-device keystore. */
    const val PASSWORD = "appforge"

    private const val FILE_NAME = "appforge-signing.p12"

    /**
     * Returns the persistent keystore, generating it on first call.
     *
     * @param context Any context; only its app-private `filesDir` is used.
     */
    fun keystore(context: Context): File {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists() || file.length() == 0L) {
            // ApkSigner with no keystore path generates a fresh RSA 2048 key pair
            // and self-signed certificate in memory; saveKeystore persists it.
            ApkSigner(keystorePath = null, keystorePassword = PASSWORD)
                .saveKeystore(file)
        }
        return file
    }

    /**
     * SHA-256 of the certificate that signs patched APKs.
     *
     * An installed app can be updated in place only when its current signer
     * matches this certificate. Stock Google apps never do, so they must be
     * installed as clones.
     */
    fun certificateSha256(context: Context): String? = runCatching {
        val store = KeyStore.getInstance("PKCS12")
        keystore(context).inputStream().use { input ->
            store.load(input, PASSWORD.toCharArray())
        }
        val alias = store.aliases().asSequence().firstOrNull { store.isKeyEntry(it) }
            ?: return null
        val certificate = store.getCertificate(alias) ?: return null
        MessageDigest.getInstance("SHA-256")
            .digest(certificate.encoded)
            .joinToString("") { byte -> "%02x".format(byte) }
    }.getOrNull()
}
