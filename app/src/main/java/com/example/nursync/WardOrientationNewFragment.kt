package com.example.nursync

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.gson.Gson
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import java.text.SimpleDateFormat
import java.util.*

class WardOrientationNewFragment : Fragment() {

    private var isLoading = false

    private lateinit var inputTitle: TextInputEditText
    private lateinit var inputWard: AutoCompleteTextView
    private lateinit var inputSummary: TextInputEditText
    private lateinit var inputDuration: TextInputEditText
    private lateinit var inputCulture: TextInputEditText
    private lateinit var inputRoutines: TextInputEditText
    private lateinit var inputCases: TextInputEditText
    private lateinit var inputWorkload: TextInputEditText
    private lateinit var inputEmergencies: TextInputEditText
    private lateinit var inputLayout: TextInputEditText
    private lateinit var inputTips: TextInputEditText
    private lateinit var btnSaveDraft: MaterialButton
    private lateinit var btnPublish: MaterialButton

    interface WardOrientationApi {
        @POST("Wards_Orientation.php")
        fun createOrientation(@Body request: WardOrientationRequest): Call<WardOrientationSaveResponse>
    }

    data class WardOrientationSaveResponse(
        val success: Boolean,
        val message: String,
        val data: WardOrientationData? = null,
        val id: Int? = null
    )

    data class WardOrientationData(
        val id: Int,
        val ward_code: String,
        val title: String,
        val summary: String?,
        val culture_text: String?,
        val routines_text: String?,
        val patient_cases_text: String?,
        val workload_text: String?,
        val emergencies_text: String?,
        val layout_locations_text: String?,
        val tips_text: String?,
        val estimated_watch_minutes: Int?,
        val status: String?,
        val created_by_faculty_id: Int?
    )

    data class WardOrientationRequest(
        val action: String,
        val ward_code: String,
        val title: String,
        val summary: String? = null,
        val culture_text: String? = null,
        val routines_text: String? = null,
        val patient_cases_text: String? = null,
        val workload_text: String? = null,
        val emergencies_text: String? = null,
        val layout_locations_text: String? = null,
        val tips_text: String? = null,
        val estimated_watch_minutes: String? = null,
        val status: String,
        val created_by_faculty_id: Int,
        val published_at: String? = null
    )

    // Ward code mapping for display text to code conversion
    private val wardCodeMap = mapOf(
        "— Select ward —" to "",
        "Community Health Nursing (CHN)" to "CHN",
        "Obstetrics (OB)" to "OB",
        "Delivery Room (DR)" to "DR",
        "Pediatrics (PEDIA)" to "PEDIA",
        "Medical–Surgical (MS)" to "MS",
        "ICU (ICU)" to "ICU",
        "Oncology (ONCO)" to "ONCO",
        "Geriatric (GERIA)" to "GERIA",
        "Orthopedics (ORTHO)" to "ORTHO",
        "Psychiatric (PSYCH)" to "PSYCH",
        "Emergency Room (ER)" to "ER",
        "Operating Room (OR)" to "OR",
        "Medicine Ward (MEDICINE)" to "MEDICINE",
        "Surgery Ward (SURGERY)" to "SURGERY",
        "Dialysis / DN (DN)" to "DN",
        "CDN (CDN)" to "CDN"
    )

    private val wardsList = listOf(
        "— Select ward —",
        "Community Health Nursing (CHN)",
        "Obstetrics (OB)",
        "Delivery Room (DR)",
        "Pediatrics (PEDIA)",
        "Medical–Surgical (MS)",
        "ICU (ICU)",
        "Oncology (ONCO)",
        "Geriatric (GERIA)",
        "Orthopedics (ORTHO)",
        "Psychiatric (PSYCH)",
        "Emergency Room (ER)",
        "Operating Room (OR)",
        "Medicine Ward (MEDICINE)",
        "Surgery Ward (SURGERY)",
        "Dialysis / DN (DN)",
        "CDN (CDN)"
    )

