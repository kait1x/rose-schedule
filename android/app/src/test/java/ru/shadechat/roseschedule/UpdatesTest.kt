package ru.shadechat.roseschedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesTest {
    private fun release(tag: String, apk: String = "https://github.com/kait1x/rose-schedule/releases/download/$tag/RoseSchedule.apk",
                        draft: Boolean = false, prerelease: Boolean = false) = """
        {"tag_name":"$tag","draft":$draft,"prerelease":$prerelease,"body":"- Новое",
         "assets":[{"name":"RoseSchedule.apk","browser_download_url":"$apk","size":100}]}
    """

    @Test fun versionsCompareNumerically() {
        assertTrue(AppVersions.compare("0.10.0", "0.9.9") > 0)
        assertTrue(AppVersions.compare("0.6.0", "0.6") == 0)
        assertTrue(AppVersions.compare("0.5.6", "0.6.0") < 0)
    }

    @Test fun picksNewestStableAndroidRelease() {
        val json = "[" + listOf(
            release("android-v0.7.0", prerelease = true),
            release("android-v0.6.1"),
            release("ios-v9.0.0"),
            release("android-v0.6.2", draft = true),
            release("android-v0.5.6"),
        ).joinToString(",") + "]"
        val update = AppVersions.pick(json, "0.6.0")!!
        assertEquals("0.6.1", update.version)
        assertEquals("- Новое", update.notes)
        assertNull(AppVersions.pick(json, "0.6.1"))
    }

    @Test fun ignoresApksOutsideGitHub() {
        val json = "[" + release("android-v1.0.0", apk = "https://example.com/rose.apk") + "]"
        assertNull(AppVersions.pick(json, "0.6.0"))
        assertFalse(AppVersions.trusted("http://github.com/x.apk"))
        assertTrue(AppVersions.trusted("https://objects.githubusercontent.com/x"))
    }
}
