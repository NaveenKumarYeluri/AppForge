package dev.appforge.patches.bundle

import java.io.File
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.MessageDigest

/**
 * Signs a patch bundle with the Manager release key.
 *
 * The signature is a raw `SHA256withRSA` signature over the bundle bytes. The
 * Manager verifies it against its own APK signing certificate, so the bundle is
 * trusted exactly when it was produced by the same key that signed the installed
 * Manager build.
 *
 * Usage:
 * `BundleSigner <bundle> <signatureOut> <keystore> <storePass> <alias> <keyPass>`
 */
object BundleSigner {
    @JvmStatic
    fun main(args: Array<String>) {
        require(args.size == 6) {
            "Usage: <bundle> <signatureOut> <keystore> <storePass> <alias> <keyPass>"
        }

        val bundle = File(args[0])
        val signatureFile = File(args[1])
        val keystoreFile = File(args[2])
        val storePassword = args[3]
        val alias = args[4]
        val keyPassword = args[5]

        require(bundle.isFile) { "Bundle not found: ${bundle.absolutePath}" }
        require(keystoreFile.isFile) { "Keystore not found: ${keystoreFile.absolutePath}" }

        val keyStore = KeyStore.getInstance(keystoreFile, storePassword.toCharArray())
        val privateKey = keyStore.getKey(alias, keyPassword.toCharArray()) as? PrivateKey
            ?: error("Alias '$alias' does not contain a private key")

        val signature = Signature.getInstance("SHA256withRSA")
        signature.initSign(privateKey)
        bundle.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                signature.update(buffer, 0, read)
            }
        }
        signatureFile.parentFile?.mkdirs()
        signatureFile.writeBytes(signature.sign())

        val digest = MessageDigest.getInstance("SHA-256")
        bundle.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        println("SIGNED ${bundle.name} sha256=${digest.digest().joinToString("") { "%02x".format(it) }}")
    }
}
