package app.timiao.et.update

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

public sealed interface UpdateResult {
    public data class Available(
        val latest: String,
        val url: String = "",
        /** Direct APK asset URL when the GitHub release uploaded one. */
        val apkUrl: String? = null,
        val notes: String? = null,
        /** Direct Timiao kernel `.so` URL for the device ABI, when present. */
        val kernelUrl: String? = null,
        /** Expected sha256 (lowercase hex) for [kernelUrl]. */
        val kernelSha256: String? = null,
        /** ABI matched for [kernelUrl] (e.g. `arm64-v8a`). */
        val kernelAbi: String? = null,
    ) : UpdateResult

    public data class UpToDate(val latest: String) : UpdateResult

    /** 404 (private repo), timeout or any other failure. The UI shows "暂无更新信息". */
    public data object Unknown : UpdateResult
}

/** Injectable HTTP seam for tests. */
public sealed interface HttpResponse {
    public data class Ok(val body: String) : HttpResponse
    public data class Status(val code: Int) : HttpResponse
    public data object Failed : HttpResponse
}

/**
 * Checks GitHub Releases. App + Timiao-patched kernel packages come from this
 * repo's stable releases. Optional [checkUpstreamKernel] only reports EasyTier
 * official tags (informational — never downloads upstream binaries).
 */
public class UpdateChecker(
    private val http: (String) -> HttpResponse = HttpGet::fetch,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    public suspend fun checkApp(currentVersion: String): UpdateResult =
        checkAppRelease(currentVersion)

    /**
     * Latest **stable** Timiao release: installable kernel `.so` when its
     * `easytier=` pin is newer than [currentKernelTag] (EasyTier tag).
     */
    public suspend fun checkKernel(currentKernelTag: String, abi: String?): UpdateResult =
        checkTimiaoKernel(currentKernelTag, abi)

    /** @see checkKernel */
    public suspend fun checkTimiaoKernel(currentKernelTag: String, abi: String?): UpdateResult =
        withContext(dispatcher) {
            if (abi.isNullOrBlank()) return@withContext UpdateResult.Unknown
            val body = fetchBody(APP_RELEASES_URL) ?: return@withContext UpdateResult.Unknown
            val release = GitHubReleaseParser.parse(body) ?: return@withContext UpdateResult.Unknown
            if (release.draft || release.prerelease) return@withContext UpdateResult.Unknown

            val soUrl = GitHubReleaseParser.pickKernelSoUrl(body, abi)
                ?: return@withContext UpdateResult.Unknown

            val manifestUrl = GitHubReleaseParser.pickNamedAssetUrl(body, "kernel-manifest.txt")
            val manifestText = manifestUrl?.let { fetchBody(it) }
            val easytierTag = manifestText?.let { KernelManifestParser.easytier(it) }
                ?: return@withContext UpdateResult.Unknown
            val sha = manifestText.let { KernelManifestParser.shaForAbi(it, abi) }
                ?: resolveKernelShaFromSums(body, soUrl)
                ?: return@withContext UpdateResult.Unknown

            val latest = normalizeVersion(easytierTag)
            if (latest.isBlank()) return@withContext UpdateResult.Unknown
            if (isKernelUpdateCandidate(easytierTag, currentKernelTag)) {
                UpdateResult.Available(
                    latest = latest,
                    url = release.htmlUrl,
                    notes = release.body?.trim()?.take(600)?.takeIf { it.isNotBlank() },
                    kernelUrl = soUrl,
                    kernelSha256 = sha,
                    kernelAbi = abi,
                )
            } else {
                UpdateResult.UpToDate(latest)
            }
        }

    /**
     * EasyTier official latest stable-ish tag (draft/prerelease skipped).
     * Informational only — does not expose download URLs.
     */
    public suspend fun checkUpstreamKernel(currentKernelTag: String): UpdateResult =
        withContext(dispatcher) {
            val body = fetchBody(KERNEL_RELEASES_URL) ?: return@withContext UpdateResult.Unknown
            val release = GitHubReleaseParser.parse(body) ?: return@withContext UpdateResult.Unknown
            if (release.draft || release.prerelease) return@withContext UpdateResult.Unknown
            val latest = normalizeVersion(release.tagName)
            if (latest.isBlank() || !isStableVersion(latest)) return@withContext UpdateResult.Unknown
            if (isNewerVersion(latest, currentKernelTag)) {
                UpdateResult.Available(latest = latest, url = release.htmlUrl)
            } else {
                UpdateResult.UpToDate(latest)
            }
        }

    private suspend fun checkAppRelease(currentVersion: String): UpdateResult =
        withContext(dispatcher) {
            val body = fetchBody(APP_RELEASES_URL) ?: return@withContext UpdateResult.Unknown
            val release = GitHubReleaseParser.parse(body) ?: return@withContext UpdateResult.Unknown
            if (release.draft || release.prerelease) return@withContext UpdateResult.Unknown
            val latest = normalizeVersion(release.tagName)
            if (latest.isBlank() || !isStableVersion(latest)) return@withContext UpdateResult.Unknown
            if (isNewerVersion(latest, currentVersion)) {
                UpdateResult.Available(
                    latest = latest,
                    url = release.htmlUrl,
                    apkUrl = release.apkDownloadUrl,
                    notes = release.body?.trim()?.take(600)?.takeIf { it.isNotBlank() },
                )
            } else {
                UpdateResult.UpToDate(latest)
            }
        }

    private fun resolveKernelShaFromSums(releaseJson: String, soUrl: String): String? {
        val sumsUrl = GitHubReleaseParser.pickNamedAssetUrl(releaseJson, "SHA256SUMS.txt")
            ?: return null
        val text = fetchBody(sumsUrl) ?: return null
        val fileName = soUrl.substringAfterLast('/')
        return KernelManifestParser.shaFromSums(text, fileName)
    }

    private fun fetchBody(url: String): String? {
        val response = try {
            http(url)
        } catch (_: Throwable) {
            HttpResponse.Failed
        }
        return when (response) {
            is HttpResponse.Ok -> response.body
            else -> null
        }
    }

    public companion object {
        public const val APP_RELEASES_URL: String =
            "https://api.github.com/repos/Kasuza-Haruki/timiao-et/releases/latest"
        public const val KERNEL_RELEASES_URL: String =
            "https://api.github.com/repos/EasyTier/EasyTier/releases/latest"
        public const val TIMEOUT_MS: Int = 8_000
    }
}

internal object HttpGet {
    fun fetch(address: String): HttpResponse {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(address).openConnection() as HttpURLConnection).apply {
                connectTimeout = UpdateChecker.TIMEOUT_MS
                readTimeout = UpdateChecker.TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "timiao-et-android")
            }
            if (connection.responseCode in 200..299) {
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                HttpResponse.Ok(body)
            } else {
                HttpResponse.Status(connection.responseCode)
            }
        } catch (_: Exception) {
            HttpResponse.Failed
        } finally {
            connection?.disconnect()
        }
    }
}
