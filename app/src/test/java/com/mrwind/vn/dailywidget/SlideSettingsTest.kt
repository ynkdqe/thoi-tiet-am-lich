package com.mrwind.vn.dailywidget

import com.mrwind.vn.dailywidget.data.*
import org.junit.Assert.*
import org.junit.Test

class SlideSettingsTest {
    @Test fun goldFirstAndLastSlideCannotBeDisabled() {
        var prefs = SlideSettings()
        assertEquals(Slide.GOLD, prefs.visible.first())
        for (slide in Slide.entries) prefs = prefs.toggle(slide)
        assertEquals(listOf(Slide.TICKETS), prefs.visible)
        assertEquals(1, prefs.pages(0).size)
        assertEquals(listOf(0, 1, 2), prefs.pages(20).map { it.ticket })
    }

    @Test fun malformedSavedPreferencesRecover() {
        val prefs = SlideSettings.restore("RATES,OLD,RATES,GOLD", Slide.entries.map { it.name }.toSet(), -1)
        assertEquals(5, prefs.seconds)
        assertEquals(Slide.entries.toList(), prefs.move(1, 0).visible)
        val manual = SlideSettings.restore("TICKETS", setOf("RATES"), 0)
        assertEquals(0, manual.seconds)
        assertEquals(4, manual.pages(2).size)
        assertEquals(Slide.TICKETS, manual.visible.first())
    }

    @Test fun ticketsRetainTotalAndReadPreviousCache() {
        val old = dailyJson.decodeFromString<WorkTicketData>("""{"openCount":4,"ticketId":"#1","title":"Thử"}""")
        assertEquals(1, old.rows.size)
        val tickets = TicketPage(62, (1L..24L).map { PendingTicket(it, title = "Việc $it") }).display()
        assertEquals(62L, tickets.openCount)
        assertEquals(20, tickets.rows.size)
        assertEquals("Việc 3", tickets.rows[2].title)
        assertEquals("#20", tickets.rows.last().ticketId)
        assertTrue(TicketPage(0, emptyList()).display().rows.isEmpty())
    }
}
