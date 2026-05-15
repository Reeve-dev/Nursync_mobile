package com.example.nursync

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.android.volley.DefaultRetryPolicy
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.json.JSONException
import org.json.JSONObject
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

/* ============================================================
 *  AUTH HELPER FUNCTIONS (EMBEDDED)
 * ============================================================ */

private const val AUTH_PREF_NAME = "MyAppPref"
private const val AUTH_KEY_IS_LOGGED_IN = "isLoggedIn"
private const val AUTH_KEY_USER_ID = "userId"
private const val AUTH_KEY_USER_NAME = "userName"
private const val AUTH_KEY_USER_EMAIL = "userEmail"
private const val AUTH_KEY_USER_TYPE = "userType"
private const val AUTH_KEY_FACULTY_ID = "facultyId"
private const val AUTH_KEY_PROFILE_IMAGE = "profileImage"
private const val AUTH_KEY_AUTH_TOKEN = "authToken"

private fun getSharedPreferences(context: Context): SharedPreferences {
    return context.getSharedPreferences(AUTH_PREF_NAME, Context.MODE_PRIVATE)
}

private fun isUserLoggedIn(context: Context): Boolean {
    val prefs = getSharedPreferences(context)
    return prefs.getBoolean(AUTH_KEY_IS_LOGGED_IN, false)
}

// FIXED: Always use userId (database ID) - NOT the employee number
private fun getCurrentFacultyId(context: Context): Int {
    val prefs = getSharedPreferences(context)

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
            Log.e("WARD_ORIENTATION", "Error getting $key: ${e.message}")
            default
        }
    }

    Log.d("WARD_ORIENTATION", "=== Getting faculty ID ===")

    // CRITICAL FIX: Always use userId first (database ID = 63)
    val userId = safeGetInt(AUTH_KEY_USER_ID, -1)
    if (userId > 0) {
        Log.d("WARD_ORIENTATION", "✓ Using DATABASE ID (userId): $userId")
        return userId
    }

    // Alternative names for userId
    val user_id = safeGetInt("user_id", -1)
    if (user_id > 0) {
        Log.d("WARD_ORIENTATION", "✓ Using user_id: $user_id")
        return user_id
    }

    val keyUserId = safeGetInt("KEY_USER_ID", -1)
    if (keyUserId > 0) {
        Log.d("WARD_ORIENTATION", "✓ Using KEY_USER_ID: $keyUserId")
        return keyUserId
    }

    // WARNING: faculty_id might be employee ID, not database ID
    val faculty_id = safeGetInt("faculty_id", -1)
    if (faculty_id > 0) {
        Log.d("WARD_ORIENTATION", "✓ Using faculty_id: $faculty_id")
        return faculty_id
    }

    // LAST RESORT: facultyId (employee number - e.g., "252008") - NOT RECOMMENDED
    val facultyId = safeGetInt(AUTH_KEY_FACULTY_ID, -1)
    if (facultyId > 0) {
        Log.w("WARD_ORIENTATION", "⚠️ Using facultyId (employee number): $facultyId - may not match database!")
        return facultyId
    }

    Log.e("WARD_ORIENTATION", "✗ No valid faculty ID found")
    return -1
}

private fun getAuthToken(context: Context): String? {
    val prefs = getSharedPreferences(context)
    return prefs.getString(AUTH_KEY_AUTH_TOKEN, null)
}

private fun getUserNurseType(context: Context): String? {
    val prefs = getSharedPreferences(context)
    return prefs.getString(AUTH_KEY_USER_TYPE, null)
}

// SIMPLIFIED: Just check if user can create orientations
private fun isFacultyUser(context: Context): Boolean {
    // Allow ALL logged-in users to create ward orientations
    return isUserLoggedIn(context)
}

private fun isAdminUser(context: Context): Boolean {
    val nurseType = getUserNurseType(context)
    return nurseType?.contains("admin", ignoreCase = true) == true ||
            nurseType?.contains("administrator", ignoreCase = true) == true
}

/* ============================================================
 *  DATA MODEL
 * ============================================================ */

