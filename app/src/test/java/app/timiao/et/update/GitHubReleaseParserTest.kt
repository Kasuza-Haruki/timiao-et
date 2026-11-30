package app.timiao.et.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubReleaseParserTest {
    @Test
    fun `parses a release payload`() {
        val json = """
            {"url":"https://api.github.test/x","tag_name":"v2.8.0",
             "html_url":"https://github.test/release/v2.8.0",
             "name":"2.8.0","draft":false,"prerelease":false,
             "body":"Line one\nLine \"two\""}
        """.trimIndent()
        val release = GitHubReleaseParser.parse(json)!!
        assertEquals("v2.8.0", release.tagName)
        assertEquals("https://github.test/release/v2.8.0", release.htmlUrl)
        assertFalse(release.draft)
        assertFalse(release.prerelease)
        assertTrue(release.body!!.contains("Line one"))
        assertTrue(release.body.contains("\"two\""))
    }

    @Test
    fun `detects draft and prerelease`() {
        val release = GitHubReleaseParser.parse(
            """{"tag_name":"v1.0.0-rc1","draft":true,"prerelease":true}""",
        )!!
        assertTrue(release.draft)
        assertTrue(release.prerelease)
    }

    @Test
    fun `missing tag is not a release`() {
        assertNull(GitHubReleaseParser.parse("""{"message":"Not Found"}"""))
        assertNull(GitHubReleaseParser.parse("not json"))
    }

    @Test
    fun `escaped unicode is decoded`() {
        val json = """{"tag_name":"v1.0.0","body":"中文"}"""
        assertEquals("中文", GitHubReleaseParser.parse(json)!!.body)
    }

    @Test
    fun `prefers signed timiao apk over unsigned`() {
        val json = """
            {"tag_name":"v1.2.0","assets":[
              {"name":"timiao-et-v1.2.0-unsigned.apk",
               "browser_download_url":"https://github.com/Kasuza-Haruki/timiao-et/releases/download/v1.2.0/timiao-et-v1.2.0-unsigned.apk"},
              {"name":"timiao-et.apk",
               "browser_download_url":"https://github.com/Kasuza-Haruki/timiao-et/releases/download/v1.2.0/timiao-et.apk"}
            ]}
        """.trimIndent()
        assertEquals(
            "https://github.com/Kasuza-Haruki/timiao-et/releases/download/v1.2.0/timiao-et.apk",
            GitHubReleaseParser.parse(json)!!.apkDownloadUrl,
        )
    }

    @Test
    fun `ignores non github apk hosts`() {
        val json = """
            {"tag_name":"v1.0.0","assets":[
              {"browser_download_url":"https://evil.example/timiao-et.apk"}
            ]}
        """.trimIndent()
        assertNull(GitHubReleaseParser.parse(json)!!.apkDownloadUrl)
    }

    @Test
    fun `picks timiao kernel so for abi`() {
        val json = """
            {"tag_name":"v1.2.0","assets":[
              {"browser_download_url":"https://github.com/Kasuza-Haruki/timiao-et/releases/download/v1.2.0/timiao-kernel-v1.2.0-x86_64.so"},
              {"browser_download_url":"https://github.com/Kasuza-Haruki/timiao-et/releases/download/v1.2.0/timiao-kernel-v1.2.0-arm64-v8a.so"},
              {"browser_download_url":"https://evil.example/timiao-kernel-v1.2.0-arm64-v8a.so"}
            ]}
        """.trimIndent()
        assertEquals(
            "https://github.com/Kasuza-Haruki/timiao-et/releases/download/v1.2.0/timiao-kernel-v1.2.0-arm64-v8a.so",
            GitHubReleaseParser.pickKernelSoUrl(json, "arm64-v8a"),
        )
        assertEquals(
            "https://github.com/Kasuza-Haruki/timiao-et/releases/download/v1.2.0/timiao-kernel-v1.2.0-x86_64.so",
            GitHubReleaseParser.pickKernelSoUrl(json, "x86_64"),
        )
        assertNull(GitHubReleaseParser.pickKernelSoUrl(json, "armeabi-v7a"))
    }

    @Test
    fun `picks named text assets on github hosts`() {
        val json = """
            {"assets":[
              {"browser_download_url":"https://evil.example/kernel-manifest.txt"},
              {"browser_download_url":"https://github.com/Kasuza-Haruki/timiao-et/releases/download/v1.2.0/kernel-manifest.txt"},
              {"browser_download_url":"https://github.com/Kasuza-Haruki/timiao-et/releases/download/v1.2.0/SHA256SUMS.txt"}
            ]}
        """.trimIndent()
        assertEquals(
            "https://github.com/Kasuza-Haruki/timiao-et/releases/download/v1.2.0/kernel-manifest.txt",
            GitHubReleaseParser.pickNamedAssetUrl(json, "kernel-manifest.txt"),
        )
        assertEquals(
            "https://github.com/Kasuza-Haruki/timiao-et/releases/download/v1.2.0/SHA256SUMS.txt",
            GitHubReleaseParser.pickNamedAssetUrl(json, "SHA256SUMS.txt"),
        )
    }
}
