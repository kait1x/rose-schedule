package ru.shadechat.roseschedule

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeFormatter
import kotlin.math.min

private data class WidgetPalette(
    val surface: Int,
    val panel: Int,
    val chip: Int,
    val primaryContainer: Int,
    val text: Int,
    val soft: Int,
    val primary: Int,
    val onPrimaryContainer: Int,
    val onSecondaryContainer: Int,
    val surfaceColor: Int,
)

private fun Appearance.palette(): WidgetPalette = when (theme) {
    RoseTheme.System, RoseTheme.Rose -> WidgetPalette(
        if (solid) R.drawable.rose_solid else R.drawable.rose_surface,
        R.drawable.rose_panel, R.drawable.rose_chip, R.drawable.rose_accent,
        0xFF2A151D.toInt(), 0xFF55414A.toInt(), 0xFF9A2A53.toInt(),
        0xFF3F1026.toInt(), 0xFF4C3340.toInt(), if (solid) 0xFFF9EBEF.toInt() else 0xFFF4E7EC.toInt(),
    )
    RoseTheme.AMOLED -> WidgetPalette(
        if (solid) R.drawable.amoled_solid else R.drawable.amoled_surface,
        R.drawable.amoled_panel, R.drawable.amoled_chip, R.drawable.amoled_accent,
        0xFFF3E4EA.toInt(), 0xFFD4BAC5.toInt(), 0xFFFFB0CB.toInt(),
        0xFFFFD8E5.toInt(), 0xFFF8E1ED.toInt(), if (solid) Color.BLACK else 0xFF20171C.toInt(),
    )
    RoseTheme.Lavender -> WidgetPalette(
        if (solid) R.drawable.lavender_solid else R.drawable.lavender_surface,
        R.drawable.lavender_panel, R.drawable.lavender_chip, R.drawable.lavender_accent,
        0xFF23182D.toInt(), 0xFF514560.toInt(), 0xFF6A4D8A.toInt(),
        0xFF29113E.toInt(), 0xFF463657.toInt(), if (solid) 0xFFF5EEFD.toInt() else 0xFFEFE7F7.toInt(),
    )
    RoseTheme.Cream -> WidgetPalette(
        if (solid) R.drawable.cream_solid else R.drawable.cream_surface,
        R.drawable.cream_panel, R.drawable.cream_chip, R.drawable.cream_accent,
        0xFF2C1C12.toInt(), 0xFF574236.toInt(), 0xFF80522F.toInt(),
        0xFF321703.toInt(), 0xFF513D2B.toInt(), if (solid) 0xFFF8EDE0.toInt() else 0xFFF4E9DD.toInt(),
    )
}

fun validAccent(value: String) = value.isEmpty() || value.matches(Regex("#[0-9a-fA-F]{6}"))

object WidgetViews {
    private val syncTime = DateTimeFormatter.ofPattern("HH:mm").withZone(ScheduleEngine.SCHOOL_ZONE)