    private val api: WardOrientationApi by lazy {
        // Safe logging
        val logging = HttpLoggingInterceptor().apply {
            val isDebug = context?.applicationInfo?.let { appInfo ->
                (appInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
            } ?: true

            level = if (isDebug) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }

        // Authentication interceptor
        val authInterceptor = Interceptor { chain ->
            val original = chain.request()
            val context = context

            val requestBuilder = original.newBuilder()
                .method(original.method, original.body)

            // Add auth token if available
            context?.let {
                val token = getAuthToken(it)
                token?.let { authToken ->
                    requestBuilder.header("Authorization", "Bearer $authToken")
                }
            }

            // Always add content type
            requestBuilder.header("Content-Type", "application/json")
            requestBuilder.header("Accept", "application/json")

            chain.proceed(requestBuilder.build())
        }

        val client = OkHttpClient.Builder()
            .addInterceptor(logging)
            .addInterceptor(authInterceptor)
            .build()

        Retrofit.Builder()
            .baseUrl("https://nursync.online/api/v1/wards_orientations/")
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(WardOrientationApi::class.java)
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val root = inflater.inflate(R.layout.ward_orientation_new, container, false)

        bindViews(root)
        setupWardDropdown()

        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Check authentication
        if (!isUserLoggedIn(requireContext())) {
            showLoginPrompt()
            disableButtons()
            return
        }

        // Setup button listeners
        btnSaveDraft.setOnClickListener {
            if (isUserLoggedIn(requireContext())) {
                submitOrientation(isDraft = true)
            } else {
                showLoginPrompt()
            }
        }

        btnPublish.setOnClickListener {
            if (isUserLoggedIn(requireContext())) {
                submitOrientation(isDraft = false)
            } else {
                showLoginPrompt()
            }
        }
    }

    private fun bindViews(root: View) {
        inputTitle = root.findViewById(R.id.inputTitle)
        inputWard = root.findViewById(R.id.inputWard)
        inputSummary = root.findViewById(R.id.inputSummary)
        inputDuration = root.findViewById(R.id.inputDuration)
        inputCulture = root.findViewById(R.id.inputCulture)
        inputRoutines = root.findViewById(R.id.inputRoutines)
        inputCases = root.findViewById(R.id.inputCases)
        inputWorkload = root.findViewById(R.id.inputWorkload)
        inputEmergencies = root.findViewById(R.id.inputEmergencies)
        inputLayout = root.findViewById(R.id.inputLayout)
        inputTips = root.findViewById(R.id.inputTips)

        btnSaveDraft = root.findViewById(R.id.btnSaveDraft)
        btnPublish = root.findViewById(R.id.btnPublish)
    }

    private fun setupWardDropdown() {
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, wardsList)
        inputWard.setAdapter(adapter)
        inputWard.setText(wardsList[0], false) // Set default to "— Select ward —"
    }

    private fun showLoading(show: Boolean) {
        isLoading = show
        btnSaveDraft.isEnabled = !show
        btnPublish.isEnabled = !show
        // You could add a progress bar here if you have one in your layout
    }

    // === CONSISTENT ID RETRIEVAL FUNCTIONS ===

