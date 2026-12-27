package com.gggnet.gweather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetIdentityTest {
    @Test fun glassWidgetRetainsExistingPinsAndPreview() {
        val style = WidgetStyles.fromName("CLEAR_GLASS")
        assertEquals("Kính trong", style.title)
        assertEquals(ClearGlassWidget::class.java, style.providerClass)
        assertEquals(ClearGlassRenderer, style.renderer)
    }

    @Test fun customQrStillEncodesUserContent() {
        val matrix = QrCodeGen.encode("example")
        assertTrue(matrix.size >= 21 && matrix.all { it.size == matrix.size })
        assertTrue(matrix[0][0] && matrix[0].last() && matrix.last()[0])
    }
}
