package app.timiao.et.update

import android.content.Context
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Downloads a Timiao-built kernel `.so` from GitHub Releases, verifies sha256 via
 * [KernelPackageStore.installFromTemp], then leaves restart to the caller
 * ([KernelUpdateApply.scheduleRestart]). Never [System.load]s mid-process.
 */
public class KernelUpdater(
    private val download: suspend (
        url: String,
        dest: File,
        onProgress: (Float?) -> Unit,
    ) -> Unit = ::downloadToFile,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    public sealed interface Outcome {
        public data class Installed(val tag: String, val abi: String) : Outcome
        public data class Failed(val messageRes: Int) : Outcome
    }

    public suspend fun downloadAndInstall(
        context: Context,
        soUrl: String,
        abi: String,
        tag: String,
        sha256: String,
        store: KernelPackageStore = KernelPackageStore(context),
        onProgress: (Float?) -> Unit = {},
    ): Outcome = downloadAndInstall(
        cacheDir = context.cacheDir,
        soUrl = soUrl,
        abi = abi,
        tag = tag,
        sha256 = sha256,
        store = store,
        onProgress = onProgress,
    )

    /** Unit-testable entry that only needs a writable [cacheDir]. */
    public suspend fun downloadAndInstall(
        cacheDir: File,
        soUrl: String,
        abi: String,
        tag: String,
        sha256: String,
        store: KernelPackageStore,
        onProgress: (Float?) -> Unit = {},
    ): Outcome = withContext(dispatcher) {
        if (!isTrustedSoUrl(soUrl)) {
            return@withContext Outcome.Failed(app.timiao.et.R.string.update_download_bad_url)
        }
        if (abi.isBlank() || tag.isBlank() || sha256.isBlank()) {
            return@withContext Outcome.Failed(app.timiao.et.R.string.update_kernel_failed)
        }
        val dir = File(cacheDir, KERNEL_UPDATES_DIR).apply {
            if (!exists()) mkdirs()
            listFiles()?.forEach { runCatching { it.delete() } }
        }
        val dest = File(dir, "timiao-kernel-$abi.so")
        try {
            download(soUrl, dest, onProgress)
            if (!dest.isFile || dest.length() < MIN_SO_BYTES) {
                dest.delete()
                return@withContext Outcome.Failed(app.timiao.et.R.string.update_download_failed)
            }
            val installed = store.installFromTemp(dest, abi, tag, sha256)
            runCatching { dest.delete() }
            if (installed == null) {
                return@withContext Outcome.Failed(app.timiao.et.R.string.update_kernel_verify_failed)
            }
            Outcome.Installed(tag = installed.tag, abi = installed.abi)
        } catch (_: Exception) {
            runCatching { dest.delete() }
            Outcome.Failed(app.timiao.et.R.string.update_download_failed)
        }
    }

    public companion object {
        public const val KERNEL_UPDATES_DIR: String = "kernel-updates"
        public const val MIN_SO_BYTES: Long = 64 * 1024
    }
}
