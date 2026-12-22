package com.pace.elite

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Contacts
import top.yukonga.miuix.kmp.icon.extended.Home
import top.yukonga.miuix.kmp.icon.extended.Messages
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Tasks
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassMaterials
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

private val RunnerIcon: ImageVector by lazy {
    ImageVector.Builder("Runner", 24.dp, 24.dp, 24f, 24f)
        .addPath(
            pathData = PathParser().parsePathString("M13.49 5.48c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm-3.6 13.9l1-4.4 2.1 2v6h2v-7.5l-2.1-2 .6-3c1.3 1.5 3.3 2.5 5.5 2.5v-2c-1.9 0-3.5-1-4.3-2.4l-1-1.6c-.4-.6-1-1-1.7-1-.3 0-.5.1-.8.1l-5.2 1.1v4.7h2v-3.4l1.8-.4-1.8 8.9-4.8-1-.4 2 7 1.4z").toNodes(),
            fill = SolidColor(Color.Black)
        )
        .build()
}

private val MeIcon: ImageVector by lazy {
    ImageVector.Builder("Me", 24.dp, 24.dp, 24f, 24f)
        .addPath(
            pathData = PathParser().parsePathString("M12 12c2.21 0 4-1.79 4-4s-1.79-4-4-4-4 1.79-4 4 1.79 4 4 4zm0 2c-2.67 0-8 1.34-8 4v2h16v-2c0-2.66-5.33-4-8-4z").toNodes(),
            fill = SolidColor(Color.Black)
        )
        .build()
}

@Composable
fun PaceApp(store: PaceStore, garmin: GarminService) {
    val systemDark = isSystemInDarkTheme()
    val theme = store.theme()
    val dark = when (theme) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }
    val blue = if (dark) Color(0xFFB5CCFF) else Color(0xFF2E5FDC)
    val scheme = if (dark) darkColorScheme(
        primary = blue,
        onPrimary = Color(0xFF10264F),
        primaryVariant = blue,
        primaryContainer = Color(0xFF213760),
        background = Color(0xFF0A0C10),
        onBackground = Color(0xFFF2F4F8),
        onBackgroundVariant = Color(0xFF9CA5B4),
        surface = Color(0xFF0D1015),
        surfaceContainer = Color(0xFF13171D),
        surfaceContainerHigh = Color(0xFF1B212A),
        onSurfaceContainerHigh = Color(0xFFE4E8F0),
        outline = Color(0xFF2B323D),
        dividerLine = Color(0xFF222832)
    ) else lightColorScheme(
        primary = blue,
        onPrimary = Color.White,
        primaryVariant = blue,
        primaryContainer = Color(0xFFE3EAFF),
        background = Color(0xFFF4F5F7),
        onBackground = Color(0xFF12151A),
        onBackgroundVariant = Color(0xFF646C79),
        surface = Color(0xFFF7F8FA),
        surfaceContainer = Color.White,
        surfaceContainerHigh = Color(0xFFECEFF4),
        onSurfaceContainerHigh = Color(0xFF191D24),
        outline = Color(0xFFDCE1E9),
        dividerLine = Color(0xFFE5E8EE)
    )
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    MiuixTheme(colors = scheme) {
        val colors = MiuixTheme.colorScheme
        val textMain = colors.onBackground
        val backdrop = rememberLayerBackdrop()
        val contentBackdrop = rememberLayerBackdrop()
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        var stack by remember { mutableStateOf(PaceNavigation()) }
        val tab = stack.tab
        val page = stack.page
        val savedRoutes = rememberSaveableStateHolder()
        var uiMsg by remember { mutableStateOf<String?>(null) }
        var syncing by remember { mutableStateOf(false) }
        var garminLogin by remember { mutableStateOf(false) }
        var dailyIso by remember { mutableStateOf<String?>(null) }
        var detailVisit by remember { mutableStateOf<DetailVisit?>(null) }
        val detailLoader = remember(store, garmin) {
            ActivityDetailLoader(store::cachedActivityDetail, garmin::performActivityDetail, store::saveActivityDetail)
        }
        var healthDetailKey by remember { mutableStateOf<String?>(null) }
        var selectedIso by remember { mutableStateOf(java.time.LocalDate.now().toString()) }
        var overrideIso by remember { mutableStateOf<String?>(null) }
        var garminPushBusy by remember { mutableStateOf(false) }
        val planRunner = remember(store, scope) { CoachPlanRunner(store, scope) }
        val profile = store.profile()
        if (profileProblem(profile) != null) {
            // 没有完整、合法的个人资料之前不进入主界面：不预置任何个人信息，由用户自己填完。
            V4OnboardingScreen(dark, java.time.LocalDate.now().toString(), profile) { p -> store.saveProfile(p) }
            return@MiuixTheme
        }
        val template = store.template()
        var calendarDate by remember { mutableStateOf(java.time.LocalDate.now().toString()) }
        LaunchedEffect(Unit) {
            while (true) {
                delay(30_000)
                val date = java.time.LocalDate.now().toString()
                if (date != calendarDate) {
                    if (selectedIso == calendarDate) selectedIso = date
                    calendarDate = date
                    planRunner.start(manual = false, initialize = false) { uiMsg = it; scope.launch { delay(2600); uiMsg = null } }
                }
            }
        }
        val weeks = remember(store.data, calendarDate) { PlanEngine.generateWeeks(profile, template, store.data) }
        val todayIso = calendarDate
        val todayWeek = weeks.indexForDate(todayIso)
        val todayDay = weeks.dayForDate(todayIso) ?: profile.dateNotice(todayIso, store.data)
        val day = weeks.dayForDate(selectedIso) ?: weeks.dayForDate(todayIso)
            ?: weeks.firstOrNull()?.days?.firstOrNull() ?: todayDay
        val weekIndex = weeks.indexForDate(day.iso)
        val week = weeks.getOrNull(weekIndex)
        LaunchedEffect(day.iso) { if (selectedIso != day.iso) selectedIso = day.iso }
        val garminState = store.data.optJSONObject("garmin") ?: JSONObject()
        val connected = garminState.optBoolean("connected", false)
        val activities = garminState.optJSONArray("activities") ?: JSONArray()
        val health = garminState.optJSONArray("health") ?: JSONArray()
        LaunchedEffect(store) {
            val status = withContext(Dispatchers.IO) { garmin.status() }
            store.refreshGarminStatus(status)
            val coach = store.data.optJSONObject("coach")
            if (coach?.optString("lastAdjustAt", "")?.take(10) != calendarDate) {
                planRunner.start(manual = false, initialize = false) { text ->
                    uiMsg = text
                    scope.launch { delay(2600); if (uiMsg == text) uiMsg = null }
                }
            }
        }

        fun showToast(text: String) {
            uiMsg = text
            scope.launch { delay(2600); if (uiMsg == text) uiMsg = null }
        }

        fun runCoachAi(reassess: Boolean = false) {
            planRunner.start(manual = false, initialize = reassess, notify = ::showToast)
        }

        fun doSync(includeProfile: Boolean = false, fromPredictions: Boolean = false) {
            if (syncing) return
            syncing = true
            scope.launch {
                try {
                    val owner = store.garminOwner()
                    val lastSync = store.data.optJSONObject("garmin")?.optString("lastSync", "") ?: ""
                    val result = withContext(Dispatchers.IO) {
                        if (fromPredictions) garmin.refreshPredictions()
                        else garmin.performGarminSync(60, lastSync, includeProfile)
                    }
                    if (owner != store.garminOwner() || store.data.optJSONObject("garmin")?.optBoolean("connected") != true) {
                        showToast("佳明连接已更改，未合并此次结果")
                    } else if (fromPredictions) {
                        store.mutate { mergeRacePredictions(it.getJSONObject("garmin"), result) }
                        val updated = store.data.getJSONObject("garmin")
                        showToast(when {
                            updated.optBoolean("racePredictionsCached") -> "未获取新预测，显示上次缓存"
                            updated.has("racePredictions") -> "已刷新佳明比赛预测"
                            else -> "佳明暂未返回比赛预测"
                        })
                    } else {
                        store.applyGarminSync(result)
                        val warning = result.optString("warning", "")
                        val synced = store.data.optJSONObject("garmin")
                        showToast(warning.ifBlank {
                            when {
                                includeProfile -> "已同步，请核对可用资料后填入"
                                synced?.optBoolean("trainingFocusCached") == true -> "已同步，训练重点沿用上次记录"
                                GarminFocusSync.current(synced) == null -> "已同步，佳明未返回训练重点"
                                else -> "已同步佳明数据和训练重点"
                            }
                        })
                        if (warning.isBlank()) runCoachAi()
                    }
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    store.mutate { st ->
                        st.optJSONObject("garmin")?.apply {
                            if (!fromPredictions) put("error", e.message ?: "同步失败")
                            if (has("racePredictions")) put("racePredictionsCached", true)
                        }
                    }
                    showToast("同步失败：${e.message ?: "未知错误"}")
                } finally {
                    syncing = false
                }
            }
        }

        fun goPage(target: String?) {
            if (target == null && stack.page != null) savedRoutes.removeState(stack.current.key)
            stack = stack.open(target)
        }

        fun selectTab(target: Int) {
            if (stack.page == null) stack = PaceNavigation(target)
        }

        fun showToday() {
            if (weeks.isEmpty()) goPage("profile") else {
                selectedIso = todayIso
                selectTab(1)
            }
        }

        fun openDetail(act: JSONObject) {
            detailVisit = DetailVisit(act)
            goPage("detail")
        }

        fun updateDaily(iso: String, rec: JSONObject) {
            store.setDaily(iso, rec)
            showToast("恢复记录已保存")
            if (profile.canSchedule(iso) && profile.canSchedule(todayIso)) runCoachAi()
        }

        fun openHealth(metric: String) {
            val key = when (metric) {
                "" -> null
                "sleep" -> "sleepH"
                else -> metric
            }
            healthDetailKey = key
            if (key == null) {
                goPage("health")
            } else {
                // Metric detail is a real stack page so Android predictive back can reveal the overview.
                var next = stack
                if (next.page != "health" && next.page != "healthMetric") next = next.open("health")
                if (next.page == "health") next = next.open("healthMetric")
                stack = next
            }
        }
        fun back() { goPage(null) }
        val route = stack.current
        val navigation = rememberPageTransition(route, stack.parent, ::back)
        // Hold page data until its exit animation finishes, including a cancelled back gesture.
        LaunchedEffect(navigation.currentState, navigation.targetState, route) {
            if (navigation.currentState == route && navigation.targetState == route) {
                if (!stack.containsPage("detail")) detailVisit = null
                if (!stack.containsPage("healthMetric")) healthDetailKey = null
            }
        }
        val realGlass = view.isHardwareAccelerated && store.data.optBoolean("realGlass", true)

        CompositionLocalProvider(LocalRealGlass provides realGlass) {
            Box(Modifier.fillMaxSize()) {
                // Never sample a layer from its own subtree. Cards see only the background.
                Box(Modifier.fillMaxSize().background(colors.background).then(if (realGlass) Modifier.layerBackdrop(contentBackdrop) else Modifier)) {
                    // Keep a valid glass backdrop during nested page transitions.
                    PaceBackground(Modifier.fillMaxSize().then(if (realGlass) Modifier.layerBackdrop(backdrop) else Modifier), dark, tab)
                    navigation.AnimatedContent(
                        modifier = Modifier.fillMaxSize().clipToBounds(),
                        transitionSpec = { paceTransform(header = false) },
                        contentKey = { it.key }
                    ) { scene ->
                        val target = scene.key
                        PaceScene(scene, tab, dark, savedRoutes, active = scene == route) {
                            if (target.startsWith("page:")) {
                                when (target.removePrefix("page:")) {
                                    "settings" -> V4SettingsScreen(
                                        store, dark, backdrop, profile, template, connected, garminState, syncing,
                                        onSync = { doSync() }, onConnect = { garminLogin = true },
                                        onLogout = { garmin.logout(); store.garminLogout(); showToast("已退出佳明账号") },
                                        onOpenProfile = { goPage("profile") }, onOpenTemplate = { goPage("template") },
                                        onOpenAi = { goPage("ai") }, onTheme = { store.setTheme(it) },
                                        onOpenData = { goPage("data") }, onOpenHrZones = { goPage("hrzones") },
                                        onOpenTrainingStatus = { goPage("training") }
                                    )
                                    "health" -> V4HealthScreen(
                                        store, dark, backdrop, null, health,
                                        onDetailChange = { key ->
                                            if (!key.isNullOrBlank() && stack.page == "health") {
                                                healthDetailKey = key
                                                goPage("healthMetric")
                                            }
                                        },
                                        onOpenDaily = { dailyIso = todayIso; goPage("daily") }
                                    )
                                    "healthMetric" -> V4HealthScreen(
                                        store, dark, backdrop, healthDetailKey, health,
                                        onDetailChange = { key ->
                                            if (key == null) goPage(null) else healthDetailKey = key
                                        },
                                        onOpenDaily = { dailyIso = todayIso; goPage("daily") }
                                    )
                                    "history" -> V4HistoryScreen(activities, dark, backdrop) { openDetail(it) }
                                    "detail" -> detailVisit?.let { visit ->
                                        V4ActivityDetailScreen(visit, detailLoader, connected, dark, backdrop, profile.lthr)
                                    }
                                    "hrzones" -> V4HrZonesScreen(profile, dark, backdrop)
                                    "profile" -> V4ProfileScreen(profile, dark, backdrop, garminState, syncing, todayIso,
                                        onSync = { if (connected) doSync(includeProfile = true) else garminLogin = true }
                                    ) { p ->
                                        store.saveProfile(p)
                                        if (profile.goalDate != p.goalDate || profile.startDate != p.startDate) {
                                            selectedIso = todayIso
                                            goPage(null)
                                        }
                                        showToast("个人设置已保存")
                                        runCoachAi(reassess = true)
                                    }
                                    "template" -> V4TemplateScreen(template, dark, backdrop) { t ->
                                        store.mutate { st ->
                                            st.put("template", JSONObject().apply {
                                                put("e1Min", t.e1Min); put("e2Min", t.e2Min); put("longMin", t.longMin); put("z3Min", t.z3Min)
                                                put("reps", t.reps); put("workMin", t.workMin); put("restMin", t.restMin)
                                            })
                                        }
                                        showToast("训练模板已保存")
                                        runCoachAi()
                                    }
                                    "ai" -> V4AiScreen(store, dark, backdrop, profile, planRunner, todayIso) { showToast(it) }
                                    "training" -> V4TrainingStatusScreen(
                                        store, dark, backdrop, profile, garminState, activities, health,
                                        syncing = syncing, onSync = { if (connected) doSync() else garminLogin = true },
                                        onOpenHistory = { goPage("history") }
                                    )
                                    "data" -> V4DataScreen(store, dark, backdrop, garmin::logout) { showToast(it) }
                                    "daily" -> {
                                        val iso = dailyIso ?: todayIso
                                        V4DailyScreen(
                                            iso, store.daily(iso) ?: PlanEngine.recordForDate(store.data, iso), dark, backdrop,
                                            onSave = { rec -> updateDaily(iso, rec); goPage(null) },
                                            onClear = { store.clearDaily(iso); goPage(null); showToast("已清空当日数据") }
                                        )
                                    }
                                    "override" -> {
                                        val iso = overrideIso ?: selectedIso
                                        val options = remember(store.data, iso, calendarDate) {
                                            PlanEngine.overrideOptions(profile, template, store.data, iso)
                                        }
                                        V4OverrideScreen(iso, dark, store.override(iso), options) { type ->
                                            store.setOverride(iso, type)
                                            selectedIso = iso
                                            goPage(null)
                                            val choice = options[type.orEmpty()]
                                            showToast(when {
                                                type == null -> "已恢复默认计划"
                                                choice?.adjustedManual == true -> "已保存${choice.calendarTitle}，当前执行${choice.items.first().short}"
                                                else -> "已改为${choice?.calendarTitle}"
                                            })
                                        }
                                    }
                                }
                            } else {
                                when (target.removePrefix("tab:").toIntOrNull() ?: 0) {
                                    0 -> V4HomeScreen(
                                        store, dark, backdrop, profile, todayDay, weeks, todayWeek,
                                        connected, garminState, activities, health, syncing,
                                        garminPushBusy,
                                        onSync = { doSync() }, onConnect = { garminLogin = true },
                                        onOpenActivity = { openDetail(it) },
                                        onOpenHealth = ::openHealth,
                                        onOpenDay = { iso -> selectedIso = iso; selectTab(1) },
                                        onOpenTraining = ::showToday,
                                        onPushWorkout = {
                                            if (!garminPushBusy) {
                                                garminPushBusy = true
                                                pushWorkout(store, garmin, todayDay, scope) { msg -> showToast(msg); garminPushBusy = false }
                                            }
                                        },
                                        onOpenHistory = { goPage("history") },
                                        onSaveDaily = { iso, rec -> updateDaily(iso, rec) },
                                        onClearDaily = { iso -> store.clearDaily(iso); showToast("已清空当日数据") }
                                    )
                                    1 -> TrainScreen(
                                        store, dark, backdrop, weeks, weekIndex, week, day, todayIso,
                                        connected, garminPushBusy,
                                        onSelectIso = { selectedIso = it },
                                        onSelectWeek = { wi ->
                                            val w = weeks.getOrNull(wi) ?: return@TrainScreen
                                            selectedIso = w.closestDay(day.iso).iso
                                        },
                                        onOpenDaily = { dailyIso = it; goPage("daily") },
                                        onOpenOverride = { overrideIso = it; goPage("override") },
                                        onPushWorkout = {
                                            if (!garminPushBusy) {
                                                garminPushBusy = true
                                                pushWorkout(store, garmin, day, scope) { msg -> showToast(msg); garminPushBusy = false }
                                            }
                                        },
                                        onDone = { store.toggleDone(day.iso) },
                                        onProfile = { goPage("profile") }
                                    )
                                    2 -> V4CoachScreen(
                                        store, dark, backdrop, profile, todayDay, weeks, todayWeek, garminState, activities, health,
                                        onOpenAi = { goPage("ai") },
                                        onOpenTrainingStatus = { goPage("training") },
                                        onRecovery = { dailyIso = todayIso; goPage("daily") },
                                        onSyncPredictions = { if (connected) doSync(fromPredictions = true) else garminLogin = true }, syncing = syncing,
                                        onOpenTraining = ::showToday
                                    )
                                    else -> V4MeScreen(
                                        store, dark, backdrop, profile, template, connected, garminState, activities, health,
                                        syncing, onSync = { doSync() }, onConnect = { garminLogin = true },
                                        onLogout = { garmin.logout(); store.garminLogout(); showToast("已退出佳明账号") },
                                        onOpenHealth = ::openHealth,
                                        onOpenHistory = { goPage("history") },
                                        onOpenActivity = { openDetail(it) },
                                        onOpenProfile = { goPage("profile") },
                                        onOpenSettings = { goPage("settings") }
                                    )
                                }
                            }
                        }
                    }
                }
                Box(Modifier.align(Alignment.TopCenter).fillMaxWidth()
                    .flatHeader(contentBackdrop, dark).padding(bottom = 12.dp).statusBarsPadding().height(62.dp)
                    .pointerInput(Unit) {
                        awaitPointerEventScope { while (true) awaitPointerEvent() }
                    }.padding(top = 3.dp, bottom = 5.dp)) {
                    navigation.AnimatedContent(
                        transitionSpec = { paceTransform(header = true) }, contentKey = { it.key }
                    ) { scene ->
                        PaceHeader(scene, dark, onBack = { if (stack.current == scene) back() },
                            onSettings = { if (stack.current == scene) goPage("settings") })
                    }
                }
                navigation.AnimatedVisibility(
                    visible = { it.root },
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 9.dp),
                    enter = slideInVertically(spring(.76f, 430f)) { it } + fadeIn(tween(210)),
                    exit = slideOutVertically(tween(190)) { it } + fadeOut(tween(140))
                ) {
                    GlassNavigationBar(
                        items = listOf(
                            GlassNavigationItem(MiuixIcons.Regular.Home, "主页", "主页"),
                            GlassNavigationItem(RunnerIcon, "训练", "训练"),
                            GlassNavigationItem(MiuixIcons.Regular.Messages, "教练", "教练"),
                            GlassNavigationItem(MeIcon, "我的", "我的")
                        ),
                        selectedIndex = tab,
                        onSelect = { if (page == null) selectTab(it) },
                        backdrop = if (realGlass) contentBackdrop else null,
                        style = GlassDefaults.style(dark),
                        material = GlassMaterials.puredThinGlass(dark),
                        height = 62.dp,
                        selectedColor = colors.primary,
                        unselectedColor = colors.onBackgroundVariant.copy(alpha = .90f),
                        indicatorColor = colors.primary.copy(alpha = .11f),
                        indicatorPressedColor = colors.primary.copy(alpha = .18f),
                        defaultWindowInsetsPadding = false,
                        modifier = Modifier.padding(horizontal = 18.dp)
                    )
                }
                AnimatedContent(
                    targetState = uiMsg, modifier = Modifier.align(Alignment.BottomCenter)
                        .navigationBarsPadding().padding(start = 18.dp, end = 18.dp, bottom = 86.dp),
                    transitionSpec = {
                        (slideInVertically(spring(.7f, 520f)) { it / 2 } + fadeIn(tween(150))) togetherWith
                            (slideOutVertically(tween(150)) { it / 3 } + fadeOut(tween(140)))
                    }, label = "Pace message"
                ) { message ->
                    if (message != null) GlassPill(contentBackdrop, dark) {
                        Text(message, color = textMain, fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
                    }
                }
            }
            if (garminLogin) {
                GarminLoginDialog(
                    onDismiss = { garminLogin = false },
                    onTicket = { ticket ->
                        garminLogin = false
                        scope.launch {
                            try {
                                val owner = store.garminOwner()
                                withContext(Dispatchers.IO) { garmin.connectWithTicket(ticket, owner) }
                                store.refreshGarminStatus(garmin.status())
                                showToast("佳明已连接，开始同步…")
                                doSync(includeProfile = page == "profile")
                            } catch (e: Exception) { showToast("连接失败：${e.message ?: "错误"}") }
                        }
                    }
                )
            }

        }
    }
}

