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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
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
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun PaceApp(store: PaceStore, garmin: GarminService) {
    val systemDark = isSystemInDarkTheme()
    val theme = store.theme()
    val dark = when (theme) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }
    val ink = PaceN.display(dark)
    val scheme = if (dark) darkColorScheme(
        primary = ink,
        onPrimary = PaceN.bg(dark),
        primaryVariant = ink,
        primaryContainer = PaceN.Raised,
        background = PaceN.Black,
        onBackground = PaceN.PrimaryDark,
        onBackgroundVariant = PaceN.SecondaryDark,
        surface = PaceN.Surface,
        surfaceContainer = PaceN.Surface,
        surfaceContainerHigh = PaceN.Raised,
        onSurfaceContainerHigh = PaceN.PrimaryDark,
        outline = PaceN.Border,
        dividerLine = PaceN.Border
    ) else lightColorScheme(
        primary = ink,
        onPrimary = PaceN.bg(dark),
        primaryVariant = ink,
        primaryContainer = PaceN.RaisedLight,
        background = PaceN.Paper,
        onBackground = PaceN.PrimaryLight,
        onBackgroundVariant = PaceN.SecondaryLight,
        surface = PaceN.Card,
        surfaceContainer = PaceN.Card,
        surfaceContainerHigh = PaceN.RaisedLight,
        onSurfaceContainerHigh = PaceN.PrimaryLight,
        outline = PaceN.BorderLight,
        dividerLine = PaceN.BorderLight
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
        // 大屏 / 横屏：内容限制在 600dp 居中列，避免整行被拉伸；手机竖屏不受影响。
        val wideScreen = LocalConfiguration.current.screenWidthDp >= 600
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
        val chatRunner = remember(store, scope) { CoachChatRunner(store, scope) }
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
        val todayDone = store.done(todayIso)
        val notifyEnabled = store.data.optJSONObject("notify")?.optBoolean("enabled", false) == true
        // 桌面小组件（今日课表 + 今日状态）+ 今日训练通知：跟着课表 / 恢复灯 / 健康数据 / 完成状态刷新（IO 线程）。
        LaunchedEffect(todayDay.iso, todayDay.calendarTitle, todayDay.workoutDescription, todayDay.dynStatus, todayDone, notifyEnabled, store.data) {
            withContext(Dispatchers.IO) {
                val info = PaceWidget.infoFor(todayDay, todayDone)
                PaceWidget.push(context, info)
                PaceStatusWidget.push(context, PaceStatusWidget.infoFor(store.data, profile, todayDay))
                if (notifyEnabled) {
                    PaceNotify.publish(context, info.title, info.detail, PaceWidget.statusLabel(info.status).first)
                    PaceNotify.scheduleReminder(context)
                } else {
                    PaceNotify.cancel(context)
                }
            }
        }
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

        fun doSync(
            includeProfile: Boolean = false, fromPredictions: Boolean = false,
            fullHistory: Boolean = false, silent: Boolean = false
        ) {
            if (syncing) return
            syncing = true
            scope.launch {
                try {
                    val owner = store.garminOwner()
                    val storedGarmin = store.data.optJSONObject("garmin")
                    val lastSync = storedGarmin?.optString("lastSync", "") ?: ""
                    // 自动同步只拉 lastSync 之后的新数据；手动「全部同步」或历史尚未补齐时才整段回填。
                    val needFullHistory = garminNeedsFullHistory(
                        fullHistory,
                        storedGarmin?.optBoolean("historyComplete", false) == true,
                        storedGarmin?.optInt("historyVersion", 0) ?: 0
                    )
                    val result = withContext(Dispatchers.IO) {
                        if (fromPredictions) garmin.refreshPredictions()
                        else garmin.performGarminSync(60, lastSync, includeProfile, needFullHistory)
                    }
                    if (owner != store.garminOwner() || store.data.optJSONObject("garmin")?.optBoolean("connected") != true) {
                        if (!silent) showToast("佳明连接已更改，未合并此次结果")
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
                        val historyNotice = result.optString("historyNotice", "")
                        val synced = store.data.optJSONObject("garmin")
                        if (!silent) showToast(warning.ifBlank {
                            historyNotice.ifBlank {
                                when {
                                    includeProfile -> "已同步，请核对可用资料后填入"
                                    fullHistory -> "已同步全部历史记录"
                                    synced?.optBoolean("trainingFocusCached") == true -> "已同步，训练重点沿用上次记录"
                                    GarminFocusSync.current(synced) == null -> "已同步，佳明未返回训练重点"
                                    else -> "已同步佳明数据和训练重点"
                                }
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
                    if (!silent) showToast("同步失败：${e.message ?: "未知错误"}")
                } finally {
                    syncing = false
                }
            }
        }

        // 进入应用（含从后台回到前台）自动同步：只拉上次同步之后的新数据；60 秒内不重复触发。
        val lifecycleOwner = LocalLifecycleOwner.current
        val lastAutoSyncAt = remember { longArrayOf(0L) }
        LaunchedEffect(connected, lifecycleOwner) {
            if (!connected) return@LaunchedEffect
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                val now = System.currentTimeMillis()
                if (now - lastAutoSyncAt[0] >= 60_000L) {
                    lastAutoSyncAt[0] = now
                    doSync(silent = true)
                }
            }
        }

        val pendingStateDrop = remember { mutableStateListOf<String>() }
        fun goPage(target: String?) {
            // Saved state of a leaving page is dropped only after its exit transition has finished
            // (see the cleanup effect below) — removing it mid-transition resets the page's state while it is still visible.
            if (target == null) stack.page?.let { pendingStateDrop.add("page:$it") }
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
                // Metric detail is a real stack page so back returns cleanly to the overview.
                var next = stack
                if (next.page != "health" && next.page != "healthMetric") next = next.open("health")
                if (next.page == "health") next = next.open("healthMetric")
                stack = next
            }
        }
        fun back() { goPage(null) }
        val route = stack.current
        // Standard back only: no predictive gesture seeking. The page transition plays on commit.
        PaceBackHandler(enabled = stack.parent != null) { back() }
        // Keep outgoing detail / metric data composed until its exit transition has finished,
        // then release it together with the saved state of pages that are no longer on the stack.
        LaunchedEffect(route) {
            delay(PaceMotion.CLEANUP.toLong())
            if (!stack.containsPage("detail")) detailVisit = null
            if (!stack.containsPage("healthMetric")) healthDetailKey = null
            if (pendingStateDrop.isNotEmpty()) {
                for (key in pendingStateDrop.toList()) {
                    val name = key.removePrefix("page:")
                    if (!stack.containsPage(name)) {
                        savedRoutes.removeState(key)
                        pendingStateDrop.remove(key)
                    }
                }
            }
        }
        // Nothing OS: no blur, no glass sampling — backdrops are no longer captured.
        CompositionLocalProvider(LocalRealGlass provides false) {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().background(colors.background)) {
                    PaceBackground(Modifier.fillMaxSize(), dark, tab)
                    AnimatedContent(
                        targetState = route,
                        modifier = (if (wideScreen) Modifier.fillMaxHeight().widthIn(max = 600.dp).align(Alignment.TopCenter)
                            else Modifier.fillMaxSize()).clipToBounds(),
                        transitionSpec = { paceTransform(header = false) },
                        contentKey = { it.key },
                        label = "Pace content"
                    ) { scene ->
                        val target = scene.key
                        PaceScene(scene, tab, dark, savedRoutes, active = scene == route) {
                            if (target.startsWith("page:")) {
                                when (target.removePrefix("page:")) {
                                    "settings" -> V4SettingsScreen(
                                        store = store, dark = dark, profile = profile, template = template,
                                        connected = connected, garminState = garminState, syncing = syncing,
                                        onSync = { doSync(fullHistory = true) }, onConnect = { garminLogin = true },
                                        onLogout = { garmin.logout(); store.garminLogout(); showToast("已退出佳明账号") },
                                        onOpenTemplate = { goPage("template") },
                                        onOpenAi = { goPage("ai") }, onTheme = { store.setTheme(it) },
                                        onOpenData = { goPage("data") }, onOpenHrZones = { goPage("hrzones") },
                                        onMessage = ::showToast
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
                                        onSync = { if (connected) doSync(includeProfile = true, fullHistory = true) else garminLogin = true }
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
                                        store.saveTemplate(t)
                                        showToast("训练模板已保存")
                                        runCoachAi()
                                    }
                                    "ai" -> V4AiScreen(store, dark, backdrop, profile, planRunner, todayIso) { showToast(it) }
                                    "training" -> V4TrainingStatusScreen(
                                        store, dark, backdrop, profile, garminState, activities, health,
                                        goal = profile.goal,
                                        syncing = syncing, onSync = { if (connected) doSync(fullHistory = true) else garminLogin = true },
                                        onSyncPredictions = { if (connected) doSync(fromPredictions = true) else garminLogin = true },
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
                                    "editDay" -> {
                                        val iso = overrideIso ?: selectedIso
                                        V4DayEditorScreen(store, iso, profile, template, dark) { msg ->
                                            selectedIso = iso
                                            goPage(null)
                                            showToast(msg)
                                        }
                                    }
                                }
                            } else {
                                when (target.removePrefix("tab:").toIntOrNull() ?: 0) {
                                    0 -> V4HomeScreen(
                                        store, dark, backdrop, profile, todayDay, weeks, todayWeek,
                                        connected, garminState, activities, health, syncing,
                                        garminPushBusy,
                                        onSync = { doSync(fullHistory = true) }, onConnect = { garminLogin = true },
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
                                        onOpenOverride = { overrideIso = it; goPage("editDay") },
                                        onOpenActivity = { openDetail(it) },
                                        onMessage = ::showToast,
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
                                        chatRunner = chatRunner,
                                        onOpenAi = { goPage("ai") },
                                        onOpenTrainingStatus = { goPage("training") },
                                        onRecovery = { dailyIso = todayIso; goPage("daily") },
                                        onSyncPredictions = { if (connected) doSync(fromPredictions = true) else garminLogin = true }, syncing = syncing,
                                        onOpenTraining = ::showToday
                                    )
                                    else -> V4MeScreen(
                                        store, dark, backdrop, profile, template, connected, garminState, activities, health,
                                        syncing, onSync = { doSync(fullHistory = true) }, onConnect = { garminLogin = true },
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
                Box(Modifier.align(Alignment.TopCenter)
                    .then(if (wideScreen) Modifier.widthIn(max = 600.dp).fillMaxWidth() else Modifier.fillMaxWidth())
                    .flatHeader(contentBackdrop, dark).statusBarsPadding().height(PaceN.HeaderHeight)) {
                    AnimatedContent(
                        targetState = route,
                        modifier = Modifier.fillMaxSize().clipToBounds(),
                        transitionSpec = { paceTransform(header = true) },
                        contentKey = { it.key },
                        label = "Pace header"
                    ) { scene ->
                        PaceHeader(scene, dark, onBack = { if (stack.current == scene) back() },
                            onSettings = { if (stack.current == scene) goPage("settings") })
                    }
                }
                AnimatedVisibility(
                    visible = page == null,
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .then(if (wideScreen) Modifier.widthIn(max = 600.dp).fillMaxWidth() else Modifier.fillMaxWidth()),
                    enter = fadeIn(tween(PaceMotion.BAR, easing = PaceEase)),
                    exit = fadeOut(tween(PaceMotion.BAR, easing = PaceEase))
                ) {
                    PaceTabBar(
                        selectedIndex = tab,
                        onSelect = { if (page == null) selectTab(it) },
                        backdrop = null,
                        dark = dark
                    )
                }
                AnimatedContent(
                    targetState = uiMsg, modifier = Modifier.align(Alignment.BottomCenter)
                        .navigationBarsPadding().padding(start = 18.dp, end = 18.dp, bottom = 86.dp),
                    transitionSpec = {
                        (slideInVertically(tween(240, easing = PaceEase)) { it / 3 } + fadeIn(tween(180, easing = PaceEase))) togetherWith
                            (slideOutVertically(tween(180, easing = PaceEase)) { it / 4 } + fadeOut(tween(150, easing = PaceEase)))
                    }, label = "Pace message"
                ) { message ->
                    if (message != null) GlassPill(contentBackdrop, dark) {
                        Text(message, color = if (dark) Color(0xFF0B0C0F) else Color.White, fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
                    }
                }
            }
            AnimatedVisibility(
                visible = garminLogin,
                modifier = Modifier.fillMaxSize(),
                enter = fadeIn(tween(200, easing = PaceEase)) +
                    slideInHorizontally(tween(280, easing = PaceEase)) { (it * .10f).toInt() },
                exit = fadeOut(tween(170, easing = PaceEase)) +
                    slideOutHorizontally(tween(220, easing = PaceEase)) { (it * .10f).toInt() },
                label = "Garmin login"
            ) {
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
        // Every page — tab roots included — paints an opaque paper layer so transitions never let
        // the outgoing page ghost through the incoming one.
        PaceBackground(Modifier.fillMaxSize(), dark, tab)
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
        "editDay" -> "编辑训练"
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
            "training" -> V4IconKind.TrainingLoad
            "data" -> V4IconKind.Backup
            "daily" -> V4IconKind.Calendar
            "override" -> V4IconKind.Calendar
            "editDay" -> V4IconKind.Calendar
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
                2 -> V4IconKind.Coach
                3 -> V4IconKind.Profile
                else -> null
            },
            brand = tab == 0
        )
    }
}

@Composable
internal fun PaceBackground(modifier: Modifier, dark: Boolean, tab: Int) {
    // Nothing OS: a flat paper tone with a very sparse dot field that only shows in the gaps
    // between opaque cards. No wash, no gradient, no bloom.
    val dot = if (dark) Color.White.copy(alpha = .18f) else Color.Black.copy(alpha = .075f)
    Canvas(modifier.background(PaceN.bg(dark))) {
        val step = 112.dp.toPx()
        val r = 1.15.dp.toPx()
        var y = step * .5f
        var row = 0
        while (y < size.height) {
            var x = step * .5f + if (row % 2 == 0) 0f else step * .5f
            while (x < size.width) {
                drawCircle(dot, r, Offset(x, y))
                x += step
            }
            y += step
            row++
        }
    }
}


@Composable
fun GlassPill(backdrop: LayerBackdrop?, dark: Boolean, content: @Composable () -> Unit) {
    // Toast: solid ink pill (inverted in dark mode) — the only fully inked surface in the app.
    val shape = RoundedCornerShape(PaceN.ControlRadius)
    Box(Modifier.clip(shape).background(PaceN.ink(dark)).padding(horizontal = 4.dp, vertical = 2.dp)) { content() }
}












@Composable
fun PaceButton(
    text: String, modifier: Modifier = Modifier, filled: Boolean = true, enabled: Boolean = true,
    signal: Boolean = false, dot: PaceDotGlyph? = null, onClick: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    val haptics = LocalPaceHaptics.current
    val dark = c.onBackground.luminance() > .5f
    val fg = when {
        !enabled -> PaceN.disabled(dark)
        signal -> Color.White
        filled -> PaceN.bg(dark)
        else -> c.onBackground
    }
    Box(modifier.defaultMinSize(minHeight = 44.dp).paceAction(filled, enabled, dark, signal)
        .clickable(enabled = enabled, role = androidx.compose.ui.semantics.Role.Button) { haptics.tap(); onClick() }
        .padding(vertical = 10.dp, horizontal = 18.dp), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (dot != null) {
                PaceDotIcon(dot, fg, Modifier.size(16.dp))
                Spacer(Modifier.width(7.dp))
            }
            Text(text.uppercase(), color = fg, style = PaceT.Label.copy(fontSize = 13.sp, letterSpacing = 0.06.em),
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun TrainScreen(
    store: PaceStore, dark: Boolean, backdrop: LayerBackdrop?, weeks: List<PlanWeek>, weekIndex: Int, week: PlanWeek?, day: PlanDay, todayIso: String,
    connected: Boolean, pushing: Boolean,
    onSelectIso: (String) -> Unit, onSelectWeek: (Int) -> Unit, onOpenDaily: (String) -> Unit,
    onOpenOverride: (String) -> Unit, onPushWorkout: () -> Unit, onDone: () -> Unit, onProfile: () -> Unit,
    onOpenActivity: (JSONObject) -> Unit, onMessage: (String) -> Unit
) {
    val profile = store.profile()
    val scope = rememberCoroutineScope()
    val ai = store.data.optJSONObject("ai") ?: JSONObject()
    val aiReady = store.aiKey().isNotEmpty()
    var reviewing by remember { mutableStateOf(false) }
    val linkedId = store.activityLink(day.iso)
    val allActs = store.data.optJSONObject("garmin")?.optJSONArray("activities") ?: JSONArray()
    val dayActs = remember(allActs, day.iso) {
        (0 until allActs.length()).mapNotNull { allActs.optJSONObject(it) }
            .filter { it.optString("date", it.optString("start", "").take(10)) == day.iso }
            .sortedByDescending { it.optString("start", it.optString("date", "")) }
    }
    val linked = remember(allActs, linkedId) {
        if (linkedId.isEmpty()) null
        else (0 until allActs.length()).mapNotNull { allActs.optJSONObject(it) }.firstOrNull { it.optString("id", "") == linkedId }
    }
    val review = store.dayReview(day.iso)?.takeIf { linkedId.isNotEmpty() && it.optString("activityId", "") == linkedId }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp).pullRebound(),
        contentPadding = PaddingValues(top = PaceN.PageTop, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(32.dp)
    ) {
        if (week == null) {
            item {
                TrainBoundarySection(day, dark, onDaily = { onOpenDaily(day.iso) }, onProfile = onProfile)
            }
            return@LazyColumn
        }
        item {
            TrainWeekSection(
                week, weekIndex, weeks.size, day, dark, store, profile, todayIso,
                onSelectIso = onSelectIso, onSelectWeek = onSelectWeek
            )
        }
        if (day.isNotice) {
            item {
                TrainBoundarySection(day, dark, onDaily = { onOpenDaily(day.iso) }, onProfile = onProfile)
            }
            return@LazyColumn
        }
        item {
            TrainDaySection(
                day, dark, done = store.done(day.iso), connected = connected, pushing = pushing,
                todayIso = todayIso, profile = profile,
                onDone = onDone, onOpenOverride = { onOpenOverride(day.iso) },
                onOpenDaily = { onOpenDaily(day.iso) }, onPushWorkout = onPushWorkout,
                onRevertDay = {
                    store.clearDayPlan(day.iso)
                    onMessage("已还原为默认课表")
                }
            )
        }
        item {
            if (!day.isRestDay) {
                TrainActualSection(
                    day, dark, dayActs, linked, review, reviewing, aiReady,
                    onLink = { id -> store.setActivityLink(day.iso, id) },
                    onReview = {
                        val act = linked ?: return@TrainActualSection
                        reviewing = true
                        scope.launch {
                            val msg = try {
                                reviewLinkedActivity(store, profile, store.template(), day.iso, act.optString("id", ""))
                            } catch (c: kotlinx.coroutines.CancellationException) {
                                throw c
                            } catch (e: Exception) {
                                "AI 评判失败：" + (e.message ?: "请稍后重试")
                            }
                            reviewing = false
                            onMessage(msg)
                        }
                    },
                    onOpenActivity = onOpenActivity
                )
            }
        }
        item {
            TrainSessionSection(day, profile, dark)
        }
    }
}






// ---- Dialogs ----

@Composable
private fun Modifier.dialogPanelShape(dark: Boolean): Modifier {
    val shape = RoundedCornerShape(PaceN.CardRadius)
    return this.clip(shape).background(PaceN.surface(dark)).border(1.dp, PaceN.borderVisible(dark), shape)
}


















@Composable
private fun GarminLoginDialog(onDismiss: () -> Unit, onTicket: (String) -> Unit) {
    var loginError by remember { mutableStateOf<String?>(null) }
    val colors = MiuixTheme.colorScheme
    val isDark = colors.onBackground.luminance() > .5f
    val scope = rememberCoroutineScope()
    PaceBackHandler { onDismiss() }
    Box(Modifier.fillMaxSize().background(colors.background)) {
        // Block touches that land on blank areas so the page underneath cannot react.
        Box(Modifier.matchParentSize().pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) awaitPointerEvent().changes.forEach { it.consume() }
            }
        })
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("连接佳明中国区账号", color = PaceN.display(isDark), style = PaceT.Subheading, modifier = Modifier.weight(1f))
                Box(
                    Modifier.elasticPress().clip(RoundedCornerShape(PaceN.ControlRadius))
                        .border(1.dp, PaceN.borderVisible(isDark), RoundedCornerShape(PaceN.ControlRadius))
                        .clickable { onDismiss() }.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("关闭", color = colors.onBackground, style = PaceT.Label)
                }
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
