package com.pace.elite

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaceWidgetTest {
    private fun item(type: String, title: String) = PlanItem(type, "短", title)

    private fun day(
        role: String = "节奏跑",
        items: List<PlanItem> = listOf(item("running", "节奏跑 45min")),
        dynStatus: String? = "green",
        dynDetail: String = "",
        manualTitle: String? = null,
        rawItems: List<PlanItem> = items
    ) = PlanDay(
        iso = "2026-12-24", dow = "四", role = role, tone = "quality",
        rawItems = rawItems, items = items, dynStatus = dynStatus,
        dynDetail = dynDetail, manualTitle = manualTitle
    )

    /* ---------- 恢复灯：与 app 内 TrainStatusBadge 同一套文案与颜色 ---------- */

    @Test fun recoveryLightLabelsMatchAppBadge() {
        assertEquals("绿灯", PaceWidget.statusLabel("green").first)
        assertEquals("黄灯", PaceWidget.statusLabel("amber").first)
        assertEquals("红灯", PaceWidget.statusLabel("red").first)
        assertEquals("未评估", PaceWidget.statusLabel(null).first)
        assertEquals("未评估", PaceWidget.statusLabel("none").first)
    }

    @Test fun recoveryLightColorsUsePaceNStatusTokens() {
        assertEquals(0xFF4A9E5C.toInt(), PaceWidget.statusLabel("green").second)
        assertEquals(0xFFD4A843.toInt(), PaceWidget.statusLabel("amber").second)
        assertEquals(0xFFD71921.toInt(), PaceWidget.statusLabel("red").second)
        assertEquals(0xFF8C8C8C.toInt(), PaceWidget.statusLabel(null).second)
    }

    /* ---------- 尺寸档位：卡片 / 单行条 ---------- */

    @Test fun shapeSwitchesToStripOnlyUnder100dp() {
        assertEquals(PaceWidgetShape.Card, PaceWidget.shapeFor(0))    // 未知尺寸按卡片
        assertEquals(PaceWidgetShape.Card, PaceWidget.shapeFor(110))  // 3×2
        assertEquals(PaceWidgetShape.Card, PaceWidget.shapeFor(100))
        assertEquals(PaceWidgetShape.Strip, PaceWidget.shapeFor(99))
        assertEquals(PaceWidgetShape.Strip, PaceWidget.shapeFor(40))  // 2×1
    }

    @Test fun matrixAndStatusHideOnNarrowCards() {
        assertTrue(PaceWidget.showsMatrix(0))
        assertTrue(PaceWidget.showsMatrix(276))    // 3×2, as reported by the launcher
        assertTrue(PaceWidget.showsMatrix(210))
        assertFalse(PaceWidget.showsMatrix(209))
        assertTrue(PaceWidget.showsStatus(180))
        assertFalse(PaceWidget.showsStatus(179))
    }

    @Test fun matrixGlyphFollowsRecoveryLightAndDoneState() {
        assertEquals(R.drawable.ic_wm_smiley, PaceWidget.matrixRes(PaceWidget.infoFor(day(dynStatus = "green"), done = false)))
        assertEquals(R.drawable.ic_wm_sound, PaceWidget.matrixRes(PaceWidget.infoFor(day(dynStatus = "amber"), done = false)))
        assertEquals(R.drawable.ic_wm_live, PaceWidget.matrixRes(PaceWidget.infoFor(day(dynStatus = "red"), done = false)))
        assertEquals(R.drawable.ic_wm_heart, PaceWidget.matrixRes(PaceWidget.infoFor(day(dynStatus = null), done = false)))
        assertEquals(R.drawable.ic_wm_check, PaceWidget.matrixRes(PaceWidget.infoFor(day(dynStatus = "green"), done = true)))
        assertEquals(R.drawable.ic_wm_check, PaceWidget.matrixRes(PaceWidget.infoFor(day(dynStatus = "red"), done = true)))
    }

    /* ---------- 日期标签（Doto 数字 + 等宽小字） ---------- */

    @Test fun datePartsUseDayMonthAndWeekday() {
        assertEquals(PaceWidgetDate("24", "12月", "周四"), PaceWidget.dateOf("2026-12-24"))
        assertEquals(PaceWidgetDate("1", "1月", "周四"), PaceWidget.dateOf("2026-01-01"))
        assertEquals(null, PaceWidget.dateOf("not-a-date"))
    }

    /* ---------- 内容：与首页 TODAY 段一致 ---------- */

    @Test fun normalWorkoutShowsRoleAndDescriptionAndSportGlyph() {
        val info = PaceWidget.infoFor(day(), done = false)
        assertEquals("节奏跑", info.title)
        assertEquals("节奏跑 45 分钟", info.detail)
        assertEquals("green", info.status)
        assertEquals(PaceDotGlyph.Run, info.glyph)
        assertFalse(info.done)
        assertEquals("2026-12-24", info.iso)
    }

    @Test fun restDayShowsRestCopyAndMoonGlyph() {
        val info = PaceWidget.infoFor(day(role = "全休", items = listOf(item("rest", "全休"))), done = false)
        assertEquals("休息日", info.title)
        assertEquals("今日不安排训练", info.detail)
        assertEquals(PaceDotGlyph.Moon, info.glyph)
    }

    @Test fun noticeDayUsesNoticeDetailAndCalendarGlyph() {
        val info = PaceWidget.infoFor(
            day(role = "比赛日", items = emptyList(), dynDetail = "全马 · 2026-12-24，当天不另排训练。"),
            done = false
        )
        assertEquals("比赛日", info.title)
        assertEquals("全马 · 2026-12-24，当天不另排训练。", info.detail)
        assertEquals(PaceDotGlyph.Calendar, info.glyph)
    }

    @Test fun ellipticalWorkoutUsesLowImpactTitle() {
        val info = PaceWidget.infoFor(day(role = "轻松恢复", items = listOf(item("elliptical", "椭圆机 40min"))), done = false)
        assertEquals("低冲击有氧", info.title)
        assertEquals(PaceDotGlyph.Elliptical, info.glyph)
    }

    @Test fun sportTypesMapToTheirDotGlyph() {
        val cases = mapOf(
            "treadmill" to PaceDotGlyph.Treadmill,
            "bike" to PaceDotGlyph.Bike,
            "strength" to PaceDotGlyph.Strength,
            "walk" to PaceDotGlyph.Walk,
            "swim" to PaceDotGlyph.Swim,
            "yoga" to PaceDotGlyph.Yoga,
            "rowing" to PaceDotGlyph.Other
        )
        for ((type, glyph) in cases) {
            val info = PaceWidget.infoFor(day(role = "训练", items = listOf(item(type, "训练 30min"))), done = false)
            assertEquals("type=$type", glyph, info.glyph)
        }
    }

    @Test fun manuallyAdjustedDayCarriesPostponedSuffix() {
        val info = PaceWidget.infoFor(
            day(items = listOf(item("running", "节奏跑 45min")), manualTitle = "轻松跑", rawItems = listOf(item("running", "长距离 60min"))),
            done = false
        )
        assertEquals("轻松跑 · 暂缓", info.title)
        assertEquals("当前执行 · 节奏跑 45 分钟", info.detail)
    }

    @Test fun doneFlagAndWhitespaceAreNormalised() {
        val info = PaceWidget.infoFor(
            day(role = "轻松跑", items = listOf(item("running", "轻松跑 40min"), item("strength", "力量 A 20min")),
                dynStatus = "amber", dynDetail = "line1\n  line2"),
            done = true
        )
        assertEquals("轻松跑", info.title)
        assertEquals("轻松跑 40 分钟 + 力量 A 20 分钟", info.detail)
        assertEquals("amber", info.status)
        assertTrue(info.done)
    }

    /* ---------- 训练效益：Garmin Training Effect 数值分档 ---------- */

    @Test fun trainingEffectBandsMatchGarminThresholds() {
        assertEquals(LoadKind.LOW to "恢复", benefitFromTrainingEffect(1.2, null))
        assertEquals(LoadKind.LOW to "基础训练", benefitFromTrainingEffect(2.1, 0.3))
        assertEquals(LoadKind.HIGH to "节奏", benefitFromTrainingEffect(3.0, 1.5))
        assertEquals(LoadKind.HIGH to "阈值", benefitFromTrainingEffect(4.0, null))
        assertEquals(LoadKind.HIGH to "最大摄氧量", benefitFromTrainingEffect(4.9, null))
        assertEquals(LoadKind.ANAEROBIC to "无氧", benefitFromTrainingEffect(2.0, 3.2))
        assertEquals(null, benefitFromTrainingEffect(null, null))
    }
}
