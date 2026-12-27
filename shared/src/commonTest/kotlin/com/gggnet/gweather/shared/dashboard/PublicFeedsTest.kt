package com.gggnet.gweather.shared.dashboard

import kotlin.test.*

class PublicFeedsTest {
    @Test fun airBandsMissingPmAndInvalidReadings() {
        for ((index, aqi) in listOf(0, 50, 51, 100, 101, 150, 151, 200, 201, 300, 301, 500).withIndex()) {
            val air = parseAir("""{"current":{"us_aqi":$aqi,"pm2_5":null}}""")
            assertEquals(index / 2, air.band)
            assertNull(air.pm25)
        }
        assertNull(DashboardCodec.air("""{"current":{"us_aqi":null}}"""))
        assertNull(DashboardCodec.air("""{"current":{"us_aqi":-1}}"""))
        val summary = assertNotNull(DashboardCodec.air("""{"latitude":1,"current":{"us_aqi":82,"pm2_5":30.7}}"""))
        assertTrue("30.7" in summary && "latitude" !in summary)
    }

    @Test fun fuelGradesRegionsAndMissingData() {
        val raw = """{"success":true,"meta":{"priceDate":"2026-12-24"},"data":[
            {"name":"Xăng E10 RON 95-V","unit":"VND/lít","region1":20930},
            {"name":"Xăng E10 RON 95-III","unit":"VND/lít","region1":18630,"region2":19000},
            {"name":"Xăng E5 RON 92-II","unit":"VND/lít","region1":17900,"region2":null},
            {"name":"DO 0,05S-II","unit":"VND/lít","region1":22350,"region2":22790}
        ]}"""
        val sheet = parseFuel(raw)
        assertEquals(3, sheet.rows.size)
        assertEquals(18630, sheet.rows.first().region1)
        assertEquals(19000, sheet.rows.first().region2)
        assertNull(sheet.rows[1].region2)
        assertEquals("DO 0,05S-II", sheet.rows.last().label)
        assertNull(DashboardCodec.fuel(raw.replace("VND/lít", "VND/kg")))
        assertNull(DashboardCodec.fuel(raw.replace("true", "false")))
        assertNull(DashboardCodec.fuel("<html>Error</html>"))
    }
}