    private fun getCurrentFacultyId(): Int {
        val context = requireContext()
        val prefs = context.getSharedPreferences(sn_login.PREF_NAME, Context.MODE_PRIVATE)

        // Safe method that handles any data type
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
                Log.e("WARD_NEW", "Error getting $key: ${e.message}")
                default
            }
        }

        Log.d("WARD_NEW", "=== Getting faculty ID ===")

        // First priority: userId (database ID)
        val userId = safeGetInt(sn_login.KEY_USER_ID, -1)
        if (userId > 0) {
            Log.d("WARD_NEW", "✓ Using userId: $userId")
            return userId
        }

        // Alternative key: user_id
        val user_id = safeGetInt("user_id", -1)
        if (user_id > 0) {
            Log.d("WARD_NEW", "✓ Using user_id: $user_id")
            return user_id
        }

        // Second priority: faculty_id
        val faculty_id = safeGetInt(sn_login.KEY_FACULTY_ID, -1)
        if (faculty_id > 0) {
            Log.d("WARD_NEW", "✓ Using faculty_id: $faculty_id")
            return faculty_id
        }

        // Last resort: facultyId
        val facultyId = safeGetInt("facultyId", -1)
        if (facultyId > 0) {
            Log.d("WARD_NEW", "✓ Using facultyId: $facultyId")
            return facultyId
        }

        Log.e("WARD_NEW", "✗ No valid faculty ID found")
        return -1
    }

    private fun getAuthToken(context: Context): String? {
        val prefs = context.getSharedPreferences(sn_login.PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getString(sn_login.KEY_AUTH_TOKEN, null)
    }

    private fun isUserLoggedIn(context: Context): Boolean {
        val prefs = context.getSharedPreferences(sn_login.PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(sn_login.KEY_IS_LOGGED_IN, false)
    }

    private fun showLoginPrompt() {
        Toast.makeText(
            requireContext(),
            "Please login to create ward orientations",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun disableButtons() {
        btnSaveDraft.isEnabled = false
        btnPublish.isEnabled = false
    }

    private fun extractWardCode(displayText: String): String {
        // Extract code from parentheses or use mapping
        val pattern = "\\(([A-Z]+)\\)".toRegex()
        val match = pattern.find(displayText)

        return match?.groupValues?.get(1) ?:
        wardCodeMap[displayText] ?:
        displayText.takeIf { it.isNotBlank() } ?: ""
    }

    private fun submitOrientation(isDraft: Boolean) {
        Log.d("WARD_NEW", "=== SUBMIT ORIENTATION DEBUG ===")
        Log.d("WARD_NEW", "isDraft: $isDraft")
        Log.d("WARD_NEW", "Faculty ID: ${getCurrentFacultyId()}")
        if (isLoading) return

        if (!validateFields()) return

        val facultyId = getCurrentFacultyId()
        if (facultyId == -1) {
            Toast.makeText(requireContext(), "Please login to create orientations", Toast.LENGTH_SHORT).show()
            showLoginPrompt()
            return
        }

        val titleStr = inputTitle.text.toString().trim()
        val wardDisplayStr = inputWard.text.toString().trim()
        val wardCode = extractWardCode(wardDisplayStr)
        val durationStr = inputDuration.text.toString().trim()

        val publishedAtStr = if (isDraft) {
            null
        } else {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        }

        val request = WardOrientationRequest(
            action = "create",
            ward_code = wardCode,
            title = titleStr,
            summary = inputSummary.text.toString().trim().takeIf { it.isNotBlank() },
            culture_text = inputCulture.text.toString().trim().takeIf { it.isNotBlank() },
            routines_text = inputRoutines.text.toString().trim().takeIf { it.isNotBlank() },
            patient_cases_text = inputCases.text.toString().trim().takeIf { it.isNotBlank() },
            workload_text = inputWorkload.text.toString().trim().takeIf { it.isNotBlank() },
            emergencies_text = inputEmergencies.text.toString().trim().takeIf { it.isNotBlank() },
            layout_locations_text = inputLayout.text.toString().trim().takeIf { it.isNotBlank() },
            tips_text = inputTips.text.toString().trim().takeIf { it.isNotBlank() },
            estimated_watch_minutes = durationStr.takeIf { it.isNotBlank() },
            status = if (isDraft) "draft" else "published",
            created_by_faculty_id = facultyId,
            published_at = publishedAtStr
        )
        Log.d("WARD_NEW", "Sending request: ${Gson().toJson(request)}")

        Log.d("WARD_NEW", "Creating orientation for faculty $facultyId, draft: $isDraft, wardCode: $wardCode")
        showLoading(true)

        api.createOrientation(request).enqueue(object : Callback<WardOrientationSaveResponse> {
            override fun onResponse(
                call: Call<WardOrientationSaveResponse>,
                response: Response<WardOrientationSaveResponse>
            ) {
                showLoading(false)
                when (response.code()) {
                    200, 201 -> {
                        response.body()?.let { apiResponse ->
                            if (apiResponse.success) {
                                val message = if (isDraft) "Saved as draft!" else "Published successfully!"
                                Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()

                                // Log the response data if available
                                apiResponse.data?.let { data ->
                                    Log.d("WARD_NEW", "Created orientation ID: ${data.id}, Status: ${data.status}")
                                }

                                // Clear form after successful creation
                                clearFields()

                                // Navigate back or show success
                                parentFragmentManager.popBackStack()
                            } else {
                                val errorMsg = apiResponse.message ?: "Failed to create orientation"
                                Toast.makeText(requireContext(), errorMsg, Toast.LENGTH_LONG).show()
                                Log.e("WARD_NEW", "Creation failed: $errorMsg")
                            }
                        } ?: run {
                            Log.w("WARD_NEW", "Empty response body for status ${response.code()}")
                            val message = if (isDraft) "Saved as draft!" else "Published successfully!"
                            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
                            clearFields()
                            parentFragmentManager.popBackStack()
                        }
                    }
                    400 -> {
                        val errorBody = response.errorBody()?.string() ?: "Bad request"
                        Toast.makeText(requireContext(), "Validation error: $errorBody", Toast.LENGTH_LONG).show()
                        Log.e("WARD_NEW", "Validation error: $errorBody")
                    }
                    401 -> {
                        Toast.makeText(requireContext(), "Session expired. Please login again.", Toast.LENGTH_LONG).show()
                        showLoginPrompt()
                    }
                    403 -> {
                        Toast.makeText(requireContext(), "You don't have permission to create orientations", Toast.LENGTH_LONG).show()
                    }
                    422 -> {
                        val errorBody = response.errorBody()?.string() ?: "Validation failed"
                        Toast.makeText(requireContext(), "Validation failed: $errorBody", Toast.LENGTH_LONG).show()
                        Log.e("WARD_NEW", "Validation failed: $errorBody")
                    }
                    500, 502, 503, 504 -> {
                        Toast.makeText(requireContext(), "Server error. Please try again later.", Toast.LENGTH_LONG).show()
                    }
                    else -> {
                        val errorBody = response.errorBody()?.string() ?: "Unknown error"
                        Toast.makeText(requireContext(), "Failed to create (${response.code()}): ${errorBody.take(100)}", Toast.LENGTH_LONG).show()
                        Log.e("WARD_NEW", "Creation error (${response.code()}): $errorBody")
                    }
                }
            }

            override fun onFailure(call: Call<WardOrientationSaveResponse>, t: Throwable) {
                showLoading(false)
                Log.e("WARD_NEW", "Network error: ${t.message}", t)
                Toast.makeText(requireContext(), "Network error: ${t.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun validateFields(): Boolean {
        var isValid = true

        val titleStr = inputTitle.text.toString().trim()
        val wardDisplayStr = inputWard.text.toString().trim()
        val wardCode = extractWardCode(wardDisplayStr)

        if (titleStr.isEmpty()) {
            inputTitle.error = "Title is required"
            isValid = false
        } else {
            inputTitle.error = null
        }

        if (wardCode.isEmpty() || wardDisplayStr == "— Select ward —") {
            inputWard.error = "Please select a ward"
            isValid = false
        } else {
            inputWard.error = null
        }

        if (inputSummary.text.isNullOrBlank()) {
            inputSummary.error = "Summary is required"
            isValid = false
        } else {
            inputSummary.error = null
        }

        val durationStr = inputDuration.text.toString().trim()
        if (durationStr.isBlank()) {
            inputDuration.error = "Duration is required"
            isValid = false
        } else {
            try {
                durationStr.toIntOrNull()?.let {
                    if (it <= 0) {
                        inputDuration.error = "Duration must be positive"
                        isValid = false
                    } else {
                        inputDuration.error = null
                    }
                } ?: run {
                    inputDuration.error = "Duration must be a number"
                    isValid = false
                }
            } catch (e: NumberFormatException) {
                inputDuration.error = "Invalid duration format"
                isValid = false
            }
        }

        return isValid
    }

    private fun clearFields() {
        inputTitle.text?.clear()
        inputWard.setText(wardsList[0], false) // Reset to "— Select ward —"
        inputSummary.text?.clear()
        inputDuration.text?.clear()
        inputCulture.text?.clear()
        inputRoutines.text?.clear()
        inputCases.text?.clear()
        inputWorkload.text?.clear()
        inputEmergencies.text?.clear()
        inputLayout.text?.clear()
        inputTips.text?.clear()
    }
}