@Composable
private fun PaceScene(
    scene: PaceRoute, tab: Int, dark: Boolean, states: androidx.compose.runtime.saveable.SaveableStateHolder,
    active: Boolean, content: @Composable () -> Unit
) {
    // Visible outgoing pages must no longer accept input, even when the user taps rapidly.
    val guard = if (active) Modifier else Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }
    Box(Modifier.fillMaxSize().then(guard)) {
        if (!scene.root) PaceBackground(Modifier.fillMaxSize(), dark, tab)
        Box(Modifier.fillMaxSize().statusBarsPadding().clipToBounds()) {
            states.SaveableStateProvider(scene.key, content)
        }
    }
}

@Composable
private fun PaceHeader(scene: PaceRoute, dark: Boolean, onBack: () -> Unit, onSettings: () -> Unit) {
    val page = scene.key.removePrefix("page:").takeIf { !scene.root }
    val tab = scene.tab ?: 0
    val pageTitle = when (page) {
        "settings" -> "设置"
        "health", "healthMetric" -> "健康状态"
        "history" -> "训练记录"
        "detail" -> "训练详情"
        "hrzones" -> "心率区间"
        "profile" -> "个人资料"
        "template" -> "训练模板"
        "ai" -> "AI 教练配置"
        "training" -> "训练状态"
        "data" -> "数据备份与重置"
        "daily" -> "恢复数据"
        "override" -> "修改训练安排"
        else -> ""
    }
    if (page != null) {
        val pageIcon = when (page) {
            "settings" -> V4IconKind.Settings
            "health", "healthMetric" -> V4IconKind.Health
            "history" -> V4IconKind.History
            "detail" -> V4IconKind.Run
            "hrzones" -> V4IconKind.Zones
            "profile" -> V4IconKind.Profile
            "template" -> V4IconKind.Template
            "ai" -> V4IconKind.Ai
            "training" -> V4IconKind.Health
            "data" -> V4IconKind.Backup
            "daily" -> V4IconKind.Calendar
            "override" -> V4IconKind.Calendar
            else -> V4IconKind.Info
        }
        V4AppBar(pageTitle, dark, onBack = onBack, icon = pageIcon)
    } else {
        V4AppBar(
            title = when (tab) { 0 -> "Pace Elite"; 1 -> "训练课表"; 2 -> "教练"; else -> "我的" },
            dark = dark,
            onSettings = if (tab == 3) onSettings else null,
            icon = when (tab) {
                1 -> V4IconKind.Calendar
                2 -> V4IconKind.Ai
                3 -> V4IconKind.Profile
                else -> null
            },
            brand = tab == 0
        )
    }
}

@Composable
internal fun PaceBackground(modifier: Modifier, dark: Boolean, tab: Int) {
    val drift = animateFloatAsState(tab.toFloat(), spring(.88f, 120f), label = "Palette")
    val base = if (dark) listOf(Color(0xFF090B0F), Color(0xFF0B0E13), Color(0xFF090C10))
        else listOf(Color(0xFFF4F5F7), Color(0xFFF8F9FB), Color(0xFFF1F3F7))
    Canvas(modifier.background(Brush.verticalGradient(base))) {
        val w = size.width
        val h = size.height
        val t = drift.value / 3f
        fun glow(x: Float, y: Float, radius: Float, tint: Color) {
            val center = Offset(x * w, y * h)
            val r = radius * w
            drawCircle(Brush.radialGradient(listOf(tint, tint.copy(alpha = 0f)), center, r), r, center)
        }
        // Barely-there light wash for depth without saturated color blocks.
        drawRect(
            Brush.linearGradient(
                listOf(Color.White.copy(alpha = if (dark) .028f else .32f),
                    Color.White.copy(alpha = 0f), Color.White.copy(alpha = 0f)),
                start = Offset(w * .06f, 0f), end = Offset(w * .82f, h * .68f)
            )
        )
        glow(.02f + .55f * t, -.05f, .98f, if (dark) Color(0x33204A9E) else Color(0x385F83F0))
        glow(.98f - .20f * t, .22f, .74f, if (dark) Color(0x261A7E7B) else Color(0x2848A0D0))
        glow(-.10f + .45f * t, .76f, .78f, if (dark) Color(0x1E6258C9) else Color(0x1E6D78D8))
        glow(.96f, .96f, .64f, if (dark) Color(0x1C2A6AA8) else Color(0x1E58A8B0))
        glow(.46f, .40f, .44f, if (dark) Color(0x16FFFFFF) else Color(0x33FFFFFF))
    }
}

@Composable
fun GlassBox(
    backdrop: LayerBackdrop?,
    dark: Boolean,
    modifier: Modifier = Modifier,
    radius: Dp = 22.dp,
    padding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    var m = modifier.fillMaxWidth().elasticPress(onClick != null, .018f).paceSurface(dark, radius)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(padding), content = content)
}

@Composable
fun GlassPill(backdrop: LayerBackdrop?, dark: Boolean, content: @Composable () -> Unit) {
    Box(Modifier.paceGlass(backdrop, dark, 28.dp, floating = true)) { content() }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier, right: String? = null, onRight: (() -> Unit)? = null) {
    val c = MiuixTheme.colorScheme
    Row(modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(4.dp).height(17.dp).clip(RoundedCornerShape(3.dp))
            .background(Brush.verticalGradient(listOf(c.primary, PaceVisual.Aqua))))
        Spacer(Modifier.width(9.dp))
        Text(text, color = c.onBackground, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (right != null) Text(right, color = c.primary, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.elasticPress().clip(RoundedCornerShape(50)).background(c.primary.copy(alpha = .10f))
                .clickable(enabled = onRight != null) { onRight?.invoke() }.padding(horizontal = 10.dp, vertical = 5.dp))
    }
}

