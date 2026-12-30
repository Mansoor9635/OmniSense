package com.omnisense.core.common

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

interface DispatcherProvider {
    val io: CoroutineDispatcher
    val default: CoroutineDispatcher
    val main: CoroutineDispatcher
}

class DefaultDispatcherProvider : DispatcherProvider {
    override val io: CoroutineDispatcher = Dispatchers.IO
    override val default: CoroutineDispatcher = Dispatchers.Default
    override val main: CoroutineDispatcher = Dispatchers.Main
}

object OmniFormatters {
    private const val KIB = 1024.0
    private const val MIB = 1024.0 * 1024.0
    private const val GIB = 1024.0 * 1024.0 * 1024.0

    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "—"
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f KB", bytes / KIB)
            bytes < 1024L * 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", bytes / MIB)
            else -> String.format(java.util.Locale.US, "%.2f GB", bytes / GIB)
        }
    }

    fun formatDuration(durationMs: Long): String {
        if (durationMs <= 0L) return "00:00"
        val totalSeconds = durationMs / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatRelativeDate(epochMs: Long, nowEpochMs: Long = System.currentTimeMillis()): String {
        if (epochMs <= 0L) return ""
        val diffMs = (nowEpochMs - epochMs).coerceAtLeast(0L)
        val minute = 60_000L
        val hour = 60L * minute
        val day = 24L * hour
        return when {
            diffMs < minute -> "Just now"
            diffMs < hour -> "${diffMs / minute}m ago"
            diffMs < day -> "${diffMs / hour}h ago"
            diffMs < 7L * day -> "${diffMs / day}d ago"
            else -> {
                val date = java.time.Instant.ofEpochMilli(epochMs)
                    .atZone(java.time.ZoneId.systemDefault())
                    .toLocalDate()
                val nowDate = java.time.Instant.ofEpochMilli(nowEpochMs)
                    .atZone(java.time.ZoneId.systemDefault())
                    .toLocalDate()
                if (date.year == nowDate.year) {
                    date.format(java.time.format.DateTimeFormatter.ofPattern("d MMM", java.util.Locale.US))
                } else {
                    date.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.US))
                }
            }
        }
    }

    fun formatCount(count: Int): String =
        java.text.NumberFormat.getIntegerInstance(java.util.Locale.US).format(count)
}

/**
 * Privacy-safe logger hook: callers pass only structural categories, counts, and error class names.
 * Never log filenames, user queries, OCR text, URIs, or potential secrets.
 */
object SafeLogger {
    @Volatile
    var sink: ((tag: String, message: String) -> Unit)? = null

    fun info(tag: String, message: String) {
        sink?.invoke(tag, message)
    }

    fun warn(tag: String, message: String, errorType: String? = null) {
        val suffix = if (errorType != null) " [$errorType]" else ""
        sink?.invoke(tag, "$message$suffix")
    }
}
