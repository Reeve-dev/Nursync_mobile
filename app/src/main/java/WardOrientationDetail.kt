package com.example.nursync

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

class WardOrientationDetailFragment : Fragment() {

    private var id: Int = 0
    private var title: String? = null
    private var summary: String? = null
    private var wardName: String? = null
    private var durationLabel: String? = null
    private var isLoading = false

    private lateinit var txtTitle: TextView
    private lateinit var txtSummary: TextView
    private lateinit var txtChipWard: TextView
    private lateinit var txtChipDuration: TextView
    private lateinit var recyclerSections: RecyclerView

    private var orientationId: String? = null

    // Ward name mapping
    private val wardNames = mapOf(
        "CHN" to "Community Health Nursing",
        "OB" to "Obstetrics",
        "DR" to "Delivery Room",
        "PEDIA" to "Pediatrics",
        "CDN" to "Community/Department of Nursing",
        "ONCO" to "Oncology",
        "MS" to "Medical-Surgical",
        "OR" to "Operating Room",
        "GERIA" to "Geriatric",
        "ORTHO" to "Orthopedic",
        "PSYCH" to "Psychiatric",
        "ICU" to "Intensive Care Unit",
        "ER" to "Emergency Room",
        "DN" to "Dialysis/Nephro",
        "MEDICINE" to "Medicine Ward",
        "SURGERY" to "Surgery Ward"
    )

    // Retrofit API interface
    interface WardOrientationApi {
        @GET("Wards_Orientation.php")
        fun getOrientation(
            @Query("id") id: String,
            @Query("faculty_id") facultyId: Int? = null
        ): Call<WardOrientationSingleResponse>
    }

