package com.mrwind.vn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetIdentityTest {
    @Test fun glassWidgetRetainsExistingPinsAndPreview() {
        val style = WidgetStyles.fromName("MR_WIND")
        assertEquals("Kính trong", style.title)
        assertEquals(MrWindWidget::class.java, style.providerClass)
        assertEquals(MrWindRenderer, style.renderer)
    }

    @Test fun customQrStillEncodesUserContent() {
        val matrix = QrCodeGen.encode("example")
        assertTrue(matrix.size >= 21 && matrix.all { it.size == matrix.size })
        assertTrue(matrix[0][0] && matrix[0].last() && matrix.last()[0])
    }
}
