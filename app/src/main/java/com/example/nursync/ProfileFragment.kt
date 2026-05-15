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
import android.widget.*
import androidx.fragment.app.Fragment
import cn.pedant.SweetAlert.SweetAlertDialog
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.VolleyError
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.google.android.material.navigation.NavigationView
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Call
import okhttp3.Request as OkHttpRequest
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import com.android.volley.Response as VolleyResponse

class ProfileFragment : Fragment() {

    // UI
    private lateinit var etEmail: EditText
    private lateinit var etUsername: EditText
    private lateinit var etCurrentPassword: EditText
    private lateinit var etNewPassword: EditText
    private lateinit var etConfirmPassword: EditText
    private lateinit var etMobile: EditText
    private lateinit var btnSaveChanges: Button
    private lateinit var btnChooseProfileImage: Button
    private lateinit var ivProfileImage: ImageView
    private lateinit var tvIdNumber: TextView

    // State
    private var selectedImageUri: Uri? = null

    // Net
    private val PICK_IMAGE_REQUEST = 100
    private val VOLLEY_TAG = "ProfileFragment"
    private var requestQueue: RequestQueue? = null

    // URL helper
    private fun getApiUrl(endpoint: String): String {
        return "https://nursync.online/api/$endpoint"
    }

    private val okHttp by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestQueue = Volley.newRequestQueue(requireContext().applicationContext)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_profile, container, false)

        // Bind views
        etEmail            = view.findViewById(R.id.etEmail)
        etUsername         = view.findViewById(R.id.etUsername)
        etMobile           = view.findViewById(R.id.etMobile)
        etCurrentPassword  = view.findViewById(R.id.etCurrentPassword)
        etNewPassword      = view.findViewById(R.id.etNewPassword)
        etConfirmPassword  = view.findViewById(R.id.etConfirmPassword)
        btnSaveChanges     = view.findViewById(R.id.btnSaveChanges)
        btnChooseProfileImage = view.findViewById(R.id.btnChooseProfileImage)
        ivProfileImage     = view.findViewById(R.id.ivProfileImage)
        tvIdNumber         = view.findViewById(R.id.tvIdNumber)

        // Get user ID using SAFE method
        val userId = getCurrentUserId()

        if (userId > 0) {
            fetchProfileData(userId)
        } else {
            SweetAlertDialog(requireContext(), SweetAlertDialog.WARNING_TYPE)
                .setTitleText("Warning")
                .setContentText("User not logged in. Please login first.")
                .setConfirmClickListener { dialog ->
                    dialog.dismissWithAnimation()
                    redirectToLogin()
                }
                .show()
        }

        btnChooseProfileImage.setOnClickListener {
            val intent = Intent(Intent.ACTION_PICK).apply { type = "image/*" }
            startActivityForResult(intent, PICK_IMAGE_REQUEST)
        }

        btnSaveChanges.setOnClickListener {
            if (userId <= 0) {
                Toast.makeText(requireContext(), "Please login first", Toast.LENGTH_SHORT).show()
                redirectToLogin()
                return@setOnClickListener
            }

            val email       = etEmail.text.toString().trim()
            val username    = etUsername.text.toString().trim()
            val mobile      = etMobile.text.toString().trim()
            val currentPass = etCurrentPassword.text.toString().trim()
            val newPass     = etNewPassword.text.toString().trim()
            val confirmPass = etConfirmPassword.text.toString().trim()

            // Validation
            if (email.isEmpty()) {
                Toast.makeText(requireContext(), "Email cannot be empty", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                Toast.makeText(requireContext(), "Please enter a valid email", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (newPass.isNotEmpty() && newPass != confirmPass) {
                Toast.makeText(requireContext(), "New password and confirm password do not match", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (newPass.isNotEmpty() && currentPass.isEmpty()) {
                Toast.makeText(requireContext(), "Current password is required to change password", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (newPass.isNotEmpty() && newPass.length < 6) {
                Toast.makeText(requireContext(), "New password must be at least 6 characters", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            updateProfile(userId, email, username, mobile, currentPass, newPass)
        }

        return view
    }

    // ============ SAFE HELPER FUNCTIONS ============

    private fun getCurrentUserId(): Int {
        val prefs = requireActivity().getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)

        // SAFE method that handles any data type
        fun safeGetInt(key: String, default: Int = -1): Int {
            return try {
                when (val value = prefs.all[key]) {
                    is Int -> value
                    is String -> value.toIntOrNull() ?: default
                    is Long -> value.toInt()
                    is Float -> value.toInt()
                    else -> default
                }
            } catch (e: Exception) {
                Log.e("ProfileFragment", "Error getting $key: ${e.message}")
                default
            }
        }

        // Try all possible user ID keys
        return when {
            safeGetInt("user_id", -1) > 0 -> safeGetInt("user_id", -1)
            safeGetInt("userId", -1) > 0 -> safeGetInt("userId", -1)
            safeGetInt("KEY_USER_ID", -1) > 0 -> safeGetInt("KEY_USER_ID", -1)
            else -> -1
        }
    }

    private fun getCurrentFacultyId(): Int {
        val prefs = requireActivity().getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)

        fun safeGetInt(key: String, default: Int = -1): Int {
            return try {
                when (val value = prefs.all[key]) {
                    is Int -> value
                    is String -> value.toIntOrNull() ?: default
                    is Long -> value.toInt()
                    is Float -> value.toInt()
                    else -> default
                }
            } catch (e: Exception) {
                Log.e("ProfileFragment", "Error getting $key: ${e.message}")
                default
            }
        }

        // Try faculty_id first
        val facultyId = safeGetInt("faculty_id", -1)
        if (facultyId > 0) return facultyId

        // Try facultyId
        val facultyId2 = safeGetInt("facultyId", -1)
        if (facultyId2 > 0) return facultyId2

        // Try KEY_FACULTY_ID
        val facultyId3 = safeGetInt("KEY_FACULTY_ID", -1)
        if (facultyId3 > 0) return facultyId3

        // Fallback to user_id
        return getCurrentUserId()
    }

    private fun isUserLoggedIn(): Boolean {
        val prefs = requireActivity().getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)

        // Safe boolean getter
        fun safeGetBoolean(key: String, default: Boolean = false): Boolean {
            return try {
                when (val value = prefs.all[key]) {
                    is Boolean -> value
                    is String -> value.equals("true", ignoreCase = true)
                    is Int -> value == 1
                    else -> default
                }
            } catch (e: Exception) {
                Log.e("ProfileFragment", "Error getting boolean $key: ${e.message}")
                default
            }
        }

        // Check all possible login keys
        return safeGetBoolean("isLoggedIn") ||
                safeGetBoolean("is_logged_in") ||
                safeGetBoolean("KEY_IS_LOGGED_IN")
    }

    private fun redirectToLogin() {
        val intent = Intent(requireContext(), sn_login::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        activity?.finish()
    }

    /* ==================== GET PROFILE ==================== */

    private fun fetchProfileData(userId: Int) {
        // Since we're using your sn_login.php, we're always faculty
        val roleParam = "faculty"
        val url = getApiUrl("get_profile.php?role=$roleParam&user_id=$userId")

        Log.d("ProfileFragment", "Fetching profile from: $url")

        val request = object : JsonObjectRequest(
            Request.Method.GET, url, null,
            VolleyResponse.Listener { response ->
                if (!isAdded) return@Listener
                val ctx = context ?: return@Listener

                Log.d("ProfileFragment", "Profile response: ${response.toString()}")

                if (response.optString("status").equals("success", true)) {
                    val data = response.optJSONObject("data") ?: JSONObject()

                    // Get user data
                    val fullName = data.optString("full_name", "")
                    val email = data.optString("email", "")
                    val facultyId = data.optString("faculty_id", "")
                    val profileImage = data.optString("profile_image", "")
                    val nurseType = data.optString("nurse_type", "")

                    // Set UI fields
                    etUsername.setText(fullName)
                    etEmail.setText(email)

                    // Display faculty ID
                    tvIdNumber.text = if (facultyId.isNotBlank()) facultyId else "Not assigned"

                    // Load profile image
                    if (profileImage.isNotBlank()) {
                        loadProfileImage(profileImage)
                    } else {
                        // Show default avatar
                        loadDefaultAvatar(fullName)
                    }

                    // Optional: Show success toast
                    Toast.makeText(ctx, "Profile loaded successfully", Toast.LENGTH_SHORT).show()

                } else {
                    val errorMsg = response.optString("message", "Failed to load profile")
                    Toast.makeText(ctx, errorMsg, Toast.LENGTH_LONG).show()
                    Log.e("ProfileFragment", "Profile fetch error: $errorMsg")
                }
            },
            VolleyResponse.ErrorListener { error ->
                handleVolleyError(error)
            }
        ) {
            override fun getHeaders(): MutableMap<String, String> = authHeaders()
        }.apply {
            tag = VOLLEY_TAG
            // Add retry policy
            retryPolicy = com.android.volley.DefaultRetryPolicy(
                10000, // 10 seconds timeout
                1, // max 1 retry
                1.0f // backoff multiplier
            )
        }

        requestQueue?.add(request)
    }

    /* ==================== UPDATE PROFILE ==================== */

    private fun updateProfile(
        userId: Int,
        email: String,
        fullName: String,
        mobile: String,
        currentPassword: String,
        newPassword: String
    ) {
        // Always faculty for your login system
        val apiRole = "faculty"

        val payload = JSONObject().apply {
            put("user_id", userId)
            put("email", email)
            put("full_name", fullName)
            put("role", apiRole)

            // Add mobile if available
            if (mobile.isNotBlank()) {
                put("mobile", mobile)
            }

            // Add password fields only if changing password
            if (newPassword.isNotBlank() && currentPassword.isNotBlank()) {
                put("current_password", currentPassword)
                put("new_password", newPassword)
                put("confirm_password", newPassword)
            }
        }

        val url = getApiUrl("update_profile.php")
        Log.d("ProfileFragment", "Updating profile at: $url")
        Log.d("ProfileFragment", "Payload: ${payload.toString()}")

        val req = object : JsonObjectRequest(
            Request.Method.POST, url, payload,
            VolleyResponse.Listener { response ->
                if (!isAdded) return@Listener
                val ctx = context ?: return@Listener

                Log.d("ProfileFragment", "Update response: ${response.toString()}")

                if (response.optString("status").equals("success", true)) {
                    SweetAlertDialog(ctx, SweetAlertDialog.SUCCESS_TYPE)
                        .setTitleText("Success")
                        .setContentText("Profile updated successfully!")
                        .setConfirmClickListener { dialog ->
                            dialog.dismissWithAnimation()

                            // Clear password fields
                            etCurrentPassword.text?.clear()
                            etNewPassword.text?.clear()
                            etConfirmPassword.text?.clear()

                            // If password was changed, update SharedPreferences and reload
                            if (newPassword.isNotBlank()) {
                                // Update user info in SharedPreferences
                                updateUserInfoInPrefs(fullName, email)

                                // Show message about password change
                                Toast.makeText(ctx, "Password updated successfully", Toast.LENGTH_SHORT).show()
                            }

                            // Refresh profile data
                            fetchProfileData(userId)
                            safeRefreshNavHeader(userId)
                        }
                        .show()
                } else {
                    val errorMsg = response.optString("message", "Update failed")
                    SweetAlertDialog(ctx, SweetAlertDialog.ERROR_TYPE)
                        .setTitleText("Error")
                        .setContentText(errorMsg)
                        .show()
                    Log.e("ProfileFragment", "Update error: $errorMsg")
                }
            },
            VolleyResponse.ErrorListener { error ->
                handleVolleyError(error)
            }
        ) {
            override fun getHeaders(): MutableMap<String, String> =
                (authHeaders() + mapOf("Content-Type" to "application/json")).toMutableMap()
        }.apply {
            tag = VOLLEY_TAG
            retryPolicy = com.android.volley.DefaultRetryPolicy(
                10000, // 10 seconds timeout
                1, // max 1 retry
                1.0f // backoff multiplier
            )
        }

        requestQueue?.add(req)
    }

    private fun updateUserInfoInPrefs(fullName: String, email: String) {
        val prefs = requireActivity().getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)
        prefs.edit().apply {
            putString("userName", fullName)
            putString("user_name", fullName)
            putString("KEY_USER_NAME", fullName)
            putString("userEmail", email)
            putString("user_email", email)
            putString("KEY_USER_EMAIL", email)
            apply()
        }
        Log.d("ProfileFragment", "Updated user info in SharedPreferences")
    }

    /* ==================== UPLOAD PROFILE IMAGE ==================== */

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == PICK_IMAGE_REQUEST && resultCode == Activity.RESULT_OK) {
            val uri = data?.data ?: return
            selectedImageUri = uri

            // Show preview
            Glide.with(this)
                .load(uri)
                .placeholder(R.drawable.ic_placeholder)
                .circleCrop()
                .into(ivProfileImage)

            // Upload image
            val userId = getCurrentUserId()
            if (userId > 0) {
                uploadProfileImage(userId, uri)
            }
        }
    }

    private fun uploadProfileImage(userId: Int, imageUri: Uri) {
        val cr = context?.contentResolver ?: return
        val bytes = cr.openInputStream(imageUri)?.use { it.readBytes() }
        val mime = cr.getType(imageUri) ?: "image/jpeg"

        if (bytes == null) {
            showErrorDialog("Failed to read image")
            return
        }

        // Get file extension
        val ext = when {
            mime.contains("png", true) -> "png"
            mime.contains("webp", true) -> "webp"
            mime.contains("gif", true) -> "gif"
            mime.contains("heic", true) -> "heic"
            mime.contains("heif", true) -> "heif"
            mime.contains("bmp", true) -> "bmp"
            else -> "jpg"
        }

        // Always faculty for your system
        val apiRole = "faculty"

        // Build multipart request
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("user_id", userId.toString())
            .addFormDataPart("role", apiRole)
            .addFormDataPart(
                "profile_image",
                "profile_${System.currentTimeMillis()}.$ext",
                bytes.toRequestBody(mime.toMediaTypeOrNull())
            )
            .build()

        val url = getApiUrl("update_profile_image.php")
        Log.d("ProfileFragment", "Uploading image to: $url")

        val request = OkHttpRequest.Builder()
            .url(url)
            .addHeader("Accept", "application/json")
            .addHeader("Content-Type", "multipart/form-data")
            .post(body)
            .build()

        okHttp.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: Call, e: IOException) {
                activity?.runOnUiThread {
                    if (!isAdded) return@runOnUiThread
                    showErrorDialog("Upload failed: ${e.message}")
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val bodyStr = response.body?.string().orEmpty()

                activity?.runOnUiThread {
                    if (!isAdded) return@runOnUiThread
                    val ctx = requireContext()

                    if (!response.isSuccessful) {
                        showErrorDialog("Upload failed: HTTP ${response.code}\n$bodyStr")
                        return@runOnUiThread
                    }

                    try {
                        val json = JSONObject(bodyStr)
                        if (!json.optString("status").equals("success", true)) {
                            showErrorDialog(json.optString("message"))
                            return@runOnUiThread
                        }

                        // Get image URL
                        val imageUrl = when {
                            json.has("image_url") -> json.getString("image_url")
                            json.has("data") && json.getJSONObject("data").has("profile_image") ->
                                json.getJSONObject("data").getString("profile_image")
                            else -> ""
                        }.trim()

                        if (imageUrl.isNotBlank()) {
                            // Reload profile to get updated image
                            fetchProfileData(userId)

                            // Update navigation header
                            safeRefreshNavHeader(userId)

                            showSuccessDialog("Profile image updated successfully!")
                        } else {
                            showSuccessDialog("Profile image updated!")
                        }

                    } catch (e: Exception) {
                        showErrorDialog("JSON parse error: ${e.message}")
                    }
                }
            }
        })
    }

    /* ==================== IMAGE LOADING HELPERS ==================== */

    private fun loadProfileImage(imageUrl: String) {
        val safeUrl = getSafeAvatarUrl(imageUrl)

        Glide.with(this)
            .load(safeUrl)
            .placeholder(R.drawable.ic_placeholder)
            .error(R.drawable.ic_placeholder)
            .circleCrop()
            .diskCacheStrategy(DiskCacheStrategy.ALL)
            .into(ivProfileImage)
    }

    private fun loadDefaultAvatar(name: String) {
        val initials = if (name.isNotBlank()) {
            name.split(" ").mapNotNull { it.firstOrNull()?.toString() }
                .take(2).joinToString("")
        } else {
            "NU"
        }

        val avatarUrl = "https://ui-avatars.com/api/?name=$initials&background=0D8ABC&color=fff&size=256"

        Glide.with(this)
            .load(avatarUrl)
            .placeholder(R.drawable.ic_placeholder)
            .circleCrop()
            .into(ivProfileImage)
    }

    private fun getSafeAvatarUrl(path: String): String {
        if (path.isBlank() || path == "null" || path == "default.png") {
            return "https://nursync.online/uploads/profile_images/default.png"
        }

        // Remove cache buster if present
        val cleanPath = path.split('?').first()

        return when {
            cleanPath.startsWith("http") -> cleanPath
            else -> {
                // Assume it's relative to your server
                "https://nursync.online/$cleanPath"
            }
        }
    }

    /* ==================== DIALOG HELPERS ==================== */

    private fun showSuccessDialog(message: String) {
        if (!isAdded) return
        SweetAlertDialog(requireContext(), SweetAlertDialog.SUCCESS_TYPE)
            .setTitleText("Success")
            .setContentText(message)
            .show()
    }

    private fun showErrorDialog(message: String) {
        if (!isAdded) return
        SweetAlertDialog(requireContext(), SweetAlertDialog.ERROR_TYPE)
            .setTitleText("Error")
            .setContentText(message)
            .show()
    }

    /* ==================== OTHER HELPERS ==================== */

    private fun handleVolleyError(error: VolleyError) {
        if (!isAdded) return

        val status = error.networkResponse?.statusCode
        val body = error.networkResponse?.data?.let {
            try { String(it) } catch (_: Exception) { null }
        }

        val msg = buildString {
            append("Network error")
            if (status != null) append(" (HTTP $status)")
            if (!body.isNullOrBlank()) append(": ${body.take(200)}")
            else if (!error.message.isNullOrBlank()) append(": ${error.message}")
        }

        showErrorDialog(msg)
        Log.e("ProfileFragment", "Volley error: $msg")
    }

    private fun authHeaders(): MutableMap<String, String> {
        val sp = requireActivity().getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)
        val token = sp.getString("auth_token", null) ?: sp.getString("access_token", null)

        val headers = mutableMapOf("Accept" to "application/json")
        if (!token.isNullOrBlank()) {
            headers["Authorization"] = "Bearer $token"
        }

        return headers
    }

    private fun safeRefreshNavHeader(userId: Int) {
        // Refresh MainActivity navigation header if we're in MainActivity
        val mainActivity = activity as? MainActivity
        mainActivity?.let {
            val navView = it.findViewById<NavigationView?>(R.id.nav_view) ?: return
            val header = if (navView.headerCount > 0) navView.getHeaderView(0) else null

            header?.let { h ->
                val navHeaderImage = h.findViewById<ImageView?>(R.id.navHeaderImage)
                val navHeaderName = h.findViewById<TextView?>(R.id.navHeaderName)
                val navHeaderEmail = h.findViewById<TextView?>(R.id.navHeaderEmail)
                val toolbarProfileImage = it.findViewById<ImageView?>(R.id.profile_image)

                if (navHeaderImage != null && navHeaderName != null &&
                    navHeaderEmail != null && toolbarProfileImage != null) {

                    // Refresh profile data
                    val prefs = requireActivity().getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)
                    val userName = prefs.getString("userName", "")
                    val userEmail = prefs.getString("userEmail", "")

                    navHeaderName.text = userName
                    navHeaderEmail.text = userEmail

                    // Reload profile image
                    fetchProfileData(userId)
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        requestQueue?.cancelAll(VOLLEY_TAG)
    }
}