    // API response model matching PHP structure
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
        val created_by_faculty_id: Int?,
        val faculty_name: String?,
        val profile_image: String?,
        val published_at: String?,
        val created_at: String,
        val updated_at: String?
    )

    // Retrofit initialization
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

            // Get auth token from shared preferences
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            id = it.getInt("id")
            title = it.getString("title")
            summary = it.getString("summary")
            wardName = it.getString("wardName")
            durationLabel = it.getString("durationLabel")
        }

        orientationId = id.toString()
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val root = inflater.inflate(R.layout.ward_orientation_detail, container, false)

        // Bind views
        txtTitle = root.findViewById(R.id.txtDetailTitle)
        txtSummary = root.findViewById(R.id.txtDetailSummary)
        txtChipWard = root.findViewById(R.id.txtChipWard)
        txtChipDuration = root.findViewById(R.id.txtChipDuration)
        recyclerSections = root.findViewById(R.id.recyclerWardSections)

        // Setup RecyclerView
        recyclerSections.layoutManager = LinearLayoutManager(requireContext())

        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Set initial data from arguments (if available)
        title?.let { txtTitle.text = it }
        summary?.let { txtSummary.text = it }
        wardName?.let { txtChipWard.text = it }
        durationLabel?.let { txtChipDuration.text = it }

        // Check authentication before fetching data
        if (!isUserLoggedIn(requireContext())) {
            showLoginPrompt()
            return
        }

        // Fetch data with authentication
        fetchOrientationDetails()
    }

    companion object {
        fun newInstance(
            id: Int,
            title: String,
            summary: String,
            wardName: String,
            durationLabel: String
        ): WardOrientationDetailFragment {
            val fragment = WardOrientationDetailFragment()
            fragment.arguments = Bundle().apply {
                putInt("id", id)
                putString("title", title)
                putString("summary", summary)
                putString("wardName", wardName)
                putString("durationLabel", durationLabel)
            }
            return fragment
        }
    }

    // === CONSISTENT ID RETRIEVAL FUNCTIONS ===

    private fun getCurrentFacultyId(context: Context): Int {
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
                Log.e("WARD_DETAIL", "Error getting $key: ${e.message}")
                default
            }
        }

        Log.d("WARD_DETAIL", "=== Getting faculty ID ===")

        // First priority: userId (database ID) - matches sn_login.KEY_USER_ID
        val userId = safeGetInt(sn_login.KEY_USER_ID, -1)
        if (userId > 0) {
            Log.d("WARD_DETAIL", "✓ Using userId: $userId")
            return userId
        }

        // Alternative key: user_id
        val user_id = safeGetInt("user_id", -1)
        if (user_id > 0) {
            Log.d("WARD_DETAIL", "✓ Using user_id: $user_id")
            return user_id
        }

        // Second priority: faculty_id - matches sn_login.KEY_FACULTY_ID
        val faculty_id = safeGetInt(sn_login.KEY_FACULTY_ID, -1)
        if (faculty_id > 0) {
            Log.d("WARD_DETAIL", "✓ Using faculty_id: $faculty_id")
            return faculty_id
        }

        // Last resort: facultyId
        val facultyId = safeGetInt("facultyId", -1)
        if (facultyId > 0) {
            Log.d("WARD_DETAIL", "✓ Using facultyId: $facultyId")
            return facultyId
        }

        Log.e("WARD_DETAIL", "✗ No valid faculty ID found")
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
            "Please login to access ward orientations",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun showLoading(show: Boolean) {
        isLoading = show
        // You could add a progress bar here if you have one in your layout
        // For now, we'll just disable interactions if needed
    }

    private fun fetchOrientationDetails() {
        val context = requireContext()

        if (orientationId.isNullOrBlank()) {
            Toast.makeText(context, "Invalid orientation ID", Toast.LENGTH_SHORT).show()
            return
        }

        // Get faculty ID for tracking/authorization
        val facultyId = getCurrentFacultyId(context)

        Log.d("WARD_DETAIL", "Fetching orientation $orientationId for faculty $facultyId")
        showLoading(true)

        // Include faculty ID in API call
        api.getOrientation(orientationId!!, if (facultyId > 0) facultyId else null)
            .enqueue(object : Callback<WardOrientationSingleResponse> {
                override fun onResponse(
                    call: Call<WardOrientationSingleResponse>,
                    response: Response<WardOrientationSingleResponse>
                ) {
                    showLoading(false)
                    when (response.code()) {
                        200 -> {
                            response.body()?.let { apiResponse ->
                                if (apiResponse.success && apiResponse.data != null) {
                                    populateUI(apiResponse.data)
                                    Log.d("WARD_DETAIL", "Successfully loaded orientation")
                                } else {
                                    val errorMsg = apiResponse.message ?: "Failed to load orientation"
                                    Toast.makeText(context, errorMsg, Toast.LENGTH_SHORT).show()
                                    Log.e("WARD_DETAIL", "API error: $errorMsg")
                                }
                            } ?: run {
                                Toast.makeText(context, "Empty response from server", Toast.LENGTH_SHORT).show()
                                Log.e("WARD_DETAIL", "Empty response body")
                            }
                        }
                        401 -> {
                            Toast.makeText(context, "Session expired. Please login again.", Toast.LENGTH_LONG).show()
                            showLoginPrompt()
                        }
                        403 -> {
                            Toast.makeText(context, "Access denied to this orientation", Toast.LENGTH_LONG).show()
                        }
                        404 -> {
                            Toast.makeText(context, "Orientation not found", Toast.LENGTH_LONG).show()
                        }
                        500, 502, 503, 504 -> {
                            Toast.makeText(context, "Server error. Please try again later.", Toast.LENGTH_LONG).show()
                        }
                        else -> {
                            val errorMsg = "Failed to load: ${response.code()}"
                            Toast.makeText(context, errorMsg, Toast.LENGTH_SHORT).show()
                            Log.e("WARD_DETAIL", errorMsg)
                        }
                    }
                }

                override fun onFailure(call: Call<WardOrientationSingleResponse>, t: Throwable) {
                    showLoading(false)
                    Log.e("WARD_DETAIL", "Network error: ${t.message}", t)
                    Toast.makeText(
                        context,
                        "Network error: ${t.localizedMessage}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            })
    }

    private fun populateUI(ward: WardOrientationData) {
        view?.post {
            txtTitle.text = ward.title
            txtSummary.text = ward.summary ?: "Nurse-led orientation"

            // Convert ward code to display name
            val wardDisplayName = wardNames[ward.ward_code] ?: ward.ward_code
            txtChipWard.text = wardDisplayName

            // Format duration
            val minutes = ward.estimated_watch_minutes ?: 30
            txtChipDuration.text = "~${minutes} mins"

            // Prepare sections
            val sections = mutableListOf<Pair<String, String>>()

            // Add sections with proper titles
            ward.culture_text?.takeIf { it.isNotBlank() }?.let {
                sections.add("Ward Culture" to it)
            }
            ward.routines_text?.takeIf { it.isNotBlank() }?.let {
                sections.add("Daily Routines" to it)
            }
            ward.patient_cases_text?.takeIf { it.isNotBlank() }?.let {
                sections.add("Typical Cases" to it)
            }
            ward.workload_text?.takeIf { it.isNotBlank() }?.let {
                sections.add("Workload Management" to it)
            }
            ward.emergencies_text?.takeIf { it.isNotBlank() }?.let {
                sections.add("Emergencies" to it)
            }
            ward.layout_locations_text?.takeIf { it.isNotBlank() }?.let {
                sections.add("Layout & Locations" to it)
            }
            ward.tips_text?.takeIf { it.isNotBlank() }?.let {
                sections.add("Practical Tips" to it)
            }

            // If no sections available, show a message
            if (sections.isEmpty()) {
                sections.add("No detailed information available" to
                        "This ward orientation doesn't have additional sections yet.")
            }

            recyclerSections.adapter = WardSectionsAdapter(sections)

            // Log for debugging
            Log.d("WARD_DETAIL", "Loaded ${sections.size} sections for ward orientation ID: ${ward.id}")
        }
    }

    // Adapter for sections
    class WardSectionsAdapter(private val items: List<Pair<String, String>>) :
        RecyclerView.Adapter<WardSectionsAdapter.SectionViewHolder>() {

        inner class SectionViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val txtSectionTitle: TextView = view.findViewById(R.id.txtSectionTitle)
            val txtSectionSubtitle: TextView = view.findViewById(R.id.txtSectionSubtitle)
            val iconSection: ImageView = view.findViewById(R.id.iconSection)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SectionViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_ward_orientation_detail, parent, false)
            return SectionViewHolder(view)
        }

        override fun onBindViewHolder(holder: SectionViewHolder, position: Int) {
            val (title, subtitle) = items[position]
            holder.txtSectionTitle.text = title
            holder.txtSectionSubtitle.text = subtitle

            // Optionally set icon based on section type
            val iconRes = when (title) {
                "Ward Culture" -> R.drawable.ic_map // Replace with your icons
                "Daily Routines" -> R.drawable.ic_map
                "Typical Cases" -> R.drawable.ic_map
                "Workload Management" -> R.drawable.ic_map
                "Emergencies" -> R.drawable.ic_map
                "Layout & Locations" -> R.drawable.ic_layout
                "Practical Tips" -> R.drawable.ic_map
                else -> R.drawable.ic_map
            }

            holder.iconSection.setImageResource(iconRes)
        }

        override fun getItemCount(): Int = items.size
    }
}