package ru.shadechat.roseschedule

import android.Manifest
import android.app.Application
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.doOnLayout
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class RoseViewModel(application: Application) : AndroidViewModel(application) {
    val app = application as RoseApp
    val intentProfile = MutableStateFlow<Profile?>(null)
    val navigation = MutableStateFlow(0)
    val resume = MutableStateFlow(0)

    fun route(intent: Intent) {
        intentProfile.value = Profile.from(intent.getStringExtra("profile"))
        if (intent.getBooleanExtra("week", false)) navigation.value += 1
    }

    fun select(profile: Profile) {
        app.settings.select(profile)
        intentProfile.value = null
        openProfile(profile)
    }

    fun openProfile(profile: Profile) {
        WidgetRuntime.requestSync(app, profile, false)
    }

    fun appearance(profile: Profile, appearance: Appearance) {
        app.settings.appearance(profile, appearance)
        WidgetRuntime.renderAll(app, profile)
    }

    fun alerts(profile: Profile, enabled: Boolean) {
        app.settings.alerts(profile, enabled)
        WidgetRuntime.reconcile(app)
    }

    fun edited(profile: Profile) {
        WidgetRuntime.renderAll(app, profile)
        WidgetRuntime.reconcile(app)
    }
}

class MainActivity : ComponentActivity() {
    private val model by viewModels<RoseViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        model.route(intent)
        setContent { RoseScreen(model) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        model.route(intent)
    }

    override fun onResume() {
        super.onResume()
        model.resume.value += 1
    }

    fun pin(profile: Profile): Boolean {
        val manager = AppWidgetManager.getInstance(this)
        if (!manager.isRequestPinAppWidgetSupported) return false
        val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        val callback = PendingIntent.getBroadcast(
            this, profile.ordinal,
            Intent(this, RefreshReceiver::class.java).setAction(RefreshReceiver.PINNED)
                .putExtra("profile", profile.key),
            PendingIntent.FLAG_UPDATE_CURRENT or mutable,
        )
        return manager.requestPinAppWidget(ComponentName(this, RoseWidget::class.java), null, callback)
    }
}

internal fun systemColorScheme(context: Context) = if (Build.VERSION.SDK_INT >= 31) {
    val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    if (night) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
} else null

