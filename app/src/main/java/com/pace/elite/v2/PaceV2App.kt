package com.pace.elite.v2

import com.pace.elite.tabSwipe
import com.pace.elite.rememberPaceHaptics
import com.pace.elite.LocalPaceHaptics
import androidx.compose.foundation.layout.Row
import android.app.Activity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.pace.elite.CoachChatRunner
import com.pace.elite.CoachPlanRunner
import com.pace.elite.GarminService
import com.pace.elite.GlassPill
import com.pace.elite.LocalRealGlass
import com.pace.elite.PaceBackground
import com.pace.elite.PaceN
import com.pace.elite.PaceNotify
import com.pace.elite.PaceStatusWidget
import com.pace.elite.PaceStore
import com.pace.elite.PaceTabBar
import com.pace.elite.PaceWidget
import com.pace.elite.PlanEngine
import com.pace.elite.canSchedule
import com.pace.elite.dateNotice
import com.pace.elite.dayForDate
import com.pace.elite.flatHeader
import com.pace.elite.garminNeedsFullHistory
import com.pace.elite.indexForDate
import com.pace.elite.mergeRacePredictions
import com.pace.elite.profileProblem
import com.pace.elite.v2.data.DefaultActivityStateRepository
import com.pace.elite.v2.data.DefaultAppStateRepository
import com.pace.elite.v2.data.DefaultCoachStateRepository
import com.pace.elite.v2.data.DefaultSecondaryStateRepository
import com.pace.elite.v2.data.DefaultSettingsStateRepository
import com.pace.elite.v2.feature.onboarding.OnboardingRoute
import com.pace.elite.v2.feature.onboarding.OnboardingRuntime
import com.pace.elite.v2.feature.home.HomeRoute
import com.pace.elite.v2.feature.home.HomeRuntime
import com.pace.elite.v2.feature.coach.CoachRoute
import com.pace.elite.v2.feature.coach.CoachRuntime
import com.pace.elite.v2.feature.health.HealthRoute
import com.pace.elite.v2.feature.health.HealthRuntime
import com.pace.elite.v2.feature.history.HistoryRoute
import com.pace.elite.v2.feature.history.HistoryRuntime
import com.pace.elite.v2.feature.activity.ActivityDetailRoute
import com.pace.elite.v2.feature.activity.ActivityDetailRuntime
import com.pace.elite.v2.feature.profile.ProfileRoute
import com.pace.elite.v2.feature.profile.ProfileRuntime
import com.pace.elite.v2.feature.template.TemplateRoute
import com.pace.elite.v2.feature.ai.AiConfigRoute
import com.pace.elite.v2.feature.ai.AiConfigRuntime
import com.pace.elite.v2.feature.ai.CoachMemoryRoute
import com.pace.elite.v2.feature.status.TrainingStatusRoute
import com.pace.elite.v2.feature.status.TrainingStatusRuntime
import com.pace.elite.v2.feature.hrzones.HrZonesRoute
import com.pace.elite.v2.feature.backup.DataBackupRoute
import com.pace.elite.v2.feature.daily.DailyLogRoute
import com.pace.elite.v2.feature.daily.DailyLogRuntime
import com.pace.elite.v2.feature.dayedit.DayEditorRoute
import com.pace.elite.v2.feature.dayedit.DayEditorRuntime
import com.pace.elite.v2.feature.train.TrainRoute
import com.pace.elite.v2.feature.train.TrainRuntime
import com.pace.elite.v2.feature.me.MeRoute
import com.pace.elite.v2.feature.me.MeRuntime
import com.pace.elite.v2.feature.settings.SettingsRoute
import com.pace.elite.v2.feature.settings.SettingsRuntime
import com.pace.elite.v2.motion.MotionSpec
import com.pace.elite.v2.motion.pagePopEnter
import com.pace.elite.v2.motion.pagePopExit
import com.pace.elite.v2.motion.pagePushEnter
import com.pace.elite.v2.motion.pagePushExit
import com.pace.elite.v2.motion.tabEnter
import com.pace.elite.v2.motion.tabExit
import com.pace.elite.v2.navigation.ActivityDetailRoute
import com.pace.elite.v2.navigation.AiConfigRoute
import com.pace.elite.v2.navigation.CoachMemoryRoute
import com.pace.elite.v2.navigation.CoachRoute
import com.pace.elite.v2.navigation.DailyLogRoute
import com.pace.elite.v2.navigation.DataBackupRoute
import com.pace.elite.v2.navigation.EditDayRoute
import com.pace.elite.v2.navigation.HealthGraph
import com.pace.elite.v2.navigation.HealthMetricRoute
import com.pace.elite.v2.navigation.HealthRoute
import com.pace.elite.v2.navigation.HistoryGraph
import com.pace.elite.v2.navigation.HistoryRoute
import com.pace.elite.v2.navigation.HomeRoute
import com.pace.elite.v2.navigation.HrZonesRoute
import com.pace.elite.v2.navigation.MeRoute
import com.pace.elite.v2.navigation.PagesGraph
import com.pace.elite.v2.navigation.ProfileRoute
import com.pace.elite.v2.navigation.SettingsRoute
import com.pace.elite.v2.navigation.TemplateRoute
import com.pace.elite.v2.navigation.TrainRoute
import com.pace.elite.v2.navigation.TrainingStatusRoute
import com.pace.elite.v2.navigation.isTabDestination
import com.pace.elite.v2.navigation.tabIndexOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme
import java.time.LocalDate

