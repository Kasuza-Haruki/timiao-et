package app.timiao.et.core.kernel

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KernelOverrideLayoutTest {
    @Test
    fun `parseMeta reads tag and sha256`() {
        val meta = KernelOverrideLayout.parseMeta(
            """
            # comment
            tag= v2.7.2
            sha256= AbCdEf
            """.trimIndent(),
        )
        assertNotNull(meta)
        assertEquals("v2.7.2", meta!!.tag)
        assertEquals("abcdef", meta.sha256)
    }

    @Test
    fun `parseMeta rejects incomplete`() {
        assertNull(KernelOverrideLayout.parseMeta(null))
        assertNull(KernelOverrideLayout.parseMeta("tag=only\n"))
        assertNull(KernelOverrideLayout.parseMeta("sha256=abc\n"))
        assertNull(KernelOverrideLayout.parseMeta("# nothing\n"))
    }

    @Test
    fun `install verifies sha and writes sidecar`() {
        val root = Files.createTempDirectory("timiao-kernel").toFile()
        try {
            val layout = KernelOverrideLayout(root)
            val temp = File(root, "temp.so").apply { writeText("fake-jni-bytes") }
            val sha = KernelOverrideLayout.sha256Hex(temp)

            assertNull(layout.installFromTemp(temp, "armeabi-v7a", "v9", sha))
            assertNull(layout.installFromTemp(temp, KernelAbi.ARM64_V8A, "v9", "deadbeef"))

            val installed = layout.installFromTemp(temp, KernelAbi.ARM64_V8A, " v2.9.0 ", sha)
            assertNotNull(installed)
            assertEquals("v2.9.0", installed!!.tag)
            assertEquals(sha, installed.sha256)
            assertTrue(installed.soFile.isFile)
            assertEquals(
                KernelOverrideMeta("v2.9.0", sha),
                KernelOverrideLayout.parseMeta(layout.metaFile(KernelAbi.ARM64_V8A).readText()),
            )

            val valid = layout.validOverrideOrNull(KernelAbi.ARM64_V8A)
            assertNotNull(valid)
            assertEquals("v2.9.0", valid!!.tag)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `validOverrideOrNull rejects sha mismatch then clear removes files`() {
        val root = Files.createTempDirectory("timiao-kernel-bad").toFile()
        try {
            val layout = KernelOverrideLayout(root)
            val temp = File(root, "temp.so").apply { writeText("good-bytes") }
            val sha = KernelOverrideLayout.sha256Hex(temp)
            assertNotNull(layout.installFromTemp(temp, KernelAbi.X86_64, "v1", sha))

            layout.soFile(KernelAbi.X86_64).writeText("tampered")
            assertNull(layout.validOverrideOrNull(KernelAbi.X86_64))

            layout.clear(KernelAbi.X86_64)
            assertFalse(layout.soFile(KernelAbi.X86_64).exists())
            assertFalse(layout.metaFile(KernelAbi.X86_64).exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `formatMeta is round-trippable`() {
        val raw = KernelOverrideLayout.formatMeta("v2.7.1", "AA")
        val meta = KernelOverrideLayout.parseMeta(raw)!!
        assertEquals("v2.7.1", meta.tag)
        assertEquals("aa", meta.sha256)
    }
}
