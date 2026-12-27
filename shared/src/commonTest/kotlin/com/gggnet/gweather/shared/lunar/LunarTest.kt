package com.gggnet.gweather.shared.lunar

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class LunarTest {
    @Test
    fun tetChangesTheLunarYearAndCanChi() {
        assertEquals(
            LunarDate(30, 12, 2023, false, "Quý Mão", "Ất Sửu", "Quý Mão"),
            lunar(LocalDate(2024, 2, 9))
        )
        assertEquals(
            LunarDate(1, 1, 2024, false, "Giáp Thìn", "Bính Dần", "Giáp Thìn"),
            lunar(LocalDate(2024, 2, 10))
        )
        assertEquals(
            LunarDate(29, 12, 2024, false, "Đinh Dậu", "Đinh Sửu", "Giáp Thìn"),
            lunar(LocalDate(2025, 1, 28))
        )
        assertEquals(
            LunarDate(1, 1, 2025, false, "Mậu Tuất", "Mậu Dần", "Ất Tỵ"),
            lunar(LocalDate(2025, 1, 29))
        )
    }

    @Test
    fun leapFebruaryStartsAtTheMarchNewMoonInVietnam() {
        // Sóc 21/03 lúc 17:23 UTC là 00:23 ngày 22/03 tại Việt Nam.
        // https://eclipse.gsfc.nasa.gov/phase/phases2001.html
        assertEquals(
            LunarDate(1, 2, 2023, false, "Kỷ Dậu", "Ất Mão", "Quý Mão"),
            lunar(LocalDate(2023, 2, 20))
        )
        assertEquals(
            LunarDate(30, 2, 2023, false, "Mậu Dần", "Ất Mão", "Quý Mão"),
            lunar(LocalDate(2023, 3, 21))
        )
        assertEquals(
            LunarDate(1, 2, 2023, true, "Kỷ Mão", "Ất Mão", "Quý Mão"),
            lunar(LocalDate(2023, 3, 22))
        )
    }

    @Test
    fun gregorianLeapDayDoesNotStartALunarLeapMonth() {
        assertEquals(
            LunarDate(20, 1, 2024, false, "Quý Hợi", "Bính Dần", "Giáp Thìn"),
            lunar(LocalDate(2024, 2, 29))
        )
    }

    @Test
    fun vietnamUsesUtcPlusSevenEvenWhenTheNextTimeZoneHasADifferentLunarDate() {
        assertEquals(
            LunarDate(1, 1, 1968, false, "Mậu Tuất", "Giáp Dần", "Mậu Thân"),
            lunar(LocalDate(1968, 1, 29))
        )
        assertEquals(
            LunarDate(30, 12, 1967, false, "Mậu Tuất", "Quý Sửu", "Đinh Mùi"),
            convertSolarToLunar(29, 1, 1968, timeZone = 8.0)
        )
    }

    @Test
    fun midnightNewMoonStartsTheNextCivilDay() {
        // 17:00 UTC ngày 07/07 = 00:00 ngày 08/07 tại Việt Nam.
        // https://eclipse.gsfc.nasa.gov/phase/phases1901.html
        assertEquals(
            LunarDate(1, 6, 1967, false, "Quý Dậu", "Đinh Mùi", "Đinh Mùi"),
            lunar(LocalDate(1967, 7, 8))
        )
    }

    @Test
    fun reverseConversionDistinguishesRegularAndLeapMonths() {
        assertEquals(Triple(29, 1, 2025), resolveSolarDateForLunar(1, 1, 2025))
        assertEquals(Triple(20, 2, 2023), resolveSolarDateForLunar(1, 2, 2023))
        assertEquals(Triple(22, 3, 2023), resolveSolarDateForLunar(1, 2, 2023, lunarLeap = true))
    }
}
