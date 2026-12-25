package com.pace.elite

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalDate

/**
 * Settings, rebuilt as Screen → Section → Item/Atom.
 * Three sections: Connection, Preferences, Data. No cards; hairlines and whitespace only.
 */

@Composable
internal fun PaceChevron(color: Color) {
    Canvas(Modifier.size(10.dp, 14.dp)) {
        val stroke = 1.5.dp.toPx()
        drawLine(color, Offset(size.width * .25f, size.height * .18f), Offset(size.width * .75f, size.height * .50f), stroke, StrokeCap.Round)
        drawLine(color, Offset(size.width * .75f, size.height * .50f), Offset(size.width * .25f, size.height * .82f), stroke, StrokeCap.Round)
    }
}

@Composable
private fun PaceSettingsRow(
    title: String,
    dark: Boolean,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: String? = null,
    trailingColor: Color? = null,
    action: String? = null,
    actionColor: Color? = null,
    actionEnabled: Boolean = true,
    onAction: (() -> Unit)? = null,
    chevron: Boolean = false,
    enabled: Boolean = true,
    divider: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    val c = MiuixTheme.colorScheme
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp)
                .then(
                    if (onClick == null) Modifier else Modifier.elasticPress(enabled, .02f)
                        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                ).padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    title, color = if (enabled) c.onBackground else c.onBackgroundVariant,
                    style = PaceT.Body15, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        subtitle, color = c.onBackgroundVariant, style = PaceT.Meta,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!trailing.isNullOrBlank()) {
                Spacer(Modifier.width(12.dp))
                Text(
                    trailing, color = trailingColor ?: c.onBackgroundVariant, style = PaceT.Meta,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End
                )
            }
            if (action != null) {
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 44.dp)
                        .then(
                            if (onAction == null) Modifier else Modifier.elasticPress(actionEnabled, .03f)
                                .clickable(enabled = actionEnabled, role = Role.Button, onClick = onAction)
                        ).padding(horizontal = 4.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Text(
                        action,
                        color = if (!actionEnabled) c.onBackgroundVariant
                        else actionColor ?: PaceN.display(dark),
                        style = PaceT.Meta, maxLines = 1
                    )
                }
            }
            if (chevron) {
                Spacer(Modifier.width(10.dp))
                PaceChevron(c.onBackgroundVariant)
            }
        }
        if (divider) PaceHairline(dark)
    }
}

@Composable
internal fun SettingsConnectionSection(
    dark: Boolean,
    connected: Boolean,
    garminState: JSONObject,
    syncing: Boolean,
    importing: Boolean,
    hasAi: Boolean,
    aiModel: String,
    onSync: () -> Unit,
    onConnect: () -> Unit,
    onLogout: () -> Unit,
    onImport: () -> Unit,
    onOpenAi: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    val error = garminState.optString("error", "")
    val lastSync = garminState.optString("lastSync", "").replace("T", " ").take(16)
    val account = garminState.optString("account", "").ifBlank { "已连接" }
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("CONNECTION", PaceDotGlyph.Sync, dark)
        Spacer(Modifier.height(4.dp))
        PaceSettingsRow(
            title = "Garmin Connect 中国区",
            subtitle = if (connected) garminSyncLabel(lastSync, LocalDate.now()) else "未连接",
            action = if (syncing) "同步中…" else if (connected) "全部同步" else "连接",
            actionEnabled = !syncing,
            onAction = { if (connected) onSync() else onConnect() },
            dark = dark,
            divider = !connected
        )
        if (connected) {
            Text(
                "进入应用自动同步新数据；「全部同步」重新拉取完整历史记录。",
                color = c.onBackgroundVariant, style = PaceT.Meta.copy(lineHeight = 16.sp),
                modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
            )
            PaceHairline(dark)
        }
        if (error.isNotBlank()) {
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                PaceDotIcon(PaceDotGlyph.Alert, PaceN.accentText(dark), Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("同步提示：$error", color = PaceN.accentText(dark), style = PaceT.Meta)
            }
            PaceHairline(dark)
        }
        if (connected) {
            PaceSettingsRow(
                title = "佳明账号",
                subtitle = account,
                action = "退出",
                actionColor = PaceN.accentText(dark),
                onAction = onLogout,
                dark = dark
            )
        }
        PaceSettingsRow(
            title = "导入活动文件",
            subtitle = if (importing) "正在解析并导入…" else "FIT / TCX / GPX，可 ZIP 打包",
            action = if (importing) null else "选择文件",
            actionEnabled = !importing,
            onAction = if (importing) null else onImport,
            dark = dark
        )
        PaceSettingsRow(
            title = "DeepSeek AI 教练",
            subtitle = if (hasAi) aiModel.ifBlank { "已配置" } else "未配置",
            action = "配置",
            onAction = onOpenAi,
            dark = dark,
            divider = false
        )
    }
}