    fun render(
        context: Context,
        profile: Profile,
        appearance: Appearance,
        state: ScheduleState,
        width: Float,
        height: Float,
        status: SyncStatus = SyncStatus(),
        lastSync: Instant? = null,
    ): RemoteViews {
        val compact = width < 238
        val short = height < 165
        val shallow = height < 133
        val narrowList = width < 320
        val palette = appearance.palette()
        val dynamic = if (appearance.theme == RoseTheme.System) systemColorScheme(context) else null
        val surface = dynamic?.surfaceContainer?.let { it.toArgb() } ?: palette.surfaceColor
        val text = dynamic?.onSurface?.let { it.toArgb() } ?: palette.text
        val soft = dynamic?.onSurfaceVariant?.let { it.toArgb() } ?: palette.soft
        val primary = dynamic?.primary?.let { it.toArgb() } ?: palette.primary
        val onPrimaryContainer = dynamic?.onPrimaryContainer?.let { it.toArgb() } ?: palette.onPrimaryContainer
        val onSecondaryContainer = dynamic?.onSecondaryContainer?.let { it.toArgb() } ?: palette.onSecondaryContainer
        val timeColor = appearance.accent.takeIf { it.isNotEmpty() && validAccent(it) }
            ?.let(Color::parseColor)?.takeIf { ColorUtils.calculateContrast(it, surface) >= 4.5 } ?: primary
        if (compact) return renderCompact(context, profile, state, width, height, status, lastSync, palette, dynamic, surface, text, soft, primary)
        // Launchers often report a slightly larger height than they draw, so keep a margin.
        val contentHeight = (height - if (short) 62f else 74f) * 0.92f
        val preferredScale = min(context.resources.configuration.fontScale.coerceAtLeast(1f), when {
            short -> 1f
            height < 185 -> 1.06f
            else -> 1.20f
        })
        val scale = generateSequence(preferredScale) { it - 0.05f }.takeWhile { it >= 0.8f }
            .firstOrNull { mainHeight(it, short) <= contentHeight } ?: 0.8f
        val remote = RemoteViews(context.packageName, if (short) R.layout.widget_short else R.layout.widget)

        fun RemoteViews.label(id: Int, value: String, size: Float, color: Int = text) {
            setTextViewText(id, value)
            setTextColor(id, color)
            setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, size * scale)
        }

        fun visible(id: Int, show: Boolean) = remote.setViewVisibility(id, if (show) View.VISIBLE else View.GONE)

        fun background(id: Int, drawable: Int, tone: Int? = null) {
            remote.setInt(id, "setBackgroundResource", drawable)
            if (Build.VERSION.SDK_INT >= 31) {
                remote.setColorStateList(id, "setBackgroundTintList", tone?.let(ColorStateList::valueOf))
            }
        }

        fun icon(id: Int, drawable: Int, color: Int = onPrimaryContainer) {
            remote.setImageViewResource(id, drawable)
            remote.setInt(id, "setColorFilter", color)
        }

        background(R.id.widget_root, palette.surface, dynamic?.let { surface })
        if (shallow) remote.setViewPadding(R.id.widget_root, dp(context, 14), dp(context, 10), dp(context, 14), dp(context, 10))
        background(R.id.panel, palette.panel, dynamic?.let {
            if (appearance.solid) surface else it.secondaryContainer.toArgb()
        })
        if (appearance.solid && dynamic == null) {
            remote.setInt(R.id.panel, "setBackgroundResource", android.R.color.transparent)
        }
        background(R.id.mode, palette.chip, dynamic?.secondaryContainer?.let { it.toArgb() })
        background(R.id.profile, palette.chip, dynamic?.surfaceContainerHigh?.let { it.toArgb() })
        background(R.id.subject_icon, palette.primaryContainer, dynamic?.primaryContainer?.let { it.toArgb() })
        background(R.id.refresh, palette.primaryContainer, dynamic?.primaryContainer?.let { it.toArgb() })

        val recent = status.changedAt?.let { Duration.between(it, state.now).seconds in 0..44 } == true
        val activity = when {
            status.active -> "Обновление…"
            recent -> listOfNotNull(status.message, status.changedAt?.let(syncTime::format)).joinToString(" · ")
            else -> ""
        }
        icon(R.id.header_icon, R.drawable.ic_school, timeColor)
        visible(R.id.header_icon, !compact)
        icon(R.id.refresh, when {
            status.active -> R.drawable.ic_hourglass
            recent && status.message == "Обновлено" -> R.drawable.ic_check
            recent -> R.drawable.ic_sync_issue
            else -> R.drawable.ic_refresh
        })
        val lastSyncTime = lastSync?.let(syncTime::format)
        remote.setContentDescription(R.id.refresh, listOfNotNull(
            "Обновить расписание", activity.takeIf { it.isNotEmpty() },
            lastSyncTime?.let { "Последняя успешная синхронизация в $it по Москве" },
        ).joinToString(". "))

