package dev.appforge.manager.source

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Small HTTP downloader that survives the redirect chains APKMirror uses.
 *
 * `HttpURLConnection`'s automatic redirect handling drops custom headers on some
 * hops, which breaks cookie-gated downloads. This follows redirects manually and
 * re-sends the `User-Agent`/`Cookie` headers each time, merging any `Set-Cookie`
 * values it encounters.
 */
object HttpDownloader {

    private const val DEFAULT_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"

    private const val MAX_REDIRECTS = 12

    /**
     * Downloads [url] into [destination].
     *
     * @param onProgress Receives a 0–100 percentage, or `null` when the server
     *                   does not report a content length.
     * @throws IOException on HTTP or I/O errors.
     */
    suspend fun download(
        url: String,
        destination: File,
        userAgent: String? = null,
        cookies: String? = null,
        onProgress: (Int?) -> Unit = {}
    ): File = withContext(Dispatchers.IO) {
        var currentUrl = url
        var cookieHeader = cookies

        repeat(MAX_REDIRECTS) {
            val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", userAgent ?: DEFAULT_USER_AGENT)
                setRequestProperty("Accept", "*/*")
                cookieHeader?.takeIf { it.isNotBlank() }?.let { setRequestProperty("Cookie", it) }
            }

            try {
                val code = connection.responseCode

                if (code in 300..399) {
                    val location = connection.getHeaderField("Location")
                        ?: throw IOException("Redirect without a Location header (HTTP $code)")
                    currentUrl = URL(URL(currentUrl), location).toString()
                    cookieHeader = mergeCookies(cookieHeader, connection.headerFields["Set-Cookie"])
                    return@repeat
                }

                if (code !in 200..299) {
                    throw IOException("Download failed: HTTP $code")
                }

                val total = connection.contentLengthLong
                destination.parentFile?.mkdirs()
                connection.inputStream.use { input ->
                    destination.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var written = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            written += read
                            onProgress(if (total > 0) ((written * 100) / total).toInt() else null)
                        }
                    }
                }

                if (destination.length() == 0L) {
                    throw IOException("Downloaded file is empty")
                }
                return@withContext destination
            } finally {
                connection.disconnect()
            }
        }

        throw IOException("Too many redirects while downloading")
    }

    /** Merges `Set-Cookie` headers into an existing `Cookie` request header. */
    private fun mergeCookies(existing: String?, setCookies: List<String>?): String? {
        if (setCookies.isNullOrEmpty()) return existing

        val jar = linkedMapOf<String, String>()
        existing?.split(';')?.forEach { part ->
            val index = part.indexOf('=')
            if (index > 0) jar[part.substring(0, index).trim()] = part.substring(index + 1).trim()
        }
        setCookies.forEach { header ->
            val pair = header.substringBefore(';')
            val index = pair.indexOf('=')
            if (index > 0) jar[pair.substring(0, index).trim()] = pair.substring(index + 1).trim()
        }
        return jar.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }
}
