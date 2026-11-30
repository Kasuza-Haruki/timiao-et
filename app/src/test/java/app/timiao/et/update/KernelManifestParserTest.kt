package app.timiao.et.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KernelManifestParserTest {
    @Test
    fun `parses tag and abi digests from kernel-manifest`() {
        val text = """
            # comment
            tag=v1.1.0
            easytier=v2.7.1
            arm64-v8a=aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa
            x86_64=bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb
        """.trimIndent()
        assertEquals("v1.1.0", KernelManifestParser.tag(text))
        assertEquals("v2.7.1", KernelManifestParser.easytier(text))
        assertEquals(
            "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
            KernelManifestParser.shaForAbi(text, "arm64-v8a"),
        )
        assertEquals(
            "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",
            KernelManifestParser.shaForAbi(text, "x86_64"),
        )
        assertNull(KernelManifestParser.shaForAbi(text, "armeabi-v7a"))
    }

    @Test
    fun `rejects non hex digests`() {
        val text = "arm64-v8a=not-a-hash\ntag=v1"
        assertNull(KernelManifestParser.shaForAbi(text, "arm64-v8a"))
        assertEquals("v1", KernelManifestParser.tag(text))
    }

    @Test
    fun `parses sha256sum lines for basename`() {
        val sums = """
            aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa  timiao-et.apk
            cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc  timiao-kernel-v1.1.0-arm64-v8a.so
            dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd *timiao-kernel-v1.1.0-x86_64.so
        """.trimIndent()
        assertEquals(
            "cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc",
            KernelManifestParser.shaFromSums(sums, "timiao-kernel-v1.1.0-arm64-v8a.so"),
        )
        assertEquals(
            "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd",
            KernelManifestParser.shaFromSums(
                sums,
                "https://example/timiao-kernel-v1.1.0-x86_64.so",
            ),
        )
        assertNull(KernelManifestParser.shaFromSums(sums, "missing.so"))
    }
}
