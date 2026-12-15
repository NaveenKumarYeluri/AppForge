package dev.appforge.manager.patch

import android.content.Context
import dev.appforge.manager.diagnostics.DiagnosticsLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Downloads the newest signed patch bundle from the GitHub release feed.
 *
 * The bundle is verified before installation. A failed download, bad signature,
 * or incompatible API leaves the existing (built-in or installed) patches in
 * place, so updating patches never breaks the Manager.
 */
object PatchBundleUpdater {

    private const val OWNER = "NaveenKumarYeluri"
    private const val REPO = "AppForge"
    private const val LATEST_RELEASE = "https://api.github.com/repos/$OWNER/$REPO/releases/latest"

    private const val BUNDLE_ASSET = "appforge-patch-bundle.jar"
    private const val SIGNATURE_ASSET = "appforge-patch-bundle.sig"

    /** Outcome of a manual or automatic patch-bundle check. */
    sealed class Result {
        data class Updated(val version: String) : Result()
        data class UpToDate(val version: String?) : Result()
        data class Failed(val reason: String) : Result()
    }

    /** Checks the release feed and installs a newer verified bundle if present. */
    suspend fun checkForUpdate(context: Context): Result = withContext(Dispatchers.IO) {
        val cache = File(context.cacheDir, "patch-bundle-update").apply { mkdirs() }
        val downloadedBundle = File(cache, "bundle.jar")
        val downloadedSignature = File(cache, "bundle.sig")
        try {
            val release = JSONObject(httpGet(LATEST_RELEASE))
            val assets = release.optJSONArray("assets")
                ?: return@withContext Result.Failed("Latest release has no assets")

            var bundleUrl: String? = null
            var signatureUrl: String? = null
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                when (asset.optString("name")) {
                    BUNDLE_ASSET -> bundleUrl = asset.optString("browser_download_url")
                    SIGNATURE_ASSET -> signatureUrl = asset.optString("browser_download_url")
                }
            }

            val jarUrl = bundleUrl?.takeIf { it.isNotBlank() }
                ?: return@withContext Result.Failed("Latest release has no patch bundle")
            val sigUrl = signatureUrl?.takeIf { it.isNotBlank() }
                ?: return@withContext Result.Failed("Latest release has no bundle signature")

            download(jarUrl, downloadedBundle)
            download(sigUrl, downloadedSignature)

            val manifest = PatchBundleStore.readManifest(downloadedBundle)
                ?: return@withContext Result.Failed("Downloaded patch bundle is invalid")
            if (manifest.bundleVersion == PatchBundleStore.installedVersion(context)) {
                return@withContext Result.UpToDate(manifest.bundleVersion)
            }

            val installed = PatchBundleStore.install(context, downloadedBundle, downloadedSignature)
                ?: return@withContext Result.Failed(
                    "Bundle signature or compatibility check failed"
                )
            Result.Updated(installed.bundleVersion)
        } catch (e: Exception) {
            Result.Failed(e.message?.takeIf { it.isNotBlank() } ?: "Update check failed")
        } finally {
            downloadedBundle.delete()
            downloadedSignature.delete()
        }
    }

    /** Convenience wrapper used by background auto-checks. */
    suspend fun checkAndInstall(context: Context): Boolean =
        checkForUpdate(context) is Result.Updated

    private fun httpGet(url: String): String {
        val connection = open(url)
        return try {
            if (connection.responseCode !in 200..299) {
                throw IOException("GitHub returned HTTP ${connection.responseCode}")
            }
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun download(url: String, destination: File) {
        val connection = open(url)
        try {
            if (connection.responseCode !in 200..299) {
                throw IOException("Download failed: HTTP ${connection.responseCode}")
            }
            destination.outputStream().use { output ->
                connection.inputStream.use { input -> input.copyTo(output) }
            }
            check(destination.length() > 0) { "Downloaded patch bundle is empty" }
        } finally {
            connection.disconnect()
        }
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 60_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "AppForge-Manager")
        }
}