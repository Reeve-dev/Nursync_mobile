package com.example.nursync.ci

import android.content.Context

// Two modes only: Nurse-side & Instructor-side
enum class CiMode {
    NURSE,
    INSTRUCTOR
}

object CiModeManager {

    private const val PREF_NAME = "nursync_ci_mode"
    private const val KEY_MODE = "mode"

    fun getMode(context: Context): CiMode {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val value = prefs.getString(KEY_MODE, CiMode.NURSE.name)
        return try {
            CiMode.valueOf(value ?: CiMode.NURSE.name)
        } catch (_: Exception) {
            CiMode.NURSE
        }
    }

    fun setMode(context: Context, mode: CiMode) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_MODE, mode.name).apply()
    }

    fun toggleMode(context: Context): CiMode {
        val current = getMode(context)
        val next = if (current == CiMode.NURSE) CiMode.INSTRUCTOR else CiMode.NURSE
        setMode(context, next)
        return next
    }
}
