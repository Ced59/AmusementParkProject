package apf.mobile.presentation.features.parkdetail

import apf.mobile.presentation.features.parkdetail.components.formatAmount
import apf.mobile.presentation.features.parkdetail.components.shortDate
import apf.mobile.presentation.features.parkdetail.components.weekdayIndex
import kotlin.test.Test
import kotlin.test.assertEquals

class PracticeFormattingTest {
    @Test fun amountsRenderShortestDecimalForm() {
        assertEquals("12.55", formatAmount(12.55))
        assertEquals("12", formatAmount(12.0))
        assertEquals("0.5", formatAmount(0.5))
        assertEquals("140", formatAmount(140.0))
    }

    @Test fun weekdayIndexIsMondayFirst() {
        // 1970-01-01 was a Thursday; 2026-12-28 is a Monday.
        assertEquals(3, weekdayIndex("1970-01-01"))
        assertEquals(0, weekdayIndex("2026-12-28"))
        assertEquals(6, weekdayIndex("2027-01-03"))
    }

    @Test fun shortDateRearrangesTheCivilDate() {
        assertEquals("28/12/2026", shortDate("2026-12-28"))
        assertEquals("2026-12", shortDate("2026-12"))
    }
}
