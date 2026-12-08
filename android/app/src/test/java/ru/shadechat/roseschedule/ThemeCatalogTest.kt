package ru.shadechat.roseschedule

import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ThemeCatalogTest {
    @Test fun allPresetColorsAreReadable() {
        val context = RuntimeEnvironment.getApplication()
        assertEquals(40, RoseTheme.entries.size)
        assertEquals(40, RoseTheme.entries.map { it.label }.toSet().size)
        for (theme in RoseTheme.entries.filter { it != RoseTheme.System }) {
            val scheme = roseColorScheme(context, theme)
            fun check(foreground: androidx.compose.ui.graphics.Color, background: androidx.compose.ui.graphics.Color) {
                val contrast = ColorUtils.calculateContrast(foreground.toArgb(), background.toArgb())
                assertTrue("${theme.name}: contrast $contrast", contrast >= 4.5)
            }
            listOf(scheme.surface, scheme.surfaceContainer, scheme.surfaceContainerHigh, scheme.surfaceContainerHighest).forEach {
                check(scheme.onSurface, it)
                check(scheme.onSurfaceVariant, it)
                check(scheme.primary, it)
                check(scheme.tertiary, it)
            }
            check(scheme.onPrimary, scheme.primary)
            check(scheme.onPrimaryContainer, scheme.primaryContainer)
            check(scheme.onSecondaryContainer, scheme.secondaryContainer)
            check(scheme.onTertiaryContainer, scheme.tertiaryContainer)
            val custom = roseColorScheme(context, theme, "#808080")
            check(custom.primary, custom.surfaceContainerHighest)
            check(custom.onPrimary, custom.primary)
        }
    }

    @Test fun themesPersistAcrossSettingsInstances() {
        val context = RuntimeEnvironment.getApplication()
        val settings = RoseSettings(context)
        settings.appearance(Profile.PHYSICS, Appearance(RoseTheme.Graphite, "#CEB2FA", true))
        settings.appearance(Profile.SOCIAL, Appearance(RoseTheme.Matcha))
        val restored = RoseSettings(context).state.value
        assertEquals(Appearance(RoseTheme.Graphite, "#CEB2FA", true), restored.appearance.getValue(Profile.PHYSICS))
        assertEquals(Appearance(RoseTheme.Matcha), restored.appearance.getValue(Profile.SOCIAL))
    }
}
