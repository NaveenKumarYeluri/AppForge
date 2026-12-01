package dev.appforge.patcher.apk

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.Security
import java.security.cert.X509Certificate
import java.util.Base64
import java.util.Date
import java.util.jar.Attributes
import java.util.jar.JarEntry
import java.util.jar.JarFile
import java.util.jar.JarOutputStream
import java.util.jar.Manifest

/**
 * Signs an APK using JAR signing (v1 signature scheme).
 *
 * APKs **must** be signed before Android will install them. This class handles
 * the entire signing process, either using an existing keystore or by
 * generating a debug keystore automatically.
 *
 * ## How APK Signing Works (v1 / JAR Signing)
 *
 * JAR signing (used since the earliest Android versions) works like this:
 * 1. **MANIFEST.MF** — Lists every file in the APK with its SHA-256 digest.
 *    This ensures no file has been tampered with.
 * 2. **CERT.SF** — Contains a digest of the entire MANIFEST.MF plus individual
 *    section digests. This prevents someone from adding entries to the manifest.
 * 3. **CERT.RSA** — A PKCS#7 signature block that cryptographically signs
 *    CERT.SF with the developer's private key. This proves the signer's identity.
 *
 * > **Note:** This implements v1 signing only. For production apps, you should
 * > also apply v2/v3 signing using the Android SDK's `apksigner` tool, which
 * > provides stronger whole-file integrity guarantees.
 *
 * ## Usage
 * ```kotlin
 * // Auto-generate a debug keystore
 * val signer = ApkSigner()
 * signer.sign(File("unsigned.apk"), File("signed.apk"))
 *
 * // Use an existing keystore
 * val signer = ApkSigner(keystorePath = File("release.keystore"), keystorePassword = "mypass")
 * signer.sign(File("unsigned.apk"), File("signed.apk"))
 * ```
 *
 * @param keystorePath Optional path to an existing PKCS12 keystore file.
 *                     If null, a debug keystore is generated automatically.
 * @param keystorePassword Password for the keystore. Defaults to "appforge".
 */
