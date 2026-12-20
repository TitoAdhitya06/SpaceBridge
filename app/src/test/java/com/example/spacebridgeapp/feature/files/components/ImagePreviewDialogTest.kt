package com.example.spacebridgeapp.feature.files.components

import org.junit.Assert.assertEquals
import org.junit.Test

class ImagePreviewDialogTest {
    @Test
    fun `calculateDownsampledSize keeps dimensions within 2048px unchanged`() {
        assertEquals(1080 to 1920, calculateDownsampledSize(1080, 1920))
        assertEquals(2048 to 1536, calculateDownsampledSize(2048, 1536))
    }

    @Test
    fun `calculateDownsampledSize scales large landscape image proportionally`() {
        assertEquals(2048 to 1536, calculateDownsampledSize(8000, 6000))
    }

    @Test
    fun `calculateDownsampledSize scales large portrait image proportionally`() {
        assertEquals(1536 to 2048, calculateDownsampledSize(3000, 4000))
    }

    @Test
    fun `calculateDownsampledSize clamps extreme aspect ratio to at least 1px`() {
        assertEquals(2048 to 1, calculateDownsampledSize(10000, 2))
    }
}
