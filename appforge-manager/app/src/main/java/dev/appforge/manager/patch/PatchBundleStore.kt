package dev.appforge.manager.patch

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import dalvik.system.DexClassLoader
import dev.appforge.manager.diagnostics.DiagnosticsLog
import dev.appforge.manager.update.UpdateChecker
import java.io.ByteArrayInputStream
import java.io.File
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.zip.ZipFile

/**
 * Stores and loads signed patch bundles.
 *
 * A bundle is trusted only when its raw `SHA256withRSA` signature verifies
 * against one of the Manager's own APK signing certificates. This ties patch
 * updates to the same release key without embedding a second secret.
 */
object PatchBundleStore {

    private const val DIR_NAME = "patch-bundles"
    private const val BUNDLE_NAME = "bundle.jar"
    private const val SIGNATURE_NAME = "bundle.sig"
    private const val MANIFEST_ENTRY = "patch-bundle.json"

    data class Loaded(
        val manifest: DynamicPatchManifest,
        val bundleFile: File,
        val classLoader: DexClassLoader
    )

    /** Version of the currently installed bundle, or `null` when none/invalid. */
    fun installedVersion(context: Context): String? {
        val bundle = bundleFile(context)
        if (!bundle.isFile) return null
        return readManifest(bundle)?.bundleVersion
    }

    /** Reads the manifest stored inside a bundle without loading its classes. */
    fun readManifest(bundle: File): DynamicPatchManifest? = runCatching {
        ZipFile(bundle).use { zip ->
            val entry = zip.getEntry(MANIFEST_ENTRY) ?: return null
            val json = zip.getInputStream(entry).use { it.readBytes().toString(Charsets.UTF_8) }
            DynamicPatchManifest.parse(json)
        }
    }.getOrNull()

    /** Loads the installed bundle when its signature and API version are valid. */
    fun load(context: Context): Loaded? {
        val bundle = bundleFile(context)
        val signature = signatureFile(context)
        if (!bundle.isFile || !signature.isFile) return null

        val manifest = readManifest(bundle)
        if (manifest == null) {
            fail(context, "manifest unreadable")
            return null
        }
        if (manifest.apiVersion != DynamicPatchManifest.API_VERSION) {
            DiagnosticsLog.log(context, "PATCH", "bundle API ${manifest.apiVersion} unsupported")
            return null
        }
        if (!managerSupports(context, manifest.minManagerVersion)) {
            DiagnosticsLog.log(context, "PATCH", "bundle requires newer Manager ${manifest.minManagerVersion}")
            return null
        }
        if (!verifySignature(context, bundle, signature)) {
            DiagnosticsLog.log(context, "PATCH", "bundle signature verification failed")
            return null
        }

        // Android 14+ refuses to load a writable DEX; bundles installed by older
        // Manager versions were left writable, so fix the mode before loading.
        bundle.setReadOnly()

        val safeVersion = manifest.bundleVersion.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val optimizedDir = File(context.codeCacheDir, "patch-bundle-dex-$safeVersion").apply { mkdirs() }
        val loader = runCatching {
            BundleDexClassLoader(
                bundle.absolutePath,
                optimizedDir.absolutePath,
                context.classLoader
            )
        }.onFailure { error ->
            DiagnosticsLog.log(context, "PATCH", "bundle classloader failed: ${error.message}")
        }.getOrNull() ?: return null

        // A bundle whose classes cannot be resolved by this Manager is treated as
        // incompatible instead of failing later while the user starts a patch.
        val classNames = manifest.apps.flatMap { app ->
            app.patches.map { it.factoryClass } + app.cloneSupportClasses
        }
        if (classNames.any { className ->
                runCatching { Class.forName(className, false, loader) }.isFailure
            }
        ) {
            DiagnosticsLog.log(context, "PATCH", "bundle classes could not be resolved")
            return null
        }

        return Loaded(manifest, bundle, loader)
    }

    private fun fail(context: Context, reason: String): Boolean {
        DiagnosticsLog.log(context, "PATCH", "bundle load failed: $reason")
        return false
    }