class ApkSigner(
    keystorePath: File? = null,
    private val keystorePassword: String = "appforge"
) {
    /**
     * The keystore containing the signing key and certificate.
     *
     * A KeyStore is Java's abstraction for a database of cryptographic keys
     * and certificates. We use PKCS12 format because it's the modern standard
     * (the older JKS format is proprietary to Java).
     */
    private val keyStore: KeyStore = if (keystorePath != null) {
        loadKeystore(keystorePath, keystorePassword)
    } else {
        generateDebugKeystore()
    }

    /** The alias under which we store the signing key in the keystore. */
    private val keyAlias = "appforge"

    companion object {
        // Register BouncyCastle as a security provider so Java's crypto APIs
        // can use its algorithms. This is a one-time setup.
        init {
            if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
                Security.addProvider(BouncyCastleProvider())
            }
        }

        /** Signature algorithm used for both the certificate and JAR signing. */
        private const val SIGNATURE_ALGORITHM = "SHA256withRSA"

        /** Digest algorithm used for computing file hashes in the manifest. */
        private const val DIGEST_ALGORITHM = "SHA-256"

        /** The attribute name for SHA-256 digests in MANIFEST.MF. */
        private const val DIGEST_ATTR = "SHA-256-Digest"

        /** How long the generated debug certificate is valid (30 years in ms). */
        private const val CERT_VALIDITY_MS = 30L * 365 * 24 * 60 * 60 * 1000
    }

    /**
     * Generates a self-signed debug keystore for signing APKs.
     *
     * This creates a fresh RSA 2048-bit keypair and a self-signed X.509
     * certificate. The certificate is valid for 30 years, which matches what
     * Android Studio generates for debug builds.
     *
     * Using a debug keystore is fine for development and patching. For
     * publishing to the Play Store, you'd use a real release keystore.
     *
     * @return A [KeyStore] containing the generated key and certificate.
     */
    private fun generateDebugKeystore(): KeyStore {
        // Step 1: Generate a 2048-bit RSA key pair.
        // RSA 2048 is the minimum recommended key size for Android APK signing.
        val keyPairGenerator = KeyPairGenerator.getInstance("RSA")
        keyPairGenerator.initialize(2048)
        val keyPair = keyPairGenerator.generateKeyPair()

        // Step 2: Define the certificate's subject/issuer.
        // Since this is self-signed, the subject and issuer are the same.
        // X500Name follows the X.500 distinguished name format.
        val issuer = X500Name("CN=AppForge, O=AppForge, L=Debug, ST=Debug, C=US")

        // Step 3: Set up the certificate's validity period.
        val now = Date()
        val notBefore = now
        val notAfter = Date(now.time + CERT_VALIDITY_MS)

        // Step 4: Generate a unique serial number for the certificate.
        // Using the current timestamp ensures uniqueness for each generation.
        val serialNumber = BigInteger.valueOf(now.time)

        // Step 5: Build the X.509 v3 certificate using BouncyCastle.
        // JcaX509v3CertificateBuilder is a helper that wraps the complex
        // ASN.1 certificate structure in a developer-friendly API.
        val certBuilder = JcaX509v3CertificateBuilder(
            issuer,              // Who issued the cert (us, since self-signed)
            serialNumber,        // Unique serial number
            notBefore,           // Valid from
            notAfter,            // Valid until
            issuer,              // Subject (same as issuer for self-signed)
            keyPair.public       // The public key to embed in the certificate
        )

        // Step 6: Create a content signer that will sign the certificate
        // data with our private key using SHA-256 with RSA.
        val contentSigner = JcaContentSignerBuilder(SIGNATURE_ALGORITHM)
            .setProvider(BouncyCastleProvider.PROVIDER_NAME)
            .build(keyPair.private)

        // Step 7: Build and convert to a standard Java X509Certificate.
        val certificate: X509Certificate = JcaX509CertificateConverter()
            .setProvider(BouncyCastleProvider.PROVIDER_NAME)
            .getCertificate(certBuilder.build(contentSigner))

        // Step 8: Store the key pair and certificate in a PKCS12 keystore.
        val ks = KeyStore.getInstance("PKCS12")
        ks.load(null, null) // Initialize an empty keystore
        ks.setKeyEntry(
            keyAlias,
            keyPair.private,
            keystorePassword.toCharArray(),
            arrayOf(certificate)
        )

        return ks
    }

    /**
     * Loads an existing keystore from disk.
     *
     * @param path Path to the keystore file (PKCS12 format).
     * @param password Password to unlock the keystore.
     * @return The loaded [KeyStore].
     * @throws ApkSigningException if the keystore cannot be loaded.
     */
    private fun loadKeystore(path: File, password: String): KeyStore {
        if (!path.exists()) {
            throw ApkSigningException(
                "Keystore file not found: ${path.absolutePath}"
            )
        }

        return try {
            val ks = KeyStore.getInstance("PKCS12")
            FileInputStream(path).use { fis ->
                ks.load(fis, password.toCharArray())
            }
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
     * Signs an APK file using the v1 (JAR) signature scheme.
     *
     * This reads every entry from the input APK, computes digests, generates
     * the signature files (MANIFEST.MF, CERT.SF, CERT.RSA), and writes
     * everything to the output APK.
     *
     * @param inputApk The unsigned APK file to sign.
     * @param outputApk The destination for the signed APK.
     * @throws ApkSigningException if signing fails for any reason.
     */
    fun sign(inputApk: File, outputApk: File) {
        if (!inputApk.exists()) {
            throw ApkSigningException(
                "Input APK does not exist: ${inputApk.absolutePath}"
            )
        }

        try {
            // Retrieve the private key and certificate from the keystore
            val privateKey = keyStore.getKey(
                keyAlias, keystorePassword.toCharArray()
            ) as PrivateKey
            val certificate = keyStore.getCertificate(keyAlias) as X509Certificate

            outputApk.parentFile?.mkdirs()

            JarFile(inputApk).use { jarFile ->
                // ── Step 1: Build MANIFEST.MF ──────────────────────────────
                // The manifest lists every file in the APK along with its
                // SHA-256 digest. When Android installs the APK, it re-computes
                // these digests and verifies they match.
                val manifest = Manifest()
                manifest.mainAttributes[Attributes.Name.MANIFEST_VERSION] = "1.0"
                manifest.mainAttributes[Attributes.Name("Created-By")] = "AppForge Patcher"

                // Map to hold raw entry data so we don't have to read the JAR twice
                val entryData = mutableMapOf<String, ByteArray>()

                val entries = jarFile.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()

                    // Skip existing signature files — we're creating fresh ones.
                    // Signature files live in META-INF/ and have specific extensions.
                    if (isSignatureFile(entry.name)) continue

                    // Read the entry's raw bytes
                    val data = jarFile.getInputStream(entry).use { it.readBytes() }
                    entryData[entry.name] = data

                    // Compute the SHA-256 digest and Base64-encode it.
                    // This is the standard format used in JAR manifests.
                    val digest = MessageDigest.getInstance(DIGEST_ALGORITHM).digest(data)
                    val digestBase64 = Base64.getEncoder().encodeToString(digest)

                    // Create a manifest section for this entry
                    val attrs = Attributes()
                    attrs[Attributes.Name(DIGEST_ATTR)] = digestBase64
                    manifest.entries[entry.name] = attrs
                }

                // ── Step 2: Build CERT.SF (Signature File) ─────────────────
                // CERT.SF contains:
                // - A digest of the entire MANIFEST.MF
                // - Individual digests of each manifest section
                // This two-level structure prevents attackers from adding or
                // removing entries from the manifest without detection.
                val manifestBytes = manifestToBytes(manifest)
                val signatureFile = buildSignatureFile(manifestBytes, manifest)

                // ── Step 3: Build CERT.RSA (Signature Block) ───────────────
                // CERT.RSA is a PKCS#7 (CMS) structure containing:
                // - The X.509 certificate (so the verifier knows the public key)
                // - A digital signature of CERT.SF using our private key
                // This is what actually proves we signed the APK.
                val signatureFileBytes = manifestToBytes(signatureFile)
                val signatureBlock = createSignatureBlock(
                    signatureFileBytes, privateKey, certificate
                )

                // ── Step 4: Write the signed APK ───────────────────────────
                // We write the signature files first (META-INF/*) because some
                // Android versions expect them at the beginning of the ZIP.
                JarOutputStream(FileOutputStream(outputApk)).use { jarOut ->
                    // Write MANIFEST.MF
                    jarOut.putNextEntry(JarEntry("META-INF/MANIFEST.MF"))
                    jarOut.write(manifestBytes)
                    jarOut.closeEntry()

                    // Write CERT.SF
                    jarOut.putNextEntry(JarEntry("META-INF/CERT.SF"))
                    jarOut.write(signatureFileBytes)
                    jarOut.closeEntry()

                    // Write CERT.RSA
                    jarOut.putNextEntry(JarEntry("META-INF/CERT.RSA"))
                    jarOut.write(signatureBlock)
                    jarOut.closeEntry()

                    // Write all original (non-signature) entries
                    for ((name, data) in entryData) {
                        jarOut.putNextEntry(JarEntry(name))
                        jarOut.write(data)
                        jarOut.closeEntry()
                    }
                }
            }
        } catch (e: ApkSigningException) {
            throw e
        } catch (e: Exception) {
            throw ApkSigningException(
                "Failed to sign APK '${inputApk.name}': ${e.message}", e
            )
        }
    }

    /**
     * Saves the current keystore to a file for future reuse.
     *
     * If you auto-generated a debug keystore, saving it means you can reuse
     * the same signing identity next time (so Android treats it as an update
     * rather than a different app).
     *
     * @param outputPath Where to save the keystore file.
     * @throws ApkSigningException if saving fails.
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

    // ── Private helpers ─────────────────────────────────────────────────

    /**
     * Checks whether a ZIP entry is part of an existing JAR signature.
     *
     * When re-signing, we must strip old signature files because they'd
     * be invalid after any modification to the APK contents.
     */
    private fun isSignatureFile(name: String): Boolean {
        val upper = name.uppercase()
        return upper.startsWith("META-INF/") && (
            upper.endsWith(".SF") ||
                upper.endsWith(".RSA") ||
                upper.endsWith(".DSA") ||
                upper.endsWith(".EC") ||
                upper == "META-INF/MANIFEST.MF"
            )
    }

    /**
     * Serializes a [Manifest] to a byte array.
     *
     * We need the raw bytes of the manifest to compute digests over it.
     */
    private fun manifestToBytes(manifest: Manifest): ByteArray {
        val baos = java.io.ByteArrayOutputStream()
        manifest.write(baos)
        return baos.toByteArray()
    }

    /**
     * Builds the CERT.SF signature file.
     *
     * The signature file has:
     * - A digest of the complete MANIFEST.MF in the main attributes
     * - A digest of each individual section of the manifest
     *
     * This two-level hashing prevents manipulation of the manifest.
     */
    private fun buildSignatureFile(
        manifestBytes: ByteArray,
        manifest: Manifest
    ): Manifest {
        val sf = Manifest()
        sf.mainAttributes[Attributes.Name.SIGNATURE_VERSION] = "1.0"
        sf.mainAttributes[Attributes.Name("Created-By")] = "AppForge Patcher"

        // Digest of the entire MANIFEST.MF
        val wholeDigest = MessageDigest.getInstance(DIGEST_ALGORITHM).digest(manifestBytes)
        sf.mainAttributes[Attributes.Name("$DIGEST_ATTR-Manifest")] =
            Base64.getEncoder().encodeToString(wholeDigest)

        // Digest of each individual manifest section.
        // A "section" is the block of attributes for one entry (e.g., one file).
        // We compute the digest of each section's textual representation.
        for ((name, attrs) in manifest.entries) {
            val sectionBytes = sectionToBytes(name, attrs)
            val sectionDigest = MessageDigest.getInstance(DIGEST_ALGORITHM).digest(sectionBytes)
            val sfAttrs = Attributes()
            sfAttrs[Attributes.Name(DIGEST_ATTR)] =
                Base64.getEncoder().encodeToString(sectionDigest)
            sf.entries[name] = sfAttrs
        }

        return sf
    }

    /**
     * Converts a single manifest section (one entry's attributes) to bytes.
     *
     * A manifest section looks like:
     * ```
     * Name: path/to/file.txt
     * SHA-256-Digest: base64EncodedHash==
     * ```
     * followed by a blank line.
     */
    private fun sectionToBytes(name: String, attrs: Attributes): ByteArray {
        val sb = StringBuilder()
        sb.append("Name: $name\r\n")
        for ((key, value) in attrs) {
            sb.append("$key: $value\r\n")
        }
        sb.append("\r\n")
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    /**
     * Creates the PKCS#7 signature block (CERT.RSA).
     *
     * This is the cryptographic heart of JAR signing. It creates a CMS
     * (Cryptographic Message Syntax) signed-data structure containing:
     * 1. The signer's X.509 certificate
     * 2. A digital signature of CERT.SF computed with the private key
     *
     * We use BouncyCastle's CMS APIs for this.
     */
    private fun createSignatureBlock(
        signatureFileBytes: ByteArray,
        privateKey: PrivateKey,
        certificate: X509Certificate
    ): ByteArray {
        // Use BouncyCastle's CMS (Cryptographic Message Syntax) to build
        // a proper PKCS#7 signed-data structure
        val certHolder = org.bouncycastle.cert.jcajce.JcaX509CertificateHolder(certificate)

        // CMSSignedDataGenerator assembles all the pieces of a CMS signature
        val generator = org.bouncycastle.cms.CMSSignedDataGenerator()

        // Create a signer info builder — this ties the private key to the
        // digest/signature algorithms and the signer's certificate identity
        val signerInfoGenerator = org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder(
            org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder()
                .setProvider(BouncyCastleProvider.PROVIDER_NAME)
                .build()
        ).build(
            JcaContentSignerBuilder(SIGNATURE_ALGORITHM)
                .setProvider(BouncyCastleProvider.PROVIDER_NAME)
                .build(privateKey),
            certificate
        )
        generator.addSignerInfoGenerator(signerInfoGenerator)

        // Include the certificate so the verifier can find the public key
        generator.addCertificates(
            org.bouncycastle.cert.jcajce.JcaCertStore(listOf(certificate))
        )

        // Generate the CMS signed data.
        // `false` = detached signature (the content isn't embedded in the CMS
        // structure itself; it's the separate CERT.SF file).
        val cmsData = org.bouncycastle.cms.CMSProcessableByteArray(signatureFileBytes)
        val signedData = generator.generate(cmsData, false)

        return signedData.encoded
    }
}

/**
 * Thrown when APK signing fails due to crypto errors, missing keystores, etc.
 *
 * @param message A human-readable description of what went wrong.
 * @param cause The underlying exception, if any.
 */
class ApkSigningException(message: String, cause: Throwable? = null) :
    Exception(message, cause)
