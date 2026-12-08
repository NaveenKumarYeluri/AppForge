package dev.appforge.manager.patch

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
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

    /** @return `true` when a newer bundle was verified and installed. */
    suspend fun checkAndInstall(context: Context): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val release = JSONObject(httpGet(LATEST_RELEASE) ?: return@runCatching false)
            val assets = release.optJSONArray("assets") ?: return@runCatching false

            var bundleUrl: String? = null
            var signatureUrl: String? = null
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                when (asset.optString("name")) {
                    BUNDLE_ASSET -> bundleUrl = asset.optString("browser_download_url")
                    SIGNATURE_ASSET -> signatureUrl = asset.optString("browser_download_url")
                }
            }

            val jarUrl = bundleUrl?.takeIf { it.isNotBlank() } ?: return@runCatching false
            val sigUrl = signatureUrl?.takeIf { it.isNotBlank() } ?: return@runCatching false

            val cache = File(context.cacheDir, "patch-bundle-update").apply { mkdirs() }
            val downloadedBundle = File(cache, "bundle.jar")
            val downloadedSignature = File(cache, "bundle.sig")
            try {
                download(jarUrl, downloadedBundle)
                download(sigUrl, downloadedSignature)

                val manifest = PatchBundleStore.readManifest(downloadedBundle)
                    ?: return@runCatching false
                if (manifest.bundleVersion == PatchBundleStore.installedVersion(context)) {
                    return@runCatching false
                }

                PatchBundleStore.install(context, downloadedBundle, downloadedSignature) != null
            } finally {
                downloadedBundle.delete()
                downloadedSignature.delete()
            }
        }.getOrDefault(false)
    }

    private fun httpGet(url: String): String? {
        val connection = open(url)
        return try {
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun download(url: String, destination: File) {
        val connection = open(url)
        try {
            if (connection.responseCode !in 200..299) {
                error("Download failed: HTTP ${connection.responseCode}")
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
