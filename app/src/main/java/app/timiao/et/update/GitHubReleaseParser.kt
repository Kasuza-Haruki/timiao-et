package app.timiao.et.update

/** Minimal fields of a GitHub release; no JSON library needed. */
public data class GitHubRelease(
    val tagName: String,
    val htmlUrl: String,
    val body: String?,
    val prerelease: Boolean,
    val draft: Boolean,
    /** Preferred `.apk` asset URL for in-app install, if the release uploaded one. */
    val apkDownloadUrl: String? = null,
)

public object GitHubReleaseParser {
    public fun parse(json: String): GitHubRelease? {
        val tag = stringField(json, "tag_name")?.takeIf { it.isNotBlank() } ?: return null
        return GitHubRelease(
            tagName = tag,
            htmlUrl = stringField(json, "html_url").orEmpty(),
            body = stringField(json, "body"),
            prerelease = boolField(json, "prerelease") ?: false,
            draft = boolField(json, "draft") ?: false,
            apkDownloadUrl = pickApkDownloadUrl(json),
        )
    }

    /**
     * Picks a release asset download URL. Prefers a signed Timiao APK over
     * `-unsigned` builds, and ignores URLs that are not on GitHub hosts.
     */
    public fun pickApkDownloadUrl(json: String): String? {
        val urls = APK_URL_REGEX.findAll(json)
            .map { it.groupValues[1] }
            .filter { isTrustedApkUrl(it) }
            .toList()
        if (urls.isEmpty()) return null
        val signedTimiao = urls.firstOrNull { url ->
            !isUnsignedAsset(url) && url.contains("timiao", ignoreCase = true)
        }
        if (signedTimiao != null) return signedTimiao
        val signed = urls.firstOrNull { !isUnsignedAsset(it) }
        if (signed != null) return signed
        return urls.firstOrNull { it.contains("timiao", ignoreCase = true) } ?: urls.first()
    }

    /**
     * Picks `timiao-kernel-<tag>-<abi>.so` for [abi] from release assets.
     * Only trusted GitHub HTTPS URLs are returned.
     */
    public fun pickKernelSoUrl(json: String, abi: String): String? {
        val needle = "-$abi.so"
        return SO_URL_REGEX.findAll(json)
            .map { it.groupValues[1] }
            .filter { isTrustedSoUrl(it) }
            .filter { url ->
                val name = url.substringAfterLast('/')
                name.contains("timiao-kernel", ignoreCase = true) &&
                    name.endsWith(needle, ignoreCase = true)
            }
            .firstOrNull()
    }

    /** First trusted asset whose file name equals [fileName] (e.g. `kernel-manifest.txt`). */
    public fun pickNamedAssetUrl(json: String, fileName: String): String? {
        val target = fileName.lowercase()
        return ANY_URL_REGEX.findAll(json)
            .map { it.groupValues[1] }
            .filter { url ->
                val path = try {
                    java.net.URI(url).path ?: return@filter false
                } catch (_: Exception) {
                    return@filter false
                }
                path.substringAfterLast('/').equals(target, ignoreCase = true)
            }
            .filter { url ->
                val ext = "." + fileName.substringAfterLast('.', missingDelimiterValue = "")
                if (ext.length > 1) isTrustedGithubAssetUrl(url, ext) else isTrustedGithubHost(url)
            }
            .firstOrNull()
    }

    private fun isTrustedGithubHost(url: String): Boolean {
        val uri = try {
            java.net.URI(url)
        } catch (_: Exception) {
            return false
        }
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase() ?: return false
        return host == "github.com" ||
            host.endsWith(".github.com") ||
            host == "objects.githubusercontent.com" ||
            host.endsWith(".githubusercontent.com")
    }

    private fun isUnsignedAsset(url: String): Boolean =
        url.contains("-unsigned", ignoreCase = true)

    /** Finds `"field": "..."`. Escaped quotes inside strings are handled. */
    internal fun stringField(json: String, field: String): String? {
        var index = valueStart(json, field) ?: return null
        if (index >= json.length || json[index] != '"') return null
        index++
        val text = StringBuilder()
        while (index < json.length) {
            when (val char = json[index]) {
                '\\' -> {
                    index++
                    if (index >= json.length) return null
                    when (val escaped = json[index]) {
                        '"', '\\', '/' -> text.append(escaped)
                        'b' -> text.append('\b')
                        'f' -> text.append('\u000C')
                        'n' -> text.append('\n')
                        'r' -> text.append('\r')
                        't' -> text.append('\t')
                        'u' -> {
                            if (index + 4 >= json.length) return null
                            val code = json.substring(index + 1, index + 5).toIntOrNull(16) ?: return null
                            text.append(code.toChar())
                            index += 4
                        }
                        else -> text.append(escaped)
                    }
                }
                '"' -> return text.toString()
                else -> text.append(char)
            }
            index++
        }
        return null
    }

    internal fun boolField(json: String, field: String): Boolean? {
        val index = valueStart(json, field) ?: return null
        return when {
            json.startsWith("true", index) -> true
            json.startsWith("false", index) -> false
            else -> null
        }
    }

    private fun valueStart(json: String, field: String): Int? {
        val keyIndex = json.indexOf("\"$field\"")
        if (keyIndex < 0) return null
        var index = keyIndex + field.length + 2
        while (index < json.length && json[index].isWhitespace()) index++
        if (index >= json.length || json[index] != ':') return null
        index++
        while (index < json.length && json[index].isWhitespace()) index++
        return index
    }

    private val APK_URL_REGEX =
        Regex("\"browser_download_url\"\\s*:\\s*\"([^\"]+\\.apk)\"", RegexOption.IGNORE_CASE)

    private val SO_URL_REGEX =
        Regex("\"browser_download_url\"\\s*:\\s*\"([^\"]+\\.so)\"", RegexOption.IGNORE_CASE)

    private val ANY_URL_REGEX =
        Regex("\"browser_download_url\"\\s*:\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE)
}