@Composable
private fun StatusPill(status: String, label: String) {
    val isDark = MiuixTheme.colorScheme.onBackground.luminance() > 0.5f
    val (bg, fg) = when (status) {
        "green" -> (if (isDark) Color(0x2E4CD964) else Color(0x2234C759)) to (if (isDark) Color(0xFF7DDB8A) else Color(0xFF146C2E))
        "amber" -> Color(0x33FFB300) to (if (isDark) Color(0xFFFFC857) else Color(0xFFC98600))
        "red" -> (if (isDark) Color(0x33FF453A) else Color(0x33FF3B30)) to (if (isDark) Color(0xFFFF8A80) else Color(0xFFD9382E))
        else -> (if (isDark) Color(0x33A8C7FA) else Color(0x220B57D0)) to (if (isDark) Color(0xFFA8C7FA) else Color(0xFF0B57D0))
    }
    Row(Modifier.clip(RoundedCornerShape(50)).background(bg).border(1.dp, fg.copy(alpha = .18f), RoundedCornerShape(50))
        .padding(start = 9.dp, end = 11.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(fg))
        Spacer(Modifier.width(6.dp))
        Text(label, color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun MetricMini(label: String, value: String, unit: String, modifier: Modifier = Modifier) {
    val c = MiuixTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Column(modifier.clip(shape).background(Brush.verticalGradient(listOf(c.surfaceContainerHigh.copy(alpha = .68f), c.surfaceContainerHigh.copy(alpha = .36f)))).border(.8.dp, c.outline.copy(alpha = 0.55f), shape).padding(vertical = 10.dp, horizontal = 8.dp)) {
        Text(label, color = c.onBackgroundVariant, fontSize = 10.sp)
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 3.dp)) {
            Text(value, color = c.onBackground, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(2.dp))
            Text(unit, color = c.onBackgroundVariant, fontSize = 9.sp, modifier = Modifier.padding(bottom = 2.dp))
        }
    }
}

@Composable
private fun HealthMiniCard(title: String, health: JSONArray, key: String, unit: String, c: top.yukonga.miuix.kmp.theme.Colors, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val last = lastHealth(health, key)
    val shape = RoundedCornerShape(18.dp)
    Column(modifier.elasticPress(depth = .025f).clip(shape).background(Brush.verticalGradient(listOf(c.surfaceContainerHigh.copy(alpha = 0.70f), c.surfaceContainerHigh.copy(alpha = 0.36f)))).border(.8.dp, c.outline.copy(alpha = 0.55f), shape).clickable { onClick() }.padding(11.dp)) {
        Text(title, color = c.onBackgroundVariant, fontSize = 11.sp)
        Text(if (last != null) formatVal(key, last) + unit else "—", color = c.onBackground, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(4.dp))
        Sparkline(health, key, c.primary, Modifier.fillMaxWidth().height(34.dp))
    }
}

fun lastHealth(health: JSONArray, key: String): Double? {
    for (i in health.length() - 1 downTo 0) {
        val o = health.optJSONObject(i) ?: continue
        if (o.has(key) && !o.isNull(key)) {
            val v = o.optDouble(key, Double.NaN)
            if (!v.isNaN()) return v
        }
    }
    return null
}

fun formatVal(key: String, v: Double): String = when (key) {
    "sleepH" -> String.format(Locale.US, "%.1f", v)
    "hrv" -> String.format(Locale.US, "%.0f", v)
    else -> if (abs(v - v.roundToInt()) < 0.05) "${v.roundToInt()}" else String.format(Locale.US, "%.1f", v)
}

@Composable
fun Sparkline(health: JSONArray, key: String, color: Color, modifier: Modifier = Modifier) {
    val points = mutableListOf<Float>()
    for (i in 0 until health.length()) {
        val o = health.optJSONObject(i) ?: continue
        if (o.has(key) && !o.isNull(key)) {
            val v = o.optDouble(key, Double.NaN)
            if (!v.isNaN()) points += v.toFloat()
        }
    }
    Canvas(modifier) {
        if (points.size < 2) return@Canvas
        val minV = points.minOrNull() ?: 0f
        val maxV = points.maxOrNull() ?: 1f
        val span = max(0.001f, maxV - minV)
        val w = size.width; val h = size.height
        val path = Path()
        val fill = Path()
        points.forEachIndexed { idx, v ->
            val x = idx.toFloat() / (points.size - 1) * w
            val y = h - ((v - minV) / span) * (h * 0.8f) - h * 0.1f
            if (idx == 0) { path.moveTo(x, y); fill.moveTo(x, h); fill.lineTo(x, y) } else { path.lineTo(x, y); fill.lineTo(x, y) }
        }
        fill.lineTo(w, h); fill.close()
        drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.22f), Color.Transparent)))
        drawPath(path, color, style = Stroke(width = 2.2f, cap = StrokeCap.Round))
    }
}