        val lesson = state.main
        val list = if (compact) emptyList() else state.following.take(panelRows(scale, short, height, contentHeight))
        val hasPanel = list.isNotEmpty()
        val displayDate = lesson?.date ?: state.date
        val baseDateHeader = displayDate.widgetHeader(compact)
        val fullDateHeader = if (!compact && displayDate == state.date.plusDays(1)) {
            "Завтра · $baseDateHeader"
        } else {
            baseDateHeader
        }
        remote.label(R.id.date, fullDateHeader, if (short) 11.5f else 12.5f, text)
        val showUpdated = lastSyncTime != null && width >= 305f
        visible(R.id.profile, !showUpdated || width >= 360f)
        remote.label(R.id.profile, profile.label, if (width < 155) 10f else 11f, soft)
        visible(R.id.updated_at, showUpdated)
        val syncLabel = if (width >= 355f) "Обновлено в $lastSyncTime" else "Обн. $lastSyncTime"
        remote.label(R.id.updated_at, if (lastSyncTime != null) syncLabel else "", 10.5f, soft)

        val chip = state.widgetContext(width < 180 || !compact && width < 275)
        visible(R.id.mode, chip != null)
        remote.label(R.id.mode, chip.orEmpty(), if (short || narrowList) 10.5f else 11.5f, onSecondaryContainer)
        val showIcon = lesson != null && width >= 156 && !shallow && (!hasPanel || width >= 275)
        visible(R.id.subject_icon, showIcon)
        visible(R.id.subject_detail, lesson != null && height >= 125)
        visible(R.id.bell_row, lesson != null)
        visible(R.id.bell_icon, lesson != null && width >= 165)
        visible(R.id.panel, hasPanel)
        remote.removeAllViews(R.id.next_rows)
        if (lesson == null) {
            remote.setInt(R.id.subject, "setMaxLines", 2)
            remote.label(R.id.subject, "Нет занятий", if (short) 18f else 22f)
            remote.setContentDescription(R.id.subject, null)
        } else {
            icon(R.id.subject_icon, subjectIcon(lesson.name))
            icon(R.id.bell_icon, R.drawable.ic_clock, timeColor)
            val titleSize = when {
                shallow -> 16f
                short -> 18f
                lesson.name.length > 13 && height < 185 -> 17f
                lesson.name.length > 13 && hasPanel && narrowList -> 19f
                compact -> 20f
                else -> 23f
            }
            val mainWidth = if (hasPanel) (width - 44f) * 0.54f else width - 32f
            val iconWidth = if (!showIcon) 0f else if (short) 39f else 49f
            val titleWidth = mainWidth - iconWidth - 4f
            val titlePaint = Paint().apply {
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                textSize = 100f
            }
            val words = lesson.name.split(' ').filter(String::isNotBlank)
            val longestWord = words.maxOfOrNull(titlePaint::measureText)?.div(100f) ?: 0f
            val twoLines = !short && words.size > 1 && mainHeight(scale, false) + line(titleSize, scale) <= contentHeight
            remote.setInt(R.id.subject, "setMaxLines", if (twoLines) 2 else 1)
            val fittingTitleSize = if (longestWord > 0) min(titleSize, (titleWidth / (longestWord * scale)).coerceAtLeast(16f))
                else titleSize
            remote.label(R.id.subject, lesson.name, fittingTitleSize)
            remote.setContentDescription(R.id.subject, lesson.name)
            val detail = buildList {
                add("Урок ${state.day.indexOf(lesson) + 1} из ${state.day.size}")
                lesson.room?.let { add("Каб. $it") }
                if (lesson.changed) add("Замена")
                if (lesson.homework != null) add("ДЗ")
            }.joinToString(" · ")
            remote.label(R.id.subject_detail, detail, if (short) 10.5f else 12f, soft)
            remote.setContentDescription(R.id.subject_detail, detail)
            remote.label(R.id.bell, state.widgetTime().orEmpty(), if (short || width < 155) 13.5f else 16.5f, timeColor)
        }

