package com.pace.elite.v2.feature.dayedit

import com.pace.elite.PlanItem
import com.pace.elite.Seg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DayEditorValidationTest {
    private fun cardio(vararg minutes: Int) = PlanItem(
        "running", "有氧", "轻松跑",
        segs = minutes.mapIndexed { i, m -> Seg("分段 ${i + 1}", m, "–", "–", "–", "e1") }
    )

    @Test fun requiresTitleAndContent() {
        assertEquals("请填写当日标题", validateDayEditor(" ", listOf(cardio(20))))
        assertEquals("至少保留一个项目，或选择「全休」", validateDayEditor("训练", emptyList()))
    }

    @Test fun restMustStandAlone() {
        val rest = PlanItem("rest", "全休", "全休")
        assertEquals("「全休」需单独使用，不能与其它项目并存", validateDayEditor("训练", listOf(rest, cardio(20))))
        assertNull(validateDayEditor("全休", listOf(rest)))
    }

    @Test fun enforcesSingleCardioAndDurationLimit() {
        assertNull(validateDayEditor("轻松跑", listOf(cardio(20, 10))))
        assertEquals(
            "单日最多一个分段的耐力项目",
            validateDayEditor("训练", listOf(cardio(20), cardio(30)))
        )
        assertEquals(
            "单日总时长请控制在 240 分钟以内",
            validateDayEditor("长课", listOf(cardio(170, 80)))
        )
    }
}
