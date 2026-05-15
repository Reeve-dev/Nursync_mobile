// Create a new file: utils/TimeUtils.kt
package com.example.nursync.utils

import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

object TimeUtils {

    private val isoFormatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())

    // Find this function (around line 250-290):
// In TimeUtils.kt, replace the getTimeAgo function with:

    fun getTimeAgo(isoDate: String): String {
        return try {
            // Parse the ISO date string
            val isoFormatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            isoFormatter.timeZone = TimeZone.getTimeZone("UTC") // Important: set timezone to UTC

            val pastDate = isoFormatter.parse(isoDate)
            val now = Calendar.getInstance().time

            if (pastDate == null) {
                return "Recently"
            }

            // Calculate difference in milliseconds
            val diff = now.time - pastDate.time

            // If future date (shouldn't happen), show "just now"
            if (diff < 0) {
                return "just now"
            }

            // Convert to different time units
            val seconds = diff / 1000
            val minutes = seconds / 60
            val hours = minutes / 60
            val days = hours / 24
            val weeks = days / 7
            val months = days / 30
            val years = days / 365

            // Return appropriate string
            return when {
                seconds < 60 -> "just now"
                minutes < 60 -> "$minutes ${if (minutes == 1L) "minute" else "minutes"} ago"
                hours < 24 -> "$hours ${if (hours == 1L) "hour" else "hours"} ago"
                days < 7 -> "$days ${if (days == 1L) "day" else "days"} ago"
                weeks < 4 -> "$weeks ${if (weeks == 1L) "week" else "weeks"} ago"
                months < 12 -> "$months ${if (months == 1L) "month" else "months"} ago"
                else -> "$years ${if (years == 1L) "year" else "years"} ago"
            }
        } catch (e: Exception) {
            e.printStackTrace()
            "Recently"
        }
    }

    // If you want to handle different date formats
    fun getTimeAgoFromDate(date: Date): String {
        val now = Date()
        val diffInMillis = now.time - date.time
        val seconds = TimeUnit.MILLISECONDS.toSeconds(diffInMillis)
        val minutes = TimeUnit.MILLISECONDS.toMinutes(diffInMillis)
        val hours = TimeUnit.MILLISECONDS.toHours(diffInMillis)
        val days = TimeUnit.MILLISECONDS.toDays(diffInMillis)
        val weeks = days / 7
        val months = days / 30
        val years = days / 365

        return when {
            seconds < 60 -> "just now"
            minutes < 60 -> "$minutes ${if (minutes == 1L) "minute" else "minutes"} ago"
            hours < 24 -> "$hours ${if (hours == 1L) "hour" else "hours"} ago"
            days < 7 -> "$days ${if (days == 1L) "day" else "days"} ago"
            weeks < 4 -> "$weeks ${if (weeks == 1L) "week" else "weeks"} ago"
            months < 12 -> "$months ${if (months == 1L) "month" else "months"} ago"
            else -> "$years ${if (years == 1L) "year" else "years"} ago"
        }
    }
}