@Composable
internal fun SettingsPreferencesSection(
    dark: Boolean,
    theme: String,
    profile: Profile,
    template: TemplatePlan,
    onTheme: (String) -> Unit,
    onOpenTemplate: () -> Unit,
    onOpenHrZones: () -> Unit,
    notifyEnabled: Boolean = false,
    onNotify: (Boolean) -> Unit = {},
    showHaptics: Boolean = false,
    hapticsEnabled: Boolean = true,
    onHaptics: (Boolean) -> Unit = {}
) {
    val haptics = LocalPaceHaptics.current
    val c = MiuixTheme.colorScheme
    val themeLabel = when (theme) {
        "light" -> "浅色"
        "dark" -> "深色"
        else -> "跟随系统"
    }
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("PREFERENCES", PaceDotGlyph.Theme, dark)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("外观", color = c.onBackground, style = PaceT.Body15, modifier = Modifier.weight(1f))
            Text(themeLabel, color = c.onBackgroundVariant, style = PaceT.Meta)
        }
        Spacer(Modifier.height(10.dp))
        PaceSegmentedChoice(
            options = listOf("system" to "跟随系统", "light" to "浅色", "dark" to "深色"),
            selected = theme,
            onSelect = onTheme
        )
        Spacer(Modifier.height(12.dp))
        PaceHairline(dark)
        Row(
            Modifier.fillMaxWidth()
                .toggleable(value = notifyEnabled, role = Role.Switch) { on ->
                    haptics.toggle(on)
                    onNotify(on)
                }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("今日训练通知", color = c.onBackground, style = PaceT.Body15)
                Spacer(Modifier.height(2.dp))
                Text(
                    "每天 08:00 提醒今日课表，应用内更新时同步到通知栏与桌面小组件",
                    color = c.onBackgroundVariant, style = PaceT.Meta.copy(lineHeight = 16.sp)
                )
            }
            Spacer(Modifier.width(12.dp))
            PaceCheckSquare(notifyEnabled, dark)
        }
        PaceHairline(dark)
        if (showHaptics) {
            Row(
                Modifier.fillMaxWidth()
                    .toggleable(value = hapticsEnabled, role = Role.Switch) { on ->
                        haptics.toggle(on)
                        onHaptics(on)
                    }
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("触感反馈", color = c.onBackground, style = PaceT.Body15)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "轻触、确认、错误、下拉与图表拖动反馈；跟随系统触感设置",
                        color = c.onBackgroundVariant, style = PaceT.Meta.copy(lineHeight = 16.sp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                PaceCheckSquare(hapticsEnabled, dark)
            }
            PaceHairline(dark)
        }
        PaceSettingsRow(
            title = "训练模板",
            trailing = "E1 ${template.e1Min}m · E2 ${template.e2Min}m · 长课 ${template.longMin}m",
            chevron = true,
            onClick = onOpenTemplate,
            dark = dark
        )
        PaceSettingsRow(
            title = "训练强度区间",
            trailing = "阈值 ${profile.lthr} bpm",
            chevron = true,
            onClick = onOpenHrZones,
            dark = dark,
            divider = false
        )
    }
}

@Composable
internal fun SettingsDataSection(
    dark: Boolean,
    onOpenData: () -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("DATA", PaceDotGlyph.Download, dark)
        Spacer(Modifier.height(4.dp))
        PaceSettingsRow(
            title = "数据备份与重置",
            chevron = true,
            onClick = onOpenData,
            dark = dark,
            divider = false
        )
    }
}

@Composable
internal fun SettingsAboutSection(
    dark: Boolean,
    onMessage: (String) -> Unit
) {
    val c = MiuixTheme.colorScheme
    val context = LocalContext.current
    val packageName = context.packageName
    val version = remember(packageName) {
        context.packageManager.getPackageInfo(
            packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0L)
        ).versionName?.substringBefore("-preview")
    }
    val edition = if (packageName.endsWith(".preview")) "预览版" else "标准版"
    var checking by remember { mutableStateOf(false) }
    var update by remember { mutableStateOf<PaceUpdateInfo?>(null) }
    var updateError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    fun check() {
        if (checking) return
        checking = true
        updateError = null
        scope.launch {
            val result = PaceUpdater.checkLatest(version.orEmpty())
            checking = false
            result.onSuccess { update = it }
                .onFailure { updateError = it.message ?: "检查失败" }
        }
    }
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("ABOUT", PaceDotGlyph.Info, dark)
        Spacer(Modifier.height(4.dp))
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Pace Elite", color = c.onBackground, style = PaceT.Body15)
                    Spacer(Modifier.height(2.dp))
                    Text("v${version ?: "—"} · $edition", color = c.onBackgroundVariant, style = PaceT.Meta)
                }
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 44.dp)
                        .elasticPress(!checking, .03f)
                        .clickable(enabled = !checking, role = Role.Button) { check() }
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Text(
                        if (checking) "检查中…" else "检查更新",
                        color = if (checking) c.onBackgroundVariant else PaceN.display(dark),
                        style = PaceT.Meta, maxLines = 1
                    )
                }
            }
            val info = update
            if (info != null && info.updateAvailable) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PaceDotIcon(PaceDotGlyph.Alert, PaceN.accentText(dark), Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("NEW ${info.latest.version}", color = PaceN.accentText(dark), style = PaceT.Meta)
                        if (info.latest.name.isNotBlank()) {
                            Text(info.latest.name, color = c.onBackgroundVariant, style = PaceT.Meta,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                V4Button("前往 GitHub 更新", Modifier.fillMaxWidth(), primary = true, dark = dark, dot = PaceDotGlyph.Download) {
                    if (!PaceUpdater.open(context, info)) onMessage("无法打开浏览器")
                }
                Spacer(Modifier.height(12.dp))
            } else if (info != null) {
                Row(Modifier.padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    PaceDotIcon(PaceDotGlyph.Check, c.onBackgroundVariant, Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("已是最新版本", color = c.onBackgroundVariant, style = PaceT.Meta)
                }
            } else if (updateError != null) {
                Row(Modifier.padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    PaceDotIcon(PaceDotGlyph.Alert, PaceN.accentText(dark), Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(updateError.orEmpty(), color = PaceN.accentText(dark), style = PaceT.Meta)
                }
            }
        }
    }
}
