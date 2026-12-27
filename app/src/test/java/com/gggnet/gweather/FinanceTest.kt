package com.gggnet.gweather

import com.gggnet.gweather.shared.finance.MarketBoard
import com.gggnet.gweather.shared.finance.Quote

import org.junit.Assert.*
import org.junit.Test

class FinanceTest {
    @Test fun bothGoldWidgetSizesKeepDistinctPinAndPreviewTargets() {
        val regular = WidgetStyles.fromName("GOLD_DAY")
        val compact = WidgetStyles.fromName("GOLD_DAY_4X2")
        assertEquals(GoldDayWidget::class.java, regular.providerClass)
        assertEquals(GoldDayCompactWidget::class.java, compact.providerClass)
        assertEquals(GoldDayRenderer, regular.renderer)
        assertEquals(GoldDayCompactRenderer, compact.renderer)
        assertTrue(compact.previewHeightDp < regular.previewHeightDp)
        assertNotEquals(regular.renderer.layoutRes, compact.renderer.layoutRes)
    }

    @Test fun widgetShowsDomesticGoldInMillionsOnly() {
        val quotes = listOf(
            Quote("Nhẫn SJC", 131_500_000.0, null),
            Quote("XAU/USD", 3600.0, 3610.0)
        )
        assertEquals(listOf(GoldRow("Nhẫn SJC", "131,50", "—")), goldRows(MarketBoard("10:00", quotes)))
        assertTrue(goldRows(null).isEmpty())
        assertTrue(goldRows(MarketBoard("10:00", quotes.takeLast(1))).isEmpty())
    }

    private val xml = """
        <!-- For reference only -->
        <ExrateList>
          <DateTime>12/21/2026 2:02:29 PM</DateTime>
          <Exrate CurrencyCode="DKK" Buy="-" Transfer="3,663.70" Sell="3,803.83"/>
          <Exrate CurrencyCode="USD" Buy="25,000.25" Transfer="25,100.00" Sell="26,000.00"/>
        </ExrateList>
    """.trimIndent()

    @Test fun convertsAtBankBuyAndSellRates() {
        val board = parseRates(xml)
        assertEquals("14:02 · 21/12/2026", board.updated)
        val usd = board.quotes.first()
        assertEquals("USD", usd.name)
        assertEquals("50001", convertAmount("2", usd, true, false).toString())
        assertEquals("37650", convertAmount("1,5", usd, true, true).toString())
        assertEquals("0.50", convertAmount("13000", usd, false, true).toString())
        assertEquals("0.00384615", convertAmount("100", usd, false, false).toString())
        assertNull(convertAmount("", usd, false, false))
        assertNull(convertAmount("-1", usd, true, false))
    }

    @Test fun missingCashPriceDoesNotBecomeZero() {
        val dkk = parseRates(xml).quotes.last()
        assertNull(convertAmount("100", dkk, true, false))
        assertEquals("366370", convertAmount("100", dkk, true, true).toString())
    }

    @Test fun rejectsUnusableRates() {
        assertThrows(Exception::class.java) { parseRates("<html/>") }
        assertThrows(Exception::class.java) { parseRates(xml.replace("Exrate ", "Missing ")) }
        assertThrows(Exception::class.java) { parseRates("<!DOCTYPE ExrateList>$xml") }
    }

    @Test fun automaticCacheAndManualRefreshHaveDifferentLimits() {
        assertTrue(Market.RATES.canReuse(false, 899_999))
        assertFalse(Market.RATES.canReuse(false, 900_000))
        assertFalse(Market.RATES.canReuse(true, 10_000))
        assertEquals(1L, Market.RATES.retryAfterSeconds(299_999))
        assertEquals(0L, Market.RATES.retryAfterSeconds(300_000))
        assertEquals(0L, Market.GOLD.retryAfterSeconds(30_000))
        assertEquals(0L, Market.RATES.retryAfterSeconds(-1))
    }
}