data class WardOrientation(
    val id: Int,
    val wardCode: String,
    val wardName: String,
    val title: String,
    val shortLabel: String,
    val durationLabel: String,
    val narratorLabel: String,
    val updatedAgo: String,
    val tags: List<String>,
    val facultyId: Int = -1,
    val createdByFacultyId: Int = -1
)

/* ============================================================
 *  ADAPTER - SIMPLIFIED EDIT BUTTON
 * ============================================================ */

class WardOrientationAdapter(
    private val items: MutableList<WardOrientation>,
    private val onOpenClicked: (WardOrientation) -> Unit,
    private val onEditClicked: (WardOrientation) -> Unit
) : RecyclerView.Adapter<WardOrientationAdapter.WardOrientationVH>() {

    inner class WardOrientationVH(view: View) : RecyclerView.ViewHolder(view) {
        val card: MaterialCardView = view.findViewById(R.id.cardWardOrientation)
        val txtTitle: TextView = view.findViewById(R.id.txtTitle)
        val txtShortLabel: TextView = view.findViewById(R.id.txtShortLabel)
        val txtWardName: TextView = view.findViewById(R.id.txtWardName)
        val txtDuration: TextView = view.findViewById(R.id.txtDuration)
        val txtNarrator: TextView = view.findViewById(R.id.txtNarrator)
        val txtUpdatedAgo: TextView = view.findViewById(R.id.txtUpdatedAgo)
        val btnOpenOrientation: MaterialButton = view.findViewById(R.id.btnOpenOrientation)
        val btnEdit: MaterialButton = view.findViewById(R.id.btnEdit)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): WardOrientationVH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_ward_orientation, parent, false)
        return WardOrientationVH(view)
    }

    override fun onBindViewHolder(holder: WardOrientationVH, position: Int) {
        val item = items[position]

        holder.txtTitle.text = item.title
        holder.txtShortLabel.text = item.shortLabel
        holder.txtWardName.text = item.wardName
        holder.txtDuration.text = item.durationLabel
        holder.txtNarrator.text = item.narratorLabel
        holder.txtUpdatedAgo.text = item.updatedAgo

        // ALWAYS show edit button - let the edit fragment handle permissions
        holder.btnEdit.visibility = View.VISIBLE
        holder.btnEdit.setOnClickListener {
            Log.d("WARD_ADAPTER", "Edit clicked for item ID: ${item.id}")
            onEditClicked(item)
        }

        // Open button
        holder.btnOpenOrientation.setOnClickListener { onOpenClicked(item) }
        holder.card.setOnClickListener { onOpenClicked(item) }
    }

    override fun getItemCount(): Int = items.size

    fun replaceData(newItems: List<WardOrientation>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }
}

/* ============================================================
 *  FRAGMENT
 * ============================================================ */

class WardOrientationFragment : Fragment() {

    companion object {
        private const val TAG = "WardOrientation"
    }

    private lateinit var requestQueue: RequestQueue
    private lateinit var recycler: RecyclerView
    private lateinit var editSearch: EditText
    private lateinit var layoutWardFilter: LinearLayout
    private lateinit var txtWardFilterLabel: TextView
    private lateinit var btnNewOrientation: MaterialButton

    private lateinit var adapter: WardOrientationAdapter

    private val allItems = mutableListOf<WardOrientation>()
    private var selectedWardCode: String? = null
    private var currentSearchQuery: String = ""
    private var facultyDbId: Int = -1
    private var userNurseType: String? = null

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Get authentication data
        facultyDbId = getCurrentFacultyId(requireContext())
        userNurseType = getUserNurseType(requireContext())

        Log.d(TAG, """
            === Authentication Debug ===
            Database Faculty ID: $facultyDbId
            Nurse Type: $userNurseType
            Is Faculty: ${isFacultyUser(requireContext())}
            Is Admin: ${isAdminUser(requireContext())}
            Is Logged In: ${isUserLoggedIn(requireContext())}
            =============================
        """.trimIndent())

        // Check authentication
        if (!isUserLoggedIn(requireContext())) {
            Toast.makeText(
                requireContext(),
                "Session expired. Please log in again.",
                Toast.LENGTH_LONG
            ).show()
            requireActivity().finish()
            return
        }

        if (facultyDbId == -1) {
            Toast.makeText(
                requireContext(),
                "Unable to verify user identity. Please log in again.",
                Toast.LENGTH_LONG
            ).show()
            requireActivity().finish()
            return
        }