    /**
     * Verifies and installs [bundle]/[signature].
     *
     * @return the installed manifest, or `null` when the signature or manifest is
     *         invalid.
     */
    fun install(context: Context, bundle: File, signature: File): DynamicPatchManifest? {
        if (!signature.isFile || !verifySignature(context, bundle, signature)) return null
        val manifest = readManifest(bundle) ?: return null
        if (manifest.apiVersion != DynamicPatchManifest.API_VERSION) return null
        if (!managerSupports(context, manifest.minManagerVersion)) return null

        val dir = bundleDir(context)
        dir.mkdirs()
        val stagedBundle = File(dir, "$BUNDLE_NAME.tmp")
        val stagedSignature = File(dir, "$SIGNATURE_NAME.tmp")
        runCatching {
            bundle.copyTo(stagedBundle, overwrite = true)
            signature.copyTo(stagedSignature, overwrite = true)

            val targetBundle = bundleFile(context)
            val targetSignature = signatureFile(context)
            if (targetBundle.exists()) targetBundle.delete()
            if (targetSignature.exists()) targetSignature.delete()
            check(stagedBundle.renameTo(targetBundle)) { "Could not install patch bundle" }
            check(stagedSignature.renameTo(targetSignature)) { "Could not install signature" }
            // Android 14+ restricts dynamic code loading from writable files.
            targetBundle.setReadOnly()
        }.onFailure {
            stagedBundle.delete()
            stagedSignature.delete()
            return null
        }
        return manifest
    }

    private fun verifySignature(context: Context, bundle: File, signature: File): Boolean {
        val signatureBytes = runCatching { signature.readBytes() }.getOrNull() ?: return false
        val algorithm = runCatching {
            if (certificates(context).firstOrNull()?.publicKey?.algorithm == "EC") {
                "SHA256withECDSA"
            } else {
                "SHA256withRSA"
            }
        }.getOrDefault("SHA256withRSA")

        return certificates(context).any { certificate ->
            runCatching {
                val verifier = Signature.getInstance(algorithm)
                verifier.initVerify(certificate.publicKey)
                bundle.inputStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        verifier.update(buffer, 0, read)
                    }
                }
                verifier.verify(signatureBytes)
            }.getOrDefault(false)
        }
    }

    /** Certificates that signed the installed Manager APK. */
    private fun certificates(context: Context): List<X509Certificate> {
        val manager = context.packageManager
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = manager.getPackageInfo(
                context.packageName,
                PackageManager.GET_SIGNING_CERTIFICATES
            )
            info.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            manager.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
        } ?: return emptyList()

        val factory = CertificateFactory.getInstance("X.509")
        return signatures.mapNotNull { signature ->
            runCatching {
                factory.generateCertificate(
                    ByteArrayInputStream(signature.toByteArray())
                ) as? X509Certificate
            }.getOrNull()
        }
    }

    private fun managerSupports(context: Context, minManagerVersion: String?): Boolean {
        if (minManagerVersion.isNullOrBlank()) return true
        val current = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: return false
        return UpdateChecker.compareVersions(minManagerVersion, current) <= 0
    }

    private fun bundleDir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { mkdirs() }

    /**
     * Loads bundle classes before the Manager's built-in copies.
     *
     * `DexClassLoader` delegates to its parent first, which would return the
     * old built-in class whenever a patch class has the same name as one
     * compiled into the Manager APK. Trying the bundle first lets signed patch
     * updates actually replace built-in patch implementations.
     */
    private class BundleDexClassLoader(
        dexPath: String,
        optimizedDirectory: String,
        parent: ClassLoader
    ) : DexClassLoader(dexPath, optimizedDirectory, null, parent) {
        override fun loadClass(name: String, resolve: Boolean): Class<*> {
            synchronized(this) {
                val loaded = findLoadedClass(name)
                if (loaded != null) {
                    if (resolve) resolveClass(loaded)
                    return loaded
                }
                val bundleClass = try {
                    findClass(name)
                } catch (_: ClassNotFoundException) {
                    null
                }
                if (bundleClass != null) {
                    if (resolve) resolveClass(bundleClass)
                    return bundleClass
                }
                return super.loadClass(name, resolve)
            }
        }
    }

    private fun bundleFile(context: Context): File = File(bundleDir(context), BUNDLE_NAME)

    private fun signatureFile(context: Context): File = File(bundleDir(context), SIGNATURE_NAME)
}
