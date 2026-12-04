package dev.appforge.manager.ui.screens

import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.appforge.manager.source.ApkSourceRepository
import dev.appforge.manager.source.DeviceTarget
import kotlinx.coroutines.launch

/**
 * In-app APKMirror browser.
 *
 * Loads the release search for the suggested version (so the user lands on the
 * right listing instead of hunting), intercepts the download tap, and prepares
 * the file for patching. Split bundles (`.apkm`) are merged into a single APK
 * by [ApkSourceRepository] using the same approach as ReVanced Manager.
 *
 * @param version Suggested YouTube version, or `null` to list all releases.
 * @param onCancel Aborts browsing.
 * @param onFileReady Called with a ready-to-patch APK once prepared.
 */
@Composable
fun ApkBrowserScreen(
    version: String?,
    hasOverride: Boolean,
    onCancel: () -> Unit,
    onFileReady: (Uri) -> Unit
) {
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Int?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    // System back returns to the dashboard instead of closing the app.
    BackHandler(enabled = true) { onCancel() }

    val context = androidx.compose.ui.platform.LocalContext.current

    fun startDownload(url: String, userAgent: String?) {
        if (downloading) return
        downloading = true
        error = null
        scope.launch {
            try {
                val uri = ApkSourceRepository.fetch(
                    context = context,
                    url = url,
                    userAgent = userAgent,
                    cookies = CookieManager.getInstance().getCookie(url)
                ) { progress = it }
                onFileReady(uri)
            } catch (e: Exception) {
                error = e.message ?: "Download failed"
            } finally {
                downloading = false
                progress = null
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "APKMirror",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (hasOverride) {
                        "Searching YouTube $version"
                    } else {
                        "Builds for ${DeviceTarget.deviceSummary()}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                )
            }
            TextButton(onClick = onCancel) { Text("Cancel") }
        }

        Box(modifier = Modifier.weight(1f)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.setSupportZoom(true)
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        webViewClient = WebViewClient()
                        setDownloadListener { url, userAgent, _, _, _ ->
                            if (url != null) startDownload(url, userAgent)
                        }
                        loadUrl(DeviceTarget.browseUrl(version, hasOverride))
                    }
                },
                onRelease = { webView -> webView.destroy() }
            )

            if (downloading) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.92f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(28.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Preparing APK…",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        val value = progress
                        if (value != null) {
                            LinearProgressIndicator(
                                progress = { value / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = value?.let { "$it%" } ?: "Downloading and merging splits…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                        )
                    }
                }
            }
        }

        error?.let { message ->
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
