package dev.appforge.manager.update

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Details of a newer release published on GitHub. */
data class UpdateInfo(
    val version: String,
    val downloadUrl: String,
    val releaseUrl: String
)

/**
 * Checks GitHub Releases for a newer signed build and downloads it.
 *
 * The APK is always fetched from the same repository whose releases the CI
 * pipeline publishes, so the on-device update path inherits the release signing
 * and cannot be redirected by the user.
 */
object UpdateChecker {

    private const val OWNER = "NaveenKumarYeluri"
    private const val REPO = "AppForge"
    private const val LATEST_RELEASE = "https://api.github.com/repos/$OWNER/$REPO/releases/latest"
    private const val APK_FILE_NAME = "appforge-update.apk"

    /**
     * Returns an [UpdateInfo] when the latest release is newer than the installed
     * build, or `null` when up to date / offline.
     */
    suspend fun check(context: Context): UpdateInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val body = httpGet(LATEST_RELEASE) ?: return@runCatching null
            val json = JSONObject(body)

            val latest = json.optString("tag_name").removePrefix("v").trim()
            val current = currentVersion(context)
            if (latest.isEmpty() || current == null || compareVersions(latest, current) <= 0) {
                return@runCatching null
            }

            val assets = json.optJSONArray("assets") ?: return@runCatching null
            var url: String? = null
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                if (asset.optString("name").endsWith(".apk", ignoreCase = true)) {
                    url = asset.optString("browser_download_url")
                    break
                }
            }

            url?.takeIf { it.isNotEmpty() }?.let {
                UpdateInfo(version = latest, downloadUrl = it, releaseUrl = json.optString("html_url"))
            }
        }.getOrNull()
    }

    /**
     * Downloads the update APK into the cache directory.
     *
     * @return the downloaded file, or `null` on failure.
     */
    suspend fun download(context: Context, info: UpdateInfo): File? = withContext(Dispatchers.IO) {
        runCatching {
            val target = File(context.cacheDir, APK_FILE_NAME)
            if (target.exists()) target.delete()

            val connection = open(info.downloadUrl, readTimeoutMs = 60_000)
            try {
                if (connection.responseCode !in 200..299) return@runCatching null
                connection.inputStream.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
            } finally {
                connection.disconnect()
            }

            target.takeIf { it.length() > 0 }
        }.getOrNull()
    }

    /** Compares dotted version strings numerically, ignoring a leading `v`. */
    fun compareVersions(a: String, b: String): Int {
        val left = parseVersion(a)
        val right = parseVersion(b)
        for (i in 0 until maxOf(left.size, right.size)) {
            val x = left.getOrElse(i) { 0 }
            val y = right.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }

    // ── Internals ─────────────────────────────────────────────────

    private fun parseVersion(value: String): List<Int> =
        value.trim().removePrefix("v")
            .split('.', '-', '+')
            .mapNotNull { it.toIntOrNull() }

    @Suppress("DEPRECATION")
    private fun currentVersion(context: Context): String? =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName

    private fun httpGet(url: String): String? {
        val connection = open(url, readTimeoutMs = 15_000)
        return try {
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun open(url: String, readTimeoutMs: Int): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = readTimeoutMs
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "AppForge-Manager")
        }
}
