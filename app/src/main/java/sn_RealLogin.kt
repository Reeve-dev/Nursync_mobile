package com.example.nursync

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import cn.pedant.SweetAlert.SweetAlertDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import org.json.JSONObject
import java.io.IOException

class SnRealLoginActivity : AppCompatActivity() {

    // UI Components
    private lateinit var etUsername: TextInputEditText
    private lateinit var etPassword: TextInputEditText
    private lateinit var btnLogin: MaterialButton
    private lateinit var btnClinicalInstructor: MaterialButton
    private lateinit var tvRegister: TextView
    private lateinit var tvForgotPassword: TextView

    // HTTP client
    private val client = OkHttpClient()
    private val JSON = "application/json; charset=utf-8".toMediaType()

    // API URLs
    private val BASE_URL = "https://nursync.online/"
    private val LOGIN_URL = "${BASE_URL}api/sn_login.php"

    companion object {
        // SharedPreferences keys - IMPORTANT: Use the same PREF name as SnMainActivity
        const val PREF = "MyAppPref" // Changed to match SnMainActivity
        const val KEY_IS_LOGGED_IN = "is_logged_in"
        const val KEY_USER_ID = "user_id"
        const val KEY_USER_EMAIL = "user_email"
        const val KEY_USER_NAME = "user_name"
        const val KEY_STUDENT_ID = "student_id"
        const val KEY_FACULTY = "faculty"
        const val KEY_LOGIN_TIMESTAMP = "login_timestamp"
        const val KEY_ROLE = "role" // Added to match your existing code

        /**
         * Static method to logout from any activity
         * This will be called from SnMainActivity
         */
        fun logout(context: Context) {
            val sharedPref = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            with(sharedPref.edit()) {
                clear() // Clear all stored data
                apply()
            }

            // Also clear Auth if it exists
            try {
                val authClass = Class.forName("com.example.nursync.Auth")
                val clearMethod = authClass.getMethod("clear", Context::class.java)
                clearMethod.invoke(null, context)
            } catch (e: Exception) {
                // Auth class might not exist, that's okay
            }

            // Navigate back to login activity
            val intent = Intent(context, sn_login::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            context.startActivity(intent)

            SweetAlertDialog(context, SweetAlertDialog.SUCCESS_TYPE)
                .setTitleText("Logged Out")
                .setContentText("Logged out successfully")
                .setConfirmText("OK")
                .show()

        }

        /**
         * Check if user is logged in from any activity
         */
        fun isLoggedIn(context: Context): Boolean {
            val sharedPref = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            return sharedPref.getBoolean(KEY_IS_LOGGED_IN, false)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.snreal_login)

        initViews()
        setupClickListeners()

        // Check if user is already logged in and session is valid
        if (isUserLoggedIn() && isSessionValid()) {
            navigateToMainActivity()
        } else if (!isSessionValid()) {
            // Session expired, clear login
            logoutUser()
            Toast.makeText(this, "Session expired. Please login again.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun initViews() {
        etUsername = findViewById(R.id.Usernameoremail)
        etPassword = findViewById(R.id.etPassword)
        btnLogin = findViewById(R.id.btnLogin)
        btnClinicalInstructor = findViewById(R.id.ClinicalStructorLogin)
        tvRegister = findViewById(R.id.registerSn)
        tvForgotPassword = findViewById(R.id.tvForgotPassword)
    }

    private fun setupClickListeners() {
        btnLogin.setOnClickListener { attemptLogin() }
        btnClinicalInstructor.setOnClickListener { navigateToCILogin() }
        tvRegister.setOnClickListener { navigateToRegistration() }
        tvForgotPassword.setOnClickListener {
            Toast.makeText(this, "Forgot password feature coming soon", Toast.LENGTH_SHORT).show()
        }
    }

    // ============================
    // SESSION MANAGEMENT FUNCTIONS
    // ============================

    /**
     * Check if user is logged in based on SharedPreferences
     */
    private fun isUserLoggedIn(): Boolean {
        val sharedPref = getSharedPreferences(PREF, MODE_PRIVATE)
        return sharedPref.getBoolean(KEY_IS_LOGGED_IN, false)
    }

    /**
     * Check if session is still valid (not expired)
     * You can set session expiry time (e.g., 7 days, 30 days, etc.)
     */
    private fun isSessionValid(): Boolean {
        val sharedPref = getSharedPreferences(PREF, MODE_PRIVATE)
        val loginTimestamp = sharedPref.getLong(KEY_LOGIN_TIMESTAMP, 0)

        // If no timestamp, session is invalid
        if (loginTimestamp == 0L) return false

        // Calculate session expiry (7 days in milliseconds)
        val sessionDuration = 7 * 24 * 60 * 60 * 1000L // 7 days
        val currentTime = System.currentTimeMillis()

        // Check if session has expired
        return (currentTime - loginTimestamp) < sessionDuration
    }

    /**
     * Logout user - clear all session data
     */
    private fun logoutUser() {
        val sharedPref = getSharedPreferences(PREF, MODE_PRIVATE)
        with(sharedPref.edit()) {
            remove(KEY_IS_LOGGED_IN)
            remove(KEY_LOGIN_TIMESTAMP)
            apply()
        }
    }

    // ============================
    // NAVIGATION FUNCTIONS
    // ============================

    private fun navigateToCILogin() {
        try {
            val intent = Intent(this, sn_login::class.java)
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "CI Login screen not found", Toast.LENGTH_SHORT).show()
        }
    }

    private fun navigateToMainActivity() {
        val intent = Intent(this, SnMainActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }

    private fun navigateToRegistration() {
        val intent = Intent(this, SnRegistrationActivity::class.java)
        startActivity(intent)
    }

    // ============================
    // LOGIN FUNCTIONS
    // ============================

    private fun attemptLogin() {
        val username = etUsername.text.toString().trim()
        val password = etPassword.text.toString().trim()

        // Validate inputs
        if (username.isEmpty()) {
            etUsername.error = "Email or Student ID is required"
            return
        }

        if (password.isEmpty()) {
            etPassword.error = "Password is required"
            return
        }

        if (password.length < 6) {
            etPassword.error = "Password must be at least 6 characters"
            return
        }

        // Disable login button during request
        btnLogin.isEnabled = false
        btnLogin.text = "Logging in..."

        // Perform login
        performLogin(username, password)
    }

    private fun performLogin(username: String, password: String) {
        val jsonObject = JSONObject().apply {
            put("email", username)
            put("password", password)
        }

        val requestBody = RequestBody.create(JSON, jsonObject.toString())

        val request = Request.Builder()
            .url(LOGIN_URL)
            .post(requestBody)
            .addHeader("Content-Type", "application/json")
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    btnLogin.isEnabled = true
                    btnLogin.text = "LOGIN"
                    showError("Network error: ${e.message}")
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val responseBody = response.body?.string()

                runOnUiThread {
                    btnLogin.isEnabled = true
                    btnLogin.text = "LOGIN"

                    try {
                        val json = JSONObject(responseBody)
                        val status = json.getString("status")
                        val message = json.getString("message")

                        when (status) {
                            "success" -> {
                                handleLoginSuccess(json)
                            }
                            "account_pending" -> {
                                showAccountPending(message, json.optJSONObject("data"))
                            }
                            "registration_required",
                            "registration_expired",
                            "requires_reregistration" -> {
                                showRegistrationRequired(message, json)
                            }
                            "account_suspended",
                            "account_blocked",
                            "account_inactive" -> {
                                showAccountIssue(status, message)
                            }
                            "error" -> {
                                showError("Login failed: $message")
                            }
                            else -> {
                                showError("Unexpected response: $message")
                            }
                        }
                    } catch (e: Exception) {
                        Log.e("Login", "Error parsing response: ${e.message}")
                        showError("Invalid server response")
                    }
                }
            }
        })
    }