private fun parseHexOrNull(hex: String): Color? {
    val clean = hex.trim()
    if (!clean.startsWith("#") || clean.length != 7) return null
    return runCatching { Color(android.graphics.Color.parseColor(clean)) }.getOrNull()
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RoseMaterial(appearance: Appearance, content: @Composable () -> Unit) {
    val window = checkNotNull(LocalActivity.current).window
    val scheme = roseColorScheme(LocalContext.current, appearance.theme, appearance.accent)
    SideEffect {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        val light = androidx.core.graphics.ColorUtils.calculateLuminance(scheme.surface.toArgb()) > 0.5
        bars.isAppearanceLightStatusBars = light
        bars.isAppearanceLightNavigationBars = light
    }
    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = MotionScheme.expressive(),
        shapes = Shapes(
            extraSmall = RoundedCornerShape(8.dp),
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(28.dp),
            extraLarge = RoundedCornerShape(36.dp),
        ),
        typography = Typography(
            displaySmall = TextStyle(fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold),
            headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold),
            headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold),
            headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold),
            titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
        ),
        content = content,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoseScreen(model: RoseViewModel) {
    val activity = LocalActivity.current as MainActivity
    val preferences by model.app.settings.state.collectAsState()
    val fromWidget by model.intentProfile.collectAsState()
    val data by model.app.repository.data.collectAsState()
    val statuses by model.app.repository.status.collectAsState()
    val edits by model.app.edits.revision.collectAsState()
    val resume by model.resume.collectAsState()
    val navigate by model.navigation.collectAsState()
    val profile = fromWidget ?: preferences.profile
    val visibleProfile = profile ?: Profile.PHYSICS
    val cached = data.getValue(visibleProfile)
    val schedule = remember(visibleProfile, cached, edits) { model.app.edits.apply(visibleProfile, cached.schedule) }
    val appearance = preferences.appearance.getValue(visibleProfile)
    val status = statuses.getValue(visibleProfile)
    var config by rememberSaveable { mutableStateOf(false) }
    var help by rememberSaveable { mutableStateOf(false) }
    var showWidgetPreview by rememberSaveable { mutableStateOf(false) }
    var offset by rememberSaveable { mutableLongStateOf(0) }
    var dayTab by rememberSaveable { mutableStateOf("today") }
    val scope = rememberCoroutineScope()
    var now by remember { mutableStateOf(Instant.now()) }
    val engine = ScheduleEngine(Clock.fixed(now, ScheduleEngine.SCHOOL_ZONE))
    val state = engine.state(schedule)
    val start = engine.weekStart(state.date, offset.toInt())
    val todayList = rememberLazyListState()
    val tomorrowList = rememberLazyListState()
    val weekList = rememberLazyListState()
    fun listFor(tab: String) = when (tab) {
        "tomorrow" -> tomorrowList
        "week" -> weekList
        else -> todayList
    }

    LaunchedEffect(resume) {
        while (true) {
            now = Instant.now()
            delay(10_000)
        }
    }
    LaunchedEffect(profile) { profile?.let(model::openProfile) }
    LaunchedEffect(resume) { model.app.updater.refresh(force = false) }
    LaunchedEffect(navigate) {
        if (navigate > 0 && profile != null) {
            config = false
            dayTab = "today"
            offset = 0
            todayList.scrollToItem(0)
        }
    }

    RoseMaterial(appearance) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).statusBarsPadding()) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(painterResource(R.drawable.ic_rose), null,
                            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(25.dp))
                        Text(if (config) "Настройки" else "Rose", Modifier.weight(1f),
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        if (profile != null && !config) {
                            IconButton(onClick = { help = true }) {
                                Icon(painterResource(R.drawable.ic_screen), "Виджеты", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (profile != null) {
                            IconButton(onClick = { config = !config }) {
                                Icon(painterResource(if (config) R.drawable.ic_check else R.drawable.ic_settings),
                                    if (config) "Готово" else "Настройки", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
        ) { padding ->
            // The scaffold and window insets remain fixed throughout onboarding.
            // Finish fading out the welcome screen before showing the timetable.
            AnimatedContent(
                targetState = profile,
                contentKey = { it == null },
                modifier = Modifier.fillMaxSize().padding(padding).clipToBounds(),
                transitionSpec = {
                    (fadeIn(tween(240, delayMillis = 145, easing = FastOutSlowInEasing)) +
                        slideInVertically(tween(285, delayMillis = 145, easing = FastOutSlowInEasing)) { it / 42 })
                        .togetherWith(fadeOut(tween(140)))
                },
                label = "Welcome to timetable",
            ) { shownProfile ->
            val profile = shownProfile
            if (profile == null) {
                ProfileOnboarding(
                    modifier = Modifier.fillMaxSize(),
                    updater = model.app.updater,
                    onContinue = model::select,
                )
            } else if (config) {
                SettingsScreen(
                    Modifier.fillMaxSize(), profile, appearance, preferences, cached, status, model,
                    onPin = { help = true },
                )
            } else {
                Column(Modifier.fillMaxSize()) {
                DashboardTabs(dayTab) { tab ->
                    dayTab = tab
                    scope.launch { listFor(tab).scrollToItem(0) }
                }
                AnimatedContent(
                    targetState = dayTab,
                    modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
                    transitionSpec = {
                        (fadeIn(tween(220, delayMillis = 40)) +
                            slideInVertically(tween(280, easing = FastOutSlowInEasing)) { it / 28 })
                            .togetherWith(fadeOut(tween(110)))
                    },
                    label = "Schedule day transition",
                ) { tab ->
                LazyColumn(
                    state = listFor(tab),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (tab == "week") {
                        item(key = "week") {
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("Расписание недели", style = MaterialTheme.typography.headlineSmall)
                                Text("${start.shortDate()} — ${start.plusDays(6).shortDate()}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                ExpressiveChoices(
                                    options = listOf(0L, 1L), selected = offset,
                                    label = { if (it == 0L) "Текущая" else "Следующая" },
                                    onSelect = { offset = it },
                                )
                            }
                        }
                        items(7, key = { "week-${start.plusDays(it.toLong())}" }) { i ->
                            val date = start.plusDays(i.toLong())
                            WeekDay(profile, date, state.date, engine.lessons(schedule, date), schedule, now, model)
                        }
                    } else {
                        val date = if (tab == "tomorrow") state.date.plusDays(1) else state.date
                        val lessons = engine.lessons(schedule, date)
                        item(key = "day-summary-$tab") {
                            DayHeading(
                                date, profile, lessons, status,
                                onRefresh = { WidgetRuntime.requestSync(activity, profile, true) },
                            )
                        }
                        if (tab == "today") {
                            item(key = "current-lesson") {
                                CurrentLessonHero(state)
                            }
                        }
                        item(key = "daily-$date") {
                            WeekDay(profile, date, state.date, lessons, schedule, now, model, showDateHeader = false)
                        }
                        if (tab == "today") {
                            val tomorrow = state.date.plusDays(1)
                            item(key = "pack-tomorrow") {
                                TomorrowPackCard(tomorrow, engine.lessons(schedule, tomorrow)) {
                                    dayTab = "tomorrow"
                                    scope.launch { tomorrowList.scrollToItem(0) }
                                }
                            }
                        }
                    }
                    item(key = "tools") {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            UpdateBanner(model.app.updater)
                            TextButton(
                                onClick = { showWidgetPreview = !showWidgetPreview },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(if (showWidgetPreview) "Скрыть предпросмотр виджета" else "Предпросмотр виджета")
                            }
                            AnimatedVisibility(visible = showWidgetPreview) {
                                WidgetPreview(visibleProfile, appearance, state, status, cached.at) {
                                    WidgetRuntime.requestSync(activity, profile, true)
                                }
                            }
                            Profiles(profile, model::select)
                        }
                    }
                }
                }
                }
            }
            }
        }

        if (help) {
            PinDialog(activity, visibleProfile) { help = false }
        }
    }
}

@Composable
private fun ProfileOnboarding(
    modifier: Modifier = Modifier,
    updater: AppUpdater,
    onContinue: (Profile) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    var choiceKey by rememberSaveable { mutableStateOf<String?>(null) }
    val choice = Profile.from(choiceKey)
    var opening by remember { mutableStateOf(false) }
    Column(
        modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Spacer(Modifier.height(6.dp))
            // The welcome mark uses the same asymmetric geometry as the rest of Rose.
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(topStart = 32.dp, topEnd = 15.dp, bottomStart = 15.dp, bottomEnd = 32.dp),
                    color = c.primaryContainer,
                    contentColor = c.onPrimaryContainer,
                ) {
                    Box(Modifier.size(62.dp), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_rose), null, modifier = Modifier.size(29.dp))
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = c.surfaceContainerHigh,
                    contentColor = c.tertiary,
                ) {
                    Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_book), null, modifier = Modifier.size(19.dp))
                    }
                }
                Spacer(Modifier.weight(1f))
                Text("ПЕРВЫЙ ЗАПУСК", style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold, color = c.onSurfaceVariant)
            }
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    "Твоя школа.\nТвой ритм.",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = c.onSurface,
                )
                Text(
                    "Выбери профиль, чтобы видеть свои уроки, домашние задания и расписание в виджете.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.onSurfaceVariant,
                )
            }
            Column(
                Modifier.fillMaxWidth().selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    "Учебный профиль",
                    Modifier.padding(start = 4.dp, top = 3.dp, bottom = 3.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = c.onSurfaceVariant,
                )
                Profile.entries.forEach { profile ->
                    OnboardingProfileCard(profile, selected = profile == choice) {
                        if (!opening) choiceKey = profile.key
                    }
                }
            }
            UpdateBanner(updater)
            Spacer(Modifier.height(4.dp))
        }
        Surface(color = c.surface, modifier = Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    enabled = choice != null && !opening,
                    onClick = {
                        if (!opening) choice?.let {
                            opening = true
                            onContinue(it)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    shape = RoundedCornerShape(28.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 5.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Открыть расписание", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(10.dp))
                        Icon(painterResource(R.drawable.ic_chevron_right), null, modifier = Modifier.size(19.dp))
                    }
                }
                Text(
                    "Профиль можно изменить в настройках",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun OnboardingProfileCard(profile: Profile, selected: Boolean, onSelect: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val isPhysics = profile == Profile.PHYSICS
    val accent = if (isPhysics) c.primary else c.tertiary
    val iconBackground = if (isPhysics) c.primaryContainer else c.tertiaryContainer
    val iconInk = if (isPhysics) c.onPrimaryContainer else c.onTertiaryContainer
    val fill by animateColorAsState(
        if (selected) lerp(c.surfaceContainerHigh, accent, 0.13f) else c.surfaceContainerLow,
        label = "profile card tone",
    )
    val borderColor by animateColorAsState(
        if (selected) accent else c.outlineVariant.copy(alpha = 0.36f),
        label = "profile card outline",
    )
    val outer by animateDpAsState(if (selected) 28.dp else 22.dp, label = "profile outer corner")
    val inner by animateDpAsState(if (selected) 28.dp else 9.dp, label = "profile inner corner")
    val shape = if (isPhysics) RoundedCornerShape(topStart = outer, topEnd = outer, bottomStart = inner, bottomEnd = inner)
        else RoundedCornerShape(topStart = inner, topEnd = inner, bottomStart = outer, bottomEnd = outer)
    Surface(
        modifier = Modifier.fillMaxWidth().clip(shape).border(if (selected) 2.dp else 1.dp, borderColor, shape)
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton),
        shape = shape,
        color = fill,
        contentColor = c.onSurface,
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 98.dp).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val iconRadius by animateDpAsState(if (selected) 30.dp else 18.dp, label = "profile emblem shape")
            Surface(
                shape = if (isPhysics) RoundedCornerShape(topStart = iconRadius, topEnd = 12.dp, bottomStart = 12.dp, bottomEnd = iconRadius)
                    else RoundedCornerShape(topStart = 12.dp, topEnd = iconRadius, bottomStart = iconRadius, bottomEnd = 12.dp),
                color = iconBackground, contentColor = iconInk,
            ) {
                Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        painterResource(if (isPhysics) R.drawable.ic_atom else R.drawable.ic_globe),
                        null, modifier = Modifier.size(29.dp),
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(profile.label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    if (isPhysics) "Физика и математика" else "Общество и экономика",
                    color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                )
            }
            Box(
                Modifier.size(25.dp).clip(CircleShape)
                    .background(if (selected) accent else Color.Transparent)
                    .border(1.5.dp, if (selected) accent else c.outline, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) Icon(
                    painterResource(R.drawable.ic_check),
                    null,
                    tint = if (isPhysics) c.onPrimary else c.onTertiary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Profiles(profile: Profile?, onSelect: (Profile) -> Unit) {
    ExpressiveChoices(Profile.entries, profile, { it.label }, onSelect)
}

// Large, accessible, animated single-choice targets with the Expressive selected silhouette.
@Composable
private fun <T> ExpressiveChoices(
    options: List<T>,
    selected: T?,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        options.forEach { option ->
            val checked = option == selected
            val radius by animateDpAsState(if (checked) 24.dp else 9.dp, label = "choice shape")
            val fill by animateColorAsState(
                if (checked) lerp(colors.surfaceContainerHigh, colors.primary, 0.18f) else colors.surfaceContainerLow,
                label = "choice color",
            )
            val foreground = if (checked) colors.primary else colors.onSurfaceVariant
            val shape = RoundedCornerShape(radius)
            Surface(
                modifier = Modifier.weight(1f).clip(shape).selectable(
                    selected = checked,
                    onClick = { onSelect(option) },
                    role = Role.RadioButton,
                ),
                color = fill,
                contentColor = foreground,
                shape = shape,
            ) {
                Box(
                    Modifier.heightIn(min = 48.dp).padding(horizontal = 6.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label(option), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun DashboardTabs(selected: String, onSelect: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    val options = listOf("today" to "Сегодня", "tomorrow" to "Завтра", "week" to "Неделя")
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(28.dp),
        color = c.surfaceContainerLow,
    ) {
        Row(Modifier.fillMaxWidth().padding(4.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            options.forEach { (key, title) ->
                val checked = key == selected
                val radius by animateDpAsState(if (checked) 24.dp else 12.dp,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 450f), label = "day tab shape")
                val fill by animateColorAsState(if (checked) c.secondaryContainer else Color.Transparent,
                    label = "day tab tone")
                val textColor by animateColorAsState(if (checked) c.onSecondaryContainer else c.onSurfaceVariant,
                    label = "day tab ink")
                val shape = RoundedCornerShape(radius)
                Box(
                    Modifier.weight(1f).clip(shape).background(fill)
                        .selectable(checked, onClick = { onSelect(key) }, role = Role.Tab)
                        .heightIn(min = 48.dp).padding(horizontal = 6.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(title, style = MaterialTheme.typography.labelLarge,
                        color = textColor, fontWeight = if (checked) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun DayHeading(
    date: LocalDate, profile: Profile, lessons: List<Lesson>, status: SyncStatus, onRefresh: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(date.shortDate(), color = c.primary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Text("·  ${profile.label}", color = c.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            }
            Text(date.dayName(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(
                if (lessons.isEmpty()) "Свободный день" else "${lessons.size} уроков · ${lessons.first().bell.start}–${lessons.last().bell.end}",
                color = c.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            )
        }
        Surface(shape = RoundedCornerShape(18.dp), color = c.surfaceContainerHigh, contentColor = c.primary) {
            IconButton(onClick = onRefresh, enabled = !status.active, modifier = Modifier.size(48.dp)) {
                Icon(painterResource(if (status.active) R.drawable.ic_hourglass else R.drawable.ic_refresh),
                    contentDescription = if (status.active) "Синхронизация" else "Обновить расписание",
                    modifier = Modifier.size(22.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CurrentLessonHero(state: ScheduleState) {
    val c = MaterialTheme.colorScheme
    val current = state.main?.takeIf { it.date == state.date }
    val complete = state.mode == Mode.FINISHED || state.mode == Mode.FREE || current == null
    val label = when {
        state.mode == Mode.ACTIVE && current != null -> "Сейчас"
        state.mode == Mode.BREAK && current != null -> "Перемена"
        current != null -> "Первый урок"
        state.today.isNotEmpty() -> "День завершён"
        else -> "Свободный день"
    }
    val title = current?.name ?: if (state.today.isNotEmpty()) "Уроки закончились" else "Сегодня отдыхаем"
    val time = if (current == null) null else if (state.mode == Mode.ACTIVE) "До ${current.bell.end}" else "В ${current.bell.start}"
    val progress = if (state.today.isEmpty()) 0f else state.done.toFloat() / state.today.size
    val animated by animateFloatAsState(progress, label = "completed lessons")
    val fill by animateColorAsState(
        if (complete) c.surfaceContainer else lerp(c.surfaceContainer, c.tertiary, 0.13f),
        label = "current lesson tone",
    )
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 12.dp, bottomEnd = 28.dp),
        color = fill, contentColor = c.onSurface,
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 7.dp, bottomStart = 7.dp, bottomEnd = 16.dp),
                    color = c.tertiaryContainer, contentColor = c.onTertiaryContainer,
                ) {
                    Box(Modifier.size(33.dp), contentAlignment = Alignment.Center) {
                        Icon(painterResource(if (complete) R.drawable.ic_check else WidgetViews.subjectIcon(current?.name.orEmpty())),
                            contentDescription = null, modifier = Modifier.size(19.dp))
                    }
                }
                Text(label, Modifier.weight(1f), color = c.tertiary,
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                if (time != null) {
                    Surface(shape = CircleShape, color = c.secondaryContainer, contentColor = c.onSecondaryContainer) {
                        Text(time, Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Text(
                title,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 23.sp, lineHeight = 28.sp, lineBreak = LineBreak.Heading,
                ),
                fontWeight = FontWeight.Bold,
            )
            if (state.today.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LinearWavyProgressIndicator(
                        progress = { animated },
                        modifier = Modifier.weight(1f).height(8.dp),
                        color = c.tertiary,
                        trackColor = c.onSurface.copy(alpha = 0.10f),
                    )
                    Text("${state.done}/${state.today.size}", style = MaterialTheme.typography.labelSmall,
                        color = c.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun TomorrowPackCard(date: LocalDate, lessons: List<Lesson>, open: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val subjects = lessons.map { it.name }.distinct()
    val homeworkCount = lessons.count { !it.homework.isNullOrBlank() }
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(topStart = 14.dp, topEnd = 32.dp, bottomStart = 32.dp, bottomEnd = 14.dp),
        color = lerp(c.surfaceContainer, c.tertiary, 0.12f),
        contentColor = c.onSurface,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Собрать портфель", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Завтра · ${date.dayName()}, ${date.shortDate()}", color = c.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = open) {
                    Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = "Открыть расписание на завтра")
                }
            }
            if (subjects.isEmpty()) Text("Завтра нет занятий", style = MaterialTheme.typography.bodyMedium)
            else {
                subjects.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        pair.forEach { subject ->
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                color = c.surfaceContainerHigh,
                            ) {
                                Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(painterResource(WidgetViews.subjectIcon(subject)), null, tint = c.tertiary, modifier = Modifier.size(17.dp))
                                    Text(subject, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                Text("${lessons.size} уроков · ДЗ записано: $homeworkCount", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExpressiveToday(state: ScheduleState, status: SyncStatus, onRefresh: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val main = state.main
    val future = main != null && main.date != state.date
    val title = when (state.mode) {
        Mode.FINISHED -> "На сегодня всё"
        Mode.FREE -> "Свободный день"
        Mode.ACTIVE, Mode.BREAK, Mode.UPCOMING -> main?.name ?: "Нет занятий"
    }
    val details = when {
        main == null -> "Отдыхай и набирайся сил"
        future -> "Дальше: ${main.name} · ${main.date.dayLabel(state.date)} · ${main.bell.start}"
        else -> "${main.bell.start} – ${main.bell.end}" + (main.room?.let { " · каб. $it" } ?: "")
    }
    val target = when (state.mode) {
        Mode.ACTIVE -> main?.end
        Mode.BREAK, Mode.UPCOMING -> main?.start
        else -> null
    }
    val minutes = target?.let { ((Duration.between(state.now, it).seconds + 59) / 60).coerceAtLeast(0) }
    val countdown = minutes?.let {
        val duration = if (it >= 60) "${it / 60} ч ${it % 60} мин" else "$it мин"
        if (state.mode == Mode.ACTIVE) "До конца урока · $duration" else "До начала · $duration"
    }
    val dayProgress = if (state.today.isEmpty()) 0f else state.done.toFloat() / state.today.size
    val animatedProgress by animateFloatAsState(dayProgress, label = "day progress")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp, bottomStart = 16.dp, bottomEnd = 16.dp),
            color = colors.primaryContainer,
            contentColor = colors.onPrimaryContainer,
        ) {
            Column(
                Modifier.fillMaxWidth().animateContentSize().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(shape = CircleShape, color = colors.tertiary, contentColor = colors.onTertiary) {
                        Icon(
                            painterResource(R.drawable.ic_clock),
                            contentDescription = null,
                            modifier = Modifier.padding(10.dp).size(20.dp),
                        )
                    }
                    Text(state.mode.label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
                Text(title, style = MaterialTheme.typography.headlineLarge)
                Text(details, style = MaterialTheme.typography.bodyLarge)
                countdown?.let {
                    Surface(shape = CircleShape, color = colors.primary, contentColor = colors.onPrimary) {
                        Text(it, Modifier.padding(horizontal = 14.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 30.dp, bottomEnd = 30.dp),
            color = colors.secondaryContainer,
            contentColor = colors.onSecondaryContainer,
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("Прогресс дня", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            if (state.today.isEmpty()) "Сегодня нет уроков" else "${state.done} из ${state.today.size} уроков завершено",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    if (state.today.isNotEmpty()) {
                        Text("${(dayProgress * 100).toInt()}%", style = MaterialTheme.typography.headlineMedium)
                    }
                }
                if (state.today.isNotEmpty()) {
                    LinearWavyProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.onSecondaryContainer,
                        trackColor = colors.onSecondaryContainer.copy(alpha = 0.18f),
                    )
                }
            }
        }
        if (!future && state.following.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                color = colors.tertiaryContainer,
                contentColor = colors.onTertiaryContainer,
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Дальше по расписанию", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    state.following.take(2).forEach { lesson ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(lesson.bell.start.toString(), style = MaterialTheme.typography.labelLarge)
                            Text(lesson.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (status.active) "Синхронизация…" else status.message ?: "Расписание на устройстве",
                Modifier.weight(1f).padding(end = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            FilledTonalButton(onClick = onRefresh, enabled = !status.active) {
                Icon(painterResource(R.drawable.ic_refresh), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Обновить")
            }
        }
    }
}

@Composable
private fun WidgetPreview(
    profile: Profile,
    appearance: Appearance,
    state: ScheduleState,
    status: SyncStatus,
    lastSync: Instant? = null,
    compact: Boolean = false,
    onRefresh: () -> Unit,
) {
    // Do not infer the selected widget size from a previously laid out Android View.
    // Compose constraints are available before RemoteViews is inflated, including after resizing.
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val previewWidth = if (compact) minOf(156.dp, maxWidth) else minOf(480.dp, maxWidth)
        val previewHeight = 174.dp
        androidx.compose.runtime.key(compact, previewWidth) {
            AndroidView(
                factory = { FrameLayout(it) },
                modifier = Modifier.width(previewWidth).height(previewHeight),
                update = { frame ->
                    val view = WidgetViews.render(
                        frame.context, profile, appearance, state,
                        previewWidth.value, previewHeight.value, status, lastSync,
                    ).apply(frame.context, frame)
                    view.findViewById<android.view.View>(R.id.refresh)?.setOnClickListener { onRefresh() }
                    frame.removeAllViews()
                    frame.addView(view, FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT,
                    ))
                },
            )
        }
    }
}

@Composable
private fun PinDialog(activity: MainActivity, profile: Profile, close: () -> Unit) {
    var requested by remember { mutableStateOf(false) }
    var manual by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Добавить виджет") },
        text = {
            Text(when {
                requested -> "Подтвердите добавление на главном экране. Если откроется выбор профиля, укажите нужный. По умолчанию используется ${profile.label}."
                manual -> "Удерживайте пустое место на главном экране. Откройте «Виджеты», найдите Rose Schedule, добавьте его и выберите профиль."
                else -> "Лаунчер попросит подтвердить добавление. Профиль можно изменить в настройках виджета, если лаунчер поддерживает эту функцию."
            })
        },
        confirmButton = {
            TextButton(onClick = {
                if (requested || manual) close() else if (activity.pin(profile)) requested = true else manual = true
            }) { Text(if (requested || manual) "Понятно" else "Открыть системное окно") }
        },
        dismissButton = {
            if (!manual && !requested) TextButton(onClick = { manual = true }) { Text("Вручную") }
        },
    )
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 4.dp),
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                content()
            }
        }
    }
}

private enum class SettingsPage(val title: String, val description: String, val icon: Int) {
    Studio("Rose Studio", "40 вариантов оформления", R.drawable.ic_rose),
    Widgets("Виджеты", "Живой предпросмотр и оформление", R.drawable.ic_screen),
    Schedule("Расписание", "Учебный профиль", R.drawable.ic_school),
    Notifications("Уведомления", "Напоминания о начале урока", R.drawable.ic_clock),
    Sync("Синхронизация", "Обновление и экспорт расписания", R.drawable.ic_refresh),
    About("О приложении", "Версия и обновления", R.drawable.ic_settings),
}

@Composable
private fun SettingsTile(page: SettingsPage, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val featured = page == SettingsPage.Studio
    val shape = if (featured) RoundedCornerShape(topStart = 30.dp, topEnd = 14.dp, bottomStart = 14.dp, bottomEnd = 30.dp)
        else RoundedCornerShape(18.dp)
    Surface(
        modifier = Modifier.fillMaxWidth().clip(shape).clickable(onClick = onClick),
        color = if (featured) c.primaryContainer else c.surfaceContainerLow,
        contentColor = if (featured) c.onPrimaryContainer else c.onSurface,
        shape = shape,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp).heightIn(min = if (featured) 82.dp else 54.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = if (featured) RoundedCornerShape(topStart = 26.dp, topEnd = 10.dp, bottomStart = 10.dp, bottomEnd = 26.dp) else CircleShape,
                color = if (featured) c.primary else c.secondaryContainer,
                contentColor = if (featured) c.onPrimary else c.onSecondaryContainer,
            ) {
                Box(Modifier.size(if (featured) 58.dp else 42.dp), contentAlignment = Alignment.Center) {
                    Icon(painterResource(page.icon), null, modifier = Modifier.size(if (featured) 28.dp else 21.dp))
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (featured) Text("PERSONAL EDITION", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                Text(page.title, style = if (featured) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(page.description, style = MaterialTheme.typography.bodySmall,
                    color = if (featured) c.onPrimaryContainer else c.onSurfaceVariant)
            }
            Icon(painterResource(R.drawable.ic_chevron_right), null, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun ThemeCard(theme: RoseTheme, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val outer = MaterialTheme.colorScheme
    val preview = roseColorScheme(LocalContext.current, theme)
    val radius by animateDpAsState(if (selected) 28.dp else 18.dp, label = "theme tile shape")
    val shape = RoundedCornerShape(radius)
    Surface(
        modifier = modifier.clip(shape).border(if (selected) 2.dp else 1.dp,
            if (selected) outer.primary else outer.outlineVariant, shape)
            .selectable(selected, onClick = onClick, role = Role.RadioButton),
        shape = shape,
        color = preview.surface,
        contentColor = preview.onSurface,
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(theme.label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (selected) Surface(shape = CircleShape, color = preview.primary, contentColor = preview.onPrimary) {
                    Box(Modifier.size(21.dp), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_check), "Выбрано", modifier = Modifier.size(13.dp))
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 7.dp, bottomEnd = 18.dp),
                color = preview.surfaceContainerHigh, contentColor = preview.onSurface,
            ) {
                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Сейчас · 5/7", color = preview.tertiary, style = MaterialTheme.typography.labelSmall)
                    Text("12:55", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("Физика", style = MaterialTheme.typography.labelLarge)
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(preview.outlineVariant)) {
                        Box(Modifier.fillMaxWidth(0.65f).height(4.dp).clip(CircleShape).background(preview.primary))
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(preview.primary, preview.tertiary, preview.surfaceContainerHighest, preview.onSurface).forEach {
                    Box(Modifier.size(15.dp).clip(CircleShape).background(it).border(1.dp, preview.outlineVariant, CircleShape))
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    modifier: Modifier,
    profile: Profile,
    appearance: Appearance,
    preferences: Preferences,
    cached: CachedSchedule,
    status: SyncStatus,
    model: RoseViewModel,
    onPin: () -> Unit,
) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    var pageName by rememberSaveable { mutableStateOf<String?>(null) }
    val page = SettingsPage.entries.firstOrNull { it.name == pageName }
    var filter by rememberSaveable { mutableStateOf("all") }
    var compact by rememberSaveable { mutableStateOf(true) }
    var pendingProfile by remember { mutableStateOf<Profile?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        pendingProfile?.let { model.alerts(it, allowed) }
        pendingProfile = null
    }
    var accent by rememberSaveable(profile.key, appearance.accent) { mutableStateOf(appearance.accent) }
    var copied by remember { mutableStateOf(false) }
    val fmt = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ScheduleEngine.SCHOOL_ZONE)
    val previewColor = parseHexOrNull(accent) ?: c.primary
    BackHandler(enabled = page != null) { pageName = null }

    Column(modifier.fillMaxSize()) {
        if (page != null) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { pageName = null }) { Text("‹ Назад") }
                Text(page.title, Modifier.padding(start = 4.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
        }
        androidx.compose.runtime.key(pageName) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (page) {
                null -> {
                    item {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)) {
                            Text("Твой Rose", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                            Text("Настрой под себя", style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                        }
                    }
                    items(SettingsPage.entries) { section ->
                        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            SettingsTile(section) { pageName = section.name }
                        }
                    }
                }
                SettingsPage.Studio -> {
                    item {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Найди свой цвет", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                            Text("${RoseTheme.entries.size} тем · приложение и виджеты", color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                            ExpressiveChoices(listOf("all", "light", "dark"), filter,
                                { when (it) { "light" -> "Светлые"; "dark" -> "Тёмные"; else -> "Все" } },
                                { filter = it })
                        }
                    }
                    val themes = RoseTheme.entries.filter {
                        filter == "all" || (it != RoseTheme.System && (it.dark == (filter == "dark")))
                    }
                    items(themes.chunked(2), key = { it.first().name }) { pair ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).selectableGroup(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { theme ->
                                ThemeCard(theme, appearance.theme == theme, Modifier.weight(1f)) {
                                    model.appearance(profile, appearance.copy(theme = theme, accent = ""))
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    item {
                        SettingsSection("Свой акцент") {
                            OutlinedTextField(
                                value = accent,
                                onValueChange = { if (it.length <= 7) accent = it },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("HEX-цвет") },
                                placeholder = { Text("#FFC0D2") },
                                isError = !validAccent(accent),
                                leadingIcon = {
                                    Box(Modifier.size(20.dp).clip(CircleShape).background(previewColor)
                                        .border(1.dp, c.outline, CircleShape))
                                },
                                supportingText = { Text("Цвет приложения и виджета. Rose подстраивает контраст для читаемости.") },
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    enabled = validAccent(accent) && appearance.accent != accent,
                                    onClick = { model.appearance(profile, appearance.copy(accent = accent)) },
                                    modifier = Modifier.weight(1f),
                                ) { Text("Применить") }
                                OutlinedButton(
                                    enabled = accent.isNotEmpty() || appearance.accent.isNotEmpty(),
                                    onClick = { accent = ""; model.appearance(profile, appearance.copy(accent = "")) },
                                    modifier = Modifier.weight(1f),
                                ) { Text("Сбросить") }
                            }
                        }
                    }
                }
                SettingsPage.Widgets -> {
                    item {
                        SettingsSection("Предпросмотр") {
                            ExpressiveChoices(listOf(true, false), compact,
                                { if (it) "2 × 2" else "4 × 2" }, { compact = it })
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                WidgetPreview(profile, appearance, ScheduleEngine().state(model.app.schedule(profile)),
                                    status, cached.at, compact = compact) {
                                    WidgetRuntime.requestSync(context, profile, true)
                                }
                            }
                            Text("Тема · ${appearance.theme.label}", color = c.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = { pageName = SettingsPage.Studio.name }, modifier = Modifier.fillMaxWidth()) { Text("Изменить тему") }
                        }
                    }
                    item {
                        SettingsSection("Параметры виджета") {
                            SettingSwitch("Однотонный фон", appearance.solid) {
                                model.appearance(profile, appearance.copy(solid = it))
                            }
                            Button(onClick = onPin, modifier = Modifier.fillMaxWidth()) { Text("Добавить виджет") }
                        }
                    }
                }
                SettingsPage.Schedule -> item {
                    SettingsSection("Учебный профиль") {
                        Text("Выбери расписание своего профиля", style = MaterialTheme.typography.bodyMedium)
                        Profiles(profile, model::select)
                    }
                }
                SettingsPage.Notifications -> item {
                    SettingsSection("Напоминания") {
                        SettingSwitch("За 5 минут до урока", profile in preferences.alerts) { enabled ->
                            if (enabled && Build.VERSION.SDK_INT >= 33 && !WidgetRuntime.notificationsAllowed(context)) {
                                pendingProfile = profile
                                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else model.alerts(profile, enabled)
                        }
                        Text("Android может задерживать фоновые уведомления.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                    }
                }
                SettingsPage.Sync -> item {
                    SettingsSection("Данные расписания") {
                        Text(cached.at?.let { "Последняя синхронизация · ${fmt.format(it)} МСК" }
                            ?: "Используется встроенное расписание", style = MaterialTheme.typography.bodyMedium)
                        if (status.active || status.message != null) {
                            Text(if (status.active) "Обновление…" else status.message.orEmpty(),
                                style = MaterialTheme.typography.bodySmall, color = c.primary)
                        }
                        FilledTonalButton(enabled = !status.active, onClick = { WidgetRuntime.requestSync(context, profile, true) },
                            modifier = Modifier.fillMaxWidth()) { Text("Обновить расписание") }
                        OutlinedButton(onClick = {
                            val json = ScheduleJson.encode(model.app.schedule(profile))
                            context.getSystemService(ClipboardManager::class.java)
                                .setPrimaryClip(ClipData.newPlainText("Rose Schedule", json))
                            copied = true
                        }, modifier = Modifier.fillMaxWidth()) { Text(if (copied) "Скопировано" else "Скопировать JSON") }
                        Text("Часовой пояс школы: Europe/Moscow.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                    }
                }
                SettingsPage.About -> item {
                    SettingsSection("Rose Schedule") {
                        Text("Personal Edition", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        UpdateSettings(model.app.updater, AppVersions.current(context))
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun SettingSwitch(label: String, enabled: Boolean, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = enabled, onCheckedChange = change)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WeekDay(
    profile: Profile,
    date: LocalDate,
    today: LocalDate,
    lessons: List<Lesson>,
    schedule: Schedule,
    now: Instant,
    model: RoseViewModel,
    showDateHeader: Boolean = true,
) {
    val changed = date in schedule.overrides
    val holiday = date in schedule.holidays
    var edit by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<Lesson?>(null) }
    val isToday = date == today

    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (showDateHeader) "${date.dayName()} · ${date.shortDate()}" else "Уроки",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (showDateHeader || changed || holiday || lessons.isEmpty()) Text(
                    when {
                        changed -> "Изменённое расписание"
                        holiday -> "Каникулы"
                        lessons.isEmpty() -> "Выходной"
                        showDateHeader && isToday -> "Сегодня · ${lessons.size} уроков"
                        showDateHeader -> "${lessons.size} уроков"
                        else -> "Нажми на урок, чтобы открыть ДЗ"
                    },
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                )
            }
            IconButton(onClick = { edit = "menu" }) {
                Icon(painterResource(R.drawable.ic_pencil), contentDescription = "Изменить расписание", tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
        }
        if (lessons.isEmpty()) {
            Surface(shape = RoundedCornerShape(24.dp), color = colors.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                Text(if (changed) "Уроки отменены" else "Нет занятий", Modifier.padding(18.dp), color = colors.onSurfaceVariant)
            }
        }

        val baseline = schedule.week[date.dayOfWeek].orEmpty()
        for ((index, bell) in schedule.times.withIndex()) {
            val lesson = lessons.firstOrNull { it.index == index }
            if (lesson == null) {
                if (changed && lessons.isNotEmpty()) baseline.getOrNull(index)?.let {
                    Text("${index + 1}. $it · Отменён · ${bell.start}", Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                continue
            }
            val active = lesson.start <= now && now < lesson.end
            val finished = lesson.end <= now
            val hasHomework = !lesson.homework.isNullOrBlank()
            val fill by animateColorAsState(
                if (active) lerp(colors.surfaceContainerHigh, colors.tertiary, 0.17f)
                else if (finished) colors.surface else colors.surfaceContainerLow,
                label = "lesson tone",
            )
            val inner by animateDpAsState(if (active) 18.dp else 7.dp, label = "lesson shape")
            val top = if (lesson == lessons.firstOrNull()) 22.dp else inner
            val bottom = if (lesson == lessons.lastOrNull()) 22.dp else inner
            val shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
            Row(
                Modifier.fillMaxWidth().clip(shape).background(fill).clickable(onClick = { selected = lesson })
                    .heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (active) {
                    Surface(shape = CircleShape, color = colors.primary, contentColor = colors.onPrimary) {
                        Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                            Text("${index + 1}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                        if (finished) Icon(painterResource(R.drawable.ic_check), contentDescription = "Урок завершён",
                            tint = colors.onSurfaceVariant, modifier = Modifier.size(15.dp))
                        else Text("${index + 1}", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        lesson.name,
                        color = if (active) colors.tertiary else if (finished) colors.onSurfaceVariant else colors.onSurface,
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 20.sp),
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        buildString {
                            append("${bell.start}–${bell.end}")
                            if (active) append(" · Сейчас")
                            if (lesson.changed) append(" · Замена")
                            lesson.room?.let { append(" · каб. $it") }
                        },
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                    )
                    lesson.homework?.takeIf { it.isNotBlank() }?.let {
                        Text("ДЗ · $it", style = MaterialTheme.typography.bodySmall, color = colors.tertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Column(Modifier.width(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        painterResource(if (hasHomework) R.drawable.ic_check else R.drawable.ic_book),
                        contentDescription = if (hasHomework) "ДЗ записано, открыть" else "Открыть домашнее задание",
                        tint = if (hasHomework) colors.tertiary else colors.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                    if (hasHomework) Text("ДЗ", style = MaterialTheme.typography.labelSmall, color = colors.tertiary)
                }
            }
        }
    }

    if (edit == "menu") {
        AlertDialog(
            onDismissRequest = { edit = null },
            title = { Text(date.dayLabel(today)) },
            text = {
                Column {
                    TextButton(onClick = { edit = "week" }) { Text("Редактировать обычный день") }
                    TextButton(onClick = { edit = "override" }) { Text("Замена на эту дату") }
                    TextButton(onClick = {
                        model.app.edits.holiday(profile, date, !holiday)
                        model.edited(profile)
                        edit = null
                    }) { Text(if (holiday) "Убрать отметку о каникулах" else "Отметить каникулы") }
                    TextButton(onClick = {
                        model.app.edits.holiday(profile, date, null)
                        model.edited(profile)
                        edit = null
                    }) { Text("Сбросить локальную отметку о каникулах") }
                }
            },
            confirmButton = { TextButton(onClick = { edit = null }) { Text("Закрыть") } },
        )
    }

    val target = edit
    if (target == "week" || target == "override") {
        val current = if (target == "week") schedule.week[date.dayOfWeek].orEmpty()
        else schedule.overrides[date] ?: schedule.week[date.dayOfWeek].orEmpty()
        EditTextDialog(
            if (target == "week") "Обычное расписание" else "Замена · ${date.shortDate()}",
            "Одна строка на слот. Пустая строка отменяет урок, пустое поле отменяет весь день.",
            current.joinToString("\n") { it.orEmpty() },
            { value -> value.isBlank() || value.lines().size <= schedule.times.size && value.lines().all { it.length <= 150 } },
            { edit = null },
        ) { value ->
            if (target == "week") model.app.edits.week(profile, date.dayOfWeek, value)
            else model.app.edits.override(profile, date, value)
            model.edited(profile)
            edit = null
        }
    }

    selected?.let { lesson ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var hwText by rememberSaveable(lesson.name, lesson.homework) { mutableStateOf(lesson.homework.orEmpty()) }
        val isValid = hwText.length <= 4000

        ModalBottomSheet(
            onDismissRequest = { selected = null },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Домашнее задание",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "${lesson.name} · ${date.shortDate()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = hwText,
                    onValueChange = { hwText = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Введите задание…") },
                    isError = !isValid,
                    minLines = 3,
                    maxLines = 8,
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            model.app.edits.homework(profile, date, lesson.index, null)
                            model.edited(profile)
                            selected = null
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Сбросить")
                    }
                    Button(
                        enabled = isValid,
                        onClick = {
                            model.app.edits.homework(profile, date, lesson.index, hwText)
                            model.edited(profile)
                            selected = null
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Сохранить")
                    }
                }
            }
        }
    }
}

@Composable
private fun EditTextDialog(
    title: String, hint: String, initial: String, valid: (String) -> Boolean,
    close: () -> Unit, save: (String?) -> Unit,
) {
    var value by rememberSaveable(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(hint)
                OutlinedTextField(value, { value = it }, Modifier.fillMaxWidth(), isError = !valid(value), maxLines = 8)
                TextButton(onClick = { save(null) }) { Text("Сбросить локальное изменение") }
            }
        },
        confirmButton = {
            TextButton(enabled = valid(value), onClick = { save(value) }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = close) { Text("Отмена") } },
    )
}

class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(RESULT_CANCELED, result)
        val provider = AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.provider
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID || provider != ComponentName(this, RoseWidget::class.java)) {
            finish()
            return
        }
        enableEdgeToEdge()
        setContent {
            val preferences by rose.settings.state.collectAsState()
            var profile by rememberSaveable { mutableStateOf(rose.settings.widget(id) ?: preferences.profile ?: Profile.PHYSICS) }
            val appearance = preferences.appearance.getValue(profile)
            val schedule = rose.schedule(profile)
            val state = ScheduleEngine().state(schedule)
            RoseMaterial(appearance) {
                Scaffold { padding ->
                    LazyColumn(
                        Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item {
                            Spacer(Modifier.height(16.dp))
                            Text("Профиль виджета", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            Profiles(profile) { profile = it }
                            Spacer(Modifier.height(12.dp))
                            WidgetPreview(profile, appearance, state, SyncStatus()) { }
                        }
                        item {
                            Button(
                                onClick = {
                                    rose.settings.setWidget(id, profile)
                                    WidgetRuntime.render(this@WidgetConfigActivity, id)
                                    WidgetRuntime.reconcile(this@WidgetConfigActivity)
                                    WidgetRuntime.requestSync(this@WidgetConfigActivity, profile, false)
                                    setResult(RESULT_OK, result)
                                    finish()
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("Сохранить виджет") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateBanner(updater: AppUpdater) {
    val state by updater.state.collectAsState()
    val update = when (val current = state) {
        is UpdateState.Available -> current.update
        is UpdateState.Downloading -> current.update
        is UpdateState.Installing -> current.update
        is UpdateState.Failed -> current.update
        else -> null
    } ?: return
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Доступна версия ${update.version}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            UpdateAction(updater, state, update)
        }
    }
}

@Composable
private fun UpdateSettings(updater: AppUpdater, version: String) {
    val state by updater.state.collectAsState()
    val scope = rememberCoroutineScope()
    Text("Установлена версия $version", style = MaterialTheme.typography.bodyMedium)
    when (val current = state) {
        is UpdateState.Available -> UpdateAction(updater, current, current.update)
        is UpdateState.Downloading -> UpdateAction(updater, current, current.update)
        is UpdateState.Installing -> UpdateAction(updater, current, current.update)
        is UpdateState.Failed -> if (current.update != null) UpdateAction(updater, current, current.update) else {
            UpdateMessage(current.message)
            OutlinedButton(onClick = { scope.launch { updater.refresh(force = true) } }, modifier = Modifier.fillMaxWidth()) {
                Text("Проверить ещё раз")
            }
        }
        else -> {
            if (current == UpdateState.UpToDate) UpdateMessage("Это последняя версия")
            OutlinedButton(
                enabled = current != UpdateState.Checking,
                onClick = { scope.launch { updater.refresh(force = true) } },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (current == UpdateState.Checking) "Проверка…" else "Проверить обновления")
            }
        }
    }
}

@Composable
private fun UpdateAction(updater: AppUpdater, state: UpdateState, update: AppUpdate) {
    val scope = rememberCoroutineScope()
    val notes = update.notes.lineSequence().map(String::trim)
        .filter { it.startsWith("- ") || it.startsWith("* ") }.take(4).joinToString("\n") { "• " + it.drop(2) }
    if (notes.isNotEmpty()) Text(notes, style = MaterialTheme.typography.bodySmall)
    when (state) {
        is UpdateState.Downloading -> {
            LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
            UpdateMessage("Загрузка… ${(state.progress * 100).toInt()}%")
        }
        is UpdateState.Installing -> UpdateMessage("Подтверди установку в системном окне")
        else -> {
            if (state is UpdateState.Failed) UpdateMessage(state.message)
            Button(onClick = { scope.launch { updater.install(update) } }, modifier = Modifier.fillMaxWidth()) {
                Text("Обновить")
            }
        }
    }
}

@Composable
private fun UpdateMessage(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
