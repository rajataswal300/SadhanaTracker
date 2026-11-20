package com.example.ui.components

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TimerHelpers {
    private val timeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())

    fun formatMinutes(minutes: Long): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            else -> "${m}m"
        }
    }

    fun formatElapsed(elapsedMs: Long): String {
        val totalSecs = (elapsedMs / 1000).coerceAtLeast(0)
        val hours = totalSecs / 3600
        val minutes = (totalSecs % 3600) / 60
        val seconds = totalSecs % 60
        return String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, seconds)
    }

    fun formatTime(millis: Long): String {
        return timeFormat.format(Date(millis))
    }

    /**
     * Returns true during evening/night hours (7:00 PM – 3:59 AM) when primary sleep
     * corresponds to Night Sleep; returns false during daytime (4:00 AM – 6:59 PM) for Nap.
     */
    fun isNightSleepWindow(timeMillis: Long = System.currentTimeMillis()): Boolean {
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = timeMillis }
        val hour = cal.get(java.util.Calendar.HOUR_OF_DAY)
        return hour >= 19 || hour < 4
    }
}
