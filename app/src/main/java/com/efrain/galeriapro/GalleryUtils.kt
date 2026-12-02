package com.efrain.galeriapro

import java.util.Locale

object GalleryUtils {
    fun formatSize(bytes: Long): String {
        return if (bytes < 1024) bytes.toString() + " B"
        else if (bytes < 1024 * 1024) String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else String.format(Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
    }

    fun trashDaysLeft(deletedAt: Long, now: Long, trashDays: Long): Int {
        val left = trashDays - (now - deletedAt) / 86400000L
        return if (left < 0) 0 else left.toInt()
    }
}
