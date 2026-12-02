package com.efrain.galeriapro

import org.junit.Assert.assertEquals
import org.junit.Test

class GalleryUtilsTest {
    @Test
    fun formatSize_bytes() {
        assertEquals("512 B", GalleryUtils.formatSize(512))
    }

    @Test
    fun formatSize_kilobytes() {
        assertEquals("1.5 KB", GalleryUtils.formatSize(1536))
    }

    @Test
    fun formatSize_megabytes() {
        assertEquals("2.0 MB", GalleryUtils.formatSize(2 * 1024 * 1024))
    }

    @Test
    fun trashDaysLeft_fresh() {
        val now = 1700000000000L
        assertEquals(30, GalleryUtils.trashDaysLeft(now, now, 30))
    }

    @Test
    fun trashDaysLeft_expired() {
        val now = 1700000000000L
        assertEquals(0, GalleryUtils.trashDaysLeft(now - 31 * 86400000L, now, 30))
    }
}
