// sn_login.kt
package com.example.nursync // CHANGE TO YOUR PACKAGE NAME

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.util.Log
import android.util.Patterns
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import cn.pedant.SweetAlert.SweetAlertDialog
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputLayout
import com.google.gson.Gson
import org.json.JSONException
import org.json.JSONObject

class sn_login : AppCompatActivity() {

    // UI Elements
    private lateinit var etEmail: EditText
    private lateinit var etPassword: EditText
    private lateinit var emailLayout: TextInputLayout
    private lateinit var passwordLayout: TextInputLayout
    private lateinit var btnLogin: Button
    private lateinit var tvRegister: TextView
    private lateinit var tvForgotPassword: TextView

    // SharedPreferences
    private lateinit var sharedPreferences: SharedPreferences
    private lateinit var editor: SharedPreferences.Editor

    // Volley Request Queue
    private lateinit var requestQueue: RequestQueue
    private val gson = Gson()

    // API URL
    companion object {
        private const val LOGIN_URL = "https://nursync.online/api/login.php"

        // SharedPreferences keys
        const val PREF_NAME = "MyAppPref"
        const val KEY_IS_LOGGED_IN = "isLoggedIn"
        const val KEY_USER_ID = "userId"
        const val KEY_USER_NAME = "userName"
        const val KEY_USER_EMAIL = "userEmail"
        const val KEY_USER_TYPE = "userType"
        const val KEY_FACULTY_ID = "facultyId"
        const val KEY_PROFILE_IMAGE = "profileImage"
        const val KEY_AUTH_TOKEN = "authToken"
    }

    // Data classes for API response
    data class LoginResponse(
        val status: String,
        val message: String,
        val user: UserData? = null,
        val token: String? = null,
        val token_expires: String? = null
    )

    data class UserData(
        val id: Int,
        val full_name: String,
        val email: String,
        val faculty_id: String,
        val nurse_type: String?,
        val profile_image: String?,
        val status: String
    )

    data class LoginRequest(
        val email: String,
        val password: String
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.sn_loginx) // Your XML file name

        // Initialize SharedPreferences
        sharedPreferences = getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        editor = sharedPreferences.edit()

        // Initialize UI elements
        initializeViews()

        // Initialize Volley RequestQueue
        requestQueue = Volley.newRequestQueue(this)
        // Add this line in onCreate() AFTER setContentView()
        val registerCIButton = findViewById<MaterialButton>(R.id.registerCI)

// Add this click listener
        registerCIButton.setOnClickListener {
            // Open sn_RealLogin.kt
            val intent = Intent(this, SnRealLoginActivity::class.java)
            startActivity(intent)
        }

        // Check if user is already logged in
        checkIfLoggedIn()