        if (hasPanel) {
            val panelTextColor = if (appearance.solid) text else onSecondaryContainer
            val dividerColor = ColorUtils.setAlphaComponent(panelTextColor, 28)
            remote.label(R.id.panel_title, "Дальше", if (short) 12f else 13.5f, panelTextColor)
            icon(R.id.panel_chevron, R.drawable.ic_chevron_right, panelTextColor)
            list.forEachIndexed { idx, next ->
                remote.addView(R.id.next_rows, RemoteViews(context.packageName, R.layout.widget_next_many).apply {
                    val mark = if (next.changed) " *" else if (next.homework != null) " · ДЗ" else ""
                    val title = if (narrowList || height < 185) tightFutureName(next.name, width < 300) else next.name
                    if (idx > 0) {
                        setViewVisibility(R.id.future_divider, View.VISIBLE)
                        setInt(R.id.future_divider, "setBackgroundColor", dividerColor)
                    } else {
                        setViewVisibility(R.id.future_divider, View.GONE)
                    }
                    label(R.id.future_name, title + mark, if (short) 11f else if (narrowList) 12f else 13f, panelTextColor)
                    setContentDescription(R.id.future_name, next.name + mark)
                    label(R.id.future_time, next.bell.start.toString(), if (short) 10.5f else 12f, soft)
                    val verticalPadding = if (short) 2 else if (height < 185) 3 else 5
                    setViewPadding(R.id.future_row, 0, dp(context, verticalPadding), 0, dp(context, verticalPadding))
                })
            }
        }
        return remote
    }

    /** Separate 2×2 composition, with a large tonal lesson card and day progress. */
    private fun renderCompact(
        context: Context, profile: Profile, state: ScheduleState,
        width: Float, height: Float, status: SyncStatus, lastSync: Instant?,
        palette: WidgetPalette, dynamic: androidx.compose.material3.ColorScheme?,
        surface: Int, text: Int, soft: Int, primary: Int,
    ): RemoteViews {
        val remote = RemoteViews(context.packageName, R.layout.widget_compact)
        val lesson = state.main
        val short = height < 145f
        val tiny = width < 145f
        val inset = if (short || tiny) 7 else 12
        val dark = ColorUtils.calculateLuminance(surface) < 0.5
        val neutral = if (dynamic != null) (if (dark) 0xFF252527.toInt() else 0xFFF0EFF0.toInt()) else surface
        val ink = if (dynamic != null) (if (dark) 0xFFF2F2F4.toInt() else 0xFF202124.toInt()) else text
        val muted = ColorUtils.blendARGB(ink, neutral, 0.25f)
        val accent = if (dynamic != null) ink else primary
        val available = (width - 2 * inset - 10f).coerceAtLeast(48f)
        fun label(id: Int, value: String, size: Float, color: Int) {
            remote.setTextViewText(id, value)
            remote.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, size)
            remote.setTextColor(id, color)
        }
        fun show(id: Int, visible: Boolean) = remote.setViewVisibility(id, if (visible) View.VISIBLE else View.GONE)
        fun bg(id: Int, drawable: Int, tint: Int?) {
            remote.setInt(id, "setBackgroundResource", drawable)
            if (Build.VERSION.SDK_INT >= 31) remote.setColorStateList(id, "setBackgroundTintList", tint?.let(ColorStateList::valueOf))
        }

        // Launcher-reported dimensions can exceed the actual drawn content width.
        // Measure the bold text with a conservative width budget before publishing.
        val subjectPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        fun fits(value: String, size: Float, budget: Float = available): Boolean {
            subjectPaint.textSize = size
            return subjectPaint.measureText(value) <= budget
        }
        fun compactName(name: String): String = when (name) {
            "Обществознание" -> "Общество"
            "Физика (профиль)" -> "Физика проф."
            "История (профиль)" -> "История проф."
            "Физика (база)" -> "Физика баз."
            "История (база)" -> "История баз."
            "Разговоры о важном" -> "Разговоры"
            "Русский язык" -> "Русский"
            "Анализ текста" -> "Анализ текста"
            "Физкультура" -> "Физ-ра"
            else -> name
        }
        fun fitLabel(name: String, size: Float): Pair<String, Float> {
            val shortName = compactName(name)
            val candidates = listOf(name, shortName, tightFutureName(name, true)).distinct()
            for (candidate in candidates) {
                if (fits(candidate, size)) return candidate to size
            }
            for (font in listOf(size - 1f, size - 2f, 11f).filter { it >= 10f }) {
                for (candidate in candidates.asReversed()) {
                    if (fits(candidate, font)) return candidate to font
                }
            }
            return shortName to 10f
        }

        bg(R.id.widget_root, palette.surface, dynamic?.let { neutral })
        bg(R.id.refresh, palette.chip, dynamic?.let { ColorUtils.blendARGB(neutral, ink, 0.10f) })
        bg(R.id.compact_next, palette.chip, dynamic?.let { ColorUtils.blendARGB(neutral, ink, 0.08f) })
        remote.setViewPadding(R.id.widget_root, dp(context, inset), dp(context, inset), dp(context, inset), dp(context, inset))

        val recent = status.changedAt?.let { Duration.between(it, state.now).seconds in 0..44 } == true
        remote.setImageViewResource(R.id.refresh, when {
            status.active -> R.drawable.ic_hourglass
            recent && status.message == "Обновлено" -> R.drawable.ic_check
            recent -> R.drawable.ic_sync_issue
            else -> R.drawable.ic_refresh
        })
        remote.setInt(R.id.refresh, "setColorFilter", muted)
        remote.setContentDescription(R.id.refresh, listOfNotNull("Обновить расписание", status.message,
            lastSync?.let { "Последняя синхронизация ${syncTime.format(it)} МСК" }).joinToString(". "))

        val date = lesson?.date ?: state.date
        val index = lesson?.let { state.day.indexOf(it) + 1 } ?: 0
        val count = if (index > 0) "$index/${state.day.size}" else ""
        val header = when {
            lesson == null -> "Rose"
            date == state.date.plusDays(1) -> "Завтра"
            date != state.date -> date.shortDate()
            state.mode == Mode.ACTIVE -> if (tiny) "Урок $count" else "Сейчас · $count"
            state.mode == Mode.BREAK -> "Перемена"
            else -> "Сегодня"
        }
        label(R.id.date, header, if (tiny) 10f else 11f, muted)
        val time = if (lesson == null) "" else if (state.mode == Mode.ACTIVE) lesson.bell.end.toString() else lesson.bell.start.toString()
        val mode = when {
            lesson == null -> ""
            state.mode == Mode.ACTIVE -> "ДО КОНЦА УРОКА"
            else -> "НАЧАЛО УРОКА"
        }
        show(R.id.mode, !short && mode.isNotEmpty())
        label(R.id.mode, mode, 9f, muted)
        val timeSize = if (short || tiny) 24f else 32f
        show(R.id.bell, time.isNotEmpty())
        label(R.id.bell, time, timeSize, accent)
        remote.setContentDescription(R.id.bell, if (state.mode == Mode.ACTIVE) "Урок до $time" else "Начало урока в $time")
        val subject = lesson?.name ?: "Нет уроков"
        val (subjectText, subjectSize) = fitLabel(subject, if (tiny || short) 13f else 17f)
        label(R.id.subject, subjectText, subjectSize, ink)
        remote.setContentDescription(R.id.subject, subject)
        val next = state.following.firstOrNull()
        val footer = when {
            next != null -> {
                val name = tightFutureName(next.name, true)
                val full = "Далее · $name"
                if (fits(full, 10f, available - 8f)) full else name
            }
            lesson != null -> if (tiny) "Последний" else "Последний урок"
            else -> profile.label
        }
        show(R.id.compact_next, !short)
        label(R.id.compact_next, footer, 10f, muted)
        if (next != null) remote.setContentDescription(R.id.compact_next, "Далее ${next.name}, ${next.bell.start}")
        val progress = if (date == state.date && state.today.isNotEmpty()) state.done.toFloat() / state.today.size else 0f
        show(R.id.compact_progress, height >= 160f && date == state.date && state.today.isNotEmpty())
        remote.setProgressBar(R.id.compact_progress, 100, (progress * 100).toInt(), false)
        if (Build.VERSION.SDK_INT >= 31) {
            remote.setColorStateList(R.id.compact_progress, "setProgressTintList", ColorStateList.valueOf(accent))
        }
        remote.setContentDescription(R.id.compact_progress, "${state.done} из ${state.today.size} уроков завершено")
        return remote
    }

    // Text line height with includeFontPadding=false is about 1.2× the font size.
    private fun line(size: Float, scale: Float) = size * scale * 1.2f

    // Estimated height of the main column (chip, subject with detail, bell) in dp, mirroring widget.xml / widget_short.xml.
    private fun mainHeight(scale: Float, short: Boolean): Float = if (short) {
        line(10.5f, scale) + 4f + 3f + maxOf(32f, line(18f, scale) + 2f + line(10.5f, scale)) + 3f + line(13.5f, scale)
    } else {
        line(11.5f, scale) + 6f + 8f + maxOf(40f, line(23f, scale) + 2f + line(12f, scale)) + 8f + line(16.5f, scale)
    }

    // How many "Дальше" rows fit in the panel without clipping.
    private fun panelRows(scale: Float, short: Boolean, height: Float, contentHeight: Float): Int {
        val overhead = if (short) 12f + 2f + line(12f, scale) else 20f + 4f + line(13.5f, scale)
        val padding = if (short) 2 else if (height < 185) 3 else 5
        val row = line(if (short) 11f else 13f, scale) + 2 * padding + 1f
        return ((contentHeight - overhead) / row).toInt().coerceIn(0, 3)
    }

    private fun dp(context: Context, value: Int) = (value * context.resources.displayMetrics.density + 0.5f).toInt()

    private fun tightFutureName(name: String, veryNarrow: Boolean): String = when (name) {
        "Физика (профиль)" -> if (veryNarrow) "Физ. пр." else "Физ. проф."
        "История (профиль)" -> if (veryNarrow) "Ист. пр." else "Ист. проф."
        "Литература" -> if (veryNarrow) "Лит-ра" else name
        "Анализ текста" -> if (veryNarrow) "Анализ" else name
        "Физика (база)" -> "Физ. баз."
        "История (база)" -> "Ист. баз."
        "Разговоры о важном" -> "Разговоры"
        "Обществознание" -> "Общество"
        "Русский язык" -> "Русский"
        "Физкультура" -> "Физ-ра"
        else -> name
    }

    internal fun subjectIcon(name: String): Int = when (name.substringBefore(" (")) {
        "Физика" -> R.drawable.ic_atom
        "История", "Обществознание" -> R.drawable.ic_history
        "География" -> R.drawable.ic_globe
        "Геометрия" -> R.drawable.ic_triangle
        "Английский", "Разговоры о важном" -> R.drawable.ic_chat
        "Алгебра" -> R.drawable.ic_math
        "Русский язык", "Анализ текста" -> R.drawable.ic_pencil
        "Биология" -> R.drawable.ic_leaf
        "Химия", "Биохимия" -> R.drawable.ic_lab
        "Информатика" -> R.drawable.ic_screen
        "ОБЗР" -> R.drawable.ic_shield
        "ТВиС" -> R.drawable.ic_dice
        "Физкультура" -> R.drawable.ic_sport
        else -> R.drawable.ic_book
    }
}
