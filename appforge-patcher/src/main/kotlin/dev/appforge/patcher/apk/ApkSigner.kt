package dev.appforge.patcher.apk

import com.android.apksig.ApkSigner as ApksigEngine
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.Date
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Signs patched APKs with the **APK Signature Scheme v1 + v2 + v3**.
 *
 * ## Why all three schemes?
 * - **v1 (JAR)** — required for very old devices and for the `META-INF` files
 *   some tooling expects.
 * - **v2** — mandatory on Android 7+ and the only accepted scheme for apps
 *   targeting API 30+ on Android 11 and newer. A v1-only APK is *rejected* on
 *   modern Android, so v2 is not optional.
 * - **v3** — adds key-rotation metadata and is what modern Android prefers.
 *
 * Signing is delegated to Google's official [`apksig`][ApksigEngine] library
 * (the same code path that `apksigner` uses), which also takes care of
 * alignment and stripping any previous signature block.
 *
 * ## Key management
 * The key comes from a PKCS#12 keystore. If none is supplied, a throwaway
 * RSA-2048 key pair and 30-year self-signed certificate are generated. Callers
 * that need **stable** signatures across runs (so users can install a re-patched
 * APK over the previous one) must pass a persistent [keystorePath] or save the
 * generated keystore with [saveKeystore] and reuse it.
 *
 * @param keystorePath Optional PKCS#12 keystore containing the signing key.
 *                     When `null`, a fresh debug keystore is generated in memory.
 * @param keystorePassword Password for the keystore (and its key entry).
 */
