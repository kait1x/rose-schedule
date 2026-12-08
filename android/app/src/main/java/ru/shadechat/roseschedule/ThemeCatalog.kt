package ru.shadechat.roseschedule

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils

/** Stable enum keys are also persisted in RoseSettings. Never rename existing entries. */
enum class RoseTheme(
    val label: String,
    val dark: Boolean,
    internal val backgroundHex: String,
    internal val accentHex: String,
    internal val secondaryHex: String,
) {
    System("Системная", false, "FFF8F9", "B13262", "906448"),
    Rose("Rose", false, "FFF8F9", "A9295A", "886142"),
    AMOLED("AMOLED", true, "000000", "FFB0CB", "FFD19A"),
    Lavender("Lavender", false, "FAF5FF", "655078", "A34474"),
    Cream("Cream", false, "FFF8EE", "795340", "52712A"),
    Graphite("Graphite", true, "19191B", "DFDFE3", "ACBAC7"),
    Sakura("Sakura", false, "FFF0F4", "A53A69", "8B5C80"),
    Midnight("Midnight", true, "101523", "9BB7FF", "DFC1F8"),
    Matcha("Matcha", false, "E8EFDF", "476237", "806136"),
    VioletNight("Violet Night", true, "241C30", "D3AEFF", "FFAFC9"),
    Cherry("Cherry", true, "240D15", "FF8DAE", "F6BA93"),
    Ocean("Ocean", true, "0C252D", "7CDDCB", "9ABFFF"),
    Peach("Peach", false, "FFF0E6", "A24C2D", "92602B"),
    Cyber("Cyber", true, "171B15", "C4F675", "B6CF9F"),
    Titanium("Titanium", true, "22272A", "B7CBD5", "D8C1A3"),
    Snow("Snow", false, "F8FAFC", "45576C", "665484"),
    Obsidian("Obsidian", true, "151217", "DED6E5", "B5A5CB"),
    Forest("Forest", true, "111F19", "A9DDB8", "D6CB8A"),
    Pistachio("Pistachio", false, "F1F4D9", "596822", "8B5A32"),
    Aurora("Aurora", true, "121D29", "96F0D8", "C4B5FD"),
    BlueHour("Blue Hour", true, "1D213A", "A9B6FE", "F3B1DC"),
    Cloud("Cloud", false, "EFF6FF", "3D6596", "665B93"),
    Mocha("Mocha", true, "261D19", "E9C0A2", "E7D58C"),
    Latte("Latte", false, "F8EFE5", "815537", "776643"),
    Citrus("Citrus", false, "FFF9DF", "7A6213", "4B7638"),
    Sunset("Sunset", true, "2B1823", "FFB39F", "E9B8F4"),
    Coral("Coral", false, "FFF1EF", "A94042", "816044"),
    Arctic("Arctic", true, "10232B", "ADE4FF", "C0D6E4"),
    Ice("Ice", false, "EBF9FC", "24667B", "50659A"),
    Grape("Grape", true, "24192D", "E0B8F4", "F0BBD6"),
    Plum("Plum", false, "F8EAF5", "844B83", "A04463"),
    Sand("Sand", false, "F5F0E3", "716035", "596C53"),
    DeepSpace("Deep Space", true, "0E101B", "B4C4FF", "C8A6F5"),
    Amber("Amber", true, "241B10", "F4CC85", "E7A995"),
    Mint("Mint", false, "E7F7F1", "26745E", "5B6999"),
    Ink("Ink", true, "101114", "EEEEF2", "AEB5D0"),
    Lilac("Lilac", false, "F4EDFE", "7051A0", "9B4A70"),
    Cocoa("Cocoa", true, "211718", "E9B5A7", "D2B9E4"),
    Paper("Paper", false, "F9F8F3", "4B5148", "805E49"),
    MonoLight("Mono Light", false, "F2F2F3", "505056", "6B6B72"),
}

private fun hex(value: String): Int = AndroidColor.parseColor("#$value")
// blendARGB truncates the floating-point alpha channel; keep all theme surfaces opaque.
private fun blend(a: Int, b: Int, fraction: Float): Int =
    ColorUtils.setAlphaComponent(ColorUtils.blendARGB(a, b, fraction), 255)
