//package com.example.nursync
//
//import android.content.Context
//import android.content.SharedPreferences
//import android.util.Log
//
//object AuthHelper {
//
//    // Constants matching sn_login.kt
//    private const val PREF_NAME = "MyAppPref"
//
//    // Key names matching sn_login.kt
//    const val KEY_IS_LOGGED_IN = "isLoggedIn"
//    const val KEY_USER_ID = "userId"
//    const val KEY_USER_NAME = "userName"
//    const val KEY_USER_EMAIL = "userEmail"
//    const val KEY_USER_TYPE = "userType"
//    const val KEY_FACULTY_ID = "facultyId"
//    const val KEY_PROFILE_IMAGE = "profileImage"
//    const val KEY_AUTH_TOKEN = "authToken"
//
//    private fun getSharedPreferences(context: Context): SharedPreferences {
//        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
//    }
//
//    // Check if user is logged in
//    fun isLoggedIn(context: Context): Boolean {
//        val prefs = getSharedPreferences(context)
//        return prefs.getBoolean(KEY_IS_LOGGED_IN, false)
//    }
//
//    // Get current faculty ID (consistent across all fragments)
//    fun getCurrentFacultyId(context: Context): Int {
//        val prefs = getSharedPreferences(context)
//
//        // Safe method that handles any data type
//        fun safeGetInt(key: String, default: Int = -1): Int {
//            return try {
//                when (val value = prefs.all[key]) {
//                    is Int -> value
//                    is String -> value.toIntOrNull() ?: default
//                    is Long -> value.toInt()
//                    is Float -> value.toInt()
//                    else -> default
//                }
//            } catch (e: Exception) {
//                Log.e("AUTH_HELPER", "Error getting $key: ${e.message}")
//                default
//            }
//        }
//
//        // First priority: userId (database ID) - matches sn_login.KEY_USER_ID
//        val userId = safeGetInt(KEY_USER_ID, -1)
//        if (userId > 0) {
//            Log.d("AUTH_HELPER", "✓ Using userId: $userId")
//            return userId
//        }
//
//        // Alternative key: user_id
//        val user_id = safeGetInt("user_id", -1)
//        if (user_id > 0) {
//            Log.d("AUTH_HELPER", "✓ Using user_id: $user_id")
//            return user_id
//        }
//
//        // Second priority: faculty_id - matches sn_login.KEY_FACULTY_ID
//        val faculty_id = safeGetInt(KEY_FACULTY_ID, -1)
//        if (faculty_id > 0) {
//            Log.d("AUTH_HELPER", "✓ Using faculty_id: $faculty_id")
//            return faculty_id
//        }
//
//        // Last resort: facultyId (employee number)
//        val facultyId = safeGetInt("facultyId", -1)
//        if (facultyId > 0) {
//            Log.d("AUTH_HELPER", "✓ Using facultyId (employee number): $facultyId")
//            return facultyId
//        }
//
//        Log.e("AUTH_HELPER", "✗ No valid faculty ID found")
//        return -1
//    }
//
//    // Get authentication token
//    fun getAuthToken(context: Context): String? {
//        val prefs = getSharedPreferences(context)
//        return prefs.getString(KEY_AUTH_TOKEN, null)
//    }
//
//    // Get user type
//    fun getUserType(context: Context): String? {
//        val prefs = getSharedPreferences(context)
//        return prefs.getString(KEY_USER_TYPE, null)
//    }
//
//    // Get user name
//    fun getUserName(context: Context): String? {
//        val prefs = getSharedPreferences(context)
//        return prefs.getString(KEY_USER_NAME, null)
//    }
//
//    // Get user email
//    fun getUserEmail(context: Context): String? {
//        val prefs = getSharedPreferences(context)
//        return prefs.getString(KEY_USER_EMAIL, null)
//    }
//
//    // Clear all auth data (for logout)
//    fun clearAuthData(context: Context) {
//        val prefs = getSharedPreferences(context)
//        prefs.edit().clear().apply()
//    }
//
//    // Save auth data after login
//    fun saveAuthData(
//        context: Context,
//        userId: Int,
//        userName: String,
//        userEmail: String,
//        userType: String?,
//        facultyId: String?,
//        profileImage: String?,
//        authToken: String?
//    ) {
//        val editor = getSharedPreferences(context).edit()
//
//        editor.putBoolean(KEY_IS_LOGGED_IN, true)
//        editor.putInt(KEY_USER_ID, userId)
//        editor.putString(KEY_USER_NAME, userName)
//        editor.putString(KEY_USER_EMAIL, userEmail)
//
//        userType?.let { editor.putString(KEY_USER_TYPE, it) }
//        facultyId?.let { editor.putString(KEY_FACULTY_ID, it) }
//        profileImage?.let { editor.putString(KEY_PROFILE_IMAGE, it) }
//        authToken?.let { editor.putString(KEY_AUTH_TOKEN, it) }
//
//        editor.apply()
//    }
//}