        // Setup click listeners
        setupClickListeners()
    }

    private fun initializeViews() {
        // Initialize all UI elements using findViewById
        etEmail = findViewById(R.id.Usernameoremail)
        etPassword = findViewById(R.id.etPassword)
        emailLayout = findViewById(R.id.usernameLayout)
        passwordLayout = findViewById(R.id.passwordLayout)
        btnLogin = findViewById(R.id.btnLogin)
        tvRegister = findViewById(R.id.register)
        tvForgotPassword = findViewById(R.id.tvForgotPassword)
    }

    private fun checkIfLoggedIn() {
        val isLoggedIn = sharedPreferences.getBoolean(KEY_IS_LOGGED_IN, false)

        if (isLoggedIn) {
            // User is already logged in, redirect to main activity
            val intent = Intent(this, MainActivity::class.java)
            startActivity(intent)
            finish() // Close login activity
        }
    }

    private fun setupClickListeners() {
        // Login button click
        btnLogin.setOnClickListener {
            attemptLogin()
        }

        // Register text click - Navigate to CIRegistrationActivity
        tvRegister.setOnClickListener {
            val intent = Intent(this, CIRegistrationActivity::class.java)
            startActivity(intent)
        }

        // Forgot password click
        tvForgotPassword.setOnClickListener {
            // Navigate to forgot password activity
            try {
                val intent = Intent(this, Class.forName("com.example.nursync.sn_forgot_password"))
                startActivity(intent)
            } catch (e: ClassNotFoundException) {
                Toast.makeText(this, "Forgot password feature coming soon", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun attemptLogin() {
        // Get input values
        val email = etEmail.text.toString().trim()
        val password = etPassword.text.toString().trim()

        // Validate inputs
        if (!validateInputs(email, password)) {
            return
        }

        // Show loading
        btnLogin.isEnabled = false
        btnLogin.text = "Logging in..."

        // Create login request data
        val loginRequest = LoginRequest(email, password)

        try {
            val jsonBody = gson.toJson(loginRequest)
            val jsonObject = JSONObject(jsonBody)

            // Create JSON request
            val jsonObjectRequest = object : JsonObjectRequest(
                Request.Method.POST, LOGIN_URL, jsonObject,
                { response ->
                    handleLoginResponse(response)
                },
                { error ->
                    handleLoginError(error)
                }
            ) {
                override fun getHeaders(): Map<String, String> {
                    val headers = HashMap<String, String>()
                    headers["Content-Type"] = "application/json"
                    headers["Accept"] = "application/json"
                    return headers
                }
            }

            // Add request to queue
            requestQueue.add(jsonObjectRequest)

        } catch (e: JSONException) {
            e.printStackTrace()
            resetLoginButton()
            Toast.makeText(this, "Error creating request", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            e.printStackTrace()
            resetLoginButton()
            Toast.makeText(this, "Unexpected error", Toast.LENGTH_SHORT).show()
        }
    }

    private fun validateInputs(email: String, password: String): Boolean {
        var isValid = true

        // Reset error states
        emailLayout.error = null
        passwordLayout.error = null

        // Validate email
        if (email.isEmpty()) {
            emailLayout.error = "Email is required"
            isValid = false
        } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            emailLayout.error = "Enter a valid email address"
            isValid = false
        }

        // Validate password
        if (password.isEmpty()) {
            passwordLayout.error = "Password is required"
            isValid = false
        } else if (password.length < 6) {
            passwordLayout.error = "Password must be at least 6 characters"
            isValid = false
        }

        return isValid
    }

    private fun handleLoginResponse(response: JSONObject) {
        try {
            val loginResponse = gson.fromJson(response.toString(), LoginResponse::class.java)

            when (loginResponse.status) {
                "success" -> {
                    // Login successful
                    loginResponse.user?.let { user ->
                        // Save user data to SharedPreferences
                        saveUserData(user, loginResponse.token)

                        // Show success message
                        Toast.makeText(this, loginResponse.message, Toast.LENGTH_SHORT).show()

                        // Navigate to main activity
                        navigateToMainActivity(user)

                    } ?: run {
                        Toast.makeText(this, "Login error: No user data received", Toast.LENGTH_SHORT).show()
                        resetLoginButton()
                    }
                }

                "error" -> {
                    // Login failed - show error message from server
                    showLoginError(loginResponse.message)
                    resetLoginButton()
                }

                else -> {
                    Toast.makeText(this, "Unknown response from server", Toast.LENGTH_SHORT).show()
                    resetLoginButton()
                }
            }

        } catch (e: Exception) {
            e.printStackTrace()
            Log.e("LoginError", "Parsing error: ${e.message}")
            Toast.makeText(this, "Error parsing server response", Toast.LENGTH_SHORT).show()
            resetLoginButton()
        }
    }

    private fun saveUserData(user: UserData, token: String?) {
        editor.apply {
            putBoolean(KEY_IS_LOGGED_IN, true)
            putInt(KEY_USER_ID, user.id)
            putString(KEY_USER_NAME, user.full_name)
            putString(KEY_USER_EMAIL, user.email)
            putString(KEY_FACULTY_ID, user.faculty_id)
            user.nurse_type?.let { putString(KEY_USER_TYPE, it) }
            user.profile_image?.let { putString(KEY_PROFILE_IMAGE, it) }
            token?.let { putString(KEY_AUTH_TOKEN, it) }
            apply() // Save immediately
        }

        Log.d("Login", "User data saved: ${user.full_name} (ID: ${user.id})")
    }

    private fun navigateToMainActivity(user: UserData) {
        val intent = Intent(this, MainActivity::class.java)
        intent.putExtra("user_id", user.id)
        intent.putExtra("user_name", user.full_name)
        intent.putExtra("user_email", user.email)
        intent.putExtra("faculty_id", user.faculty_id)
        intent.putExtra("nurse_type", user.nurse_type ?: "")
        startActivity(intent)
        finish() // Close login activity
    }

    private fun showLoginError(message: String) {
        // Handle specific error messages from server
        when {
            message.contains("pending", ignoreCase = true) -> {
                SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                    .setTitleText("Pending Approval")
                    .setContentText("Account pending approval. Please wait for administrator approval.")
                    .setConfirmText("OK")
                    .show()
            }

            message.contains("rejected", ignoreCase = true) -> {
                SweetAlertDialog(this, SweetAlertDialog.ERROR_TYPE)
                    .setTitleText("Account Rejected")
                    .setContentText("Account has been rejected. Please contact the administrator.")
                    .setConfirmText("OK")
                    .show()
            }


            message.contains("archived", ignoreCase = true) -> {
                SweetAlertDialog(this, SweetAlertDialog.ERROR_TYPE)
                    .setTitleText("Account Archived")
                    .setContentText("Account is archived. Please contact the administrator.")
                    .setConfirmText("OK")
                    .show()
            }


            message.contains("invalid", ignoreCase = true) -> {
                SweetAlertDialog(this, SweetAlertDialog.ERROR_TYPE)
                    .setTitleText("Invalid Credentials")
                    .setContentText("Invalid email or password. Please try again.")
                    .setConfirmText("OK")
                    .show()
            }


            else -> {
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun handleLoginError(error: com.android.volley.VolleyError) {
        Log.e("LoginError", "Volley error: ${error.message}")

        // Reset button state first
        resetLoginButton()

        // Handle different types of errors
        when {
            error.networkResponse != null -> {
                // Server responded with error code
                when (error.networkResponse.statusCode) {
                    400 -> {
                        SweetAlertDialog(this, SweetAlertDialog.ERROR_TYPE)
                            .setTitleText("Bad Request")
                            .setContentText("Please check your input and try again.")
                            .setConfirmText("OK")
                            .show()
                    }

                    401 -> {
                        SweetAlertDialog(this, SweetAlertDialog.ERROR_TYPE)
                            .setTitleText("Unauthorized")
                            .setContentText("Invalid email or password.")
                            .setConfirmText("OK")
                            .show()
                    }

                    403 -> {
                        try {
                            val responseBody = String(error.networkResponse.data, Charsets.UTF_8)
                            val jsonResponse = JSONObject(responseBody)
                            val message = jsonResponse.optString("message", "Access forbidden")
                            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                        } catch (e: Exception) {
                            Toast.makeText(this, "Account not approved or archived", Toast.LENGTH_SHORT).show()
                        }
                    }
                    404 -> Toast.makeText(this, "Server endpoint not found", Toast.LENGTH_SHORT).show()
                    405 -> Toast.makeText(this, "Method not allowed", Toast.LENGTH_SHORT).show()
                    500 -> Toast.makeText(this, "Server error. Please try again later.", Toast.LENGTH_SHORT).show()
                    else -> Toast.makeText(this, "Server error (${error.networkResponse.statusCode})", Toast.LENGTH_SHORT).show()
                }
            }

            error.message?.contains("NoConnectionError") == true ||
                    error.message?.contains("UnknownHostException") == true -> {
                SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
                    .setTitleText("No Internet Connection")
                    .setContentText("Please check your network and try again.")
                    .setConfirmText("OK")
                    .show()

            }

            error.message?.contains("TimeoutError") == true -> {
                Toast.makeText(this, "Connection timeout. Server might be busy.", Toast.LENGTH_SHORT).show()
            }

            else -> {
                Toast.makeText(this, "Network error: ${error.message?.substring(0, minOf(50, error.message?.length ?: 0))}...", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun resetLoginButton() {
        btnLogin.isEnabled = true
        btnLogin.text = "LOGIN"
    }

    // Optional: Clear login data (for logout functionality)
    fun clearLoginData() {
        editor.clear().apply()

        SweetAlertDialog(this, SweetAlertDialog.SUCCESS_TYPE)
            .setTitleText("Logged Out")
            .setContentText("Logged out successfully.")
            .setConfirmText("OK")
            .show()
    }


    // Optional: Get current user data
    fun getCurrentUser(): UserData? {
        return if (sharedPreferences.getBoolean(KEY_IS_LOGGED_IN, false)) {
            UserData(
                id = sharedPreferences.getInt(KEY_USER_ID, -1),
                full_name = sharedPreferences.getString(KEY_USER_NAME, "") ?: "",
                email = sharedPreferences.getString(KEY_USER_EMAIL, "") ?: "",
                faculty_id = sharedPreferences.getString(KEY_FACULTY_ID, "") ?: "",
                nurse_type = sharedPreferences.getString(KEY_USER_TYPE, null),
                profile_image = sharedPreferences.getString(KEY_PROFILE_IMAGE, null),
                status = "approved" // Assuming if logged in, status is approved
            )
        } else {
            null
        }
    }
}