@Composable
private fun ActivityCard(act: JSONObject, dark: Boolean, backdrop: LayerBackdrop?, onClick: () -> Unit) {
    val c = MiuixTheme.colorScheme
    val date = act.optString("date", "").take(10)
    val type = act.optString("typeKey", act.optString("type", ""))
    val dur = act.optDouble("durationSec", 0.0)
    val dist = act.optDouble("distanceM", 0.0)
    GlassBox(backdrop, dark, padding = 14.dp, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(c.primary.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                Text(actIconText(type), color = c.primary, fontSize = 18.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(act.optString("name", "训练"), color = c.onBackground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("$date · ${fmtDuration(dur)}${if (dist > 1) " · ${String.format(Locale.US, "%.2f", dist / 1000.0)} km" else ""}", color = c.onBackgroundVariant, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${act.optDouble("avgHR", 0.0).roundToInt()} bpm", color = c.onBackground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("均心率", color = c.onBackgroundVariant, fontSize = 10.sp)
            }
        }
    }
}

private fun actIconText(type: String): String {
    val t = type.lowercase()
    return when {
        t.contains("run") || t.contains("treadmill") -> "跑"
        t.contains("elliptical") -> "椭"
        t.contains("strength") -> "力"
        t.contains("walk") || t.contains("hike") -> "走"
        t.contains("cycl") || t.contains("bik") -> "骑"
        else -> "训"
    }
}

private fun fmtDuration(sec: Double): String {
    val s = sec.roundToInt()
    val h = s / 3600; val m = (s % 3600) / 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

private fun dotColor(tone: String): Color = when (tone) {
    "hard" -> Color(0xFFE8503A)
    "test" -> Color(0xFF8B5CF6)
    "rest" -> Color(0xFF8A94A6)
    else -> Color(0xFF2F7DFF)
}

@Composable
fun PaceButton(text: String, modifier: Modifier = Modifier, filled: Boolean = true, enabled: Boolean = true, onClick: () -> Unit) {
    val c = MiuixTheme.colorScheme
    val fg = when {
        !enabled -> c.onBackgroundVariant
        filled -> c.onPrimary
        else -> c.primary
    }
    Box(modifier.defaultMinSize(minHeight = 42.dp).paceAction(filled, enabled, c.onBackground.luminance() > .5f)
        .clickable(enabled = enabled, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
        .padding(vertical = 10.dp, horizontal = 14.dp), contentAlignment = Alignment.Center) {
        Text(text, color = fg, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = .1.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TrainScreen(
    store: PaceStore, dark: Boolean, backdrop: LayerBackdrop?, weeks: List<PlanWeek>, weekIndex: Int, week: PlanWeek?, day: PlanDay, todayIso: String,
    connected: Boolean, pushing: Boolean,
    onSelectIso: (String) -> Unit, onSelectWeek: (Int) -> Unit, onOpenDaily: (String) -> Unit,
    onOpenOverride: (String) -> Unit, onPushWorkout: () -> Unit, onDone: () -> Unit, onProfile: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    val profile = store.profile()
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp).pullRebound(),
        contentPadding = PaddingValues(top = 74.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (week == null) {
            item { PlanBoundaryCard(day, dark, backdrop, onProfile, onOpenDaily) }
            return@LazyColumn
        }
        item {
            val upcoming = todayIso < profile.startDate
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(week.label, color = c.onBackground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("${profile.goalDayTitle} ${profile.goalDate}", color = c.onBackgroundVariant, fontSize = 11.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PaceButton(if (upcoming) "首日" else "今天", filled = false) {
                        onSelectIso(if (upcoming) profile.startDate else todayIso)
                    }
                    PaceButton("上一周", filled = false, enabled = weekIndex > 0) { onSelectWeek(weekIndex - 1) }
                    PaceButton("下一周", filled = false, enabled = weekIndex < weeks.lastIndex) { onSelectWeek(weekIndex + 1) }
                }
            }
        }
        item {
            GlassBox(backdrop, dark, padding = 9.dp) {
                PaceWeekStrip(week, day.iso, store, dark, onSelectIso)
            }
        }
        if (day.isNotice) {
            item { PlanBoundaryCard(day, dark, backdrop, onProfile, onOpenDaily) }
            return@LazyColumn
        }
        item {
            var more by rememberSaveable { mutableStateOf(true) }
            PaceFeaturePanel(backdrop, dark) {
                Row(Modifier.fillMaxWidth().foldTap("训练安排", more) { more = !more }, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${day.iso} · 周${day.dow}" + if (day.manualTitle != null) " · 手动安排" else "", color = c.onBackgroundVariant, fontSize = 12.sp)
                        Text(day.calendarTitle, color = c.onBackground, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 3.dp))
                    }
                    StatusPill(if (day.dynStatus == null) "none" else day.dynStatus, day.dynStatus?.let { when (it) { "green" -> "绿灯"; "amber" -> "黄灯"; else -> "红灯" } } ?: "计划")
                    Spacer(Modifier.width(7.dp))
                    FoldIndicator(more)
                }
                if (day.adjustedManual) {
                    Text(day.rawItems.joinToString(" + ") { it.title.replace("min", " 分钟") } + " · 暂缓",
                        color = c.onBackgroundVariant, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                    Text("当前执行 · " + day.items.joinToString(" + ") { it.title.replace("min", " 分钟") },
                        color = c.primary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp))
                }
                val explanation = if (day.adjustedManual) day.dynReasons.joinToString("；") else day.dynDetail
                if (explanation.isNotEmpty()) Text(explanation, color = c.onBackgroundVariant, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 8.dp))
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaceButton(if (store.done(day.iso)) "已完成" else "标记完成", Modifier.weight(1f).pacePop(store.done(day.iso), .085f), filled = !store.done(day.iso)) { onDone() }
                    PaceButton(if (day.iso == java.time.LocalDate.now().toString()) "修改今日安排" else "修改当日安排", Modifier.weight(1f), filled = false) { onOpenOverride(day.iso) }
                }
                PaceReveal(more) {
                    Spacer(Modifier.height(8.dp))
                    val canPush = connected && todayIso < profile.goalDate && day.items.any { it.type != "rest" }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TrainingLink("恢复记录", V4IconKind.Health, Modifier.weight(1f)) { onOpenDaily(day.iso) }
                        if (canPush) {
                            Box(Modifier.width(1.dp).height(18.dp).background(c.outline.copy(alpha = .25f)))
                            TrainingLink(when {
                                pushing -> "正在同步…"
                                day.adjustedManual -> "同步调整后的课"
                                else -> "同步到手表"
                            }, V4IconKind.Sync, Modifier.weight(1f), !pushing, onPushWorkout)
                        }
                    }
                }
            }
        }
        // The rest-day heading already explains a normal day off. Keep any recovery instructions.
        val courses = if (day.isRestDay && day.items.all { it.note.isBlank() }) emptyList() else day.items
        itemsIndexed(courses, key = { i, item -> "course:${day.iso}:$i:${item.title}" }) { _, item ->
            TrainingItemCard(item, profile, dark, backdrop)
        }
        if (day.adjustedManual) {
            item {
                var expanded by androidx.compose.runtime.saveable.rememberSaveable(day.iso, day.rawItems) { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().foldTap("暂缓的原课表", expanded) { expanded = !expanded }
                    .heightIn(min = 46.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("暂缓的${day.calendarTitle}课表", color = c.primary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    FoldIndicator(expanded)
                }
                PaceReveal(expanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("仅供查看，当前不会同步这组分段。", color = c.onBackgroundVariant, fontSize = 12.sp,
                            modifier = Modifier.padding(top = 10.dp))
                        day.rawItems.forEach { TrainingItemCard(it, profile, dark, backdrop, showAll = true) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanBoundaryCard(
    day: PlanDay, dark: Boolean, backdrop: LayerBackdrop?, onProfile: () -> Unit, onDaily: (String) -> Unit
) {
    val c = MiuixTheme.colorScheme
    PaceFeaturePanel(backdrop, dark) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PaceIconBadge(V4IconKind.Calendar, size = 40.dp)
            Spacer(Modifier.width(11.dp))
            Text(day.role, color = c.onBackground, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
        }
        Text(day.dynDetail, color = c.onBackgroundVariant, fontSize = 14.sp, lineHeight = 21.sp,
            modifier = Modifier.padding(top = 10.dp))
        if (day.dynStatus in setOf("red", "amber")) {
            Text(day.dynReasons.joinToString("；"), color = c.onBackground, fontSize = 12.sp,
                modifier = Modifier.padding(top = 8.dp))
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaceButton("恢复记录", Modifier.weight(1f), filled = false) { onDaily(day.iso) }
            PaceButton("设置目标", Modifier.weight(1f), filled = true, onClick = onProfile)
        }
    }
}

@Composable
private fun TrainingLink(title: String, icon: V4IconKind, modifier: Modifier, enabled: Boolean = true, action: () -> Unit) {
    val color = MiuixTheme.colorScheme.primary
    Row(modifier.heightIn(min = 42.dp).elasticPress(enabled).clip(RoundedCornerShape(12.dp))
        .clickable(enabled = enabled, role = androidx.compose.ui.semantics.Role.Button, onClick = action),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        V4Icon(icon, color, Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(title, color = color, fontWeight = FontWeight.Medium, fontSize = 13.sp)
    }
}

@Composable
private fun TrainingItemCard(item: PlanItem, profile: Profile, dark: Boolean, backdrop: LayerBackdrop?, showAll: Boolean = false) {
    val c = MiuixTheme.colorScheme
    val canFold = item.segs.isNotEmpty() || item.list.isNotEmpty()
    var open by rememberSaveable(item.title) { mutableStateOf(showAll || item.segs.size + item.list.size <= 6) }
    GlassBox(backdrop, dark) {
        val heading = if (canFold) Modifier.foldTap(item.title, open) { open = !open } else Modifier
        Row(Modifier.fillMaxWidth().then(heading), verticalAlignment = Alignment.CenterVertically) {
            PaceSportBadge(item.type, dark)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(item.title.replace("min", " 分钟"), color = c.onBackground, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                if (canFold) {
                    val totalSec = item.segs.sumOf { it.seconds }
                    val duration = if (totalSec % 60 == 0) "${totalSec / 60} 分钟" else raceClock(totalSec)
                    val caption = when {
                        item.segs.isEmpty() -> "${item.list.size} 个动作"
                        duration in item.title.replace("min", " 分钟") -> "共 ${item.segs.size} 段"
                        else -> "共 ${item.segs.size} 段 · $duration"
                    }
                    Text(caption, color = c.onBackgroundVariant, fontSize = 12.sp)
                }
            }
            if (canFold) FoldIndicator(open)
        }
        if (item.type == "running" && !showAll) {
            val main = item.mainStep()
            main?.trainingTarget(profile)?.let { target ->
                Text(target, color = c.primary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 9.dp))
            }
            val info = when {
                item.paceSource != null -> "配速估算 · ${item.paceSource}  ·  以心率和体感为准"
                main != null -> "暂无可用配速参考，请核对佳明比赛预测和个人心率设置。"
                else -> null
            }
            if (info != null) Text(info, color = c.onBackgroundVariant, fontSize = 11.sp,
                lineHeight = 16.sp, modifier = Modifier.padding(top = 5.dp))
        }
        if (item.note.isNotEmpty()) Text(item.note, color = c.onBackgroundVariant, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 6.dp))
        if (canFold) PaceReveal(open) {
            Spacer(Modifier.height(8.dp))
            item.segs.forEachIndexed { index, sg ->
                if (index > 0) V4Divider()
                Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    val tint = when (sg.zone) {
                        "z4", "z5" -> if (dark) Color(0xFFFFA982) else Color(0xFFBF4818)
                        "warm", "rec", "walk" -> c.onBackgroundVariant
                        else -> c.primary
                    }
                    Box(Modifier.size(25.dp).clip(CircleShape).background(tint.copy(alpha = .11f)),
                        contentAlignment = Alignment.Center) {
                        Text((index + 1).toString(), color = tint, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f)) {
                        Text(sg.label, color = c.onBackground, fontSize = 13.sp)
                        sg.suggestedPace?.let { pace ->
                            Text("$pace/km", color = c.primary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }
                        if (item.type == "elliptical" && sg.res != "—" && sg.res != "–") {
                            Text("阻力 ${sg.res} · 坡度 ${sg.inc} · ${sg.rpm} rpm",
                                color = c.onBackgroundVariant, fontSize = 11.sp)
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(if (sg.seconds % 60 == 0) "${sg.seconds / 60} 分钟" else raceClock(sg.seconds),
                            color = c.onBackground, fontSize = 12.sp)
                        val hr = PlanEngine.hrText(profile, sg.zone)
                        if (item.type == "running" && sg.zone == "rec") {
                            Text("放松慢跑", color = c.onBackgroundVariant, fontSize = 11.sp)
                        } else if (hr != "—" && !(item.type == "test" && sg.zone == "run")) {
                            Text("$hr bpm", color = c.onBackgroundVariant, fontSize = 11.sp)
                        }
                    }
                }
            }
            item.list.forEach { si ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                    Box(Modifier.padding(top = 5.dp).size(5.dp).clip(CircleShape).background(c.primary))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(si.name, color = c.onBackground, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(si.detail, color = c.onBackgroundVariant, fontSize = 11.sp, modifier = Modifier.padding(top = 1.dp))
                    }
                }
            }
            if (item.segs.size + item.list.size > 6) {
                Box(Modifier.fillMaxWidth().foldTap(item.title, true) { open = false }
                    .heightIn(min = 44.dp), contentAlignment = Alignment.Center) { FoldIndicator(true) }
            }
        }
    }
}

@Composable
private fun LinearProgressBox(progress: Float, color: Color, modifier: Modifier = Modifier) {
    val p = progress.coerceIn(0f, 1f)
    Box(modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.16f))) {
        Box(Modifier.fillMaxWidth(p).fillMaxHeight().clip(RoundedCornerShape(50)).background(color))
    }
}

@Composable
private fun CoachScreen(
    store: PaceStore, dark: Boolean, backdrop: LayerBackdrop?, profile: Profile, today: PlanDay,
    weeks: List<PlanWeek>, todayWeek: Int,
    activities: JSONArray, health: JSONArray, connected: Boolean,
    onOpenAi: () -> Unit, onOpenProfile: () -> Unit, onOpenHistory: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    val rec = PlanEngine.recordForDate(store.data, today.iso)
    val ev = if (rec != null && PlanEngine.hasMetrics(rec)) PlanEngine.evaluate(profile, rec) else null
    val currentWeek = weeks.getOrNull(todayWeek) ?: weeks.firstOrNull()
    val doneDays = currentWeek?.days?.count { store.done(it.iso) } ?: 0
    val doneEllipseMin = currentWeek?.days?.filter { store.done(it.iso) }?.flatMap { it.items }?.filter { it.type == "elliptical" || it.type == "test" }?.sumOf { it.segs.sumOf { sg -> sg.min } } ?: 0
    val doneStrength = currentWeek?.days?.filter { store.done(it.iso) }?.flatMap { it.items }?.count { it.type == "strength" } ?: 0
    val aiLog = store.data.optJSONArray("aiLog") ?: JSONArray()
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassBox(backdrop, dark) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("本周分析", color = c.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("查看记录", color = c.primary, fontSize = 12.sp, modifier = Modifier.clickable { onOpenHistory() }.padding(4.dp))
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SummaryTile("完成天数", "$doneDays / 7", Modifier.weight(1f))
                    SummaryTile("交叉训练", "${doneEllipseMin} min", Modifier.weight(1f))
                    SummaryTile("力量次数", "$doneStrength", Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Text("本周共 ${activities.length()} 条佳明记录 · 以实际完成与恢复状态为准调整下周负荷。", color = c.onBackgroundVariant, fontSize = 12.sp, lineHeight = 18.sp)
            }
        }
        item {
            GlassBox(backdrop, dark) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("今日建议", color = c.onBackgroundVariant, fontSize = 12.sp)
                        Text(when (ev?.status) { "green" -> "按计划执行"; "amber" -> "降低强度"; "red" -> "恢复优先"; else -> "先记录恢复数据" }, color = c.onBackground, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 3.dp))
                    }
                    StatusPill(ev?.status ?: "none", when (ev?.status) { "green" -> "绿灯"; "amber" -> "黄灯"; "red" -> "红灯"; else -> "无数据" })
                }
                Spacer(Modifier.height(8.dp))
                Text(if (ev != null) ev.reasons.joinToString("；") + "。今日安排：${today.role} · ${today.items.joinToString(" + ") { it.short }}" else "连接佳明或记录 HRV、静息心率、疲劳与疼痛，查看今日训练建议。", color = c.onBackgroundVariant, fontSize = 13.sp, lineHeight = 19.sp)
                Spacer(Modifier.height(12.dp))
                PaceButton("配置 DeepSeek AI 教练", Modifier.fillMaxWidth(), filled = true) { onOpenAi() }
            }
        }
        item {
            GlassBox(backdrop, dark) {
                Text("你的训练档案", color = c.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                InfoRow("目标", "${profile.goal} · ${profile.goalDate}")
                InfoRow("训练模式", when { TrainingSafety.inRehab(profile) -> "伤病期低冲击"; profile.mode == "elliptical" -> "低冲击训练"; profile.mode == "runwalk" -> "走跑交替"; profile.mode == "running" -> "跑步训练"; else -> profile.mode })
                InfoRow("伤情", profile.injury)
                InfoRow("阈值心率", "${profile.lthr} bpm")
                InfoRow("基准静息/HRV", "${profile.baseRhr} bpm / ${profile.baseHrv} ms")
                Spacer(Modifier.height(8.dp))
                PaceButton("编辑个人资料", Modifier.fillMaxWidth(), filled = false) { onOpenProfile() }
            }
        }
        item {
            GlassBox(backdrop, dark) {
                Text("训练原则", color = c.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text("• 轻松恢复课按 E1 心率控制，非伤病期默认恢复跑。\n• 伤病康复期可做椭圆机（单车），高疲劳或疼痛时也优先选择低冲击有氧。\n• 疼痛明显加重或疲劳严重时停止训练。", color = c.onBackgroundVariant, fontSize = 13.sp, lineHeight = 20.sp)
            }
        }
        item {
            GlassBox(backdrop, dark) {
                Text("近期健康摘要", color = c.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                val rhr = lastHealth(health, "rhr"); val hrv = lastHealth(health, "hrv")
                Text(if (rhr == null && hrv == null) (if (connected) "同步后显示健康数据" else "未连接佳明") else "最近静息心率 ${rhr?.roundToInt() ?: "—"} bpm · HRV ${hrv?.roundToInt() ?: "—"} ms", color = c.onBackgroundVariant, fontSize = 13.sp, lineHeight = 19.sp)
            }
        }
        if (store.data.optString("aiSummary", "").isNotEmpty()) {
            item {
                GlassBox(backdrop, dark) {
                    Text("AI 分析", color = c.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(store.data.optString("aiSummary", ""), color = c.onBackgroundVariant, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        if (aiLog.length() > 0) {
            item {
                GlassBox(backdrop, dark) {
                    Text("教练对话", color = c.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    val start = max(0, aiLog.length() - 8)
                    for (i in start until aiLog.length()) {
                        val m = aiLog.optJSONObject(i) ?: continue
                        val isUser = m.optString("role", "") == "user"
                        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp)).background(if (isUser) c.primaryContainer.copy(alpha = 0.5f) else c.surfaceContainerHigh.copy(alpha = 0.45f)).padding(10.dp)) {
                            Text(if (isUser) "你" else "AI 教练", color = if (isUser) c.primary else c.onBackgroundVariant, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            Text(m.optString("text", ""), color = c.onBackground, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 3.dp))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    PaceButton("和 AI 教练对话", Modifier.fillMaxWidth(), filled = false) { onOpenAi() }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val c = MiuixTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, color = c.onBackgroundVariant, fontSize = 13.sp, modifier = Modifier.width(110.dp))
        Text(value, color = c.onBackground, fontSize = 13.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun MeScreen(
    store: PaceStore, dark: Boolean, backdrop: LayerBackdrop?, profile: Profile, template: TemplatePlan,
    connected: Boolean, garminState: JSONObject, activities: JSONArray, health: JSONArray, syncing: Boolean,
    onSync: () -> Unit, onConnect: () -> Unit, onLogout: () -> Unit, onOpenProfile: () -> Unit, onOpenTemplate: () -> Unit,
    onOpenAi: () -> Unit, onOpenDaily: () -> Unit, onTheme: (String) -> Unit, onOpenHealth: (String) -> Unit,
    onSyncGarminStatus: () -> Unit, onOpenHistory: () -> Unit, onOpenData: () -> Unit, onOpenHrZones: () -> Unit,
    onOpenActivity: (JSONObject) -> Unit
) {
    val c = MiuixTheme.colorScheme
    val theme = store.theme()
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("我的", color = c.onBackground, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
        }
        item {
            GlassBox(backdrop, dark, onClick = onOpenProfile) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(54.dp).clip(CircleShape).background(c.primary.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                        Text(profile.name.take(1), color = c.primary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(profile.name, color = c.onBackground, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("${profile.goal} · ${profile.goalDate}", color = c.onBackgroundVariant, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                        Text(profile.injury, color = c.onBackgroundVariant, fontSize = 11.sp)
                    }
                    Text("编辑", color = c.primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        item {
            GlassBox(backdrop, dark) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("佳明数据同步", color = c.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(if (connected) "已连接 · ${garminState.optString("account", "佳明中国区")}" else "未连接佳明中国区账号", color = c.onBackgroundVariant, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                    if (connected) PaceButton(if (syncing) "同步中…" else "同步", filled = true, enabled = !syncing) { onSync() } else PaceButton("连接", filled = true) { onConnect() }
                }
                if (connected) {
                    Spacer(Modifier.height(8.dp))
                    val last = garminState.optString("lastSync", "")
                    if (last.isNotEmpty()) Text("最近同步：$last", color = c.onBackgroundVariant, fontSize = 11.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PaceButton("刷新状态", Modifier.weight(1f), filled = false) { onSyncGarminStatus() }
                        PaceButton("退出佳明", Modifier.weight(1f), filled = false) { onLogout() }
                    }
                }
            }
        }
        item {
            GlassBox(backdrop, dark, padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("最近训练", color = c.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("全部 ${activities.length()} 条", color = c.primary, fontSize = 12.sp, modifier = Modifier.clickable { onOpenHistory() }.padding(4.dp))
                }
                Spacer(Modifier.height(4.dp))
                val recent = (0 until minOf(activities.length(), 3)).mapNotNull { activities.optJSONObject(it) }
                if (recent.isEmpty()) Text(if (connected) "同步后显示最近训练记录" else "连接佳明后显示训练记录", color = c.onBackgroundVariant, fontSize = 12.sp)
                else recent.forEach { act ->
                    Row(Modifier.fillMaxWidth().clickable { onOpenActivity(act) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(34.dp).clip(CircleShape).background(c.primary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                            Text(actIconText(act.optString("typeKey", act.optString("type", ""))), color = c.primary, fontSize = 13.sp)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(act.optString("name", "训练"), color = c.onBackground, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${act.optString("date", "").take(10)} · ${fmtDuration(act.optDouble("durationSec", 0.0))}", color = c.onBackgroundVariant, fontSize = 11.sp)
                        }
                        Text("${act.optDouble("avgHR", 0.0).roundToInt()} bpm", color = c.onBackgroundVariant, fontSize = 11.sp)
                    }
                }
            }
        }
        item {
            GlassBox(backdrop, dark) {
                Text("健康分项", color = c.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HealthMiniCard("静息心率", health, "rhr", "bpm", c, Modifier.weight(1f)) { onOpenHealth("rhr") }
                    HealthMiniCard("HRV", health, "hrv", "ms", c, Modifier.weight(1f)) { onOpenHealth("hrv") }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HealthMiniCard("睡眠", health, "sleepH", "h", c, Modifier.weight(1f)) { onOpenHealth("sleep") }
                    HealthMiniCard("压力", health, "stress", "", c, Modifier.weight(1f)) { onOpenHealth("stress") }
                }
            }
        }
        item {
            GlassBox(backdrop, dark) {
                Text("外观", color = c.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("system" to "跟随系统", "light" to "浅色", "dark" to "深色").forEach { (k, label) ->
                        val selected = theme == k
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (selected) c.primary else c.surfaceContainerHigh.copy(alpha = 0.6f)).clickable { onTheme(k) }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                            Text(label, color = if (selected) c.onPrimary else c.onBackground, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
        item {
            GlassBox(backdrop, dark) {
                Text("设置", color = c.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                SettingRow("训练模板", "E1 ${template.e1Min}m · E2 ${template.e2Min}m · 长课 ${template.longMin}m") { onOpenTemplate() }
                SettingRow("今日恢复数据", "手动记录/更新") { onOpenDaily() }
                SettingRow("DeepSeek AI 教练", "API 配置") { onOpenAi() }
                SettingRow("健康详情", "查看趋势与参考范围") { onOpenHealth("rhr") }
                SettingRow("心率区间", "基于阈值心率的 Z1–Z5 区间") { onOpenHrZones() }
                SettingRow("数据备份与重置", "导出、导入 JSON 或清空本机记录") { onOpenData() }
            }
        }
        item {
            GlassBox(backdrop, dark) {
                Text("数据概览", color = c.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                InfoRow("训练记录", "${activities.length()} 条")
                InfoRow("健康数据", "${health.length()} 天")
                InfoRow("版本", "Pace Elite 3.3.0")
                Text("本应用数据保存在本机，佳明账号仅用于同步你的个人运动与健康数据。", color = c.onBackgroundVariant, fontSize = 11.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

@Composable
private fun SettingRow(title: String, subtitle: String, onClick: () -> Unit) {
    val c = MiuixTheme.colorScheme
    Row(Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.onBackground, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = c.onBackgroundVariant, fontSize = 11.sp, modifier = Modifier.padding(top = 1.dp))
        }
        Text("›", color = c.onBackgroundVariant, fontSize = 20.sp)
    }
}

// ---- Dialogs ----

@Composable
private fun Modifier.dialogPanelShape(dark: Boolean): Modifier {
    val shape = RoundedCornerShape(26.dp)
    val bg = Brush.verticalGradient(
        if (dark) listOf(Color(0xFF202A38), Color(0xFF121923))
        else listOf(Color(0xFFFEFFFF), Color(0xFFF1F6FD))
    )
    return this.clip(shape).background(bg).border(1.dp, if (dark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.9f), shape)
}

@Composable
private fun DialogShell(dark: Boolean, onDismiss: () -> Unit, title: String, content: @Composable ColumnScope.() -> Unit) {
    val c = MiuixTheme.colorScheme
    val backProgress by rememberPredictiveDismissProgress(onDismiss)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val progress = backProgress
        Box(
            Modifier.fillMaxSize()
                .background(Color.Black.copy(alpha = 0.42f * (1f - progress * .32f)))
                .clickable { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp).heightIn(max = 720.dp)
                    .graphicsLayer {
                        val p = progress.coerceIn(0f, 1f)
                        scaleX = 1f - p * .085f
                        scaleY = 1f - p * .085f
                        alpha = 1f - p * .30f
                    }
                    .dialogPanelShape(dark).clickable {}.verticalScroll(rememberScrollState()).padding(18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, color = c.onBackground, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("关闭", color = c.primary, fontSize = 13.sp, modifier = Modifier.clickable { onDismiss() }.padding(6.dp))
                }
                Spacer(Modifier.height(10.dp))
                content()
            }
        }
    }
}

@Composable
private fun FormField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, keyboardType: KeyboardType = KeyboardType.Text, singleLine: Boolean = true) {
    val c = MiuixTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Column(modifier.padding(vertical = 5.dp)) {
        Text(label, color = c.onBackgroundVariant, fontSize = 12.sp, modifier = Modifier.padding(bottom = 4.dp))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = singleLine,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            textStyle = TextStyle(color = c.onBackground, fontSize = 14.sp),
            modifier = Modifier.fillMaxWidth().clip(shape).background(c.surfaceContainerHigh.copy(alpha = 0.5f)).border(1.dp, c.outline.copy(alpha = 0.45f), shape).padding(horizontal = 12.dp, vertical = 10.dp)
        )
    }
}

@Composable
private fun DailyDialog(
    store: PaceStore, dark: Boolean, backdrop: LayerBackdrop?, iso: String, record: JSONObject?,
    onDismiss: () -> Unit, onSave: (JSONObject) -> Unit, onClear: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    var rhr by remember { mutableStateOf(record?.opt("rhr")?.toString()?.takeIf { it != "null" } ?: "") }
    var hrv by remember { mutableStateOf(record?.opt("hrv")?.toString()?.takeIf { it != "null" } ?: "") }
    var sleepQuality by remember { mutableStateOf(if (record?.optString("sleepQuality") == "low") "low" else "high") }
    var fatigue by remember { mutableStateOf((record?.optInt("fatigue", 1) ?: 1).toString()) }
    var pain by remember { mutableStateOf((record?.optInt("pain", 0) ?: 0).toString()) }
    var note by remember { mutableStateOf(record?.optString("note", "") ?: "") }
    DialogShell(dark, onDismiss, "每日恢复记录 · $iso") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FormField("静息心率 bpm", rhr, { rhr = it }, Modifier.weight(1f), KeyboardType.Number)
            FormField("HRV ms", hrv, { hrv = it }, Modifier.weight(1f), KeyboardType.Number)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaceButton("睡眠质量 · 高", Modifier.weight(1f), filled = sleepQuality != "low") { sleepQuality = "high" }
            PaceButton("睡眠质量 · 低", Modifier.weight(1f), filled = sleepQuality == "low") { sleepQuality = "low" }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FormField("主观疲劳 1–5", fatigue, { fatigue = it }, Modifier.weight(1f), KeyboardType.Number)
            FormField("疼痛 0–10", pain, { pain = it }, Modifier.weight(1f), KeyboardType.Number)
        }
        FormField("备注", note, { note = it })
        Spacer(Modifier.height(6.dp))
        Text("保存后，红黄绿灯会自动调整今日训练内容。", color = c.onBackgroundVariant, fontSize = 11.sp)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaceButton("保存记录", Modifier.weight(1.3f), filled = true) {
                val rec = JSONObject()
                rhr.toDoubleOrNull()?.let { rec.put("rhr", it) }
                hrv.toDoubleOrNull()?.let { rec.put("hrv", it) }
                rec.put("sleepQuality", sleepQuality)
                fatigue.toIntOrNull()?.let { rec.put("fatigue", it) }
                pain.toIntOrNull()?.let { rec.put("pain", it) }
                if (note.isNotEmpty()) rec.put("note", note)
                onSave(rec)
            }
            PaceButton("清空", Modifier.weight(0.7f), filled = false) { onClear() }
        }
    }
}

@Composable
private fun ActivityDetailDialog(detail: JSONObject, loading: Boolean, dark: Boolean, backdrop: LayerBackdrop?, onDismiss: () -> Unit) {
    val c = MiuixTheme.colorScheme
    val act = detail.optJSONObject("activity") ?: JSONObject()
    val err = detail.optString("error", "")
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).clickable { onDismiss() }, contentAlignment = Alignment.Center) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).heightIn(max = 720.dp).dialogPanelShape(dark).clickable {}.verticalScroll(rememberScrollState()).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(act.optString("name", "训练详情"), color = c.onBackground, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(act.optString("date", ""), color = c.onBackgroundVariant, fontSize = 12.sp)
                    }
                    Text("关闭", color = c.primary, fontSize = 13.sp, modifier = Modifier.clickable { onDismiss() }.padding(6.dp))
                }
                Spacer(Modifier.height(10.dp))
                if (loading) {
                    Text("正在加载佳明训练详情…", color = c.onBackgroundVariant, fontSize = 13.sp, modifier = Modifier.padding(vertical = 20.dp))
                } else if (err.isNotEmpty()) {
                    Text("详情加载失败：$err", color = Color(0xFFD9382E), fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    ActivitySummary(act, c)
                } else {
                    ActivitySummary(detail.optJSONObject("activity") ?: act, c)
                    Spacer(Modifier.height(12.dp))
                    val samples = detail.optJSONArray("samples") ?: JSONArray()
                    val route = detail.optJSONArray("route") ?: JSONArray()
                    if (route.length() > 1) {
                        Text("运动路线", color = c.onBackground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        RouteMap(route, c.primary, Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(16.dp)).background(c.surfaceContainerHigh.copy(alpha = 0.35f)).padding(8.dp))
                    }
                    if (samples.length() > 1) {
                        Text("心率曲线", color = c.onBackground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        SampleChart(samples, "hr", Color(0xFFE8503A), Modifier.fillMaxWidth().height(120.dp).padding(top = 6.dp))
                        Text("踏频曲线", color = c.onBackground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                        SampleChart(samples, "cad", Color(0xFF2F7DFF), Modifier.fillMaxWidth().height(110.dp).padding(top = 6.dp))
                        val pacePts = mutableListOf<Float>()
                        for (i in 0 until samples.length()) {
                            val s = samples.optJSONObject(i) ?: continue
                            val sp = s.optDouble("speed", 0.0)
                            if (sp > 0.6) pacePts += (1000.0 / sp).toFloat()
                        }
                        if (pacePts.size > 2) {
                            Text("配速变化", color = c.onBackground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                            Canvas(Modifier.fillMaxWidth().height(100.dp).padding(top = 6.dp)) {
                                val minV = pacePts.minOrNull() ?: 0f; val maxV = pacePts.maxOrNull() ?: 1f
                                val span = max(0.001f, maxV - minV)
                                val path = Path()
                                pacePts.forEachIndexed { idx, v ->
                                    val x = idx.toFloat() / (pacePts.size - 1) * size.width
                                    val y = ((v - minV) / span) * (size.height * 0.8f) + size.height * 0.1f
                                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                }
                                drawPath(path, c.primary, style = Stroke(width = 2.4f, cap = StrokeCap.Round))
                            }
                        }
                    }
                    val splits = detail.optJSONArray("splits") ?: JSONArray()
                    if (splits.length() > 0) {
                        Spacer(Modifier.height(12.dp))
                        Text("分段", color = c.onBackground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        for (i in 0 until splits.length()) {
                            val sp = splits.optJSONObject(i) ?: continue
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                Text("第 ${sp.optInt("index", i + 1)} 段", color = c.onBackground, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                Text("${sp.optDouble("durationSec", 0.0).takeIf { it > 0 }?.let { fmtDurSec(it) } ?: "—"} · HR ${sp.optDouble("avgHR", 0.0).roundToInt()} · 踏频 ${sp.optDouble("avgCadence", 0.0).takeIf { it > 0 }?.roundToInt() ?: "—"}", color = c.onBackgroundVariant, fontSize = 11.sp)
                            }
                        }
                    }
                    val sets = detail.optJSONArray("exerciseSets") ?: JSONArray()
                    if (sets.length() > 0) {
                        Spacer(Modifier.height(12.dp))
                        Text("力量组数", color = c.onBackground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        BodyHeatmap(sets, c, Modifier.fillMaxWidth().height(170.dp).padding(top = 8.dp))
                        Spacer(Modifier.height(6.dp))
                        val grouped = linkedMapOf<String, Pair<Int, Double>>()
                        for (i in 0 until sets.length()) {
                            val st = sets.optJSONObject(i) ?: continue
                            if (st.optString("setType", "") == "REST") continue
                            val nm = st.optString("name", "动作")
                            val old = grouped[nm]
                            grouped[nm] = Pair((old?.first ?: 0) + 1, max(old?.second ?: 0.0, st.optDouble("weight", 0.0)))
                        }
                        grouped.forEach { (name, v) ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                Text(name, color = c.onBackground, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                Text("${v.first} 组${if (v.second > 0) " · ${String.format(Locale.US, "%.1f", v.second)} kg" else ""}", color = c.onBackgroundVariant, fontSize = 11.sp)
                            }
                        }
                    }
                    val zones = detail.optJSONArray("hrZones") ?: JSONArray()
                    if (zones.length() > 0) {
                        Spacer(Modifier.height(12.dp))
                        Text("心率区间", color = c.onBackground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        val zoneColors = listOf(Color(0xFF6AA8FF), Color(0xFF4CAF50), Color(0xFFFFC107), Color(0xFFFF9800), Color(0xFFE53935))
                        var totalSec = 0.0
                        for (i in 0 until zones.length()) totalSec += zones.optJSONObject(i)?.optDouble("seconds", 0.0) ?: 0.0
                        for (i in 0 until zones.length()) {
                            val z = zones.optJSONObject(i) ?: continue
                            val sec = z.optDouble("seconds", 0.0)
                            val pct = if (totalSec > 0) sec / totalSec else z.optDouble("percent", 0.0) / 100.0
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(z.optString("name", "Z${z.optInt("zone", i + 1)}"), color = c.onBackground, fontSize = 11.sp, modifier = Modifier.width(64.dp))
                                LinearProgressBox(pct.toFloat(), zoneColors[i % zoneColors.size], Modifier.weight(1f))
                                Text("${fmtDurSec(sec)} · ${String.format(Locale.US, "%.0f", pct * 100)}%", color = c.onBackgroundVariant, fontSize = 10.sp, modifier = Modifier.padding(start = 8.dp).width(78.dp))
                            }
                        }
                    }
                    if (route.length() <= 1 && samples.length() == 0 && sets.length() == 0 && zones.length() == 0 && splits.length() == 0) {
                        Text("暂无更多详情数据", color = c.onBackgroundVariant, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun RouteMap(route: JSONArray, color: Color, modifier: Modifier = Modifier) {
    val pts = mutableListOf<Offset>()
    var minLat = Double.MAX_VALUE; var maxLat = -Double.MAX_VALUE; var minLon = Double.MAX_VALUE; var maxLon = -Double.MAX_VALUE
    for (i in 0 until route.length()) {
        val p = route.optJSONArray(i) ?: continue
        val lat = p.optDouble(0, Double.NaN); val lon = p.optDouble(1, Double.NaN)
        if (lat.isNaN() || lon.isNaN()) continue
        pts += Offset(lon.toFloat(), lat.toFloat())
        minLat = minOf(minLat, lat); maxLat = maxOf(maxLat, lat); minLon = minOf(minLon, lon); maxLon = maxOf(maxLon, lon)
    }
    Canvas(modifier) {
        if (pts.size < 2) return@Canvas
        val pad = 12f
        val spanX = max(1e-6, maxLon - minLon); val spanY = max(1e-6, maxLat - minLat)
        val scale = minOf((size.width - pad * 2) / spanX.toFloat(), (size.height - pad * 2) / spanY.toFloat())
        val offX = (size.width - spanX.toFloat() * scale) / 2f
        val offY = (size.height - spanY.toFloat() * scale) / 2f
        val path = Path()
        pts.forEachIndexed { idx, p ->
            val x = offX + ((p.x - minLon).toFloat()) * scale
            val y = offY + ((maxLat - p.y).toFloat()) * scale
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, Color.Black.copy(alpha = 0.25f), style = Stroke(width = 6f, cap = StrokeCap.Round))
        drawPath(path, color, style = Stroke(width = 3f, cap = StrokeCap.Round))
        val first = pts.first(); val last = pts.last()
        drawCircle(Color(0xFF18A058), 5f, Offset(offX + (first.x - minLon).toFloat() * scale, offY + (maxLat - first.y).toFloat() * scale))
        drawCircle(Color(0xFFE8503A), 5f, Offset(offX + (last.x - minLon).toFloat() * scale, offY + (maxLat - last.y).toFloat() * scale))
    }
}

@Composable
private fun BodyHeatmap(sets: JSONArray, c: top.yukonga.miuix.kmp.theme.Colors, modifier: Modifier = Modifier) {
    val names = StringBuilder()
    for (i in 0 until sets.length()) {
        val st = sets.optJSONObject(i) ?: continue
        names.append(' ').append(st.optString("name", "")).append(' ').append(st.optString("category", ""))
    }
    val text = names.toString().lowercase()
    fun on(vararg keys: String) = keys.any { text.contains(it) }
    val chest = on("俯卧撑", "卧推", "胸", "push"); val back = on("划船", "引体", "背", "row"); val arms = on("弯举", "三头", "二头", "肩推", "推举", "臂")
    val core = on("核心", "腹", "平板", "桥", "plank", "crunch"); val quads = on("蹲", "腿举", "股四", "弓步", "squat"); val posterior = on("腘绳", "腿弯举", "硬拉", "臀", "臀桥", "rdl", "calf", "提踵")
    val active = Color(0xFFE5484D); val none = if (c.onBackground.luminance() > 0.5f) Color(0xFF39424E) else Color(0xFFDDE3EC)
    val lines = mutableListOf<Pair<String, Boolean>>().apply {
        add("胸部" to chest); add("背部" to back); add("肩臂" to arms); add("核心" to core); add("股四头/小腿" to quads); add("臀腿后侧" to posterior)
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().height(110.dp)) {
            val cx = size.width / 2f; val h = size.height
            drawCircle(if (chest || back || arms || core || quads || posterior) active else none, radius = h * 0.105f, center = Offset(cx, h * 0.12f))
            drawRoundRect(if (chest || back || core) active else none, topLeft = Offset(cx - h * 0.19f, h * 0.25f), size = Size(h * 0.38f, h * 0.36f), cornerRadius = CornerRadius(h * 0.12f))
            drawLine(none, Offset(cx - h * 0.2f, h * 0.3f), Offset(cx - h * 0.34f, h * 0.58f), strokeWidth = h * 0.09f, cap = StrokeCap.Round)
            drawLine(none, Offset(cx + h * 0.2f, h * 0.3f), Offset(cx + h * 0.34f, h * 0.58f), strokeWidth = h * 0.09f, cap = StrokeCap.Round)
            drawLine(if (quads || posterior) active else none, Offset(cx - h * 0.09f, h * 0.64f), Offset(cx - h * 0.14f, h * 0.95f), strokeWidth = h * 0.11f, cap = StrokeCap.Round)
            drawLine(if (quads || posterior) active else none, Offset(cx + h * 0.09f, h * 0.64f), Offset(cx + h * 0.14f, h * 0.95f), strokeWidth = h * 0.11f, cap = StrokeCap.Round)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            lines.filter { it.second }.take(5).forEach { (n, _) ->
                Box(Modifier.clip(RoundedCornerShape(50)).background(active.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Text(n, color = active, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

private fun fmtDurSec(sec: Double): String {
    val s = sec.roundToInt()
    return "${s / 60}:${String.format(Locale.US, "%02d", s % 60)}"
}

@Composable
private fun ActivitySummary(act: JSONObject, c: top.yukonga.miuix.kmp.theme.Colors) {
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SummaryTile("时长", fmtDuration(act.optDouble("durationSec", 0.0)), Modifier.weight(1f))
            SummaryTile("距离", if (act.optDouble("distanceM", 0.0) > 1) String.format(Locale.US, "%.2f km", act.optDouble("distanceM", 0.0) / 1000) else "—", Modifier.weight(1f))
            SummaryTile("卡路里", act.optDouble("calories", 0.0).takeIf { it > 0 }?.roundToInt()?.toString() ?: "—", Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SummaryTile("平均心率", act.optDouble("avgHR", 0.0).takeIf { it > 0 }?.roundToInt()?.toString() ?: "—", Modifier.weight(1f))
            SummaryTile("最大心率", act.optDouble("maxHR", 0.0).takeIf { it > 0 }?.roundToInt()?.toString() ?: "—", Modifier.weight(1f))
            SummaryTile("有氧效果", act.optDouble("teAerobic", 0.0).takeIf { it > 0 }?.let { String.format(Locale.US, "%.1f", it) } ?: "—", Modifier.weight(1f))
        }
    }
}

@Composable
private fun SummaryTile(label: String, value: String, modifier: Modifier = Modifier) {
    val c = MiuixTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Column(modifier.clip(shape).background(c.surfaceContainerHigh.copy(alpha = 0.45f)).border(1.dp, c.outline.copy(alpha = 0.3f), shape).padding(8.dp)) {
        Text(label, color = c.onBackgroundVariant, fontSize = 10.sp)
        Text(value, color = c.onBackground, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun SampleChart(samples: JSONArray, key: String, color: Color, modifier: Modifier = Modifier) {
    val pts = mutableListOf<Float>()
    for (i in 0 until samples.length()) {
        val o = samples.optJSONObject(i) ?: continue
        if (o.has(key) && !o.isNull(key)) {
            val v = o.optDouble(key, Double.NaN)
            if (!v.isNaN()) pts += v.toFloat()
        }
    }
    Canvas(modifier) {
        if (pts.size < 2) return@Canvas
        val minV = pts.minOrNull() ?: 0f; val maxV = pts.maxOrNull() ?: 1f
        val span = max(0.001f, maxV - minV)
        val path = Path()
        pts.forEachIndexed { i, v ->
            val x = i.toFloat() / (pts.size - 1) * size.width
            val y = size.height - ((v - minV) / span) * (size.height * 0.82f) - size.height * 0.09f
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(width = 2.2f, cap = StrokeCap.Round))
    }
}

@Composable
private fun HealthDetailDialog(
    store: PaceStore, dark: Boolean, backdrop: LayerBackdrop?, metric: String, range: Int, health: JSONArray,
    onRange: (Int) -> Unit, onDismiss: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).clickable { onDismiss() }, contentAlignment = Alignment.Center) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp).heightIn(max = 720.dp).dialogPanelShape(dark).clickable(enabled = false) {}.verticalScroll(rememberScrollState()).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("健康趋势详情", color = c.onBackground, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("关闭", color = c.primary, fontSize = 13.sp, modifier = Modifier.clickable { onDismiss() }.padding(6.dp))
                }
                Spacer(Modifier.height(8.dp))
                val tabs = listOf("rhr" to "静息心率", "hrv" to "HRV", "sleep" to "睡眠", "stress" to "压力")
                var selected by remember { mutableStateOf(metric) }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tabs.forEach { (k, label) ->
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (selected == k) c.primary else c.surfaceContainerHigh.copy(alpha = 0.55f)).clickable { selected = k }.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                            Text(label, color = if (selected == k) c.onPrimary else c.onBackground, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(7, 14, 30, 60).forEach { r ->
                        val on = r == range
                        Box(Modifier.clip(RoundedCornerShape(50)).background(if (on) c.primary else c.surfaceContainerHigh.copy(alpha = 0.5f)).clickable { onRange(r) }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                            Text("${r}天", color = if (on) c.onPrimary else c.onBackground, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                val key = when (selected) { "sleep" -> "sleepH"; "stress" -> "stress"; else -> selected }
                val unit = when (selected) { "rhr" -> " bpm"; "hrv" -> " ms"; "sleep" -> " h"; else -> "" }
                val fromDate = java.time.LocalDate.now().minusDays((range - 1).toLong()).toString()
                val filtered = JSONArray()
                for (i in 0 until health.length()) {
                    val h = health.optJSONObject(i) ?: continue
                    if (h.optString("date", "") >= fromDate) filtered.put(h)
                }
                val lastObj = (filtered.length() - 1 downTo 0).firstNotNullOfOrNull { idx -> filtered.optJSONObject(idx)?.takeIf { it.has(key) && !it.isNull(key) } }
                val last = lastObj?.optDouble(key, Double.NaN)?.takeIf { !it.isNaN() }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (last != null) formatVal(key, last) + unit else "暂无数据", color = c.onBackground, fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    val (lo, hi) = when (selected) {
                        "rhr" -> lastObj?.optDouble("rhrLow", Double.NaN)?.takeIf { !it.isNaN() } to lastObj?.optDouble("rhrHigh", Double.NaN)?.takeIf { !it.isNaN() }
                        "hrv" -> lastObj?.optDouble("hrvLow", Double.NaN)?.takeIf { !it.isNaN() } to lastObj?.optDouble("hrvHigh", Double.NaN)?.takeIf { !it.isNaN() }
                        "sleep" -> 7.0 to 9.0
                        "stress" -> 0.0 to 40.0
                        else -> null to null
                    }
                    if (lo != null || hi != null) {
                        val inRange = last != null && (lo == null || last >= lo) && (hi == null || last <= hi)
                        StatusPill(if (inRange) "green" else "amber", if (inRange) "在范围内" else "需关注")
                        Spacer(Modifier.width(6.dp))
                        Text("参考 ${lo?.let { formatVal(key, it) } ?: "—"}–${hi?.let { formatVal(key, it) } ?: "—"}$unit", color = c.onBackgroundVariant, fontSize = 10.sp)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("最近 $range 天趋势", color = c.onBackgroundVariant, fontSize = 12.sp)
                Sparkline(filtered, key, c.primary, Modifier.fillMaxWidth().height(140.dp).padding(vertical = 8.dp))
                // recent table
                val rows = mutableListOf<JSONObject>()
                for (i in filtered.length() - 1 downTo max(0, filtered.length() - 14)) filtered.optJSONObject(i)?.let { rows += it }
                rows.forEach { h ->
                    val d = h.optString("date", "")
                    if (h.has(key) && !h.isNull(key)) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(d, color = c.onBackgroundVariant, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            Text(formatVal(key, h.optDouble(key, 0.0)) + unit, color = c.onBackground, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                if (health.length() == 0) Text(if (store.data.optJSONObject("garmin")?.optBoolean("connected", false) == true) "同步后显示健康趋势" else "连接佳明并同步后显示健康趋势", color = c.onBackgroundVariant, fontSize = 13.sp, modifier = Modifier.padding(vertical = 14.dp))
            }
        }
    }
}

@Composable
private fun HistoryDialog(
    activities: JSONArray, dark: Boolean, backdrop: LayerBackdrop?, onOpenActivity: (JSONObject) -> Unit, onDismiss: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    var filter by remember { mutableStateOf("all") }
    var group by remember { mutableStateOf("week") }
    val filters = listOf(
        "all" to "全部", "run" to "跑步", "elliptical" to "椭圆机", "ride" to "骑行",
        "strength" to "力量", "walk" to "步行", "swim" to "游泳", "yoga" to "瑜伽", "other" to "其他"
    )
    fun typeOf(act: JSONObject): String {
        val t = (act.optString("typeKey", "") + " " + act.optString("type", "")).lowercase()
        return when {
            t.contains("run") || t.contains("treadmill") -> "run"
            t.contains("elliptical") -> "elliptical"
            t.contains("cycl") || t.contains("bik") -> "ride"
            t.contains("strength") -> "strength"
            t.contains("walk") || t.contains("hike") -> "walk"
            t.contains("swim") -> "swim"
            t.contains("yoga") -> "yoga"
            else -> "other"
        }
    }
    val list = mutableListOf<JSONObject>()
    for (i in 0 until activities.length()) {
        val a = activities.optJSONObject(i) ?: continue
        if (filter == "all" || typeOf(a) == filter) list += a
    }
    val sorted = list.sortedByDescending { it.optString("date", "") }
    fun groupKey(date: String): String {
        return try {
            val d = java.time.LocalDate.parse(date.take(10))
            when (group) {
                "year" -> "${d.year} 年"
                "month" -> "${d.year} 年 ${d.monthValue} 月"
                else -> {
                    val mon = d.minusDays((d.dayOfWeek.value - 1).toLong())
                    "${mon.monthValue}月${mon.dayOfMonth}日 周"
                }
            }
        } catch (_: Exception) { "未知日期" }
    }
    DialogShell(dark, onDismiss, "训练记录") {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            filters.forEach { (k, label) ->
                val on = filter == k
                Box(Modifier.clip(RoundedCornerShape(50)).background(if (on) c.primary else c.surfaceContainerHigh.copy(alpha = 0.5f)).clickable { filter = k }.padding(horizontal = 11.dp, vertical = 6.dp)) {
                    Text(label, color = if (on) c.onPrimary else c.onBackground, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("week" to "按周", "month" to "按月", "year" to "按年").forEach { (k, label) ->
                val on = group == k
                Box(Modifier.clip(RoundedCornerShape(50)).background(if (on) c.primaryContainer else c.surfaceContainerHigh.copy(alpha = 0.4f)).clickable { group = k }.padding(horizontal = 11.dp, vertical = 5.dp)) {
                    Text(label, color = if (on) c.primary else c.onBackgroundVariant, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        if (sorted.isEmpty()) {
            Text(if (activities.length() == 0) "暂无训练记录，连接佳明并同步后会显示在这里。" else "该分类下没有训练记录。", color = c.onBackgroundVariant, fontSize = 13.sp, modifier = Modifier.padding(vertical = 18.dp))
        } else {
            var lastGroup = ""
            for (act in sorted) {
                val g = groupKey(act.optString("date", ""))
                if (g != lastGroup) {
                    lastGroup = g
                    Text(g, color = c.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
                }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onOpenActivity(act) }.padding(vertical = 8.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(38.dp).clip(CircleShape).background(c.primary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                        Text(actIconText(act.optString("typeKey", act.optString("type", ""))), color = c.primary, fontSize = 14.sp)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(act.optString("name", "训练"), color = c.onBackground, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${act.optString("date", "").take(10)} · ${fmtDuration(act.optDouble("durationSec", 0.0))}${if (act.optDouble("distanceM", 0.0) > 1) " · ${String.format(Locale.US, "%.2f", act.optDouble("distanceM", 0.0) / 1000)} km" else ""}", color = c.onBackgroundVariant, fontSize = 11.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${act.optDouble("avgHR", 0.0).roundToInt()} bpm", color = c.onBackground, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Text("均心率", color = c.onBackgroundVariant, fontSize = 9.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun DataDialog(store: PaceStore, dark: Boolean, backdrop: LayerBackdrop?, onDismiss: () -> Unit, onToast: (String) -> Unit) {
    val c = MiuixTheme.colorScheme
    val context = LocalContext.current
    var text by remember { mutableStateOf(store.data.toString()) }
    var confirmReset by remember { mutableStateOf(false) }
    DialogShell(dark, onDismiss, "数据备份与重置") {
        Text("本机数据（JSON）", color = c.onBackgroundVariant, fontSize = 12.sp)
        Spacer(Modifier.height(6.dp))
        val shape = RoundedCornerShape(14.dp)
        BasicTextField(
            value = text, onValueChange = { text = it },
            textStyle = TextStyle(color = c.onBackground, fontSize = 11.sp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 150.dp, max = 230.dp).clip(shape).background(c.surfaceContainerHigh.copy(alpha = 0.45f)).border(1.dp, c.outline.copy(alpha = 0.45f), shape).padding(10.dp).verticalScroll(rememberScrollState())
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaceButton("复制数据", Modifier.weight(1f), filled = false) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("PaceElite", store.data.toString()))
                onToast("已复制到剪贴板")
            }
            PaceButton("导入 JSON", Modifier.weight(1f), filled = true) {
                if (store.importState(text)) { onToast("已导入本机数据") } else onToast("JSON 格式不正确")
            }
        }
        Spacer(Modifier.height(8.dp))
        PaceButton(if (confirmReset) "再次点击确认清空全部本机数据" else "重置本机数据", Modifier.fillMaxWidth(), filled = false) {
            if (confirmReset) {
                store.resetAll(); text = store.data.toString(); confirmReset = false
                onToast("已重置本机数据")
            } else confirmReset = true
        }
        if (confirmReset) Text("重置会清空每日记录、训练完成状态、佳明连接与健康缓存，请先复制备份。", color = Color(0xFFD9382E), fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
        Text("佳明账号密码不会存入本地；应用只保存登录令牌与同步数据。", color = c.onBackgroundVariant, fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp))
    }
}

@Composable
private fun HrZonesDialog(profile: Profile, dark: Boolean, backdrop: LayerBackdrop?, onDismiss: () -> Unit) {
    val c = MiuixTheme.colorScheme
    val zones = listOf(
        Triple("warm", "热身 / Z1–Z2", "热身、冷身与轻松恢复"),
        Triple("e1", "E1 轻松", "有氧基础，主要轻松跑/椭圆主段"),
        Triple("e2", "E2 轻松", "较长有氧基础，仍可对话"),
        Triple("z3", "Z3 稳态", "节奏/稳态，控制在短课或长课末尾"),
        Triple("z4", "Z4 阈值", "阈值训练，按组控制"),
        Triple("z5", "Z5 冲刺", "短脉冲/速度，需充足恢复")
    )
    DialogShell(dark, onDismiss, "心率区间 · LTHR ${profile.lthr} bpm") {
        Text("区间按你的阈值心率（LTHR）自动计算，用于训练分段与佳明课表心率目标。", color = c.onBackgroundVariant, fontSize = 12.sp, lineHeight = 18.sp)
        Spacer(Modifier.height(8.dp))
        zones.forEach { (key, name, desc) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(name, color = c.onBackground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(desc, color = c.onBackgroundVariant, fontSize = 11.sp)
                }
                Text("${PlanEngine.hrText(profile, key)} bpm", color = c.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ProfileDialog(profile: Profile, dark: Boolean, backdrop: LayerBackdrop?, onDismiss: () -> Unit, onSave: (Profile) -> Unit) {
    var name by remember { mutableStateOf(profile.name) }
    var goal by remember { mutableStateOf(profile.goal) }
    var goalDate by remember { mutableStateOf(profile.goalDate) }
    var mode by remember { mutableStateOf(profile.mode) }
    var injury by remember { mutableStateOf(profile.injury) }
    var lthr by remember { mutableStateOf(profile.lthr.toString()) }
    var baseRhr by remember { mutableStateOf(profile.baseRhr.toString()) }
    var baseHrv by remember { mutableStateOf(profile.baseHrv.toString()) }
    var startDate by remember { mutableStateOf(profile.startDate) }
    var resBase by remember { mutableStateOf(profile.resBase.toString()) }
    var longDay by remember { mutableStateOf(profile.longDay.toString()) }
    var qualityDay by remember { mutableStateOf(profile.qualityDay.toString()) }
    var trainDays by remember { mutableStateOf(profile.trainDays.toSet()) }
    val c = MiuixTheme.colorScheme
    DialogShell(dark, onDismiss, "个人与训练配置") {
        FormField("姓名", name, { name = it })
        Text("目标预设", color = c.onBackgroundVariant, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("5km", "10km", "半马", "全马", "康复").forEach { g ->
                val on = goal == g
                Box(Modifier.clip(RoundedCornerShape(50)).background(if (on) c.primary else c.surfaceContainerHigh.copy(alpha = 0.5f)).clickable { goal = g }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Text(g, color = if (on) c.onPrimary else c.onBackground, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FormField("目标", goal, { goal = it }, Modifier.weight(1f))
            FormField("目标日期", goalDate, { goalDate = it }, Modifier.weight(1f))
        }
        Text("训练模式", color = c.onBackgroundVariant, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("elliptical" to "低冲击训练", "runwalk" to "走跑交替", "running" to "跑步训练").forEach { (k, label) ->
                val on = mode == k
                Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) c.primary else c.surfaceContainerHigh.copy(alpha = 0.5f)).clickable { mode = k }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text(label, color = if (on) c.onPrimary else c.onBackground, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        FormField("伤情/阶段", injury, { injury = it })
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FormField("阈值心率 LTHR", lthr, { lthr = it }, Modifier.weight(1f), KeyboardType.Number)
            FormField("基准静息心率", baseRhr, { baseRhr = it }, Modifier.weight(1f), KeyboardType.Number)
            FormField("基准 HRV", baseHrv, { baseHrv = it }, Modifier.weight(1f), KeyboardType.Number)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FormField("计划开始日期", startDate, { startDate = it }, Modifier.weight(1f))
            FormField("椭圆机基准阻力", resBase, { resBase = it }, Modifier.weight(1f), KeyboardType.Number)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FormField("长课日 0–6（周一=0）", longDay, { longDay = it }, Modifier.weight(1f), KeyboardType.Number)
            FormField("质量课日 0–6", qualityDay, { qualityDay = it }, Modifier.weight(1f), KeyboardType.Number)
        }
        Text("训练日（周一=0 … 周日=6）", color = c.onBackgroundVariant, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf("一", "二", "三", "四", "五", "六", "日").forEachIndexed { idx, label ->
                val on = trainDays.contains(idx)
                Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) c.primary else c.surfaceContainerHigh.copy(alpha = 0.6f)).clickable { trainDays = if (on) trainDays - idx else trainDays + idx }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text(label, color = if (on) c.onPrimary else c.onBackground, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        PaceButton("保存", Modifier.fillMaxWidth(), filled = true) {
            onSave(profile.copy(
                onboarded = true, name = name, goal = goal, goalDate = goalDate, injury = injury,
                mode = mode,
                lthr = lthr.toIntOrNull() ?: profile.lthr, baseRhr = baseRhr.toIntOrNull() ?: profile.baseRhr,
                baseHrv = baseHrv.toIntOrNull() ?: profile.baseHrv, startDate = startDate,
                resBase = resBase.toIntOrNull() ?: profile.resBase,
                trainDays = trainDays.toList().sorted(), longDay = longDay.toIntOrNull() ?: profile.longDay,
                qualityDay = qualityDay.toIntOrNull() ?: profile.qualityDay
            ))
            onDismiss()
        }
    }
}

@Composable
private fun TemplateDialog(template: TemplatePlan, dark: Boolean, backdrop: LayerBackdrop?, onDismiss: () -> Unit, onSave: (TemplatePlan) -> Unit) {
    var e1 by remember { mutableStateOf(template.e1Min.toString()) }
    var e2 by remember { mutableStateOf(template.e2Min.toString()) }
    var longMin by remember { mutableStateOf(template.longMin.toString()) }
    var z3 by remember { mutableStateOf(template.z3Min.toString()) }
    var reps by remember { mutableStateOf(template.reps.toString()) }
    var work by remember { mutableStateOf(template.workMin.toString()) }
    var rest by remember { mutableStateOf(template.restMin.toString()) }
    DialogShell(dark, onDismiss, "训练模板") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FormField("E1 时长 min", e1, { e1 = it }, Modifier.weight(1f), KeyboardType.Number)
            FormField("E2 时长 min", e2, { e2 = it }, Modifier.weight(1f), KeyboardType.Number)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FormField("长课 min", longMin, { longMin = it }, Modifier.weight(1f), KeyboardType.Number)
            FormField("长课 Z3 min", z3, { z3 = it }, Modifier.weight(1f), KeyboardType.Number)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FormField("阈值组数", reps, { reps = it }, Modifier.weight(1f), KeyboardType.Number)
            FormField("每组 min", work, { work = it }, Modifier.weight(1f), KeyboardType.Number)
            FormField("休息 min", rest, { rest = it }, Modifier.weight(1f), KeyboardType.Number)
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaceButton("保存模板", Modifier.weight(1f), filled = true) {
                onSave(TemplatePlan(e1Min = e1.toIntOrNull() ?: template.e1Min, e2Min = e2.toIntOrNull() ?: template.e2Min, longMin = longMin.toIntOrNull() ?: template.longMin, z3Min = z3.toIntOrNull() ?: template.z3Min, reps = reps.toIntOrNull() ?: template.reps, workMin = work.toIntOrNull() ?: template.workMin, restMin = rest.toIntOrNull() ?: template.restMin))
                onDismiss()
            }
            PaceButton("恢复默认", Modifier.weight(1f), filled = false) {
                val d = TemplatePlan()
                e1 = d.e1Min.toString(); e2 = d.e2Min.toString(); longMin = d.longMin.toString(); z3 = d.z3Min.toString()
                reps = d.reps.toString(); work = d.workMin.toString(); rest = d.restMin.toString()
                onSave(d)
            }
        }
    }
}

@Composable
private fun AiDialog(store: PaceStore, dark: Boolean, backdrop: LayerBackdrop?, profile: Profile, onDismiss: () -> Unit) {
    val c = MiuixTheme.colorScheme
    val ai = store.data.optJSONObject("ai") ?: JSONObject()
    var baseUrl by remember { mutableStateOf(ai.optString("baseUrl", "https://api.deepseek.com/v1")) }
    var model by remember { mutableStateOf(ai.optString("model", "deepseek-chat")) }
    var apiKey by remember { mutableStateOf(ai.optString("apiKey", "")) }
    var autoAdjust by remember { mutableStateOf(ai.optBoolean("autoAdjust", false)) }
    var question by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var answer by remember { mutableStateOf(store.data.optString("aiSummary", "")) }
    val scope = rememberCoroutineScope()
    fun appendLog(role: String, text: String) {
        store.mutate { st ->
            val arr = st.optJSONArray("aiLog") ?: JSONArray().also { st.put("aiLog", it) }
            arr.put(JSONObject().put("role", role).put("text", text))
            while (arr.length() > 40) arr.remove(0)
        }
    }
    fun ask(prompt: String, systemPrompt: String, onDone: (String) -> Unit) {
        if (apiKey.isEmpty()) { answer = "请先填写并保存 API Key"; return }
        busy = true
        scope.launch {
            try {
                val url = baseUrl.trimEnd('/') + "/chat/completions"
                val txt = withContext(Dispatchers.IO) { GarminService.postChatPublic(url, apiKey, model, systemPrompt, prompt) }
                answer = txt
                onDone(txt)
            } catch (e: Exception) {
                answer = "AI 调用失败：${e.message ?: "未知错误"}"
                appendLog("coach", answer)
            }
            busy = false
        }
    }
    DialogShell(dark, onDismiss, "DeepSeek AI 教练") {
        FormField("API Base URL", baseUrl, { baseUrl = it })
        FormField("模型", model, { model = it })
        FormField("API Key（仅保存在本机）", apiKey, { apiKey = it })
        Row(Modifier.fillMaxWidth().clickable { autoAdjust = !autoAdjust }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(18.dp).clip(RoundedCornerShape(5.dp)).background(if (autoAdjust) c.primary else c.surfaceContainerHigh).border(1.dp, c.outline, RoundedCornerShape(5.dp)), contentAlignment = Alignment.Center) {
                if (autoAdjust) Icon(MiuixIcons.Regular.Ok, null, tint = c.onPrimary, modifier = Modifier.size(14.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text("保存恢复记录后自动生成 AI 建议", color = c.onBackground, fontSize = 12.sp)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaceButton("保存配置", Modifier.weight(1f), filled = false) {
                store.mutate { st -> st.put("ai", JSONObject().apply { put("baseUrl", baseUrl); put("model", model); put("apiKey", apiKey); put("autoAdjust", autoAdjust) }) }
            }
            PaceButton(if (busy) "分析中…" else "生成今日建议", Modifier.weight(1f), filled = true, enabled = apiKey.isNotEmpty() && !busy) {
                val prompt = buildString {
                    append("你是马拉松训练教练，结合恢复状态给出简洁中文建议。\n")
                    append("目标：${profile.goal} ${profile.goalDate}，伤情：${profile.injury}，LTHR ${profile.lthr}，基准静息心率 ${profile.baseRhr}，基准 HRV ${profile.baseHrv}。\n")
                    val health = store.data.optJSONObject("garmin")?.optJSONArray("health") ?: JSONArray()
                    append("最近健康数据：")
                    for (i in max(0, health.length() - 7) until health.length()) {
                        append(health.optJSONObject(i)?.let(CoachKnowledge::recoveryContext) ?: "")
                        append("; ")
                    }
                    append("\n请评估是否适合按原计划训练，给出 3 条具体可执行的恢复或降级建议。")
                }
                ask(prompt, CoachKnowledge.chatSystemPrompt()) { txt ->
                    store.mutate { it.put("aiSummary", txt) }
                    appendLog("coach", "今日建议：\n$txt")
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        FormField("向 AI 教练提问", question, { question = it })
        PaceButton(if (busy) "回答中…" else "发送问题", Modifier.fillMaxWidth(), filled = false, enabled = apiKey.isNotEmpty() && question.trim().isNotEmpty() && !busy) {
            val q = question.trim()
            question = ""
            appendLog("user", q)
            val prompt = buildString {
                append("目标：${profile.goal} ${profile.goalDate}，伤情：${profile.injury}，LTHR ${profile.lthr}。\n")
                val health = store.data.optJSONObject("garmin")?.optJSONArray("health") ?: JSONArray()
                append("最近健康：")
                for (i in max(0, health.length() - 7) until health.length()) append(health.optJSONObject(i)?.let(CoachKnowledge::recoveryContext) ?: "")
                append("\n用户问题：$q")
            }
            ask(prompt, CoachKnowledge.chatSystemPrompt()) { txt -> appendLog("coach", txt) }
        }
        if (answer.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(answer, color = c.onBackgroundVariant, fontSize = 13.sp, lineHeight = 19.sp)
        }
    }
}

@Composable
private fun GarminLoginDialog(onDismiss: () -> Unit, onTicket: (String) -> Unit) {
    var loginError by remember { mutableStateOf<String?>(null) }
    val colors = MiuixTheme.colorScheme
    val scope = rememberCoroutineScope()
    var backProgress by remember { mutableFloatStateOf(0f) }
    PredictiveBackHandler(enabled = true) { progress ->
        try {
            progress.collect { event -> backProgress = event.progress.coerceIn(0f, 1f) }
            animate(backProgress, 1f, animationSpec = tween(110)) { value, _ -> backProgress = value }
            onDismiss()
        } catch (_: kotlinx.coroutines.CancellationException) {
            scope.launch {
                animate(backProgress, 0f, animationSpec = spring(dampingRatio = .86f, stiffness = 420f)) { value, _ ->
                    backProgress = value
                }
            }
        }
    }
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer {
                val p = backProgress.coerceIn(0f, 1f)
                scaleX = 1f - p * .045f
                scaleY = 1f - p * .045f
                translationX = p * size.width * .22f
                shape = RoundedCornerShape((p * 26f).dp)
                clip = true
                shadowElevation = p * 14.dp.toPx()
            }
            .background(colors.background)
    ) {
        // Block touches that land on blank areas so the page underneath cannot react.
        Box(Modifier.matchParentSize().pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) awaitPointerEvent().changes.forEach { it.consume() }
            }
        })
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("连接佳明中国区账号", color = colors.onBackground, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("关闭", color = colors.primary, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.elasticPress().clip(CircleShape).clickable { onDismiss() }.padding(horizontal = 10.dp, vertical = 8.dp))
            }
            if (loginError != null) {
                Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("暂时无法打开佳明中国区登录页", color = colors.onBackground, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Text(loginError.orEmpty() + " 本机已有的训练记录不受影响。", color = colors.onBackgroundVariant, fontSize = 13.sp, lineHeight = 20.sp)
                    PaceButton("重新加载", Modifier.fillMaxWidth(), filled = true) { loginError = null }
                }
            } else AndroidView(
                modifier = Modifier.fillMaxWidth().weight(1f),
                onRelease = { web ->
                    web.stopLoading()
                    web.webViewClient = WebViewClient()
                    web.destroy()
                },
                factory = { ctx ->
                    val handled = booleanArrayOf(false)
                    val web = WebView(ctx)
                    web.settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        databaseEnabled = true
                        loadWithOverviewMode = true
                        useWideViewPort = true
                        setSupportZoom(true)
                        builtInZoomControls = true
                        displayZoomControls = false
                        userAgentString = web.settings.userAgentString
                    }
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
                    web.webChromeClient = WebChromeClient()
                    fun capture(url: String): Boolean {
                        if (handled[0]) return true
                        if (!GarminService.isTrustedLoginUrl(url)) return false
                        try {
                            val parsed = Uri.parse(url)
                            val ticket = parsed.getQueryParameter("ticket")
                            if (!ticket.isNullOrEmpty()) {
                                handled[0] = true
                                onTicket(ticket)
                                return true
                            }
                        } catch (_: Exception) {}
                        return false
                    }
                    web.webViewClient = object : WebViewClient() {
                        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError) {
                            if (!handled[0] && request.isForMainFrame) {
                                handled[0] = true
                                loginError = "连接中断，请检查网络后重试（错误码 ${error.errorCode}）。"
                            }
                        }
                        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: android.webkit.WebResourceResponse) {
                            if (!handled[0] && request.isForMainFrame && response.statusCode >= 500) {
                                handled[0] = true
                                loginError = "服务器暂不可用，请稍后重试（HTTP ${response.statusCode}）。"
                            }
                        }
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            if (request?.isForMainFrame != true) return false
                            return capture(request.url.toString())
                        }
                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            super.onPageStarted(view, url, favicon)
                            if (url != null) capture(url)
                        }
                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            if (handled[0] || url == null || !GarminService.isTrustedLoginUrl(url) || view?.url != url) return
                            view.evaluateJavascript("(function(){try{var s=location.href+'\\n'+document.documentElement.outerHTML;var m=s.match(/[?&]ticket=([^\\s\"'&<>]+)/);return m?decodeURIComponent(m[1]):'';}catch(e){return '';}})()") { value ->
                                if (handled[0] || view.url != url || value.isNullOrEmpty() || value == "null") return@evaluateJavascript
                                try {
                                    val t = JSONArray("[$value]").optString(0, "")
                                    if (t.isNotEmpty()) { handled[0] = true; onTicket(t) }
                                } catch (_: Exception) {}
                            }
                        }
                    }
                    web.loadUrl("https://sso.garmin.cn/sso/embed?clientId=GarminConnect&locale=zh&service=" + Uri.encode("https://connect.garmin.cn/modern"))
                    web
                }
            )
        }
    }
}

private fun pushWorkout(store: PaceStore, garmin: GarminService, day: PlanDay, scope: kotlinx.coroutines.CoroutineScope, onResult: (String) -> Unit) {
    val profile = store.profile()
    scope.launch {
        try {
            if (!profile.canSchedule(day.iso) || java.time.LocalDate.now().toString() >= profile.goalDate) {
                onResult("该日期不在本期训练范围内")
                return@launch
            }
            val payloads = GarminWorkouts.buildPayloads(day, profile)
            if (payloads.length() == 0) {
                onResult("今日没有可推送到佳明的训练")
                return@launch
            }
            val res = withContext(Dispatchers.IO) { garmin.pushWorkouts(payloads.toString(), day.iso) }
            val results = res.optJSONArray("results") ?: JSONArray()
            val ok = (0 until results.length()).count { results.optJSONObject(it)?.optBoolean("ok", false) == true }
            val firstError = (0 until results.length()).firstNotNullOfOrNull { i ->
                val row = results.optJSONObject(i) ?: return@firstNotNullOfOrNull null
                if (row.optBoolean("ok", false)) null else row.optString("error", "").ifBlank { null }
            }
            onResult(
                if (ok == payloads.length() && ok == results.length()) "佳明已排程 $ok 个训练，请在佳明端确认设备同步"
                else "已排程 $ok/${payloads.length()} 个训练" + (firstError?.let { "：$it" } ?: "")
            )
        } catch (e: Exception) {
            onResult("推送失败：${e.message ?: "未知错误"}")
        }
    }
}

object GarminWorkouts {
    private fun sportType(key: String): JSONObject = when (key) {
        "running" -> JSONObject().put("sportTypeId", 1).put("sportTypeKey", "running").put("displayOrder", 1)
        "strength" -> JSONObject().put("sportTypeId", 5).put("sportTypeKey", "strength_training").put("displayOrder", 3)
        else -> JSONObject().put("sportTypeId", 3).put("sportTypeKey", "other").put("displayOrder", 13)
    }

    private fun stepType(type: String): JSONObject = when (type) {
        "warmup" -> JSONObject().put("stepTypeId", 1).put("stepTypeKey", "warmup").put("displayOrder", 1)
        "cooldown" -> JSONObject().put("stepTypeId", 2).put("stepTypeKey", "cooldown").put("displayOrder", 2)
        "recovery" -> JSONObject().put("stepTypeId", 4).put("stepTypeKey", "recovery").put("displayOrder", 4)
        else -> JSONObject().put("stepTypeId", 3).put("stepTypeKey", "interval").put("displayOrder", 3)
    }

    private fun step(order: Int, desc: String, sec: Int, lap: Boolean, type: String, hr: Pair<Int, Int>?): JSONObject {
        return JSONObject().apply {
            put("type", "ExecutableStepDTO")
            put("stepId", JSONObject.NULL)
            put("stepOrder", order)
            put("stepType", stepType(type))
            put("childStepId", JSONObject.NULL)
            put("description", desc.take(20).ifBlank { null } ?: JSONObject.NULL)
            put("endCondition", if (lap) {
                JSONObject().put("conditionTypeId", 1).put("conditionTypeKey", "lap.button").put("displayOrder", 1).put("displayable", true)
            } else {
                JSONObject().put("conditionTypeId", 2).put("conditionTypeKey", "time").put("displayOrder", 2).put("displayable", true)
            })
            put("endConditionValue", if (lap) JSONObject.NULL else sec.coerceAtLeast(1).toDouble())
            put("preferredEndConditionUnit", JSONObject.NULL)
            put("endConditionCompare", JSONObject.NULL)
            put("targetType", if (hr != null) {
                JSONObject().put("workoutTargetTypeId", 4).put("workoutTargetTypeKey", "heart.rate.zone").put("displayOrder", 4)
            } else {
                JSONObject().put("workoutTargetTypeId", 1).put("workoutTargetTypeKey", "no.target").put("displayOrder", 1)
            })
            put("targetValueOne", hr?.first ?: JSONObject.NULL)
            put("targetValueTwo", hr?.second ?: JSONObject.NULL)
            put("targetValueUnit", JSONObject.NULL)
            put("zoneNumber", JSONObject.NULL)
            put("secondaryTargetType", JSONObject.NULL)
            put("secondaryTargetValueOne", JSONObject.NULL)
            put("secondaryTargetValueTwo", JSONObject.NULL)
            put("secondaryTargetValueUnit", JSONObject.NULL)
            put("secondaryZoneNumber", JSONObject.NULL)
            put("endConditionZone", JSONObject.NULL)
            put("strokeType", JSONObject().put("strokeTypeId", 0).put("strokeTypeKey", JSONObject.NULL).put("displayOrder", 0))
            put("equipmentType", JSONObject().put("equipmentTypeId", 0).put("equipmentTypeKey", JSONObject.NULL).put("displayOrder", 0))
            put("category", JSONObject.NULL)
            put("exerciseName", JSONObject.NULL)
            put("workoutProvider", JSONObject.NULL)
            put("providerExerciseSourceId", JSONObject.NULL)
            put("weightValue", JSONObject.NULL)
            put("weightUnit", JSONObject.NULL)
        }
    }

    fun buildPayloads(day: PlanDay, profile: Profile): JSONArray {
        val out = JSONArray()
        if (day.isNotice || !profile.canSchedule(day.iso)) return out
        for (item in day.items) {
            if (item.type == "rest") continue
            val date = day.iso.drop(5)
            val desc = item.title + if (item.note.isNotBlank()) " · ${item.note}" else ""
            if (item.segs.isNotEmpty()) {
                val isRun = item.type == "running" || item.segs.any { it.zone == "run" || it.zone == "walk" }
                val sport = sportType(if (isRun) "running" else "other")
                val steps = JSONArray()
                item.segs.forEachIndexed { i, sg ->
                    val st = when {
                        sg.label.contains("冷身") -> "cooldown"
                        sg.label.contains("热身") -> "warmup"
                        sg.zone == "rec" || sg.zone == "walk" -> "recovery"
                        else -> "interval"
                    }
                    val hr = if (isRun && sg.zone == "rec") null else PlanEngine.hrRange(profile, sg.zone)
                    val label = sg.suggestedPace?.let { "$it/km ${sg.label}" } ?: sg.label
                    steps.put(step(i + 1, label, sg.seconds, false, st, hr))
                }
                out.put(JSONObject().apply {
                    put("workoutName", "Pace Elite $date ${item.short.ifBlank { item.title }}".take(80))
                    put("description", desc)
                    put("sportType", sport)
                    put("workoutSegments", JSONArray().put(segment(1, sport, steps)))
                })
            } else if (item.list.isNotEmpty()) {
                val sport = sportType("strength")
                val steps = JSONArray()
                item.list.forEachIndexed { i, si ->
                    val base = si.name.split("｜")[0].replace(Regex("\\s*\\d+×\\d+.*$"), "").trim()
                    val name = base.ifBlank { "动作 ${i + 1}" }
                    steps.put(step(i + 1, "$name ${si.detail}", 60, true, "interval", null))
                }
                out.put(JSONObject().apply {
                    put("workoutName", "Pace Elite $date ${item.short.ifBlank { item.title }}".take(80))
                    put("description", desc)
                    put("sportType", sport)
                    put("workoutSegments", JSONArray().put(segment(1, sport, steps)))
                })
            }
        }
        return out
    }

    private fun segment(order: Int, sport: JSONObject, steps: JSONArray): JSONObject = JSONObject().apply {
        put("segmentOrder", order)
        put("sportType", sport)
        put("poolLengthUnit", JSONObject.NULL)
        put("poolLength", JSONObject.NULL)
        put("avgTrainingSpeed", JSONObject.NULL)
        put("estimatedDurationInSecs", JSONObject.NULL)
        put("estimatedDistanceInMeters", JSONObject.NULL)
        put("estimatedDistanceUnit", JSONObject.NULL)
        put("estimateType", JSONObject.NULL)
        put("description", JSONObject.NULL)
        put("workoutSteps", steps)
    }
}
