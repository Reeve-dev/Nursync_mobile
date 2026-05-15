package com.example.nursync

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import cn.pedant.SweetAlert.SweetAlertDialog
import com.android.volley.Request
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import com.bumptech.glide.Glide
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import org.json.JSONObject

class ProfileSNFragment : Fragment() {

    // UI Components
    private lateinit var etUsername: TextInputEditText
    private lateinit var tvIdNumber: TextInputEditText
    private lateinit var etCurrentPassword: TextInputEditText
    private lateinit var etNewPassword: TextInputEditText
    private lateinit var etConfirmPassword: TextInputEditText
    private lateinit var btnSaveChanges: MaterialButton
    private lateinit var btnChooseProfileImage: MaterialButton
    private lateinit var ivProfileImage: android.widget.ImageView

    private var selectedImageUri: Uri? = null
    private val PICK_IMAGE_REQUEST = 100

    // SharedPreferences keys
    companion object {
        const val PREF = "MyAppPref"
        const val KEY_IS_LOGGED_IN = "is_logged_in"
        const val KEY_USER_ID = "user_id"
        const val KEY_USER_NAME = "user_name"
        const val KEY_USER_EMAIL = "user_email"
        const val KEY_STUDENT_ID = "student_id"
        const val KEY_FACULTY = "faculty"
        const val KEY_ROLE = "role"
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_sn_profile, container, false)

        // Initialize views
        etUsername = view.findViewById(R.id.etUsername)
        tvIdNumber = view.findViewById(R.id.tvIdNumber)
        etCurrentPassword = view.findViewById(R.id.etCurrentPassword)
        etNewPassword = view.findViewById(R.id.etNewPassword)
        etConfirmPassword = view.findViewById(R.id.etConfirmPassword)
        btnSaveChanges = view.findViewById(R.id.btnSaveChanges)
        btnChooseProfileImage = view.findViewById(R.id.btnChooseProfileImage)
        ivProfileImage = view.findViewById(R.id.ivProfileImage)

        // Load user data
        loadUserData()

        // Setup click listeners
        setupClickListeners()