        requestQueue = Volley.newRequestQueue(requireContext())
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        if (requireActivity().isFinishing) {
            return null
        }

        val root = inflater.inflate(R.layout.ward_orientation, container, false)

        recycler = root.findViewById(R.id.recyclerWardOrientations)
        editSearch = root.findViewById(R.id.editSearch)
        layoutWardFilter = root.findViewById(R.id.layoutWardFilter)
        txtWardFilterLabel = root.findViewById(R.id.txtWardFilterLabel)
        btnNewOrientation = root.findViewById(R.id.btnNewOrientation)

        setupRecycler()
        setupSearch()
        setupWardFilter()
        setupButtons()

        fetchWardOrientations()

        return root
    }

    private fun setupRecycler() {
        adapter = WardOrientationAdapter(
            mutableListOf(),
            onOpenClicked = { item ->
                openDetailFragment(item)
            },
            onEditClicked = { item ->
                openEditFragment(item)
            }
        )

        recycler.layoutManager = GridLayoutManager(requireContext(), 1)
        recycler.adapter = adapter
    }

    private fun openDetailFragment(item: WardOrientation) {
        val detailFragment = WardOrientationDetailFragment.newInstance(
            id = item.id,
            title = item.title,
            summary = item.shortLabel,
            wardName = item.wardName,
            durationLabel = item.durationLabel
        )

        parentFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, detailFragment)
            .addToBackStack(null)
            .commit()
    }

    private fun openEditFragment(item: WardOrientation) {
        Log.d(TAG, "Opening edit fragment for item ID: ${item.id}")
        val editFragment = WardOrientationEditFragment.newInstance(item.id.toString())

        parentFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, editFragment)
            .addToBackStack(null)
            .commit()
    }

    private fun setupButtons() {
        btnNewOrientation.setOnClickListener {
            // Check if user can create new orientation
            val canCreate = isFacultyUser(requireContext()) || isAdminUser(requireContext())

            if (!canCreate) {
                Toast.makeText(
                    requireContext(),
                    "Only faculty members can create ward orientations.",
                    Toast.LENGTH_LONG
                ).show()
                return@setOnClickListener
            }

            val newFragment = WardOrientationNewFragment()
            parentFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, newFragment)
                .addToBackStack(null)
                .commit()
        }
    }

    private fun setupSearch() {
        editSearch.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                currentSearchQuery = s?.toString()?.trim() ?: ""
                applyFilters()
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })
    }

    private fun setupWardFilter() {
        val wardLabels = mutableListOf("All wards")
        val wardCodes = mutableListOf<String?>()
        wardCodes.add(null)

        val orderedCodes = listOf(
            "CHN", "OB", "DR", "PEDIA", "CDN", "ONCO", "MS", "OR",
            "GERIA", "ORTHO", "PSYCH", "ICU", "ER", "DN",
            "MEDICINE", "SURGERY"
        )
        for (code in orderedCodes) {
            val label = wardNames[code] ?: code
            wardLabels.add("$label ($code)")
            wardCodes.add(code)
        }

        layoutWardFilter.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Filter by ward")
                .setItems(wardLabels.toTypedArray()) { _, which ->
                    selectedWardCode = wardCodes[which]
                    txtWardFilterLabel.text =
                        selectedWardCode?.let { wardNames[it] ?: it } ?: "All wards"
                    applyFilters()
                }
                .show()
        }
    }

    private fun fetchWardOrientations() {
        val authToken = getAuthToken(requireContext())
        val facultyId = getCurrentFacultyId(requireContext())
        val nurseType = getUserNurseType(requireContext())

        // ========== COMPREHENSIVE DEBUG LOGGING ==========
        Log.d(TAG, """
        ╔══════════════════════════════════════════════╗
        ║           FETCH WARD ORIENTATIONS            ║
        ╚══════════════════════════════════════════════╝
    """.trimIndent())

        Log.d(TAG, "=== USER AUTHENTICATION DEBUG ===")
        Log.d(TAG, "1️⃣ Database Faculty ID: $facultyId")
        Log.d(TAG, "2️⃣ Nurse Type from SharedPreferences: '$nurseType'")
        Log.d(TAG, "3️⃣ Auth Token Present: ${authToken != null}")

        // Check SharedPreferences directly
        val prefs = getSharedPreferences(requireContext())
        Log.d(TAG, "=== SHARED PREFERENCES DUMP ===")
        for ((key, value) in prefs.all) {
            Log.d(TAG, "   🔑 $key = '$value' (${value?.javaClass?.simpleName})")
        }
        Log.d(TAG, "=================================")

        val baseUrl = "https://nursync.online/api/v1/wards_orientations/Wards_Orientation.php"

        // ========== URL CONSTRUCTION DEBUG ==========
        Log.d(TAG, "=== URL CONSTRUCTION ===")
        Log.d(TAG, "Base URL: $baseUrl")

        val urlBuilder = StringBuilder()
        urlBuilder.append(baseUrl)
        Log.d(TAG, "   📍 Step 1: Added base URL")

        urlBuilder.append("?status=published")
        Log.d(TAG, "   📍 Step 2: Added ?status=published")

        urlBuilder.append("&per_page=200")
        Log.d(TAG, "   📍 Step 3: Added &per_page=200")

        // CRITICAL FIX: ALWAYS send faculty_id if we have a valid user ID
        Log.d(TAG, "   ⚙️  Faculty Filter Condition Check:")
        Log.d(TAG, "      - facultyId > 0: ${facultyId > 0} (facultyId = $facultyId)")
        Log.d(TAG, "      - Nurse Type: '$nurseType'")

        if (facultyId > 0) {
            urlBuilder.append("&faculty_id=$facultyId")
            Log.d(TAG, "   ✅ Step 4: ADDED &faculty_id=$facultyId")
            Log.d(TAG, "      Reason: All logged-in users should filter by their ID")
        } else {
            Log.d(TAG, "   ❌ Step 4: SKIPPED faculty_id parameter")
            Log.d(TAG, "      Reason: Invalid faculty ID ($facultyId)")
        }

        val finalUrl = urlBuilder.toString()

        // ========== FINAL URL ANALYSIS ==========
        Log.d(TAG, "=== FINAL URL ANALYSIS ===")
        Log.d(TAG, "🌐 Complete URL: $finalUrl")

        // Extract parameters from URL for verification
        val urlParts = finalUrl.split("?")
        if (urlParts.size > 1) {
            val queryString = urlParts[1]
            val params = queryString.split("&")
            Log.d(TAG, "📋 Parsed Parameters:")
            params.forEach { param ->
                val keyValue = param.split("=")
                if (keyValue.size == 2) {
                    Log.d(TAG, "   🔍 ${keyValue[0]} = ${keyValue[1]}")
                }
            }
        }

        // Check if faculty_id is in URL
        val hasFacultyId = finalUrl.contains("faculty_id")
        Log.d(TAG, "🔎 Contains 'faculty_id' in URL: $hasFacultyId")

        if (hasFacultyId) {
            val regex = "faculty_id=(\\d+)".toRegex()
            val match = regex.find(finalUrl)
            if (match != null) {
                val extractedId = match.groupValues[1]
                Log.d(TAG, "✅ Extracted faculty_id from URL: $extractedId")
                Log.d(TAG, "✅ Matches current facultyId ($facultyId): ${extractedId == facultyId.toString()}")
            }
        }

        Log.d(TAG, "══════════════════════════════════════════════")

        // ========== MAKE THE REQUEST ==========
        Log.d(TAG, "🚀 Making API request...")

        val request = object : JsonObjectRequest(
            Request.Method.GET,
            finalUrl,
            null,
            { response ->
                handleApiResponse(response)
            },
            { error ->
                handleVolleyError(error)
            }
        ) {
            override fun getHeaders(): MutableMap<String, String> {
                val headers = HashMap<String, String>()
                headers["Content-Type"] = "application/json"
                headers["Accept"] = "application/json"
                authToken?.let {
                    headers["Authorization"] = "Bearer $it"
                    Log.d(TAG, "🔐 Added Authorization header")
                } ?: run {
                    Log.d(TAG, "⚠️ No auth token available")
                }
                return headers
            }

            // Add request debugging
            override fun deliverResponse(response: JSONObject) {
                Log.d(TAG, "📦 Received response from server")
                super.deliverResponse(response)
            }
        }.apply {
            retryPolicy = DefaultRetryPolicy(
                30000,
                DefaultRetryPolicy.DEFAULT_MAX_RETRIES,
                DefaultRetryPolicy.DEFAULT_BACKOFF_MULT
            )

            // Add request debugging
            setShouldCache(false)
        }

        // Add request to queue with logging
        Log.d(TAG, "➕ Adding request to Volley queue")
        requestQueue.add(request)

        // Log the exact moment request is sent
        Log.d(TAG, "✅ Request sent to: ${finalUrl.substringBefore("?")}...")
        Log.d(TAG, "══════════════════════════════════════════════\n")
    }

    private fun handleApiResponse(response: org.json.JSONObject) {
        try {
            Log.d(TAG, "📬 API Response Received")
            Log.d(TAG, "=== RESPONSE ANALYSIS ===")

            val success = response.optBoolean("success", false)
            Log.d(TAG, "✅ Success: $success")

            if (!success) {
                val errorMsg = response.optString("message", "Failed to load orientations.")
                Toast.makeText(requireContext(), errorMsg, Toast.LENGTH_SHORT).show()
                Log.e(TAG, "API error: $errorMsg")
                return
            }

            val itemsArr = response.optJSONArray("items") ?: return
            allItems.clear()

            Log.d(TAG, "🔍 Checking PHP Filter Info:")
            // Debug: Show filter info from API
            val filterInfo = response.optJSONObject("filter_info")

            if (filterInfo != null) {
                Log.d(TAG, "   📊 Filter Info Found:")
                val appliedFacultyFilter = filterInfo.optJSONObject("applied_filters")?.optBoolean("faculty_filter", false) ?: false
                val apiFacultyId = filterInfo.optInt("faculty_id", 0)
                val status = filterInfo.optString("status", "unknown")

                Log.d(TAG, "   🎯 faculty_filter: $appliedFacultyFilter")
                Log.d(TAG, "   🎯 faculty_id from PHP: $apiFacultyId")
                Log.d(TAG, "   🎯 status: $status")
            }

            Log.d(TAG, "📦 Found ${itemsArr.length()} items in response")
            for (i in 0 until itemsArr.length()) {
                val obj = itemsArr.getJSONObject(i)

                val wardCode = obj.optString("ward_code", "")
                val wardName = wardNames[wardCode] ?: wardCode

                // Using both title and short_label from API response
                val title = obj.optString("title", "Untitled")
                val shortLabel = obj.optString("short_label",
                    obj.optString("summary", "Nurse-led orientation"))
                val minutes = if (obj.isNull("estimated_watch_minutes"))
                    null else obj.optInt("estimated_watch_minutes")
                val updatedAt = obj.optString("updated_at", "")
                val updatedAgoStr = obj.optString("updated_ago", "")

                val createdByFacultyId = obj.optInt("created_by_faculty_id", -1)
                val facultyId = obj.optInt("faculty_id", -1)

                val tags = mutableListOf<String>()

                // Use duration_label from API if available, otherwise calculate
                val durationLabel = obj.optString("duration_label",
                    minutes?.let { "~$it mins" } ?: "~30 mins")

                Log.d(TAG, "   📝 Item $i: ID=${obj.optInt("id")}, CreatedBy=$createdByFacultyId, Title='${title.take(20)}...'")

                // Use updated_ago from API if available, otherwise calculate
                val updatedAgo = if (updatedAgoStr.isNotBlank()) {
                    "Updated $updatedAgoStr"
                } else {
                    formatUpdatedAgo(updatedAt)
                }

                val item = WardOrientation(
                    id = obj.optInt("id"),
                    wardCode = wardCode,
                    wardName = wardName,
                    title = title,
                    shortLabel = shortLabel,
                    durationLabel = durationLabel,
                    narratorLabel = obj.optString("narrator_label", "Nurse-led orientation"),
                    updatedAgo = updatedAgo,
                    tags = tags,
                    facultyId = facultyId,
                    createdByFacultyId = createdByFacultyId
                )

                allItems.add(item)
            }

            Log.d(TAG, "✅ Loaded ${allItems.size} ward orientations")

            // Debug: Check ownership
            val currentUserId = getCurrentFacultyId(requireContext())
            val itemsFromOthers = allItems.filter { it.createdByFacultyId != currentUserId }

            if (itemsFromOthers.isNotEmpty()) {
                Log.w(TAG, "⚠️ PROBLEM DETECTED!")
                Log.w(TAG, "⚠️ Found ${itemsFromOthers.size} items NOT created by current user (ID: $currentUserId)")
                Log.w(TAG, "⚠️ These items are from faculty IDs: ${itemsFromOthers.map { it.createdByFacultyId }.distinct()}")
            } else {
                Log.d(TAG, "🎉 SUCCESS: All ${allItems.size} items belong to current user!")
            }

            applyFilters()

        } catch (e: JSONException) {
            Log.e(TAG, "❌ JSON parse error", e)
            Toast.makeText(requireContext(), "Parse error loading orientations.", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Log.e(TAG, "❌ Load error", e)
            Toast.makeText(requireContext(), "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun applyFilters() {
        val q = currentSearchQuery.lowercase(Locale.getDefault())

        val filtered = allItems.filter { item ->
            val wardOk = selectedWardCode?.let { code ->
                item.wardCode.equals(code, ignoreCase = true)
            } ?: true

            val searchOk = if (q.isBlank()) {
                true
            } else {
                (item.title.lowercase(Locale.getDefault()).contains(q) ||
                        item.shortLabel.lowercase(Locale.getDefault()).contains(q) ||
                        item.wardName.lowercase(Locale.getDefault()).contains(q))
            }

            wardOk && searchOk
        }

        adapter.replaceData(filtered)

        // Debug: Show what's being displayed
        Log.d(TAG, "🔄 Displaying ${filtered.size} filtered items")
        if (filtered.isNotEmpty()) {
            Log.d(TAG, "📊 Items shown from faculty IDs: ${filtered.map { it.createdByFacultyId }.distinct()}")
        }
    }

    private fun formatUpdatedAgo(updatedAt: String): String {
        if (updatedAt.isBlank()) return "Updated recently"

        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        return try {
            val date = sdf.parse(updatedAt) ?: return "Updated recently"
            val now = Date()
            val diffMillis = abs(now.time - date.time)

            val minutes = diffMillis / (60 * 1000)
            val hours = diffMillis / (60 * 60 * 1000)
            val days = diffMillis / (24 * 60 * 60 * 1000)

            val label = when {
                minutes < 60 -> "$minutes min ago"
                hours < 24 -> "$hours hours ago"
                days < 7 -> "$days days ago"
                else -> "on ${SimpleDateFormat("MMM d", Locale.getDefault()).format(date)}"
            }

            "Updated $label"
        } catch (e: ParseException) {
            "Updated recently"
        }
    }

    private fun handleVolleyError(error: com.android.volley.VolleyError) {
        Log.e(TAG, "Volley error", error)

        val errorMsg = when {
            error.networkResponse != null -> {
                when (error.networkResponse.statusCode) {
                    401 -> {
                        requireActivity().runOnUiThread {
                            Toast.makeText(
                                requireContext(),
                                "Session expired. Please log in again.",
                                Toast.LENGTH_LONG
                            ).show()
                            requireActivity().finish()
                        }
                        "Session expired"
                    }
                    403 -> "You don't have permission to view ward orientations."
                    404 -> {
                        "Ward orientations API endpoint not found. Please contact support."
                    }
                    500 -> "Server error. Please try again later."
                    else -> "Server error (${error.networkResponse.statusCode})"
                }
            }
            error.message?.contains("NoConnectionError") == true ||
                    error.message?.contains("UnknownHostException") == true -> {
                "No internet connection. Please check your network."
            }
            error.message?.contains("TimeoutError") == true ||
                    error.message?.contains("SocketTimeoutException") == true -> {
                "Request timed out. Please try again."
            }
            else -> "Network error: ${error.message?.take(50)}"
        }

        requireActivity().runOnUiThread {
            Toast.makeText(requireContext(), errorMsg, Toast.LENGTH_LONG).show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        if (::requestQueue.isInitialized) {
            requestQueue.cancelAll { true }
        }
    }
}