private fun contrast(a: Int, b: Int): Double = ColorUtils.calculateContrast(a, b)
private fun readableInk(background: Int): Int =
    if (contrast(AndroidColor.WHITE, background) >= contrast(AndroidColor.BLACK, background)) AndroidColor.WHITE else AndroidColor.BLACK

/** Adjust a seed toward readable ink until it reaches WCAG AA on every specified surface. */
internal fun contrastAccent(seed: Int, vararg backgrounds: Int): Int {
    val ink = readableInk(backgrounds.first())
    for (step in 0..20) {
        val candidate = blend(seed, ink, step / 20f)
        if (backgrounds.all { contrast(candidate, it) >= 4.5 }) return candidate
    }
    return ink
}

internal fun roseColorScheme(context: Context, theme: RoseTheme, customAccent: String = ""): ColorScheme {
    val actual = if (theme == RoseTheme.System) {
        val dynamic = systemColorScheme(context)
        if (dynamic != null) return withCustomAccent(dynamic, customAccent)
        val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        if (night) RoseTheme.Graphite else RoseTheme.Rose
    } else theme
    val bg = hex(actual.backgroundHex)
    val ink = if (actual.dark) blend(bg, AndroidColor.WHITE, 0.94f) else blend(bg, AndroidColor.BLACK, 0.88f)
    val low = if (actual.dark) blend(bg, ink, 0.055f) else blend(bg, ink, 0.035f)
    val middle = if (actual.dark) blend(bg, ink, 0.09f) else blend(bg, ink, 0.055f)
    val high = if (actual.dark) blend(bg, ink, 0.13f) else blend(bg, ink, 0.085f)
    val highest = if (actual.dark) blend(bg, ink, 0.17f) else blend(bg, ink, 0.11f)
    val primary = contrastAccent(hex(actual.accentHex), bg, low, middle, high, highest)
    val tertiary = contrastAccent(hex(actual.secondaryHex), bg, low, middle, high, highest)
    val primaryContainer = blend(middle, primary, if (actual.dark) 0.24f else 0.17f)
    val secondaryContainer = blend(middle, primary, 0.11f)
    val tertiaryContainer = blend(middle, tertiary, if (actual.dark) 0.21f else 0.15f)
    val muted = contrastAccent(blend(ink, bg, 0.26f), bg, low, middle, high, highest)
    val base = if (actual.dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = Color(primary), onPrimary = Color(readableInk(primary)),
        primaryContainer = Color(primaryContainer), onPrimaryContainer = Color(readableInk(primaryContainer)),
        secondary = Color(primary), onSecondary = Color(readableInk(primary)),
        secondaryContainer = Color(secondaryContainer), onSecondaryContainer = Color(readableInk(secondaryContainer)),
        tertiary = Color(tertiary), onTertiary = Color(readableInk(tertiary)),
        tertiaryContainer = Color(tertiaryContainer), onTertiaryContainer = Color(readableInk(tertiaryContainer)),
        background = Color(bg), onBackground = Color(ink),
        surface = Color(bg), onSurface = Color(ink),
        surfaceContainerLowest = Color(bg),
        surfaceContainerLow = Color(low), surfaceContainer = Color(middle),
        surfaceContainerHigh = Color(high), surfaceContainerHighest = Color(highest),
        surfaceVariant = Color(high), onSurfaceVariant = Color(muted),
        outline = Color(muted), outlineVariant = Color(blend(bg, ink, 0.20f)),
        surfaceTint = Color(primary),
        inverseSurface = Color(ink), inverseOnSurface = Color(bg),
        inversePrimary = Color(contrastAccent(hex(actual.accentHex), ink)),
    )
    return withCustomAccent(scheme, customAccent)
}

private fun withCustomAccent(scheme: ColorScheme, value: String): ColorScheme {
    if (value.isBlank() || !validAccent(value)) return scheme
    val parsed = runCatching { AndroidColor.parseColor(value) }.getOrNull() ?: return scheme
    val primary = contrastAccent(parsed, scheme.surface.toArgb(), scheme.surfaceContainerHigh.toArgb(), scheme.surfaceContainerHighest.toArgb())
    val container = blend(scheme.surfaceContainer.toArgb(), primary, 0.20f)
    return scheme.copy(
        primary = Color(primary), onPrimary = Color(readableInk(primary)),
        primaryContainer = Color(container), onPrimaryContainer = Color(readableInk(container)),
        surfaceTint = Color(primary),
    )
}
