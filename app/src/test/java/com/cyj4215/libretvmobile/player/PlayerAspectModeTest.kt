package com.cyj4215.libretvmobile.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerAspectModeTest {
    @Test
    fun aspectMode_mapsFitCropStretchAndFixedRatios() {
        assertNull(AspectMode.FIT.viewportRatio())
        assertNull(AspectMode.ORIGINAL.viewportRatio())
        assertNull(AspectMode.CROP.viewportRatio())
        assertNull(AspectMode.STRETCH.viewportRatio())

        assertEquals(16f / 9f, AspectMode.RATIO_16_9.viewportRatio())
        assertEquals(4f / 3f, AspectMode.RATIO_4_3.viewportRatio())
        assertEquals(21f / 9f, AspectMode.RATIO_21_9.viewportRatio())
    }

    @Test
    fun aspectMode_identifiesFixedRatioViewports() {
        assertFalse(AspectMode.FIT.isFixedViewport())
        assertFalse(AspectMode.ORIGINAL.isFixedViewport())
        assertTrue(AspectMode.RATIO_16_9.isFixedViewport())
        assertTrue(AspectMode.RATIO_4_3.isFixedViewport())
        assertTrue(AspectMode.RATIO_21_9.isFixedViewport())
    }
}
