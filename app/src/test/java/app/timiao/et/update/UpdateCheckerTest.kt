package app.timiao.et.update

import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    private val armSha = "a".repeat(64)
    private val releaseJson = """
        {"tag_name":"v1.2.0","html_url":"https://github.com/Kasuza-Haruki/timiao-et/releases/tag/v1.2.0",
         "body":"kernel+apk","draft":false,"prerelease":false,
         "assets":[
           {"name":"timiao-et.apk",
            "browser_download_url":"https://github.com/Kasuza-Haruki/timiao-et/releases/download/v1.2.0/timiao-et.apk"},
           {"name":"timiao-kernel-v1.2.0-arm64-v8a.so",
            "browser_download_url":"https://github.com/Kasuza-Haruki/timiao-et/releases/download/v1.2.0/timiao-kernel-v1.2.0-arm64-v8a.so"},
           {"name":"kernel-manifest.txt",
            "browser_download_url":"https://github.com/Kasuza-Haruki/timiao-et/releases/download/v1.2.0/kernel-manifest.txt"},
           {"name":"SHA256SUMS.txt",
            "browser_download_url":"https://github.com/Kasuza-Haruki/timiao-et/releases/download/v1.2.0/SHA256SUMS.txt"}
         ]}
    """.trimIndent()

    private val manifestBody = """
        tag=v1.2.0
        easytier=v2.8.0
        arm64-v8a=$armSha
        x86_64=${"b".repeat(64)}
    """.trimIndent()

    @Test
    fun `404 degrades to unknown`() = runBlocking {
        val checker = UpdateChecker(http = { HttpResponse.Status(404) })
        assertEquals(UpdateResult.Unknown, checker.checkApp("0.1.0"))
    }

    @Test
    fun `network failure degrades to unknown`() = runBlocking {
        val checker = UpdateChecker(http = { throw IOException("offline") })
        assertEquals(UpdateResult.Unknown, checker.checkApp("0.1.0"))
        assertEquals(UpdateResult.Unknown, checker.checkKernel("v2.7.1", "arm64-v8a"))
    }

    @Test
    fun `newer app release is available`() = runBlocking {
        val checker = UpdateChecker(http = { HttpResponse.Ok(releaseJson) })
        val result = checker.checkApp("1.1.0")
        assertTrue(result is UpdateResult.Available)
        result as UpdateResult.Available
        assertEquals("1.2.0", result.latest)
        assertEquals(
            "https://github.com/Kasuza-Haruki/timiao-et/releases/download/v1.2.0/timiao-et.apk",
            result.apkUrl,
        )
        assertNull(result.kernelUrl)
        assertEquals("kernel+apk", result.notes)
    }

    @Test
    fun `same or older release is up to date`() = runBlocking {
        val body = """{"tag_name":"v0.1.0"}"""
        val checker = UpdateChecker(http = { HttpResponse.Ok(body) })
        assertEquals(UpdateResult.UpToDate("0.1.0"), checker.checkApp("0.1.0"))
        assertEquals(UpdateResult.UpToDate("0.1.0"), checker.checkApp("0.2.0"))
    }

    @Test
    fun `timiao kernel available when easytier pin is newer`() = runBlocking {
        val checker = UpdateChecker(http = { url ->
            when {
                url.contains("Kasuza-Haruki") && url.endsWith("/releases/latest") ->
                    HttpResponse.Ok(releaseJson)
                url.endsWith("kernel-manifest.txt") -> HttpResponse.Ok(manifestBody)
                else -> HttpResponse.Status(404)
            }
        })
        val result = checker.checkKernel("v2.7.1", "arm64-v8a") as UpdateResult.Available
        assertEquals("2.8.0", result.latest)
        assertEquals(
            "https://github.com/Kasuza-Haruki/timiao-et/releases/download/v1.2.0/timiao-kernel-v1.2.0-arm64-v8a.so",
            result.kernelUrl,
        )
        assertEquals(armSha, result.kernelSha256)
        assertEquals("arm64-v8a", result.kernelAbi)
        assertNull(result.apkUrl)
    }

    @Test
    fun `kernel up to date when easytier pin matches`() = runBlocking {
        val checker = UpdateChecker(http = { url ->
            when {
                url.contains("Kasuza-Haruki") && url.endsWith("/releases/latest") ->
                    HttpResponse.Ok(releaseJson)
                url.endsWith("kernel-manifest.txt") -> HttpResponse.Ok(manifestBody)
                else -> HttpResponse.Status(404)
            }
        })
        assertEquals(UpdateResult.UpToDate("2.8.0"), checker.checkKernel("v2.8.0", "arm64-v8a"))
    }

    @Test
    fun `same easytier pin as bundled is not an update even if timiao tag differs`() = runBlocking {
        val samePinManifest = """
            tag=v1.2.0
            easytier=v2.7.1
            arm64-v8a=$armSha
        """.trimIndent()
        val checker = UpdateChecker(http = { url ->
            when {
                url.contains("Kasuza-Haruki") && url.endsWith("/releases/latest") ->
                    HttpResponse.Ok(releaseJson)
                url.endsWith("kernel-manifest.txt") -> HttpResponse.Ok(samePinManifest)
                else -> HttpResponse.Status(404)
            }
        })
        assertEquals(UpdateResult.UpToDate("2.7.1"), checker.checkKernel("v2.7.1", "arm64-v8a"))
    }

    @Test
    fun `kernel without easytier in manifest is unknown`() = runBlocking {
        val noEasytier = """
            tag=v1.2.0
            arm64-v8a=$armSha
        """.trimIndent()
        val checker = UpdateChecker(http = { url ->
            when {
                url.contains("Kasuza-Haruki") && url.endsWith("/releases/latest") ->
                    HttpResponse.Ok(releaseJson)
                url.endsWith("kernel-manifest.txt") -> HttpResponse.Ok(noEasytier)
                else -> HttpResponse.Status(404)
            }
        })
        assertEquals(UpdateResult.Unknown, checker.checkKernel("v2.7.1", "arm64-v8a"))
    }

    @Test
    fun `upstream easytier check is informational`() = runBlocking {
        val body = """{"tag_name":"v2.9.0","html_url":"https://github.com/EasyTier/EasyTier/releases/tag/v2.9.0","draft":false,"prerelease":false}"""
        val checker = UpdateChecker(http = { HttpResponse.Ok(body) })
        val result = checker.checkUpstreamKernel("v2.7.1") as UpdateResult.Available
        assertEquals("2.9.0", result.latest)
        assertNull(result.kernelUrl)
        assertNull(result.apkUrl)
    }

    @Test
    fun `null abi is unknown`() = runBlocking {
        val checker = UpdateChecker(http = { HttpResponse.Ok(releaseJson) })
        assertEquals(UpdateResult.Unknown, checker.checkKernel("v2.7.1", null))
    }

    @Test
    fun `prerelease is ignored`() = runBlocking {
        val body = """{"tag_name":"v3.0.0-rc1","prerelease":true}"""
        val checker = UpdateChecker(http = { HttpResponse.Ok(body) })
        assertEquals(UpdateResult.Unknown, checker.checkKernel("v2.7.1", "arm64-v8a"))
        assertEquals(UpdateResult.Unknown, checker.checkApp("1.0.0"))
        assertEquals(UpdateResult.Unknown, checker.checkUpstreamKernel("v2.7.1"))
    }

    @Test
    fun `draft is ignored`() = runBlocking {
        val body = """{"tag_name":"v9.0.0","draft":true,"prerelease":false}"""
        val checker = UpdateChecker(http = { HttpResponse.Ok(body) })
        assertEquals(UpdateResult.Unknown, checker.checkTimiaoKernel("v2.7.1", "arm64-v8a"))
    }
}
