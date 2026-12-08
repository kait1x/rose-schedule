package ru.shadechat.roseschedule

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Clock

/** Renders the widget at real launcher sizes and checks that no text or icon is cut off. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class WidgetLayoutTest {
    private val context: android.content.Context get() = RuntimeEnvironment.getApplication()
    private val schedule = ScheduleJson.parse(builtin(Profile.PHYSICS))

    private fun render(name: String, width: Float, height: Float, fontScale: Float, time: String = "21:07"): List<String> {
        RuntimeEnvironment.setFontScale(fontScale)
        val state = ScheduleEngine(Clock.fixed(moscow(monday.plusDays(1), time), schoolZone)).state(schedule)
        val views = WidgetViews.render(context, Profile.PHYSICS, Appearance(RoseTheme.AMOLED), state, width, height)
        val host = FrameLayout(context)
        val root = views.apply(context, host)
        val density = context.resources.displayMetrics.density
        val w = (width * density).toInt()
        val h = (height * density).toInt()
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        File("build/widget-shots").mkdirs()
        File("build/widget-shots/$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val failures = clipped(root).toMutableList()
        if (width < 238f) {
            val subject = root.findViewById<TextView>(R.id.subject)
            if (subject.lineCount != 1) failures += "compact subject wraps"
            if ((subject.layout?.getEllipsisCount(0) ?: 0) > 0) failures += "compact subject is ellipsized: ${subject.text}"
        }
        return failures
    }

    /** Visible text and icons that got less height than they need, or stick out of their parent. */
    private fun clipped(root: View): List<String> {
        val problems = mutableListOf<String>()
        fun name(view: View): String = if (view.id > 0) context.resources.getResourceEntryName(view.id) else view.javaClass.simpleName
        fun walk(view: View, parent: ViewGroup?) {
            if (view.visibility != View.VISIBLE) return
            if (parent != null && (view.bottom > parent.height + 1 || view.right > parent.width + 1)) {
                problems += "${name(view)} sticks out of ${name(parent)}"
            }
            if (view is ViewGroup) {
                for (i in 0 until view.childCount) walk(view.getChildAt(i), view)
            } else if (view is TextView && view.width > 0 && view.height > 0) {
                view.measure(
                    View.MeasureSpec.makeMeasureSpec(view.width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                )
                if (view.measuredHeight > view.height + 1) problems += "${name(view)} squeezed to ${view.height}px of ${view.measuredHeight}px"
            } else if (view is TextView && view.text.isNotEmpty()) {
                problems += "${name(view)} has no room"
            }
        }
        walk(root, null)
        return problems
    }

    @Test fun nothingIsCutOffAtCommonSizes() {
        val cases = listOf(
            Triple("4x2-samsung", 357f to 188f, 1.0f),
            Triple("4x2-samsung-bigfont", 357f to 188f, 1.15f),
            Triple("4x2-samsung-hugefont", 357f to 188f, 1.3f),
            Triple("4x2-pixel", 330f to 170f, 1.0f),
            Triple("4x2-short", 357f to 150f, 1.15f),
            Triple("3x2", 260f to 188f, 1.15f),
            Triple("2x2", 170f to 170f, 1.15f),
            Triple("4x3", 357f to 280f, 1.15f),
        )
        val failures = cases.flatMap { (name, size, font) ->
            render(name, size.first, size.second, font).map { "$name: $it" }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }
    @Test fun compactWidgetFitsActiveAndUpcomingLessons() {
        val cases = listOf(170f to 170f, 145f to 150f, 130f to 132f, 110f to 112f)
        val failures = cases.flatMap { (w, h) ->
            listOf("08:25", "09:25", "10:25", "11:30", "12:25", "13:15", "14:00", "21:07").flatMap { time ->
                render("compact-$w-$h-${time.replace(':', '-')}", w, h, 1.15f, time).map { "$w × $h $time: $it" }
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }
}
