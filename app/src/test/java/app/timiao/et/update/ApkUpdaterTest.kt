package app.timiao.et.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApkUpdaterTest {
    @Test
    fun `trusted github apk urls`() {
        assertTrue(
            isTrustedApkUrl(
                "https://github.com/Kasuza-Haruki/timiao-et/releases/download/v1.1.0/timiao-et.apk",
            ),
        )
        assertTrue(
            isTrustedApkUrl(
                "https://objects.githubusercontent.com/github-production-release-asset/timiao-et.apk",
            ),
        )
    }

    @Test
    fun `rejects non https non apk or foreign hosts`() {
        assertFalse(isTrustedApkUrl("http://github.com/x/y.apk"))
        assertFalse(isTrustedApkUrl("https://github.com/x/y.zip"))
        assertFalse(isTrustedApkUrl("https://evil.example/timiao-et.apk"))
        assertFalse(
            isTrustedApkUrl(
                "https://objects.githubusercontent.com/github-production-release-asset/123/abc",
            ),
        )
        assertFalse(isTrustedApkUrl("not a url"))
    }

    @Test
    fun `trusted github so urls`() {
        assertTrue(
            isTrustedSoUrl(
                "https://github.com/Kasuza-Haruki/timiao-et/releases/download/v1.2.0/timiao-kernel-v1.2.0-arm64-v8a.so",
            ),
        )
        assertTrue(
            isTrustedSoUrl(
                "https://objects.githubusercontent.com/github-production-release-asset/lib.so",
            ),
        )
        assertFalse(isTrustedSoUrl("https://github.com/x/y.apk"))
        assertFalse(isTrustedSoUrl("https://evil.example/timiao-kernel.so"))
        assertFalse(isTrustedSoUrl("http://github.com/x/y.so"))
    }
}
