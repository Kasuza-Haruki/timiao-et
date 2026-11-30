package app.timiao.et.core.kernel

import java.io.File
import java.security.MessageDigest

/** On-disk layout for a cold-replaced EasyTier JNI `.so` under app-private storage. */
public data class KernelOverridePackage(
    public val abi: String,
    public val soFile: File,
    public val tag: String,
    public val sha256: String,
)

/** Sidecar fields for [KernelOverrideLayout.metaFile]. */
public data class KernelOverrideMeta(
    public val tag: String,
    public val sha256: String,
)

/**
 * Directory tree: `{filesDir}/kernel/<abi>/libeasytier_android_jni.so` plus a sidecar
 * `override.meta` holding `tag` and `sha256`.
 */
public class KernelOverrideLayout(public val filesDir: File) {
    public val root: File = File(filesDir, ROOT_DIR)

    public fun abiDir(abi: String): File = File(root, abi)

    public fun soFile(abi: String): File = File(abiDir(abi), SO_NAME)

    public fun metaFile(abi: String): File = File(abiDir(abi), META_NAME)

    /** Returns a package only when the `.so` exists, meta parses, and sha256 matches. */
    public fun validOverrideOrNull(abi: String): KernelOverridePackage? {
        if (!KernelAbi.isSupported(abi)) return null
        val so = soFile(abi)
        if (!so.isFile || so.length() <= 0L) return null
        val meta = parseMeta(metaFile(abi).takeIf { it.isFile }?.readText()) ?: return null
        val actual = sha256Hex(so)
        if (!actual.equals(meta.sha256, ignoreCase = true)) return null
        return KernelOverridePackage(
            abi = abi,
            soFile = so,
            tag = meta.tag,
            sha256 = actual,
        )
    }

    /**
     * Verifies [expectedSha256] against [tempSo], then replaces the override for [abi].
     * @return installed package, or null when verification / write fails
     */
    public fun installFromTemp(
        tempSo: File,
        abi: String,
        tag: String,
        expectedSha256: String,
    ): KernelOverridePackage? {
        if (!KernelAbi.isSupported(abi)) return null
        val trimmedTag = tag.trim()
        val expected = expectedSha256.trim().lowercase()
        if (trimmedTag.isEmpty() || expected.isEmpty()) return null
        if (!tempSo.isFile || tempSo.length() <= 0L) return null
        val actual = sha256Hex(tempSo)
        if (!actual.equals(expected, ignoreCase = true)) return null

        val dir = abiDir(abi)
        if (!dir.exists() && !dir.mkdirs()) return null
        val dest = soFile(abi)
        val staging = File(dir, "$SO_NAME.staging")
        val meta = metaFile(abi)
        return try {
            tempSo.inputStream().use { input ->
                staging.outputStream().use { output -> input.copyTo(output) }
            }
            if (dest.exists()) dest.delete()
            if (!staging.renameTo(dest)) {
                staging.inputStream().use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
                staging.delete()
            }
            meta.writeText(formatMeta(trimmedTag, actual))
            KernelOverridePackage(abi = abi, soFile = dest, tag = trimmedTag, sha256 = actual)
        } catch (_: Exception) {
            runCatching { staging.delete() }
            null
        }
    }

    public fun clear(abi: String? = null) {
        val targets = if (abi != null) {
            listOf(abiDir(abi))
        } else {
            root.listFiles()?.toList().orEmpty()
        }
        for (dir in targets) {
            if (!dir.isDirectory) continue
            dir.listFiles()?.forEach { runCatching { it.delete() } }
            runCatching { dir.delete() }
        }
        if (abi == null) runCatching { root.delete() }
    }

    public companion object {
        public const val ROOT_DIR: String = "kernel"
        public const val SO_NAME: String = "libeasytier_android_jni.so"
        public const val META_NAME: String = "override.meta"

        /** First non-empty `tag=` / `sha256=` lines; unit-testable. */
        public fun parseMeta(raw: String?): KernelOverrideMeta? {
            if (raw == null) return null
            var tag: String? = null
            var sha: String? = null
            for (line in raw.lineSequence()) {
                val trimmed = line.trim()
                if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
                val eq = trimmed.indexOf('=')
                if (eq <= 0) continue
                val key = trimmed.substring(0, eq).trim()
                val value = trimmed.substring(eq + 1).trim()
                when (key) {
                    "tag" -> if (value.isNotEmpty()) tag = value
                    "sha256" -> if (value.isNotEmpty()) sha = value.lowercase()
                }
            }
            val t = tag ?: return null
            val s = sha ?: return null
            return KernelOverrideMeta(tag = t, sha256 = s)
        }

        public fun formatMeta(tag: String, sha256: String): String =
            "tag=${tag.trim()}\nsha256=${sha256.trim().lowercase()}\n"

        public fun sha256Hex(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    digest.update(buf, 0, n)
                }
            }
            return digest.digest().joinToString("") { b -> "%02x".format(b) }
        }
    }
}
