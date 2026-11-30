package app.timiao.et.update

import app.timiao.et.core.kernel.KernelAbi
import app.timiao.et.core.kernel.KernelOverrideLayout
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class KernelPackageStoreTest {
    @Test
    fun `activeTag prefers override then falls back to bundled`() {
        val root = Files.createTempDirectory("timiao-store").toFile()
        try {
            val layout = KernelOverrideLayout(root)
            val store = KernelPackageStore(
                layout = layout,
                primaryAbi = KernelAbi.ARM64_V8A,
                bundledTagProvider = { "v2.7.1" },
            )
            assertEquals("v2.7.1", store.activeTag())
            assertNull(store.installedOverrideOrNull())

            val temp = File(root, "down.so").apply { writeText("override-so") }
            val sha = KernelOverrideLayout.sha256Hex(temp)
            val installed = store.installFromTemp(temp, KernelAbi.ARM64_V8A, "v2.9.9", sha)
            assertNotNull(installed)
            assertEquals("v2.9.9", store.activeTag())
            assertEquals("v2.9.9", store.installedOverrideOrNull()!!.tag)

            store.clearOverride()
            assertEquals("v2.7.1", store.activeTag())
            assertNull(store.installedOverrideOrNull())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `null primary abi yields no override`() {
        val root = Files.createTempDirectory("timiao-store-null").toFile()
        try {
            val store = KernelPackageStore(
                layout = KernelOverrideLayout(root),
                primaryAbi = null,
                bundledTagProvider = { "bundled" },
            )
            assertNull(store.installedOverrideOrNull())
            assertEquals("bundled", store.activeTag())
        } finally {
            root.deleteRecursively()
        }
    }
}
