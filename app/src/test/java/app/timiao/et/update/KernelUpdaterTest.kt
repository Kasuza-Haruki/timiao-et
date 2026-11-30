package app.timiao.et.update

import app.timiao.et.core.kernel.KernelAbi
import app.timiao.et.core.kernel.KernelOverrideLayout
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KernelUpdaterTest {
    @Test
    fun `rejects untrusted so url`() = runBlocking {
        val root = Files.createTempDirectory("timiao-kup-bad").toFile()
        try {
            val store = KernelPackageStore(
                layout = KernelOverrideLayout(root),
                primaryAbi = KernelAbi.ARM64_V8A,
                bundledTagProvider = { "v2.7.1" },
            )
            val updater = KernelUpdater(download = { _, _, _ -> error("should not download") })
            val outcome = updater.downloadAndInstall(
                cacheDir = File(root, "cache").also { it.mkdirs() },
                soUrl = "https://evil.example/timiao-kernel.so",
                abi = KernelAbi.ARM64_V8A,
                tag = "v1.2.0",
                sha256 = "a".repeat(64),
                store = store,
            )
            assertTrue(outcome is KernelUpdater.Outcome.Failed)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `download verify and install succeeds`() = runBlocking {
        val root = Files.createTempDirectory("timiao-kup-ok").toFile()
        try {
            val layout = KernelOverrideLayout(root)
            val store = KernelPackageStore(
                layout = layout,
                primaryAbi = KernelAbi.ARM64_V8A,
                bundledTagProvider = { "v2.7.1" },
            )
            val payload = ByteArray(70 * 1024) { 7 }
            val updater = KernelUpdater(download = { _, dest, onProgress ->
                dest.parentFile?.mkdirs()
                dest.writeBytes(payload)
                onProgress(1f)
            })
            val tempForSha = File(root, "probe.so").apply { writeBytes(payload) }
            val sha = KernelOverrideLayout.sha256Hex(tempForSha)
            val outcome = updater.downloadAndInstall(
                cacheDir = File(root, "cache").also { it.mkdirs() },
                soUrl = "https://github.com/Kasuza-Haruki/timiao-et/releases/download/v1.2.0/timiao-kernel-v1.2.0-arm64-v8a.so",
                abi = KernelAbi.ARM64_V8A,
                tag = "v1.2.0",
                sha256 = sha,
                store = store,
            )
            assertEquals(KernelUpdater.Outcome.Installed("v1.2.0", KernelAbi.ARM64_V8A), outcome)
            assertEquals("v1.2.0", store.activeTag())
        } finally {
            root.deleteRecursively()
        }
    }
}
