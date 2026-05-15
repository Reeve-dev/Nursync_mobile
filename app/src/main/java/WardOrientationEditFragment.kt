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
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class WardOrientationEditFragment : Fragment() {

    private var orientationId: String? = null
    private var isLoading = false

    // Inputs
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

    // Buttons
    private lateinit var btnSaveDraft: MaterialButton
    private lateinit var btnPublish: MaterialButton

    interface WardOrientationApi {
        @GET("Wards_Orientation.php")
        fun getOrientation(
            @Query("id") id: String,
            @Query("faculty_id") facultyId: Int? = null
        ): Call<WardOrientationSingleResponse>

        @POST("Wards_Orientation.php")
        fun saveOrientation(@Body request: WardOrientationRequest): Call<WardOrientationSaveResponse>
    }

    data class WardOrientationSingleResponse(
        val success: Boolean,
        val message: String,
        val data: WardOrientationData?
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

    data class WardOrientationSaveResponse(
        val success: Boolean,
        val message: String,
        val data: WardOrientationData? = null,
        val id: Int? = null
    )

    data class WardOrientationRequest(
        val id: String? = null,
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

    // Reverse mapping for code to display text
    private val wardDisplayMap = wardCodeMap.entries.associate { (k, v) -> v to k }

    private val api: WardOrientationApi by lazy {
        // Safe logging - matches sn_login pattern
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

        // Authentication interceptor - matches sn_login pattern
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

            // Always add content type - matches login.php headers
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let { orientationId = it.getString("id") }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.ward_orientation_edit, container, false)

        // Bind inputs
        inputTitle = view.findViewById(R.id.inputTitleEdit)
        inputWard = view.findViewById(R.id.inputWardEdit)
        inputSummary = view.findViewById(R.id.inputSummaryEdit)
        inputDuration = view.findViewById(R.id.inputDurationEdit)
        inputCulture = view.findViewById(R.id.inputCultureEdit)
        inputRoutines = view.findViewById(R.id.inputRoutinesEdit)
        inputCases = view.findViewById(R.id.inputCasesEdit)
        inputWorkload = view.findViewById(R.id.inputWorkloadEdit)
        inputEmergencies = view.findViewById(R.id.inputEmergenciesEdit)
        inputLayout = view.findViewById(R.id.inputLayoutEdit)
        inputTips = view.findViewById(R.id.inputTipsEdit)

        // Buttons
        btnSaveDraft = view.findViewById(R.id.btnSaveDraftEdit)
        btnPublish = view.findViewById(R.id.btnPublishEdit)

        btnSaveDraft.setOnClickListener {
            if (validateInputs()) {
                saveOrientation(false)
            }
        }

        btnPublish.setOnClickListener {
            if (validateInputs()) {
                saveOrientation(true)
            }
        }

        // Ward dropdown
        val wards = listOf(
            "— Select ward —", "Community Health Nursing (CHN)", "Obstetrics (OB)",
            "Delivery Room (DR)", "Pediatrics (PEDIA)", "Medical–Surgical (MS)",
            "ICU (ICU)", "Oncology (ONCO)", "Geriatric (GERIA)", "Orthopedics (ORTHO)",
            "Psychiatric (PSYCH)", "Emergency Room (ER)", "Operating Room (OR)",
            "Medicine Ward (MEDICINE)", "Surgery Ward (SURGERY)",
            "Dialysis / DN (DN)", "CDN (CDN)"
        )
        val wardAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, wards)
        inputWard.setAdapter(wardAdapter)
        if (orientationId == null) inputWard.setText(wards[0], false)

        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Check authentication before loading data
        if (!isUserLoggedIn(requireContext())) {
            showLoginPrompt()
            return
        }

        // Load existing orientation if editing
        orientationId?.let {
            loadOrientation(it)
        }
    }

    // === CONSISTENT ID RETRIEVAL FUNCTIONS ===

    private fun getCurrentFacultyId(): Int {
        val context = requireContext()
        val prefs = context.getSharedPreferences(sn_login.PREF_NAME, Context.MODE_PRIVATE)

        // Safe method that handles any data type - matches WardOrientationDetailFragment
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
                Log.e("WARD_EDIT", "Error getting $key: ${e.message}")
                default
            }
        }

        Log.d("WARD_EDIT", "=== Getting faculty ID ===")

        // First priority: userId (database ID) - matches sn_login.KEY_USER_ID
        val userId = safeGetInt(sn_login.KEY_USER_ID, -1)
        if (userId > 0) {
            Log.d("WARD_EDIT", "✓ Using userId: $userId")
            return userId
        }

        // Alternative key: user_id
        val user_id = safeGetInt("user_id", -1)
        if (user_id > 0) {
            Log.d("WARD_EDIT", "✓ Using user_id: $user_id")
            return user_id
        }

        // Second priority: faculty_id - matches sn_login.KEY_FACULTY_ID
        val faculty_id = safeGetInt(sn_login.KEY_FACULTY_ID, -1)
        if (faculty_id > 0) {
            Log.d("WARD_EDIT", "✓ Using faculty_id: $faculty_id")
            return faculty_id
        }

        // Last resort: facultyId
        val facultyId = safeGetInt("facultyId", -1)
        if (facultyId > 0) {
            Log.d("WARD_EDIT", "✓ Using facultyId: $facultyId")
            return facultyId
        }

        Log.e("WARD_EDIT", "✗ No valid faculty ID found")
        return -1
    }

    private fun getAuthToken(context: Context): String? {
        val prefs = context.getSharedPreferences(sn_login.PREF_NAME, Context.MODE_PRIVATE)
        // Matches sn_login.KEY_AUTH_TOKEN
        return prefs.getString(sn_login.KEY_AUTH_TOKEN, null)
    }

    private fun isUserLoggedIn(context: Context): Boolean {
        val prefs = context.getSharedPreferences(sn_login.PREF_NAME, Context.MODE_PRIVATE)
        // Matches sn_login.KEY_IS_LOGGED_IN
        return prefs.getBoolean(sn_login.KEY_IS_LOGGED_IN, false)
    }

    private fun showLoginPrompt() {
        Toast.makeText(
            requireContext(),
            "Please login to edit ward orientations",
            Toast.LENGTH_LONG
        ).show()

        // Disable buttons if not logged in
        btnSaveDraft.isEnabled = false
        btnPublish.isEnabled = false
    }

    private fun showLoading(show: Boolean) {
        isLoading = show
        btnSaveDraft.isEnabled = !show
        btnPublish.isEnabled = !show
        // You could add a progress bar here if you have one in your layout
    }

    private fun loadOrientation(id: String) {
        val facultyId = getCurrentFacultyId()

        if (facultyId == -1) {
            Toast.makeText(requireContext(), "Faculty not logged in", Toast.LENGTH_SHORT).show()
            return
        }

        Log.d("WARD_EDIT", "Loading orientation $id for faculty $facultyId")
        showLoading(true)

        api.getOrientation(id, facultyId).enqueue(object : Callback<WardOrientationSingleResponse> {
            override fun onResponse(
                call: Call<WardOrientationSingleResponse>,
                response: Response<WardOrientationSingleResponse>
            ) {
                showLoading(false)
                when {
                    response.isSuccessful -> {
                        response.body()?.let { apiResponse ->
                            if (apiResponse.success && apiResponse.data != null) {
                                populateUI(apiResponse.data)
                            } else {
                                Toast.makeText(requireContext(), apiResponse.message ?: "Failed to load orientation", Toast.LENGTH_SHORT).show()
                            }
                        } ?: run {
                            Toast.makeText(requireContext(), "Empty response from server", Toast.LENGTH_SHORT).show()
                        }
                    }
                    response.code() == 401 -> {
                        Toast.makeText(requireContext(), "Session expired. Please login again.", Toast.LENGTH_LONG).show()
                        showLoginPrompt()
                    }
                    response.code() == 403 -> {
                        Toast.makeText(requireContext(), "Access denied to edit this orientation", Toast.LENGTH_LONG).show()
                    }
                    response.code() == 404 -> {
                        Toast.makeText(requireContext(), "Orientation not found", Toast.LENGTH_LONG).show()
                    }
                    else -> {
                        Toast.makeText(requireContext(), "Failed to load orientation: ${response.code()}", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            override fun onFailure(call: Call<WardOrientationSingleResponse>, t: Throwable) {
                showLoading(false)
                Log.e("WARD_EDIT", "Network error: ${t.message}", t)
                Toast.makeText(requireContext(), "Network error: ${t.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun populateUI(ward: WardOrientationData) {
        view?.post {
            inputTitle.setText(ward.title)
            inputSummary.setText(ward.summary ?: "")
            inputDuration.setText(ward.estimated_watch_minutes?.toString() ?: "")
            inputCulture.setText(ward.culture_text ?: "")
            inputRoutines.setText(ward.routines_text ?: "")
            inputCases.setText(ward.patient_cases_text ?: "")
            inputWorkload.setText(ward.workload_text ?: "")
            inputEmergencies.setText(ward.emergencies_text ?: "")
            inputLayout.setText(ward.layout_locations_text ?: "")
            inputTips.setText(ward.tips_text ?: "")

            // Convert ward code to display text
            val displayText = wardDisplayMap[ward.ward_code] ?: ward.ward_code
            inputWard.setText(displayText, false)
        }
    }

    private fun extractWardCode(displayText: String): String {
        // Extract code from parentheses or use mapping
        val pattern = "\\(([A-Z]+)\\)".toRegex()
        val match = pattern.find(displayText)

        return match?.groupValues?.get(1) ?:
        wardCodeMap[displayText] ?:
        displayText.takeIf { it.isNotBlank() } ?: ""
    }

    private fun validateInputs(): Boolean {
        val titleStr = inputTitle.text.toString().trim()
        val wardDisplayStr = inputWard.text.toString().trim()
        val wardCode = extractWardCode(wardDisplayStr)

        if (titleStr.isEmpty()) {
            Toast.makeText(requireContext(), "Title is required", Toast.LENGTH_SHORT).show()
            inputTitle.requestFocus()
            return false
        }

        if (wardCode.isEmpty() || wardDisplayStr == "— Select ward —") {
            Toast.makeText(requireContext(), "Please select a ward", Toast.LENGTH_SHORT).show()
            inputWard.requestFocus()
            return false
        }

        return true
    }

    private fun saveOrientation(publish: Boolean) {
        if (isLoading) return

        val facultyId = getCurrentFacultyId()
        if (facultyId == -1) {
            Toast.makeText(requireContext(), "Please login to save orientation", Toast.LENGTH_SHORT).show()
            return
        }

        val titleStr = inputTitle.text.toString().trim()
        val wardDisplayStr = inputWard.text.toString().trim()
        val wardCode = extractWardCode(wardDisplayStr)
        val durationStr = inputDuration.text.toString().trim()

        val publishedAtStr = if (publish) {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        } else {
            null
        }

        val request = WardOrientationRequest(
            id = orientationId,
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
            status = if (publish) "published" else "draft",
            created_by_faculty_id = facultyId,
            published_at = publishedAtStr
        )

        Log.d("WARD_EDIT", "Saving orientation for faculty $facultyId, publish: $publish, wardCode: $wardCode")
        showLoading(true)

        api.saveOrientation(request).enqueue(object : Callback<WardOrientationSaveResponse> {
            override fun onResponse(
                call: Call<WardOrientationSaveResponse>,
                response: Response<WardOrientationSaveResponse>
            ) {
                showLoading(false)
                when (response.code()) {
                    200, 201 -> {
                        response.body()?.let { apiResponse ->
                            if (apiResponse.success) {
                                val message = if (publish) "Published successfully!" else "Saved as draft!"
                                Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()

                                // Log the response data if available
                                apiResponse.data?.let { data ->
                                    Log.d("WARD_EDIT", "Saved orientation ID: ${data.id}, Status: ${data.status}")
                                }

                                parentFragmentManager.popBackStack()
                            } else {
                                val errorMsg = apiResponse.message ?: "Failed to save orientation"
                                Toast.makeText(requireContext(), errorMsg, Toast.LENGTH_LONG).show()
                                Log.e("WARD_EDIT", "Save failed: $errorMsg")
                            }
                        } ?: run {
                            Log.w("WARD_EDIT", "Empty response body for status ${response.code()}")
                            val message = if (publish) "Published successfully!" else "Saved as draft!"
                            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
                            parentFragmentManager.popBackStack()
                        }
                    }
                    400 -> {
                        val errorBody = response.errorBody()?.string() ?: "Bad request"
                        Toast.makeText(requireContext(), "Validation error: $errorBody", Toast.LENGTH_LONG).show()
                        Log.e("WARD_EDIT", "Validation error: $errorBody")
                    }
                    401 -> {
                        Toast.makeText(requireContext(), "Session expired. Please login again.", Toast.LENGTH_LONG).show()
                        showLoginPrompt()
                    }
                    403 -> {
                        Toast.makeText(requireContext(), "You don't have permission to edit this orientation", Toast.LENGTH_LONG).show()
                    }
                    404 -> {
                        Toast.makeText(requireContext(), "Orientation not found", Toast.LENGTH_LONG).show()
                    }
                    422 -> {
                        val errorBody = response.errorBody()?.string() ?: "Validation failed"
                        Toast.makeText(requireContext(), "Validation failed: $errorBody", Toast.LENGTH_LONG).show()
                        Log.e("WARD_EDIT", "Validation failed: $errorBody")
                    }
                    500, 502, 503, 504 -> {
                        Toast.makeText(requireContext(), "Server error. Please try again later.", Toast.LENGTH_LONG).show()
                    }
                    else -> {
                        val errorBody = response.errorBody()?.string() ?: "Unknown error"
                        Toast.makeText(requireContext(), "Failed to save (${response.code()}): ${errorBody.take(100)}", Toast.LENGTH_LONG).show()
                        Log.e("WARD_EDIT", "Save error (${response.code()}): $errorBody")
                    }
                }
            }

            override fun onFailure(call: Call<WardOrientationSaveResponse>, t: Throwable) {
                showLoading(false)
                Log.e("WARD_EDIT", "Network error: ${t.message}", t)
                Toast.makeText(requireContext(), "Network error: ${t.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
        })
    }

    companion object {
        fun newInstance(id: String? = null): WardOrientationEditFragment {
            return WardOrientationEditFragment().apply {
                arguments = Bundle().apply { putString("id", id) }
            }
        }
    }
}