    private fun handleLoginSuccess(json: JSONObject) {
        val data = json.optJSONObject("data")
        val canLogin = json.optBoolean("can_login", false)

        if (canLogin && data != null) {
            // Save user session with timestamp
            saveUserSession(data)

            // Show success message
            val userName = data.optString("name", "User")
            val expiryMessage = json.optString("expires_at", null)?.let {
                try {
                    val dateFormat = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
                    val displayFormat = java.text.SimpleDateFormat("MMM dd, yyyy", java.util.Locale.getDefault())
                    val date = dateFormat.parse(it)
                    "\nRegistration valid until: ${displayFormat.format(date)}"
                } catch (e: Exception) {
                    ""
                }
            } ?: ""

            SweetAlertDialog(this, SweetAlertDialog.SUCCESS_TYPE)
                .setTitleText("Welcome Back!")
                .setContentText("Welcome back, $userName!$expiryMessage")
                .setConfirmText("OK")
                .show()


            // Navigate to main activity
            navigateToMainActivity()
        } else {
            showError("Login failed: Invalid response")
        }
    }

    private fun saveUserSession(userData: JSONObject) {
        val sharedPref = getSharedPreferences(PREF, MODE_PRIVATE)
        with(sharedPref.edit()) {
            putBoolean(KEY_IS_LOGGED_IN, true)
            putString(KEY_USER_ID, userData.optString("user_id"))
            putString(KEY_USER_EMAIL, userData.optString("email"))
            putString(KEY_USER_NAME, userData.optString("name"))
            putString(KEY_STUDENT_ID, userData.optString("id_number"))
            putString(KEY_FACULTY, userData.optString("faculty"))
            putLong(KEY_LOGIN_TIMESTAMP, System.currentTimeMillis())
            putString(KEY_ROLE, "student") // Set role as student
            apply()
        }
    }

