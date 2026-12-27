package com.gggnet.gweather.shared.finance

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNull

class MarketTest {
    private fun response(prices: String) = """
        {"success":true,"date":"2026-12-21","time":"10:00","prices":{$prices}}
    """.trimIndent()

    @Test fun respectsUnitsAndMissingPrices() {
        val board = parseGold(response("""
            "SJ9999":{"currency":"VND","buy":130000000,"sell":null},
            "DOHNL":{"currency":"USD","buy":99},
            "XAUUSD":{"currency":"USD","sell":3651.46}
        """))
        assertEquals("10:00 · 21/12/2026", board.updated)
        assertEquals(listOf("Nhẫn SJC", "XAU/USD"), board.quotes.map { it.name })
        assertEquals(130000000.0, board.quotes.first().buy)
        assertNull(board.quotes.first().sell)
        assertEquals(3651.46, board.quotes.last().sell)
    }

    @Test fun rejectsInvalidResponsesBeforeCaching() {
        assertFails { parseGold("""{"success":false}""") }
        assertFails { parseGold(response("")) }
        assertFails { parseGold(response(""""XAUUSD":{"currency":"VND","sell":900}""")) }
    }
}