/**
 * Pace Elite v2 入口 —— 类型安全 Navigation Compose + 统一 MotionSpec。
 * 全部页面均使用 Route → ViewModel → immutable UiState → Stateless Screen。
 */
@Composable
fun PaceV2App(store: PaceStore, garmin: GarminService) {
    val systemDark = isSystemInDarkTheme()
    val theme = store.theme()
    val dark = when (theme) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }
    val ink = PaceN.display(dark)
    val hapticsEnabled = store.data.optJSONObject("ui")?.optBoolean("haptics", true) != false
    val haptics = rememberPaceHaptics(hapticsEnabled)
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
        val backdrop = rememberLayerBackdrop()
        val contentBackdrop = rememberLayerBackdrop()
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        val nav = rememberNavController()
        val appRepository = remember(store) { DefaultAppStateRepository(store) }
        val settingsRepository = remember(store, context) { DefaultSettingsStateRepository(store, context.applicationContext) }
        val backStackEntry by nav.currentBackStackEntryAsState()
        val wideScreen = LocalConfiguration.current.screenWidthDp >= 600

        var uiMsg by remember { mutableStateOf<String?>(null) }
        var syncing by remember { mutableStateOf(false) }
        var garminLogin by remember { mutableStateOf(false) }
        var dailyIso by remember { mutableStateOf<String?>(null) }
        var detailSummary by remember { mutableStateOf<JSONObject?>(null) }
        val activityRepository = remember(store, garmin) { DefaultActivityStateRepository(store, garmin) }
        var healthDetailKey by remember { mutableStateOf<String?>(null) }
        var selectedIso by remember { mutableStateOf(LocalDate.now().toString()) }
        var overrideIso by remember { mutableStateOf<String?>(null) }
        var garminPushBusy by remember { mutableStateOf(false) }
        val planRunner = remember(store, scope) { CoachPlanRunner(store, scope) }
        val chatRunner = remember(store, scope) { CoachChatRunner(store, scope) }
        val coachRepository = remember(store, chatRunner) { DefaultCoachStateRepository(store, chatRunner) }
        val secondaryRepository = remember(store, planRunner) { DefaultSecondaryStateRepository(store, planRunner) }
        val profile = store.profile()
        if (profileProblem(profile) != null) {
            OnboardingRoute(
                repository = secondaryRepository,
                runtime = OnboardingRuntime(todayIso = LocalDate.now().toString(), dark = dark)
            )
            return@MiuixTheme
        }
        val template = store.template()
        var calendarDate by remember { mutableStateOf(LocalDate.now().toString()) }
        LaunchedEffect(Unit) {
            while (true) {
                delay(30_000)
                val date = LocalDate.now().toString()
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
        // 桌面小组件 + 今日训练通知（与旧入口同一逻辑）。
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
                                    com.pace.elite.GarminFocusSync.current(synced) == null -> "已同步，佳明未返回训练重点"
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

        /* ------------------------------------------------------------ v2 导航助记符 */

        fun go(route: Any) { nav.navigate(route) }
        fun back() { nav.popBackStack() }

        fun selectTab(target: Int) {
            val route: Any = when (target) {
                0 -> HomeRoute
                1 -> TrainRoute
                2 -> CoachRoute
                else -> MeRoute
            }
            nav.navigate(route) {
                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }

        fun showToday() {
            if (weeks.isEmpty()) go(ProfileRoute) else {
                selectedIso = todayIso
                selectTab(1)
            }
        }

        fun openDetail(act: JSONObject) {
            detailSummary = act
            go(ActivityDetailRoute(act.optString("id")))
        }

        fun openHealth(metric: String) {
            val key = when (metric) {
                "" -> null
                "sleep" -> "sleepH"
                else -> metric
            }
            healthDetailKey = key
            if (key == null) {
                go(HealthRoute)
            } else {
                val cur = nav.currentBackStackEntry?.destination
                if (cur?.hasRoute<HealthRoute>() != true && cur?.hasRoute<HealthMetricRoute>() != true) go(HealthRoute)
                go(HealthMetricRoute(key))
            }
        }

        val dest: NavDestination? = backStackEntry?.destination
        val tabIndex = dest?.tabIndexOf() ?: 0
        val isTab = dest == null || dest.isTabDestination()
        val headerKey = headerKeyOf(dest)

        fun headerTransition(): androidx.compose.animation.ContentTransform =
            (fadeIn(tween(220, delayMillis = 50, easing = MotionSpec.Ease)) +
                slideInHorizontally(tween(220, delayMillis = 50, easing = MotionSpec.Ease)) { it / 14 }) togetherWith
                (fadeOut(tween(120, easing = MotionSpec.Ease)) +
                    slideOutHorizontally(tween(120, easing = MotionSpec.Ease)) { -it / 18 })

        // Nothing OS: no blur, no glass sampling.
        CompositionLocalProvider(LocalRealGlass provides false, LocalPaceHaptics provides haptics) {
            Box(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxSize().background(colors.background)) {
                    if (wideScreen) {
                        V2WideNavRail(
                            selectedIndex = tabIndex,
                            onSelect = { selectTab(it) },
                            dark = dark
                        )
                    }
                    Box(Modifier.weight(1f).fillMaxHeight().background(colors.background)) {
                    val twoPane = wideScreen && (
                        dest?.hasRoute<HealthMetricRoute>() == true ||
                        dest?.hasRoute<ActivityDetailRoute>() == true
                    )
                    PaceBackground(Modifier.fillMaxSize(), dark, tabIndex)
                    NavHost(
                        navController = nav,
                        startDestination = HomeRoute,
                        modifier = (if (wideScreen && !twoPane) Modifier.widthIn(max = 880.dp).fillMaxWidth().fillMaxHeight().align(Alignment.TopCenter) else Modifier.fillMaxSize())
                            .clipToBounds()
                            .tabSwipe(enabled = isTab && !garminLogin) { dir ->
                                val next = (tabIndex + dir).coerceIn(0, 3)
                                if (next != tabIndex) {
                                    haptics.tick()
                                    selectTab(next)
                                }
                            },
                        enterTransition = {
                            if (initialState.destination.isTabDestination() && targetState.destination.isTabDestination()) tabEnter() else pagePushEnter()
                        },
                        exitTransition = {
                            if (initialState.destination.isTabDestination() && targetState.destination.isTabDestination()) tabExit() else pagePushExit()
                        },
                        popEnterTransition = {
                            if (initialState.destination.isTabDestination() && targetState.destination.isTabDestination()) tabEnter() else pagePopEnter()
                        },
                        popExitTransition = {
                            if (initialState.destination.isTabDestination() && targetState.destination.isTabDestination()) tabExit() else pagePopExit()
                        }
                    ) {
                        /* ---------------- 一级 Tab ---------------- */
                        composable<HomeRoute> { entry ->
                            V2Scene(nav, entry, dark, 0) {
                                HomeRoute(
                                    repository = appRepository,
                                    runtime = HomeRuntime(
                                        todayIso = todayIso,
                                        syncing = syncing,
                                        pushing = garminPushBusy,
                                        dark = dark
                                    ),
                                    onOpenHealth = ::openHealth,
                                    onOpenTraining = ::showToday,
                                    onConnect = { garminLogin = true },
                                    onPushWorkout = {
                                        if (!garminPushBusy) {
                                            garminPushBusy = true
                                            v2PushWorkout(store, garmin, todayDay, scope) { msg ->
                                                showToast(msg)
                                                garminPushBusy = false
                                            }
                                        }
                                    },
                                    onRecoverySaved = { iso ->
                                        showToast("恢复记录已保存")
                                        if (profile.canSchedule(iso) && profile.canSchedule(todayIso)) runCoachAi()
                                    },
                                    onRecoveryCleared = { showToast("已清空当日数据") }
                                )
                            }
                        }
                        composable<TrainRoute> { entry ->
                            V2Scene(nav, entry, dark, 1) {
                                TrainRoute(
                                    repository = appRepository,
                                    runtime = TrainRuntime(
                                        todayIso = todayIso,
                                        selectedIso = selectedIso,
                                        pushing = garminPushBusy,
                                        dark = dark
                                    ),
                                    onSelectIso = { selectedIso = it },
                                    onOpenDaily = { dailyIso = it; go(DailyLogRoute(it)) },
                                    onOpenOverride = { overrideIso = it; go(EditDayRoute(it)) },
                                    onOpenActivity = { openDetail(it) },
                                    onPushWorkout = { target ->
                                        if (!garminPushBusy) {
                                            garminPushBusy = true
                                            v2PushWorkout(store, garmin, target, scope) { msg ->
                                                showToast(msg)
                                                garminPushBusy = false
                                            }
                                        }
                                    },
                                    onOpenProfile = { go(ProfileRoute) },
                                    onMessage = ::showToast
                                )
                            }
                        }
                        composable<CoachRoute> { entry ->
                            V2Scene(nav, entry, dark, 2) {
                                CoachRoute(
                                    repository = coachRepository,
                                    runtime = CoachRuntime(todayIso = todayIso, dark = dark),
                                    onOpenAi = { go(AiConfigRoute) },
                                    onOpenTrainingStatus = { go(TrainingStatusRoute) },
                                    onRecovery = { dailyIso = todayIso; go(DailyLogRoute(todayIso)) },
                                    onOpenTraining = ::showToday
                                )
                            }
                        }
                        composable<MeRoute> { entry ->
                            V2Scene(nav, entry, dark, 3) {
                                MeRoute(
                                    repository = appRepository,
                                    runtime = MeRuntime(dark = dark, syncing = syncing),
                                    onSync = { doSync(fullHistory = true) },
                                    onConnect = { garminLogin = true },
                                    onOpenProfile = { go(ProfileRoute) },
                                    onOpenHealth = ::openHealth,
                                    onOpenHistory = { go(HistoryRoute) },
                                    onOpenActivity = { openDetail(it) }
                                )
                            }
                        }

                        /* ---------------- 二级页 nested graph ---------------- */
                        navigation<PagesGraph>(startDestination = SettingsRoute) {
                            composable<SettingsRoute> { entry ->
                                V2Scene(nav, entry, dark, tabIndex) {
                                    SettingsRoute(
                                        repository = settingsRepository,
                                        runtime = SettingsRuntime(dark = dark, syncing = syncing),
                                        onSync = { doSync(fullHistory = true) },
                                        onConnect = { garminLogin = true },
                                        onLogout = { garmin.logout(); store.garminLogout(); showToast("已退出佳明账号") },
                                        onOpenTemplate = { go(TemplateRoute) },
                                        onOpenAi = { go(AiConfigRoute) },
                                        onOpenData = { go(DataBackupRoute) },
                                        onOpenHrZones = { go(HrZonesRoute) },
                                        onMessage = ::showToast
                                    )
                                }
                            }
                            composable<ProfileRoute> { entry ->
                                V2Scene(nav, entry, dark, tabIndex) {
                                    ProfileRoute(
                                        repository = secondaryRepository,
                                        runtime = ProfileRuntime(todayIso = todayIso, syncing = syncing, dark = dark),
                                        onSync = { isConnected ->
                                            if (isConnected) doSync(includeProfile = true, fullHistory = true) else garminLogin = true
                                        },
                                        onSaved = { p ->
                                            if (profile.goalDate != p.goalDate || profile.startDate != p.startDate) {
                                                selectedIso = todayIso
                                                back()
                                            }
                                            showToast("个人设置已保存")
                                            runCoachAi(reassess = true)
                                        }
                                    )
                                }
                            }
                            composable<TemplateRoute> { entry ->
                                V2Scene(nav, entry, dark, tabIndex) {
                                    TemplateRoute(
                                        repository = secondaryRepository,
                                        dark = dark,
                                        onSaved = {
                                            showToast("训练模板已保存")
                                            runCoachAi()
                                        }
                                    )
                                }
                            }
                            composable<AiConfigRoute> { entry ->
                                V2Scene(nav, entry, dark, tabIndex) {
                                    AiConfigRoute(
                                        repository = secondaryRepository,
                                        runtime = AiConfigRuntime(todayIso = todayIso, dark = dark),
                                        onOpenMemory = { go(CoachMemoryRoute) },
                                        onMessage = ::showToast
                                    )
                                }
                            }
                            composable<CoachMemoryRoute> { entry ->
                                V2Scene(nav, entry, dark, tabIndex) {
                                    CoachMemoryRoute(
                                        repository = secondaryRepository,
                                        dark = dark,
                                        onMessage = ::showToast
                                    )
                                }
                            }
                            composable<TrainingStatusRoute> { entry ->
                                V2Scene(nav, entry, dark, tabIndex) {
                                    TrainingStatusRoute(
                                        repository = secondaryRepository,
                                        runtime = TrainingStatusRuntime(dark = dark, syncing = syncing),
                                        onSync = { if (connected) doSync(fullHistory = true) else garminLogin = true },
                                        onSyncPredictions = { if (connected) doSync(fromPredictions = true) else garminLogin = true },
                                        onOpenHistory = { go(HistoryRoute) }
                                    )
                                }
                            }
                            composable<HrZonesRoute> { entry ->
                                V2Scene(nav, entry, dark, tabIndex) {
                                    HrZonesRoute(repository = secondaryRepository, dark = dark)
                                }
                            }
                            composable<DataBackupRoute> { entry ->
                                V2Scene(nav, entry, dark, tabIndex) {
                                    DataBackupRoute(
                                        repository = secondaryRepository,
                                        dark = dark,
                                        onClearSession = { garmin.logout() },
                                        onMessage = ::showToast
                                    )
                                }
                            }
                            composable<DailyLogRoute> { entry ->
                                V2Scene(nav, entry, dark, tabIndex) {
                                    val iso = dailyIso ?: todayIso
                                    DailyLogRoute(
                                        repository = secondaryRepository,
                                        runtime = DailyLogRuntime(iso = iso, dark = dark),
                                        onSaved = { savedIso ->
                                            showToast("恢复记录已保存")
                                            if (profile.canSchedule(savedIso) && profile.canSchedule(todayIso)) runCoachAi()
                                            back()
                                        },
                                        onCleared = {
                                            back()
                                            showToast("已清空当日数据")
                                        }
                                    )
                                }
                            }
                            composable<EditDayRoute> { entry ->
                                V2Scene(nav, entry, dark, tabIndex) {
                                    val iso = overrideIso ?: selectedIso
                                    DayEditorRoute(
                                        repository = secondaryRepository,
                                        runtime = DayEditorRuntime(iso = iso, dark = dark),
                                        onDone = { msg ->
                                            selectedIso = iso
                                            back()
                                            showToast(msg)
                                        }
                                    )
                                }
                            }
                            navigation<HealthGraph>(startDestination = HealthRoute) {
                                composable<HealthRoute> { entry ->
                                    V2Scene(nav, entry, dark, tabIndex) {
                                        HealthRoute(
                                            repository = appRepository,
                                            runtime = HealthRuntime(dark = dark, detailKey = null),
                                            onMetric = { key ->
                                                if (key.isNotBlank()) {
                                                    healthDetailKey = key
                                                    go(HealthMetricRoute(key))
                                                }
                                            },
                                            onOpenDaily = { dailyIso = todayIso; go(DailyLogRoute(todayIso)) }
                                        )
                                    }
                                }
                                composable<HealthMetricRoute> { entry ->
                                    V2Scene(nav, entry, dark, tabIndex) {
                                        val detailKey = healthDetailKey ?: entry.toRoute<HealthMetricRoute>().key
                                        if (wideScreen) {
                                            V2TwoPane(
                                                dark = dark,
                                                left = {
                                                    HealthRoute(
                                                        repository = appRepository,
                                                        runtime = HealthRuntime(dark = dark, detailKey = null),
                                                        onMetric = { key -> healthDetailKey = key },
                                                        onOpenDaily = { dailyIso = todayIso; go(DailyLogRoute(todayIso)) },
                                                        viewModelKey = "health-overview",
                                                        compactPane = true
                                                    )
                                                },
                                                right = {
                                                    HealthRoute(
                                                        repository = appRepository,
                                                        runtime = HealthRuntime(dark = dark, detailKey = detailKey),
                                                        onMetric = { key -> healthDetailKey = key },
                                                        onOpenDaily = { dailyIso = todayIso; go(DailyLogRoute(todayIso)) },
                                                        viewModelKey = "health-detail"
                                                    )
                                                }
                                            )
                                        } else {
                                            HealthRoute(
                                                repository = appRepository,
                                                runtime = HealthRuntime(dark = dark, detailKey = detailKey),
                                                onMetric = { key -> healthDetailKey = key },
                                                onOpenDaily = { dailyIso = todayIso; go(DailyLogRoute(todayIso)) }
                                            )
                                        }
                                    }
                                }
                            }
                            navigation<HistoryGraph>(startDestination = HistoryRoute) {
                                composable<HistoryRoute> { entry ->
                                    V2Scene(nav, entry, dark, tabIndex) {
                                        HistoryRoute(
                                            repository = appRepository,
                                            runtime = HistoryRuntime(dark = dark),
                                            onOpenActivity = { openDetail(it) }
                                        )
                                    }
                                }
                                composable<ActivityDetailRoute> { entry ->
                                    V2Scene(nav, entry, dark, tabIndex) {
                                        val route = entry.toRoute<ActivityDetailRoute>()
                                        @Composable fun detail() {
                                            ActivityDetailRoute(
                                                repository = activityRepository,
                                                runtime = ActivityDetailRuntime(
                                                    activityId = route.activityId,
                                                    summary = detailSummary,
                                                    dark = dark
                                                )
                                            )
                                        }
                                        if (wideScreen) {
                                            V2TwoPane(
                                                dark = dark,
                                                left = {
                                                    HistoryRoute(
                                                        repository = appRepository,
                                                        runtime = HistoryRuntime(dark = dark),
                                                        onOpenActivity = { act ->
                                                            detailSummary = act
                                                            nav.navigate(ActivityDetailRoute(act.optString("id"))) {
                                                                popUpTo<ActivityDetailRoute> { inclusive = true }
                                                            }
                                                        }
                                                    )
                                                },
                                                right = { detail() }
                                            )
                                        } else {
                                            detail()
                                        }
                                    }
                                }
                            }
                        }
                    }
                Box(Modifier.align(Alignment.TopCenter)
                    .then(if (wideScreen && !twoPane) Modifier.widthIn(max = 880.dp).fillMaxWidth() else Modifier.fillMaxWidth())
                    .flatHeader(contentBackdrop, dark).statusBarsPadding().height(PaceN.HeaderHeight)) {
                    AnimatedContent(
                        targetState = headerKey,
                        modifier = Modifier.fillMaxSize().clipToBounds(),
                        transitionSpec = { headerTransition() },
                        label = "v2 header"
                    ) { key ->
                        V2Header(key, dark, onBack = { back() }, onSettings = { go(SettingsRoute) })
                    }
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = isTab && !wideScreen,
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                    enter = fadeIn(tween(MotionSpec.BAR, easing = MotionSpec.Ease)),
                    exit = fadeOut(tween(MotionSpec.BAR, easing = MotionSpec.Ease))
                ) {
                    PaceTabBar(
                        selectedIndex = tabIndex,
                        onSelect = { if (isTab) selectTab(it) },
                        backdrop = null,
                        dark = dark
                    )
                }
                AnimatedContent(
                    targetState = uiMsg, modifier = Modifier.align(Alignment.BottomCenter)
                        .navigationBarsPadding().padding(start = 18.dp, end = 18.dp, bottom = if (wideScreen) 20.dp else 86.dp),
                    transitionSpec = {
                        (slideInVertically(tween(240, easing = MotionSpec.Ease)) { it / 3 } + fadeIn(tween(180, easing = MotionSpec.Ease))) togetherWith
                            (slideOutVertically(tween(180, easing = MotionSpec.Ease)) { it / 4 } + fadeOut(tween(150, easing = MotionSpec.Ease)))
                    }, label = "v2 message"
                ) { message ->
                    if (message != null) GlassPill(contentBackdrop, dark) {
                        Text(message, color = if (dark) Color(0xFF0B0C0F) else Color.White, fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
                    }
                }
                }
            }
            AnimatedVisibility(
                visible = garminLogin,
                modifier = Modifier.fillMaxSize(),
                enter = fadeIn(tween(200, easing = MotionSpec.Ease)) +
                    scaleIn(tween(220, easing = MotionSpec.Ease), initialScale = 0.96f),
                exit = fadeOut(tween(160, easing = MotionSpec.Ease)) +
                    scaleOut(tween(180, easing = MotionSpec.Ease), targetScale = 0.96f),
                label = "v2 garmin login"
            ) {
                V2GarminLogin(
                    onDismiss = { garminLogin = false },
                    onTicket = { ticket ->
                        garminLogin = false
                        scope.launch {
                            try {
                                val owner = store.garminOwner()
                                withContext(Dispatchers.IO) { garmin.connectWithTicket(ticket, owner) }
                                store.refreshGarminStatus(garmin.status())
                                showToast("佳明已连接，开始同步…")
                                doSync(includeProfile = dest?.hasRoute<ProfileRoute>() == true)
                            } catch (e: Exception) { showToast("连接失败：${e.message ?: "错误"}") }
                        }
                    }
                )
            }
        }
    }
}
}

/** 顶层 headerKey（与旧 PaceRoute.key 语义一致：tab:N / page:name）。 */
private fun headerKeyOf(dest: NavDestination?): String = when {
    dest == null -> "tab:0"
    dest.hasRoute<HomeRoute>() -> "tab:0"
    dest.hasRoute<TrainRoute>() -> "tab:1"
    dest.hasRoute<CoachRoute>() -> "tab:2"
    dest.hasRoute<MeRoute>() -> "tab:3"
    dest.hasRoute<SettingsRoute>() -> "page:settings"
    dest.hasRoute<HealthRoute>() || dest.hasRoute<HealthMetricRoute>() -> "page:health"
    dest.hasRoute<HistoryRoute>() -> "page:history"
    dest.hasRoute<ActivityDetailRoute>() -> "page:detail"
    dest.hasRoute<HrZonesRoute>() -> "page:hrzones"
    dest.hasRoute<ProfileRoute>() -> "page:profile"
    dest.hasRoute<TemplateRoute>() -> "page:template"
    dest.hasRoute<AiConfigRoute>() -> "page:ai"
    dest.hasRoute<CoachMemoryRoute>() -> "page:memory"
    dest.hasRoute<TrainingStatusRoute>() -> "page:training"
    dest.hasRoute<DataBackupRoute>() -> "page:data"
    dest.hasRoute<DailyLogRoute>() -> "page:daily"
    dest.hasRoute<EditDayRoute>() -> "page:editDay"
    else -> "tab:0"
}
