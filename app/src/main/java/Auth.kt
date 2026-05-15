package com.example.nursync

import android.content.Context

object Auth {
    private const val PREFS = "MyAppPref"
    private const val KEY_TOKEN = "auth_token"
    private const val KEY_COOKIE = "session_cookie"

    fun saveBearer(ctx: Context, token: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_TOKEN, token).apply()
    }

    fun saveCookie(ctx: Context, setCookieHeader: String) {
        val value = setCookieHeader.split(";").firstOrNull()?.trim().orEmpty()
        if (value.isNotEmpty()) {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_COOKIE, value).apply()
        }
    }

    /** ✅ Add these: */
    fun getBearer(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_TOKEN, "") ?: ""

    fun getCookie(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_COOKIE, "") ?: ""

    fun headers(ctx: Context): MutableMap<String, String> {
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val h = mutableMapOf("Accept" to "application/json")
        sp.getString(KEY_TOKEN, null)?.takeIf { it.isNotBlank() }?.let {
            h["Authorization"] = "Bearer $it"
        }
        sp.getString(KEY_COOKIE, null)?.takeIf { it.isNotBlank() }?.let {
            h["Cookie"] = it
        }
        return h
    }

    fun clear(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_TOKEN)
            .remove(KEY_COOKIE)
            .apply()
    }
}
