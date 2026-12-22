package com.pace.elite

import android.app.DatePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

// Match the limits used when storing manual corrections and evaluating each day's readings.
private data class ReadingField(val key: String, val name: String, val hint: String, val range: IntRange)
private val dailyFields = listOf(
    ReadingField("rhr", "静息心率", "bpm", 20..220),
    ReadingField("hrv", "HRV", "ms", 1..500),
    ReadingField("fatigue", "主观疲劳", "1–5", 1..5),
    ReadingField("pain", "疼痛", "0–10", 0..10)
)

internal data class DailyInput(val row: JSONObject?, val issue: String? = null)

internal fun parseDailyInput(fields: Map<String, String>): DailyInput {
    val row = JSONObject()
    for ((key, name, _, range) in dailyFields) {
        val text = fields[key].orEmpty().trim()
        if (text.isEmpty()) continue
        val value = text.toIntOrNull()
        if (value == null || value !in range)
            return DailyInput(null, "${name}请填 ${range.first}–${range.last} 的整数")
        row.put(key, value)
    }
    fields["note"]?.trim()?.takeIf { it.isNotEmpty() }?.let { row.put("note", it) }
    // 空表单不该能保存：没有读数、没有备注、也没标低睡眠质量时返回 null。
    val quality = fields["sleepQuality"]
    if (row.length() == 0 && quality != "low") return DailyInput(null)
    row.put("sleepQuality", if (quality == "low") "low" else "high")
    return DailyInput(row)
}

@Composable
internal fun DailyDateRow(iso: String, today: String, change: (String) -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val date = LocalDate.parse(iso)
    fun choose(next: LocalDate) {
        focus.clearFocus()
        change(next.toString())
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        V4Button(if (iso == today) "昨天" else "前一天", primary = false, compact = true) { choose(date.minusDays(1)) }
        V4Button((if (iso == today) "今天 · " else "") + "$iso  ▾",
            Modifier.weight(1f), primary = false, compact = true) {
            focus.clearFocus()
            DatePickerDialog(context, { _, y, m, d -> choose(LocalDate.of(y, m + 1, d)) },
                date.year, date.monthValue - 1, date.dayOfMonth).show()
        }
        if (iso != today) V4Button("今天", primary = false, compact = true) { choose(LocalDate.parse(today)) }
    }
}

@Composable
internal fun DailyFields(iso: String, record: JSONObject?, onSave: (JSONObject) -> Unit, onClear: () -> Unit) {
    val c = MiuixTheme.colorScheme
    val focus = LocalFocusManager.current
    // Keep only changed fields in the draft. A background sync may refresh the rest while editing.
    var draft by rememberSaveable(iso) { mutableStateOf(hashMapOf<String,String>()) }
    var clearing by remember(iso, record) { mutableStateOf(false) }
    var sleepExpanded by rememberSaveable(iso) { mutableStateOf(false) }
    val original = remember(record) {
        dailyFields.associate { field ->
            val value = TrainingSafety.metric(record, field.key)
            field.key to (value?.roundToInt()?.toString() ?: "")
        } + ("sleepQuality" to if (record?.optString("sleepQuality") == "low") "low" else "high") +
            ("note" to (record?.opt("note") as? String).orEmpty())
    }
    val fields = original + draft
    fun edit(key: String, value: String) {
        clearing = false
        draft = HashMap(draft).apply { put(key, value) }
    }
    val input = parseDailyInput(fields)
    Column {
        dailyFields.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { field ->
                    val key = field.key
                    V4Field("${field.name} · ${field.hint}", fields.getValue(key), { edit(key, it) }, Modifier.weight(1f),
                        KeyboardType.Number, placeholder = "未记录")
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().clickable { sleepExpanded = !sleepExpanded }
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("睡眠质量 · ${if (fields.getValue("sleepQuality") == "low") "低" else "高"}",
                color = c.onBackground, fontSize = 13.sp, modifier = Modifier.weight(1f))
            FoldIndicator(sleepExpanded)
        }
        PaceReveal(sleepExpanded) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                V4Button("高质量", Modifier.weight(1f), primary = fields.getValue("sleepQuality") != "low") {
                    draft = HashMap(draft).apply { put("sleepQuality", "high") }
                }
                V4Button("低质量", Modifier.weight(1f), primary = fields.getValue("sleepQuality") == "low") {
                    draft = HashMap(draft).apply { put("sleepQuality", "low") }
                }
            }
        }
        V4Field("备注", fields.getValue("note"), { edit("note", it) }, placeholder = "训练感受（可选）")
        input.issue?.let { Text(it, color = c.primary, fontSize = 12.sp, modifier = Modifier.padding(vertical = 5.dp)) }
        Spacer(Modifier.height(6.dp))
        if (clearing) {
            Text("清空 $iso 的本地恢复记录？", color = c.onBackground, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V4Button("取消", Modifier.weight(1f), primary = false) { clearing = false }
                V4Button("确认清空", Modifier.weight(1f)) {
                    focus.clearFocus()
                    clearing = false
                    draft = hashMapOf()
                    onClear()
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V4Button("保存记录", Modifier.weight(1f), enabled = input.row != null) {
                    focus.clearFocus()
                    input.row?.let(onSave)
                    draft = hashMapOf()
                }
                V4Button("清空", primary = false, enabled = record != null || draft.isNotEmpty()) {
                    focus.clearFocus()
                    clearing = true
                }
            }
        }
    }
}
