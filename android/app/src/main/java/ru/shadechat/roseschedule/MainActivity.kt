package ru.shadechat.roseschedule

import android.Manifest
import android.app.Application
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.doOnLayout
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Clock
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

internal fun sharedHomeworkBrowserIntent(address: String): Intent? =
    sharedHomeworkAddress(address)?.let {
        Intent(Intent.ACTION_VIEW, Uri.parse(it)).addCategory(Intent.CATEGORY_BROWSABLE)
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

    internal fun openSharedHomework(address: String): Boolean {
        val browserIntent = sharedHomeworkBrowserIntent(address) ?: return false
        return try {
            startActivity(browserIntent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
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

private fun themePreviewColor(theme: RoseTheme): Color = when (theme) {
    RoseTheme.System -> Color(0xFF6750A4)
    RoseTheme.Rose -> Color(0xFFB13262)
    RoseTheme.AMOLED -> Color(0xFF1A1A1A)
    RoseTheme.Lavender -> Color(0xFF625078)
    RoseTheme.Cream -> Color(0xFF795340)
}

private fun parseHexOrNull(hex: String): Color? {
    val clean = hex.trim()
    if (!clean.startsWith("#") || clean.length != 7) return null
    return runCatching { Color(android.graphics.Color.parseColor(clean)) }.getOrNull()
}

@Composable
private fun RoseMaterial(theme: RoseTheme, content: @Composable () -> Unit) {
    val window = checkNotNull(LocalActivity.current).window
    val scheme = when (theme) {
        RoseTheme.AMOLED -> darkColorScheme(
            primary = Color(0xFFFFB0CB), onPrimary = Color(0xFF5C1232), primaryContainer = Color(0xFF482837),
            onPrimaryContainer = Color(0xFFFFD8E5), background = Color.Black, surface = Color(0xFF0F0B0D),
            surfaceContainerLow = Color(0xFF171215), surfaceContainer = Color(0xFF211A1E),
            secondaryContainer = Color(0xFF35232B), onSecondaryContainer = Color(0xFFFFD8E5),
        )
        RoseTheme.Lavender -> lightColorScheme(
            primary = Color(0xFF625078), background = Color(0xFFFAF5FF), surface = Color(0xFFFAF5FF),
            surfaceContainerLow = Color(0xFFF3EBFA), secondaryContainer = Color(0xFFEDE0F8),
        )
        RoseTheme.Cream -> lightColorScheme(
            primary = Color(0xFF795340), background = Color(0xFFFFF8EE), surface = Color(0xFFFFF8EE),
            surfaceContainerLow = Color(0xFFF8EFE4), secondaryContainer = Color(0xFFF2DFCE),
        )
        RoseTheme.System, RoseTheme.Rose -> (if (theme == RoseTheme.System) systemColorScheme(LocalContext.current) else null)
            ?: lightColorScheme(
                primary = Color(0xFFB13262), onPrimary = Color.White, primaryContainer = Color(0xFFFFD8E5),
                onPrimaryContainer = Color(0xFF3F1026), background = Color(0xFFFFF8F9), surface = Color(0xFFFFF8F9),
                surfaceContainerLow = Color(0xFFFAF0F3), surfaceContainer = Color(0xFFF7E5EB),
                secondaryContainer = Color(0xFFF7E5EB), onSecondaryContainer = Color(0xFF3F1026),
            )
    }
    SideEffect {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        val light = androidx.core.graphics.ColorUtils.calculateLuminance(scheme.surface.toArgb()) > 0.5
        bars.isAppearanceLightStatusBars = light
        bars.isAppearanceLightNavigationBars = light
    }
    MaterialTheme(colorScheme = scheme, content = content)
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
    var showBrowserError by remember { mutableStateOf(false) }
    var offset by rememberSaveable { mutableLongStateOf(0) }
    var now by remember { mutableStateOf(Instant.now()) }
    val engine = ScheduleEngine(Clock.fixed(now, ScheduleEngine.SCHOOL_ZONE))
    val state = engine.state(schedule)
    val start = engine.weekStart(state.date, offset.toInt())
    val list = rememberLazyListState()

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
            offset = 0
            list.scrollToItem(1)
        }
    }

    RoseMaterial(appearance.theme) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            if (config) "Настройки" else "Rose Schedule",
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    actions = {
                        if (profile != null && !config) {
                            TextButton(onClick = { help = true }) {
                                Text("Виджет")
                            }
                        }
                        if (profile != null) {
                            TextButton(onClick = { config = !config }) {
                                Text(if (config) "Готово" else "Настройки")
                            }
                        }
                    },
                )
            },
        ) { padding ->
            if (config && profile != null) {
                SettingsScreen(
                    Modifier.padding(padding), profile, appearance, preferences, cached, status, model,
                    onPin = { help = true },
                )
            } else {
                LazyColumn(
                    state = list,
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "overview") {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (profile == null) {
                                Text(
                                    "Выберите учебный профиль",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Profiles(null, model::select)
                            } else {
                                Text(
                                    "${state.date.dayName()} · ${state.date.shortDate()}",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Profiles(profile, model::select)
                            }
                            UpdateBanner(model.app.updater)
                            WidgetPreview(visibleProfile, appearance, state, status, cached.at) {
                                if (profile != null) WidgetRuntime.requestSync(activity, profile, true)
                            }
                            if (profile != null) preferences.sharedHomeworkUrl?.let { address ->
                                OutlinedButton(
                                    onClick = { showBrowserError = !activity.openSharedHomework(address) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text("Общее ДЗ класса") }
                                if (showBrowserError) Text(
                                    "Не удалось открыть ссылку. Проверьте, установлен ли браузер.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                    if (profile != null) {
                        item(key = "week") {
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        "Расписание недели",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        "${start.shortDate()} — ${start.plusDays(6).shortDate()}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                                    SegmentedButton(
                                        selected = offset == 0L,
                                        onClick = { offset = 0 },
                                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                    ) { Text("Текущая") }
                                    SegmentedButton(
                                        selected = offset == 1L,
                                        onClick = { offset = 1 },
                                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                    ) { Text("Следующая") }
                                }
                            }
                        }
                        items(7, key = { start.plusDays(it.toLong()).toString() }) { i ->
                            val date = start.plusDays(i.toLong())
                            WeekDay(profile, date, state.date, engine.lessons(schedule, date), schedule, now, model)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Profiles(profile: Profile?, onSelect: (Profile) -> Unit) {
    val entries = Profile.entries
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        entries.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == profile,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = entries.size),
            ) {
                Text(option.label)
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
    onRefresh: () -> Unit,
) {
    val density = LocalDensity.current
    AndroidView(
        factory = { FrameLayout(it) },
        modifier = Modifier.fillMaxWidth().widthIn(max = 480.dp).height(174.dp),
        update = { frame ->
            fun render(width: Float) {
                if (width <= 0) return
                val view = WidgetViews.render(frame.context, profile, appearance, state, width, 174f, status, lastSync)
                    .apply(frame.context, frame)
                view.findViewById<android.view.View>(R.id.refresh)?.setOnClickListener { onRefresh() }
                frame.removeAllViews()
                frame.addView(view)
            }
            frame.doOnLayout { render(it.width / density.density) }
        },
    )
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
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 4.dp),
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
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
    var pendingProfile by remember { mutableStateOf<Profile?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        pendingProfile?.let { model.alerts(it, allowed) }
        pendingProfile = null
    }
    var accent by rememberSaveable(profile.key, appearance.accent) { mutableStateOf(appearance.accent) }
    var copied by remember { mutableStateOf(false) }
    val fmt = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ScheduleEngine.SCHOOL_ZONE)
    val previewColor = parseHexOrNull(accent) ?: MaterialTheme.colorScheme.primary

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            SettingsSection("Учебный профиль") {
                Profiles(profile, model::select)
            }
        }
        item {
            SettingsSection("Оформление") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(RoseTheme.entries) { theme ->
                        FilterChip(
                            selected = appearance.theme == theme,
                            onClick = { model.appearance(profile, appearance.copy(theme = theme)) },
                            label = { Text(theme.label) },
                            leadingIcon = {
                                Box(
                                    Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(themePreviewColor(theme))
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                                )
                            },
                        )
                    }
                }
                OutlinedTextField(
                    value = accent,
                    onValueChange = { if (it.length <= 7) accent = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("HEX-акцент") },
                    placeholder = { Text("#FFC0D2") },
                    isError = !validAccent(accent),
                    leadingIcon = {
                        Box(
                            Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(previewColor)
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                        )
                    },
                    supportingText = {
                        Text("Пустое поле возвращает цвет темы. Акцент применяется при достаточном контрасте.")
                    },
                )
                FilledTonalButton(
                    enabled = validAccent(accent) && appearance.accent != accent,
                    onClick = { model.appearance(profile, appearance.copy(accent = accent)) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Сохранить акцент")
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                SettingSwitch("Однотонный фон", appearance.solid) {
                    model.appearance(profile, appearance.copy(solid = it))
                }
            }
        }
        item {
            SettingsSection("Расписание и уведомления") {
                Text(
                    cached.at?.let { "Последняя синхронизация · ${fmt.format(it)} МСК" }
                        ?: "Используется встроенное расписание",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (status.active || status.message != null) {
                    Text(
                        if (status.active) "Обновление…" else status.message.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        enabled = !status.active,
                        onClick = { WidgetRuntime.requestSync(context, profile, true) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Обновить")
                    }
                    OutlinedButton(
                        onClick = {
                            val json = ScheduleJson.encode(model.app.schedule(profile))
                            context.getSystemService(ClipboardManager::class.java)
                                .setPrimaryClip(ClipData.newPlainText("Rose Schedule", json))
                            copied = true
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (copied) "Скопировано" else "JSON")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                SettingSwitch("Уведомления за 5 минут", profile in preferences.alerts) { enabled ->
                    if (enabled && Build.VERSION.SDK_INT >= 33 && !WidgetRuntime.notificationsAllowed(context)) {
                        pendingProfile = profile
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else model.alerts(profile, enabled)
                }
                Text(
                    "Android может задерживать фоновые обновления и уведомления. Время школы · Europe/Moscow.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            SettingsSection("Общее ДЗ класса") {
                SharedHomeworkSettings(preferences.sharedHomeworkUrl, model.app.settings::saveSharedHomeworkUrl)
            }
        }
        item {
            SettingsSection("Виджет и приложение") {
                OutlinedButton(
                    onClick = onPin,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Добавить виджет на главный экран")
                }
            }
        }
        item {
            SettingsSection("Обновления") {
                UpdateSettings(model.app.updater, AppVersions.current(context))
            }
        }
    }
}

@Composable
private fun SharedHomeworkSettings(savedUrl: String?, save: (String) -> Boolean) {
    var address by rememberSaveable(savedUrl) { mutableStateOf(savedUrl.orEmpty()) }
    val validated = sharedHomeworkAddress(address)
    val valid = address.isBlank() || validated != null
    OutlinedTextField(
        value = address,
        onValueChange = { address = it },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        label = { Text("Адрес общего ДЗ (HTTPS)") },
        isError = !valid,
        supportingText = {
            Text(if (valid) "Вводите только адрес от организатора класса. Вход откроется в браузере."
                 else "Нужен адрес HTTPS без логина, пароля, параметров и фрагмента.")
        },
    )
    FilledTonalButton(
        enabled = valid && validated != savedUrl,
        onClick = { if (save(address)) address = validated.orEmpty() },
        modifier = Modifier.fillMaxWidth(),
    ) { Text(if (address.isBlank() && savedUrl != null) "Отключить общее ДЗ" else "Сохранить адрес") }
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
) {
    val changed = date in schedule.overrides
    val holiday = date in schedule.holidays
    var edit by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<Lesson?>(null) }
    val isToday = date == today

    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(20.dp),
        color = if (isToday) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "${date.dayName()} · ${date.shortDate()}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        if (isToday) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primary,
                            ) {
                                Text(
                                    "Сегодня",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                    Text(
                        when {
                            changed -> "Изменённое расписание"
                            holiday -> "Каникулы"
                            lessons.isEmpty() -> "Выходной"
                            else -> "Уроков: ${lessons.size}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { edit = "menu" }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_pencil),
                        contentDescription = "Изменить",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (lessons.isEmpty()) {
                Text(
                    if (changed) "Уроки отменены" else "Нет занятий",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }

            val baseline = schedule.week[date.dayOfWeek].orEmpty()
            for ((index, bell) in schedule.times.withIndex()) {
                val lesson = lessons.firstOrNull { it.index == index }
                if (lesson == null) {
                    if (changed && lessons.isNotEmpty()) baseline.getOrNull(index)?.let {
                        Text(
                            "${index + 1}. $it · Отменён · ${bell.start}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    continue
                }
                val active = lesson.start <= now && now < lesson.end
                val hasHomework = !lesson.homework.isNullOrBlank()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(
                            if (active) MaterialTheme.colorScheme.surface else Color.Transparent,
                            RoundedCornerShape(12.dp),
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "${index + 1}. ${lesson.name}",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            buildString {
                                append("${bell.start} – ${bell.end}")
                                if (active) append(" · Сейчас")
                                if (lesson.changed) append(" · Замена")
                                lesson.room?.let { append(" · каб. $it") }
                            },
                            style = MaterialTheme.typography.bodySmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        lesson.homework?.takeIf { it.isNotBlank() }?.let { hw ->
                            Text(
                                "ДЗ · $hw",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    FilledTonalButton(
                        onClick = { selected = lesson },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp),
                    ) {
                        Text(
                            if (hasHomework) "ДЗ ✓" else "ДЗ",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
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
                    style = MaterialTheme.typography.titleLarge,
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
            RoseMaterial(appearance.theme) {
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
