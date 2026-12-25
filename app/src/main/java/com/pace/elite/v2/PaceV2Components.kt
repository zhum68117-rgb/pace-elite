package com.pace.elite.v2

import com.pace.elite.PaceBrandMark
import androidx.compose.foundation.layout.BoxWithConstraints
import com.pace.elite.SpaceMono
import com.pace.elite.PaceDotIcon
import com.pace.elite.PaceDotGlyph
import com.pace.elite.LocalPaceHaptics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Arrangement
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import com.pace.elite.GarminService
import com.pace.elite.GarminWorkouts
import com.pace.elite.PaceBackHandler
import com.pace.elite.PaceButton
import com.pace.elite.PaceN
import com.pace.elite.PaceStore
import com.pace.elite.canSchedule
import com.pace.elite.PaceT
import com.pace.elite.V4AppBar
import com.pace.elite.V4IconKind
import com.pace.elite.elasticPress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * v2 场景壳：退出动画期间屏蔽旧页面 pointer 输入（与旧 PaceScene 的 guard 行为一致），
 * 并给每个页面（含 tab 根）铺一层不透明 PaceBackground，避免转场时透字。
 */
@Composable
internal fun V2Scene(
    nav: NavHostController,
    entry: NavBackStackEntry,
    dark: Boolean,
    tab: Int,
    content: @Composable () -> Unit
) {
    val active = nav.currentBackStackEntry?.id == entry.id
    val guard = if (active) Modifier else Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }
    Box(Modifier.fillMaxSize().then(guard)) {
        com.pace.elite.PaceBackground(Modifier.fillMaxSize(), dark, tab)
        Box(Modifier.fillMaxSize().statusBarsPadding().clipToBounds()) { content() }
    }
}

/** v2 顶栏：与旧 PaceHeader 的标题/图标映射一字不差（tab 0 为品牌头，tab 3 带设置入口）。 */
@Composable
internal fun V2Header(headerKey: String, dark: Boolean, onBack: () -> Unit, onSettings: () -> Unit) {
    if (headerKey.startsWith("page:")) {
        val page = headerKey.removePrefix("page:")
        val title = when (page) {
            "settings" -> "设置"
            "health", "healthMetric" -> "健康状态"
            "history" -> "训练记录"
            "detail" -> "训练详情"
            "hrzones" -> "心率区间"
            "profile" -> "个人资料"
            "template" -> "训练模板"
            "ai" -> "AI 教练配置"
            "memory" -> "教练记忆"
            "training" -> "训练状态"
            "data" -> "数据备份与重置"
            "daily" -> "恢复数据"
            "override" -> "修改训练安排"
            "editDay" -> "编辑训练"
            else -> ""
        }
        val icon = when (page) {
            "settings" -> V4IconKind.Settings
            "health", "healthMetric" -> V4IconKind.Health
            "history" -> V4IconKind.History
            "detail" -> V4IconKind.Run
            "hrzones" -> V4IconKind.Zones
            "profile" -> V4IconKind.Profile
            "template" -> V4IconKind.Template
            "ai" -> V4IconKind.Ai
            "memory" -> V4IconKind.Ai
            "training" -> V4IconKind.TrainingLoad
            "data" -> V4IconKind.Backup
            "daily" -> V4IconKind.Calendar
            "override" -> V4IconKind.Calendar
            "editDay" -> V4IconKind.Calendar
            else -> V4IconKind.Info
        }
        V4AppBar(title, dark, onBack = onBack, icon = icon)
    } else {
        val tab = headerKey.removePrefix("tab:").toIntOrNull() ?: 0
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

/** 佳明中国区登录全屏层（从旧 PaceApp 的 private GarminLoginDialog 复制的等价实现）。 */
@Composable
internal fun V2GarminLogin(onDismiss: () -> Unit, onTicket: (String) -> Unit) {
    var loginError by remember { mutableStateOf<String?>(null) }
    val colors = MiuixTheme.colorScheme
    val isDark = colors.onBackground.luminance() > .5f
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
                Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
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

/** 推课表到佳明（从旧 PaceApp 的 private pushWorkout 复制）。 */
internal fun v2PushWorkout(store: PaceStore, garmin: GarminService, day: com.pace.elite.PlanDay, scope: kotlinx.coroutines.CoroutineScope, onResult: (String) -> Unit) {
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

/** 平板宽屏左侧导航栏：品牌在顶、导航自上而下、日期落底，保持 Nothing 单色工业风。 */
@Composable
internal fun V2WideNavRail(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    dark: Boolean,
    modifier: Modifier = Modifier
) {
    val haptics = LocalPaceHaptics.current
    val border = PaceN.border(dark)
    val items = listOf(
        Triple(PaceDotGlyph.Home, "HOME", "主页"),
        Triple(PaceDotGlyph.Calendar, "TRAIN", "训练"),
        Triple(PaceDotGlyph.Chat, "COACH", "教练"),
        Triple(PaceDotGlyph.User, "ME", "我的")
    )
    Column(
        modifier.width(84.dp).fillMaxHeight().background(PaceN.bg(dark))
            .drawBehind {
                drawLine(border, Offset(size.width, 0f), Offset(size.width, size.height), 1.dp.toPx())
            }
            .statusBarsPadding().navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(18.dp))
        PaceBrandMark(Modifier.size(36.dp), 9.dp)
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(border))
        Spacer(Modifier.height(10.dp))
        items.forEachIndexed { i, (glyph, label, desc) ->
            val selected = i == selectedIndex
            val ink = if (selected) PaceN.display(dark) else PaceN.secondary(dark)
            Column(
                Modifier.heightIn(min = 80.dp).fillMaxWidth()
                    .selectable(selected = selected, role = Role.Tab) {
                        if (!selected) { haptics.tick(); onSelect(i) }
                    }
                    .semantics { contentDescription = desc },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                PaceDotIcon(glyph, ink, Modifier.size(26.dp))
                Spacer(Modifier.height(4.dp))
                Text(
                    label, color = ink, fontSize = 10.sp, fontFamily = SpaceMono,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    letterSpacing = 1.2.sp, maxLines = 1
                )
                Spacer(Modifier.height(4.dp))
                if (selected) {
                    Box(Modifier.size(5.dp).clip(CircleShape).background(PaceN.Accent))
                } else {
                    Spacer(Modifier.size(5.dp))
                }
            }
        }
        Spacer(Modifier.weight(1f))
        val now = java.time.LocalDate.now()
        Text(
            "${now.monthValue}.${now.dayOfMonth.toString().padStart(2, '0')}",
            color = PaceN.secondary(dark), style = PaceT.MonoBold, maxLines = 1
        )
        Spacer(Modifier.height(18.dp))
    }
}

/** 宽屏双栏：左栏宽度随屏幕变化，并带 1px 分隔线；紧凑平板左栏不小于 320dp。 */
@Composable
internal fun V2TwoPane(
    dark: Boolean,
    left: @Composable () -> Unit,
    right: @Composable () -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val leftWidth = (maxWidth * 0.42f).coerceIn(320.dp, 440.dp)
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.width(leftWidth).fillMaxHeight()) { left() }
            Box(Modifier.width(1.dp).fillMaxHeight().background(PaceN.border(dark)))
            Box(Modifier.weight(1f).fillMaxHeight()) { right() }
        }
    }
}
