package ru.shadechat.roseschedule

import android.app.Application
import android.content.Context
import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SharedHomeworkTest {
    @Test fun browserHandoffDoesNotSendClassOrProfileData() {
        assertNull(sharedHomeworkBrowserIntent("http://class.example/rose"))
        val intent = requireNotNull(sharedHomeworkBrowserIntent("https://class.example/rose"))
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("https://class.example/rose", intent.dataString)
        assertTrue(intent.hasCategory(Intent.CATEGORY_BROWSABLE))
        assertNull(intent.extras)
        assertNull(intent.`package`)
    }

    @Test fun optInPersistsAcrossSettingsInstancesAndCanBeRemoved() {
        val context: Context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("rose_settings", Context.MODE_PRIVATE).edit().clear().apply()
        val settings = RoseSettings(context)
        assertNull(settings.state.value.sharedHomeworkUrl)
        settings.select(Profile.PHYSICS)
        settings.alerts(Profile.PHYSICS, true)
        assertTrue(settings.saveSharedHomeworkUrl("https://class.example/rose"))
        assertFalse(settings.saveSharedHomeworkUrl("http://class.example/rose"))
        val reloaded = RoseSettings(context)
        assertEquals("https://class.example/rose", reloaded.state.value.sharedHomeworkUrl)
        assertEquals(Profile.PHYSICS, reloaded.state.value.profile)
        assertTrue(Profile.PHYSICS in reloaded.state.value.alerts)
        assertTrue(reloaded.saveSharedHomeworkUrl("   "))
        val cleared = RoseSettings(context)
        assertNull(cleared.state.value.sharedHomeworkUrl)
        assertEquals(Profile.PHYSICS, cleared.state.value.profile)
        assertTrue(Profile.PHYSICS in cleared.state.value.alerts)
    }
}