    // ============================
    // DIALOG AND UI FUNCTIONS
    // ============================

    private fun showAccountPending(message: String, data: JSONObject?) {
        val userName = data?.optString("name", "User") ?: "User"
        val userId = data?.optString("user_id", "") ?: ""

        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("Account Pending ⏳")
            .setContentText("Hello $userName!\n\n$message\n\nPlease wait for your registration card to be verified.")
            .setConfirmText("OK")
            .setCancelText("Check Status")
            .setConfirmClickListener { dialog ->
                dialog.dismissWithAnimation()
                etPassword.text?.clear()
            }
            .setCancelClickListener { dialog ->
                dialog.dismissWithAnimation()
                checkAccountStatus(userId)
            }
            .show()
    }


    private fun showRegistrationRequired(message: String, json: JSONObject) {
        val data = json.optJSONObject("data")
        val userName = data?.optString("name", "User") ?: "User"

        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("Registration Required 📋")
            .setContentText("Hello $userName!\n\n$message")
            .setConfirmText("Register")
            .setCancelText("Later")
            .setConfirmClickListener { dialog ->
                dialog.dismissWithAnimation()
                navigateToRegistration()
            }
            .setCancelClickListener { dialog ->
                dialog.dismissWithAnimation()
                etPassword.text?.clear()
            }
            .show()
    }


    private fun showAccountIssue(status: String, message: String) {
        val title = when (status) {
            "account_suspended" -> "Account Suspended ⚠️"
            "account_blocked" -> "Account Blocked 🚫"
            else -> "Account Inactive"
        }

        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("OK") { dialog, _ ->
                dialog.dismiss()
                etPassword.text?.clear()
            }
            .show()
    }

    private fun checkAccountStatus(userIdentifier: String) {
        Toast.makeText(this, "Checking account status...", Toast.LENGTH_SHORT).show()
    }

    private fun showError(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    // ============================
    // XML onClick HANDLER
    // ============================

    fun onClick(view: android.view.View) {
        when (view.id) {
            R.id.btnLogin -> attemptLogin()
            R.id.registerSn -> navigateToRegistration()
            R.id.ClinicalStructorLogin -> navigateToCILogin()
        }
    }
}