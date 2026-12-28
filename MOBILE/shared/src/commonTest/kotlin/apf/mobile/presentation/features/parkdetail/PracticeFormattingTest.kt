package apf.mobile.presentation.features.parkdetail

import apf.mobile.presentation.features.parkdetail.components.currencySymbol
import apf.mobile.presentation.features.parkdetail.components.formatAmount
import apf.mobile.presentation.features.parkdetail.components.formatMoney
import apf.mobile.presentation.features.parkdetail.components.formatPriceAmount
import apf.mobile.presentation.features.parkdetail.components.itemDateDisplay
import apf.mobile.presentation.features.parkdetail.components.shortDate
import apf.mobile.presentation.features.parkdetail.components.weekdayIndex
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PracticeFormattingTest {
    @Test fun amountsRenderShortestDecimalForm() {
        assertEquals("12.55", formatAmount(12.55))
        assertEquals("12", formatAmount(12.0))
        assertEquals("0.5", formatAmount(0.5))
        assertEquals("140", formatAmount(140.0))
    }

    @Test fun amountsFollowTheActiveLanguage() {
        // French (and regional variants): comma decimal separator and a
        // no-break-space thousands grouping (recipe fix, IMP-037).
        assertEquals("12,55", formatAmount(12.55, "fr"))
        assertEquals("12,55", formatAmount(12.55, "fr-CA"))
        assertEquals("1\u00A0250", formatAmount(1250.0, "fr"))
        assertEquals("45,5", formatAmount(45.5, "fr"))
        // German: dot grouping, comma decimal. English and no tag: unchanged.
        assertEquals("1.250,5", formatAmount(1250.5, "de"))
        assertEquals("1,250.5", formatAmount(1250.5, "en"))
        assertEquals("12.55", formatAmount(12.55, null))
    }

    @Test fun priceAmountsShowCentsOnlyWhenFractional() {
        assertEquals("20,50", formatPriceAmount(20.5, "fr"))
        assertEquals("20.50", formatPriceAmount(20.5, "en"))
        assertEquals("19", formatPriceAmount(19.0, "fr"))
        assertEquals("12,90", formatPriceAmount(12.9, "fr"))
        assertEquals("0,50", formatPriceAmount(0.5, "fr"))
        // Rounded to the cent, half up (0.125 is exact in binary).
        assertEquals("0,13", formatPriceAmount(0.125, "fr"))
    }

    @Test fun moneyPlacesTheCurrencyByLanguage() {
        assertEquals("20,50 €", formatMoney(20.5, "EUR", "fr"))
        assertEquals("€20.50", formatMoney(20.5, "EUR", "en"))
        assertEquals("$20.50", formatMoney(20.5, "USD", "en"))
        assertEquals("20,50 zł", formatMoney(20.5, "PLN", "pl"))
        // An unknown currency keeps its code as a suffix, and a missing
        // currency renders the bare amount.
        assertEquals("20,50 XXX", formatMoney(20.5, "XXX", "fr"))
        assertEquals("20,50", formatMoney(20.5, null, "fr"))
        assertEquals("€", currencySymbol("EUR"))
        assertNull(currencySymbol("XXX"))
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

    @Test fun itemDatePrefersTheStructuredDateAndFallsBackToTheText() {
        assertEquals("20/06/1998", itemDateDisplay("1998-06-20T00:00:00", "été 1998"))
        assertEquals("20/06/1998", itemDateDisplay("1998-06-20", null))
        assertEquals("été 1998", itemDateDisplay(null, "été 1998"))
        assertEquals("été 1998", itemDateDisplay(" ", "été 1998"))
        assertEquals(null, itemDateDisplay(null, null))
        assertEquals(null, itemDateDisplay("", ""))
    }
}