        return view
    }

    // ==================== HELPER METHODS ====================

    private fun isUserLoggedIn(): Boolean {
        val sharedPref = requireContext().getSharedPreferences(PREF, Context.MODE_PRIVATE)
        return sharedPref.getBoolean(KEY_IS_LOGGED_IN, false)
    }

    private fun getUserData(): Map<String, String?> {
        val sharedPref = requireContext().getSharedPreferences(PREF, Context.MODE_PRIVATE)
        return mapOf(
            KEY_USER_ID to sharedPref.getString(KEY_USER_ID, null),
            KEY_USER_NAME to sharedPref.getString(KEY_USER_NAME, null),
            KEY_USER_EMAIL to sharedPref.getString(KEY_USER_EMAIL, null),
            KEY_STUDENT_ID to sharedPref.getString(KEY_STUDENT_ID, null),
            KEY_FACULTY to sharedPref.getString(KEY_FACULTY, null),
            KEY_ROLE to sharedPref.getString(KEY_ROLE, "student")
        )
    }

    private fun saveUserData(key: String, value: String) {
        val sharedPref = requireContext().getSharedPreferences(PREF, Context.MODE_PRIVATE)
        with(sharedPref.edit()) {
            putString(key, value)
            apply()
        }
    }

    // ==================== DATA LOADING ====================

    private fun loadUserData() {
        if (!isUserLoggedIn()) {
            showError("You are not logged in. Please login first.")
            redirectToLogin()
            return
        }

        // Get user data from SharedPreferences
        val userData = getUserData()

        // Set user data in profile fields
        val userName = userData[KEY_USER_NAME]
        if (userName != null && userName.isNotEmpty()) {
            etUsername.setText(userName)
        }

        val studentId = userData[KEY_STUDENT_ID]
        if (studentId != null && studentId.isNotEmpty()) {
            tvIdNumber.setText(studentId)
        } else {
            tvIdNumber.setText("Not assigned")
        }

        // Load profile image from API
        loadProfileImageFromAPI()
    }

    private fun loadProfileImageFromAPI() {
        val userData = getUserData()
        val userId = userData[KEY_USER_ID]

        if (userId == null || userId.isEmpty()) {
            Log.d("ProfileSNFragment", "User ID is null or empty")
            return
        }

        val url = "https://nursync.online/api/get_profile.php?user_id=$userId&role=student"

        Log.d("ProfileSNFragment", "Loading profile from: $url")

        val request = JsonObjectRequest(
            Request.Method.GET, url, null,
            { response ->
                try {
                    Log.d("ProfileSNFragment", "Profile response: ${response.toString()}")

                    if (response.optString("status") == "success") {
                        val data = response.optJSONObject("data")
                        if (data != null) {
                            // Update username if different
                            val apiUsername = data.optString("username")
                                ?: data.optString("full_name")
                                ?: data.optString("name")

                            if (!apiUsername.isNullOrEmpty()) {
                                val currentUsername = etUsername.text.toString()
                                if (apiUsername != currentUsername) {
                                    etUsername.setText(apiUsername)
                                    saveUserData(KEY_USER_NAME, apiUsername)
                                }
                            }

                            // Update student ID if different
                            val apiStudentId = data.optString("id_number")
                            if (!apiStudentId.isNullOrEmpty()) {
                                val currentStudentId = tvIdNumber.text.toString()
                                if (apiStudentId != currentStudentId) {
                                    tvIdNumber.setText(apiStudentId)
                                    saveUserData(KEY_STUDENT_ID, apiStudentId)
                                }
                            }

                            // Load profile image
                            val profileImage = data.optString("profile_image", "")
                            if (!profileImage.isNullOrEmpty()) {
                                loadProfileImage(profileImage)
                            }
                        }
                    } else {
                        Log.e("ProfileSNFragment", "API error: ${response.optString("message")}")
                    }
                } catch (e: Exception) {
                    Log.e("ProfileSNFragment", "Error parsing response: ${e.message}")
                }
            },
            { error ->
                Log.e("ProfileSNFragment", "Network error: ${error.message}")
            }
        )

        Volley.newRequestQueue(requireContext()).add(request)
    }

    private fun loadProfileImage(imageUrl: String) {
        if (imageUrl.isEmpty()) {
            // Load default placeholder
            Glide.with(this)
                .load(R.drawable.ic_placeholder)
                .circleCrop()
                .into(ivProfileImage)
            return
        }

        val safeUrl = if (imageUrl.startsWith("http", true)) {
            imageUrl
        } else {
            "https://nursync.online/$imageUrl".trimStart('/')
        }

        Log.d("ProfileSNFragment", "Loading profile image from: $safeUrl")

        Glide.with(this)
            .load(safeUrl)
            .placeholder(R.drawable.ic_placeholder)
            .error(R.drawable.ic_placeholder)
            .circleCrop()
            .into(ivProfileImage)
    }

    // ==================== CLICK LISTENERS ====================

    private fun setupClickListeners() {
        btnChooseProfileImage.setOnClickListener {
            val intent = Intent(Intent.ACTION_PICK)
            intent.type = "image/*"
            startActivityForResult(intent, PICK_IMAGE_REQUEST)
        }

        btnSaveChanges.setOnClickListener {
            if (!isUserLoggedIn()) {
                showError("You are not logged in. Please login first.")
                redirectToLogin()
                return@setOnClickListener
            }
            updateProfile()
        }
    }

    // ==================== IMAGE HANDLING ====================

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == PICK_IMAGE_REQUEST && resultCode == Activity.RESULT_OK) {
            data?.data?.let { uri ->
                selectedImageUri = uri
                // Show preview
                Glide.with(this)
                    .load(uri)
                    .placeholder(R.drawable.ic_placeholder)
                    .circleCrop()
                    .into(ivProfileImage)

                // Show info message about upload
                SweetAlertDialog(requireContext(), SweetAlertDialog.WARNING_TYPE)
                    .setTitleText("Info")
                    .setContentText("Profile image preview saved. Upload feature coming soon!")
                    .show()
            }
        }
    }

    // ==================== PROFILE UPDATE ====================

    private fun updateProfile() {
        val userData = getUserData()
        val userId = userData[KEY_USER_ID]

        if (userId == null || userId.isEmpty()) {
            showError("User not logged in")
            redirectToLogin()
            return
        }

        val username = etUsername.text.toString().trim()
        val currentPassword = etCurrentPassword.text.toString().trim()
        val newPassword = etNewPassword.text.toString().trim()
        val confirmPassword = etConfirmPassword.text.toString().trim()

        // Validate inputs
        if (username.isEmpty()) {
            showError("Username cannot be empty")
            return
        }

        // Password validation
        if (newPassword.isNotEmpty()) {
            if (currentPassword.isEmpty()) {
                showError("Current password is required to change password")
                return
            }

            if (newPassword.length < 6) {
                showError("New password must be at least 6 characters")
                return
            }

            if (newPassword != confirmPassword) {
                showError("New password and confirm password do not match")
                return
            }
        }

        // Prepare update data - student profile update
        val updateData = JSONObject().apply {
            put("user_id", userId)
            put("username", username)
            put("role", "student") // Student role

            if (currentPassword.isNotEmpty() && newPassword.isNotEmpty()) {
                put("current_password", currentPassword)
                put("new_password", newPassword)
            }
        }

        // Send update request
        val url = "https://nursync.online/api/update_profile.php"

        Log.d("ProfileSNFragment", "Updating profile at: $url")
        Log.d("ProfileSNFragment", "Update data: ${updateData.toString()}")

        val request = JsonObjectRequest(
            Request.Method.POST, url, updateData,
            { response ->
                Log.d("ProfileSNFragment", "Update response: ${response.toString()}")

                if (response.optString("status") == "success") {
                    showSuccess("Profile updated successfully!")

                    // Save updated username locally
                    saveUserData(KEY_USER_NAME, username)

                    // Clear password fields
                    etCurrentPassword.text?.clear()
                    etNewPassword.text?.clear()
                    etConfirmPassword.text?.clear()

                    // Refresh data
                    loadProfileImageFromAPI()

                } else {
                    val errorMsg = response.optString("message", "Update failed")
                    showError(errorMsg)
                }
            },
            { error ->
                Log.e("ProfileSNFragment", "Update error: ${error.message}")
                showError("Network error: ${error.message}")
            }
        )

        Volley.newRequestQueue(requireContext()).add(request)
    }

    // ==================== NAVIGATION & UI ====================

    private fun redirectToLogin() {
        val intent = Intent(requireContext(), sn_login::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        activity?.finish()
    }

    private fun showSuccess(message: String) {
        SweetAlertDialog(requireContext(), SweetAlertDialog.SUCCESS_TYPE)
            .setTitleText("Success")
            .setContentText(message)
            .show()
    }

    private fun showError(message: String) {
        SweetAlertDialog(requireContext(), SweetAlertDialog.ERROR_TYPE)
            .setTitleText("Error")
            .setContentText(message)
            .show()
    }

    // ==================== LIFECYCLE ====================

    override fun onResume() {
        super.onResume()
        // Refresh data when fragment is resumed
        if (isUserLoggedIn()) {
            loadUserData()
        } else {
            redirectToLogin()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        // Clean up any resources if needed
    }
}