class ApkSigner(
    keystorePath: File? = null,
    private val keystorePassword: String = "appforge"
) {
    /**
     * Alias of the signing key entry inside the keystore.
     *
     * Must be declared **before** [keyStore]: the keystore is created during
     * property initialisation, and generating one reads this alias. Declaring it
     * later left it `null` and crashed `setKeyEntry` with an NPE.
     */
    private val keyAlias = "appforge"

    /** The keystore holding the signing key and certificate. */
    private val keyStore: KeyStore = if (keystorePath != null) {
        loadKeystore(keystorePath, keystorePassword)
    } else {
        generateDebugKeystore()
    }

    /**
     * Signs [inputApk] into [outputApk] using v1 + v2 + v3 schemes.
     *
     * Any pre-existing v1 signature files copied from the source APK are removed
     * first so the new signature is the only one present.
     *
     * @throws ApkSigningException if the input is missing or signing fails.
     */
    fun sign(inputApk: File, outputApk: File) {
        if (!inputApk.exists()) {
            throw ApkSigningException("Input APK does not exist: ${inputApk.absolutePath}")
        }

        outputApk.parentFile?.mkdirs()
        // Keep the stripped copy next to the (temporary) input rather than next to
        // the final output: the output folder is user-visible through FileProvider,
        // and a leftover 90 MB file there would be surprising.
        val sanitized = File(inputApk.parentFile, "${inputApk.nameWithoutExtension}.unsigned.apk")
        val stripped = File(inputApk.parentFile, "${inputApk.nameWithoutExtension}.stripped.apk")

        try {
            stripExistingSignatures(inputApk, stripped)
            // Alignment must be done after stripping signature files and before
            // signing; apksig preserves the aligned local headers when it adds
            // the v2/v3 signature block.
            ApkAligner().align(stripped, sanitized)

            val privateKey = keyStore.getKey(keyAlias, keystorePassword.toCharArray()) as PrivateKey
            val certificate = keyStore.getCertificate(keyAlias) as X509Certificate

            val signerConfig = ApksigEngine.SignerConfig.Builder(
                "AppForge",
                privateKey,
                listOf(certificate)
            ).build()

            ApksigEngine.Builder(listOf(signerConfig))
                .setInputApk(sanitized)
                .setOutputApk(outputApk)
                .setV1SigningEnabled(true)
                .setV2SigningEnabled(true)
                .setV3SigningEnabled(true)
                .build()
                .sign()
        } catch (e: ApkSigningException) {
            throw e
        } catch (e: Exception) {
            throw ApkSigningException(
                "Failed to sign APK '${inputApk.name}': ${e.message}", e
            )
        } finally {
            sanitized.delete()
            stripped.delete()
        }
    }

    /**
     * Saves the keystore to [outputPath] so a generated key can be reused, which
     * keeps the signing identity stable across patching runs.
     */
    fun saveKeystore(outputPath: File) {
        try {
            outputPath.parentFile?.mkdirs()
            FileOutputStream(outputPath).use { fos ->
                keyStore.store(fos, keystorePassword.toCharArray())
            }
        } catch (e: Exception) {
            throw ApkSigningException(
                "Failed to save keystore to '${outputPath.name}': ${e.message}", e
            )
        }
    }

    // ── Keystore handling ────────────────────────────────────────────────

    /**
     * Generates a self-signed RSA-2048 key pair valid for 30 years, matching the
     * shape of Android Studio's debug keystore.
     */
    private fun generateDebugKeystore(): KeyStore {
        val keyPairGenerator = KeyPairGenerator.getInstance("RSA")
        keyPairGenerator.initialize(2048)
        val keyPair = keyPairGenerator.generateKeyPair()

        val issuer = X500Name("CN=AppForge, O=AppForge, C=US")
        val now = Date()
        val notAfter = Date(now.time + CERT_VALIDITY_MS)
        val serialNumber = BigInteger.valueOf(now.time)

        val certBuilder = JcaX509v3CertificateBuilder(
            issuer, serialNumber, now, notAfter, issuer, keyPair.public
        )
        // Use the platform's default JCA provider. Explicitly selecting "BC" breaks
        // on Android P+: the system BouncyCastle provider is deprecated for
        // SHA256withRSA and throws NoSuchAlgorithmException.
        val contentSigner = JcaContentSignerBuilder(SIGNATURE_ALGORITHM)
            .build(keyPair.private)
        val certificate: X509Certificate = JcaX509CertificateConverter()
            .getCertificate(certBuilder.build(contentSigner))

        val ks = KeyStore.getInstance("PKCS12")
        ks.load(null, null)
        ks.setKeyEntry(keyAlias, keyPair.private, keystorePassword.toCharArray(), arrayOf(certificate))
        return ks
    }

    /** Loads an existing PKCS#12 keystore from disk. */
    private fun loadKeystore(path: File, password: String): KeyStore {
        if (!path.exists()) {
            throw ApkSigningException("Keystore file not found: ${path.absolutePath}")
        }
        return try {
            val ks = KeyStore.getInstance("PKCS12")
            FileInputStream(path).use { fis -> ks.load(fis, password.toCharArray()) }
            ks
        } catch (e: Exception) {
            throw ApkSigningException(
                "Failed to load keystore '${path.name}': ${e.message}. " +
                    "Make sure the password is correct and the file is a valid PKCS12 keystore.",
                e
            )
        }
    }

    /**
     * Copies [source] to [destination], dropping any files that belong to an
     * existing v1 (JAR) signature so the output has exactly one signature.
     */
    private fun stripExistingSignatures(source: File, destination: File) {
        ZipFile(source).use { zip ->
            ZipOutputStream(FileOutputStream(destination)).use { out ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (isSignatureFile(entry.name)) continue

                    // Preserve the original compression: resources.arsc and already
                    // compressed media must stay STORED so apksig can align them.
                    val copy = ZipEntry(entry.name)
                    if (entry.method == ZipEntry.STORED) {
                        copy.method = ZipEntry.STORED
                        copy.size = entry.size
                        copy.compressedSize = entry.size
                        copy.crc = entry.crc
                    } else {
                        copy.method = ZipEntry.DEFLATED
                    }

                    out.putNextEntry(copy)
                    zip.getInputStream(entry).use { it.copyTo(out) }
                    out.closeEntry()
                }
            }
        }
    }

    /**
     * True for `META-INF/MANIFEST.MF` and signature files such as
     * `META-INF/CERT.SF`, `META-INF/CERT.RSA`, `.DSA` and `.EC`.
     */
    private fun isSignatureFile(name: String): Boolean {
        val upper = name.uppercase()
        if (!upper.startsWith("META-INF/")) return false
        if (upper == "META-INF/MANIFEST.MF") return true
        val simple = upper.removePrefix("META-INF/")
        if (simple.contains('/')) return false
        return simple.endsWith(".SF") || simple.endsWith(".RSA") ||
            simple.endsWith(".DSA") || simple.endsWith(".EC")
    }

    companion object {
        private const val SIGNATURE_ALGORITHM = "SHA256withRSA"
        private const val CERT_VALIDITY_MS = 30L * 365 * 24 * 60 * 60 * 1000
    }
}

/** Thrown when APK signing fails due to crypto errors, missing keystores, etc. */
class ApkSigningException(message: String, cause: Throwable? = null) :
    Exception(message, cause)
