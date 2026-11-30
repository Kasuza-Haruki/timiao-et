package app.timiao.et.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import kotlin.coroutines.coroutineContext

/**
 * Downloads a signed release APK from GitHub and hands it to the system installer.
 * Native libraries are never loaded from the download — only a full APK install is used.
 */
public class ApkUpdater(
    private val download: suspend (
        url: String,
        dest: File,
        onProgress: (Float?) -> Unit,
    ) -> Unit = ::downloadToFile,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    public sealed interface Outcome {
        public data class Downloaded(val file: File) : Outcome
        public data class Failed(val messageRes: Int) : Outcome
        /** Caller should open [installPermissionSettingsIntent] and retry. */
        public data object NeedInstallPermission : Outcome
    }

    public fun canRequestInstall(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        return context.packageManager.canRequestPackageInstalls()
    }

    public fun installPermissionSettingsIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        )

    public suspend fun downloadUpdate(
        context: Context,
        apkUrl: String,
        onProgress: (Float?) -> Unit = {},
    ): Outcome = withContext(dispatcher) {
        if (!isTrustedApkUrl(apkUrl)) {
            return@withContext Outcome.Failed(app.timiao.et.R.string.update_download_bad_url)
        }
        if (!canRequestInstall(context)) {
            return@withContext Outcome.NeedInstallPermission
        }
        val dir = File(context.cacheDir, UPDATES_DIR).apply {
            if (!exists()) mkdirs()
            listFiles()?.forEach { runCatching { it.delete() } }
        }
        val dest = File(dir, "timiao-update.apk")
        try {
            download(apkUrl, dest, onProgress)
            if (!dest.isFile || dest.length() < MIN_APK_BYTES) {
                dest.delete()
                return@withContext Outcome.Failed(app.timiao.et.R.string.update_download_failed)
            }
            Outcome.Downloaded(dest)
        } catch (_: Exception) {
            runCatching { dest.delete() }
            Outcome.Failed(app.timiao.et.R.string.update_download_failed)
        }
    }

    public fun install(context: Context, file: File): Boolean {
        if (!file.isFile) return false
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    public companion object {
        public const val UPDATES_DIR: String = "updates"
        public const val APK_MIME: String = "application/vnd.android.package-archive"
        public const val MIN_APK_BYTES: Long = 64 * 1024
        public const val MAX_APK_BYTES: Long = 300L * 1024 * 1024
        public const val TIMEOUT_MS: Int = 60_000
    }
}

/** Only GitHub release asset hosts; rejects arbitrary http(s) URLs. */
public fun isTrustedApkUrl(url: String): Boolean =
    isTrustedGithubAssetUrl(url, ".apk")

/** Same host rules as [isTrustedApkUrl], for Timiao kernel `.so` assets. */
public fun isTrustedSoUrl(url: String): Boolean =
    isTrustedGithubAssetUrl(url, ".so")

/** HTTPS GitHub / GitHubusercontent hosts with a fixed file extension. */
public fun isTrustedGithubAssetUrl(url: String, extension: String): Boolean {
    val uri = try {
        URI(url)
    } catch (_: Exception) {
        return false
    }
    if (!uri.scheme.equals("https", ignoreCase = true)) return false
    val host = uri.host?.lowercase() ?: return false
    val trusted = host == "github.com" ||
        host.endsWith(".github.com") ||
        host == "objects.githubusercontent.com" ||
        host.endsWith(".githubusercontent.com")
    if (!trusted) return false
    val path = uri.path ?: return false
    val ext = if (extension.startsWith(".")) extension else ".$extension"
    return path.endsWith(ext, ignoreCase = true)
}

internal suspend fun downloadToFile(
    url: String,
    dest: File,
    onProgress: (Float?) -> Unit,
) {
    var connection: HttpURLConnection? = null
    try {
        connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = ApkUpdater.TIMEOUT_MS
            readTimeout = ApkUpdater.TIMEOUT_MS
            instanceFollowRedirects = true
            requestMethod = "GET"
            setRequestProperty("Accept", "application/octet-stream")
            setRequestProperty("User-Agent", "timiao-et-android")
        }
        val code = connection.responseCode
        if (code !in 200..299) error("http $code")
        val total = connection.contentLengthLong.takeIf { it > 0 }
        if (total != null && total > ApkUpdater.MAX_APK_BYTES) error("too large")
        connection.inputStream.use { input ->
            dest.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var readTotal = 0L
                while (true) {
                    coroutineContext.ensureActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    output.write(buffer, 0, n)
                    readTotal += n
                    if (readTotal > ApkUpdater.MAX_APK_BYTES) error("too large")
                    if (total != null) {
                        onProgress((readTotal.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                    } else {
                        onProgress(null)
                    }
                }
            }
        }
        onProgress(1f)
    } finally {
        connection?.disconnect()
    }
}
