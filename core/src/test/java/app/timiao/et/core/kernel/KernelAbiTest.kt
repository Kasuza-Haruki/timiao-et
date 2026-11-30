package app.timiao.et.core.kernel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KernelAbiTest {
    @Test
    fun `maps primary arm64 and x86_64`() {
        assertEquals(KernelAbi.ARM64_V8A, KernelAbi.primaryOrNull(arrayOf("arm64-v8a", "armeabi-v7a")))
        assertEquals(KernelAbi.X86_64, KernelAbi.primaryOrNull(arrayOf("x86_64", "x86")))
        assertEquals(KernelAbi.ARM64_V8A, KernelAbi.primaryOrNull(arrayOf("arm64-v8a")))
    }

    @Test
    fun `rejects unsupported or empty`() {
        assertNull(KernelAbi.primaryOrNull(null))
        assertNull(KernelAbi.primaryOrNull(emptyArray()))
        assertNull(KernelAbi.primaryOrNull(arrayOf("armeabi-v7a")))
        assertNull(KernelAbi.primaryOrNull(arrayOf("x86")))
        assertFalse(KernelAbi.isSupported("armeabi-v7a"))
        assertTrue(KernelAbi.isSupported(KernelAbi.ARM64_V8A))
    }
}
