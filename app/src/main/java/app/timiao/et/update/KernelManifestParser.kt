package app.timiao.et.update

/**
 * Parses Timiao release digests for kernel packages.
 *
 * Prefer `kernel-manifest.txt` (`tag=` / `arm64-v8a=` / `x86_64=`).
 * Fall back to a `SHA256SUMS.txt` line for a specific `.so` file name.
 */
public object KernelManifestParser {
    private val HEX_SHA256 = Regex("^[0-9a-fA-F]{64}$")

    /** Value of `tag=` (Timiao release tag) in a kernel-manifest, or null. */
    public fun tag(manifestText: String): String? =
        keyValue(manifestText, "tag")?.takeIf { it.isNotBlank() }

    /**
     * EasyTier upstream pin for the packaged `.so` (`easytier=v2.7.1`).
     * Used for version compare against [KernelPackageStore.activeTag].
     */
    public fun easytier(manifestText: String): String? =
        keyValue(manifestText, "easytier")?.takeIf { it.isNotBlank() }

    /** Hex digest for [abi] from `arm64-v8a=<sha>` / `x86_64=<sha>` lines. */
    public fun shaForAbi(manifestText: String, abi: String): String? {
        val raw = keyValue(manifestText, abi.trim()) ?: return null
        val sha = raw.trim().lowercase()
        return sha.takeIf { HEX_SHA256.matches(it) }
    }

    /**
     * Finds `<sha256>  <fileName>` (or ` *fileName`) in GNU `sha256sum` output.
     * [fileName] is matched on the basename only.
     */
    public fun shaFromSums(sumsText: String, fileName: String): String? {
        val target = fileName.substringAfterLast('/').trim()
        if (target.isEmpty()) return null
        for (line in sumsText.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            val sha = trimmed.takeWhile { !it.isWhitespace() }
            if (!HEX_SHA256.matches(sha)) continue
            val rest = trimmed.substring(sha.length).trimStart()
            val name = when {
                rest.startsWith("*") -> rest.substring(1).trim()
                else -> rest.trim()
            }.substringAfterLast('/')
            if (name.equals(target, ignoreCase = true)) {
                return sha.lowercase()
            }
        }
        return null
    }

    private fun keyValue(text: String, key: String): String? {
        val want = key.trim()
        if (want.isEmpty()) return null
        for (line in text.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            val eq = trimmed.indexOf('=')
            if (eq <= 0) continue
            if (!trimmed.substring(0, eq).trim().equals(want, ignoreCase = true)) continue
            return trimmed.substring(eq + 1).trim()
        }
        return null
    }
}
