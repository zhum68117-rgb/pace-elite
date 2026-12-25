package com.pace.elite.v2.feature.settings

import android.net.Uri
import com.pace.elite.Profile
import com.pace.elite.TemplatePlan
import com.pace.elite.testProfile
import com.pace.elite.v2.data.SettingsImportOutcome
import com.pace.elite.v2.data.SettingsStateRepository
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsUiStateTest {
    private class FakeSettingsRepository(
        private val data: JSONObject,
        private val aiReady: Boolean = true,
        private val selectedTheme: String = "dark",
        private val notify: Boolean = true
    ) : SettingsStateRepository {
        override val state: JSONObject get() = data
        override fun profile(): Profile = testProfile()
        override fun template(): TemplatePlan = TemplatePlan()
        override fun daily(iso: String): JSONObject? = null
        override fun done(iso: String): Boolean = false
        override fun setDaily(iso: String, record: JSONObject) = Unit
        override fun clearDaily(iso: String) = Unit
        override fun theme(): String = selectedTheme
        override fun setTheme(theme: String) = Unit
        override fun aiReady(): Boolean = aiReady
        override fun notifyEnabled(): Boolean = notify
        override fun canPostNotifications(): Boolean = true
        override fun applyNotify(enabled: Boolean) = Unit
        override fun hapticsEnabled(): Boolean = true
        override fun setHaptics(enabled: Boolean) = Unit
        override suspend fun importActivities(uris: List<Uri>): SettingsImportOutcome =
            SettingsImportOutcome(0, 0, "")
    }

    @Test fun mapsConnectionPreferencesAiAndNotifyState() {
        val data = JSONObject()
            .put("garmin", JSONObject().put("connected", true).put("account", "tester"))
            .put("ai", JSONObject().put("model", "deepseek-v3"))
        val state = buildSettingsUiState(
            FakeSettingsRepository(data),
            SettingsRuntime(dark = true, syncing = true),
            importing = true,
            notifyEnabled = true
        )

        assertTrue(state.dark)
        assertTrue(state.connected)
        assertTrue(state.syncing)
        assertTrue(state.importing)
        assertTrue(state.hasAi)
        assertEquals("deepseek-v3", state.aiModel)
        assertEquals("dark", state.theme)
        assertTrue(state.notifyEnabled)
        assertEquals("tester", state.garminState.optString("account"))
    }

    @Test fun importMessageMatchesLegacyCopy() {
        assertEquals("已导入 2 条活动，跳过 1 个文件", settingsImportMessage(SettingsImportOutcome(2, 1, "")))
        assertEquals("已导入 2 条活动", settingsImportMessage(SettingsImportOutcome(2, 0, "")))
        assertEquals("文件损坏", settingsImportMessage(SettingsImportOutcome(0, 0, "文件损坏")))
        assertEquals("没有可导入的活动文件", settingsImportMessage(SettingsImportOutcome(0, 0, "")))
        assertFalse(settingsImportMessage(SettingsImportOutcome(0, 0, "")).isBlank())
    }
}
