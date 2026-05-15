package com.example.nursync

import android.content.Context
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.nursync.R
import com.example.nursync.skillmastery.SkillMasteryChecklistNew
import com.google.android.flexbox.FlexboxLayout
import com.google.android.material.button.MaterialButton
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

/* ============================================================
 *  2) RETROFIT API - FIXED
 * ============================================================ */

interface SkillChecklistApi {
    @GET("Skill_Mastery_Checklist.php")
    fun getChecklists(
        @Query("action") action: String = "view",
        @Query("status") status: String? = null,
        @Query("faculty_id") faculty_id: Int? = null  // FIXED: faculty_id not facultyId
    ): Call<SkillChecklistResponse>

    @GET("Skill_Mastery_Checklist.php")
    fun getChecklistDetail(
        @Query("action") action: String = "view",
        @Query("id") id: Int,
        @Query("faculty_id") faculty_id: Int? = null
    ): Call<SkillChecklistDetailResponse>  // Different response type
}


/* ============================================================
 *  3) ADAPTER FOR item_skill_checklist.xml
 * ============================================================ */

class SkillChecklistAdapter(
    private var items: List<SkillChecklist>,
    private val onOpen: (SkillChecklist) -> Unit,
    private val onEdit: (SkillChecklist) -> Unit
) : RecyclerView.Adapter<SkillChecklistAdapter.SkillVH>() {

    class SkillVH(view: View) : RecyclerView.ViewHolder(view) {
        val title: TextView = view.findViewById(R.id.txtSkillTitle)
        val summary: TextView = view.findViewById(R.id.txtSkillShortSummary)
        val statusText: TextView = view.findViewById(R.id.txtSkillStatus)
        val stepsCount: TextView = view.findViewById(R.id.txtSkillSteps)
        val updatedAt: TextView = view.findViewById(R.id.txtSkillUpdatedAt)
        val editButton: MaterialButton = view.findViewById(R.id.btnEdit)
        val chipLayout: FlexboxLayout = view.findViewById(R.id.layoutSkillChips)
        val openButton: MaterialButton = view.findViewById(R.id.btnOpenChecklist)
        val iconStatus: ImageView = view.findViewById(R.id.imgSkillStatusIcon)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SkillVH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_skill_checklist, parent, false)
        return SkillVH(v)
    }

    override fun onBindViewHolder(holder: SkillVH, position: Int) {
        val item = items[position]

        holder.title.text = item.title
        holder.summary.text = item.summary ?: "No summary provided"

        // Status styling
        when (item.status) {
            "published" -> {
                holder.statusText.text = "Published · View-only"
                holder.iconStatus.setColorFilter(0xFF22C55E.toInt()) // green
            }
            "draft" -> {
                holder.statusText.text = "Draft · Not visible"
                holder.iconStatus.setColorFilter(0xFFEAB308.toInt()) // yellow
            }
            else -> {
                holder.statusText.text = item.status ?: "Unknown"
                holder.iconStatus.setColorFilter(0xFF6B7280.toInt())
            }
        }

        // Chips (category, skill_area)
        holder.chipLayout.removeAllViews()
        fun makeChip(context: Context, txt: String): TextView {
            val chip = TextView(context)
            chip.text = txt
            chip.setPadding(22, 8, 22, 8)
            chip.setTextSize(11f)
            chip.setTextColor(0xFF334155.toInt())
            chip.background = context.getDrawable(R.drawable.bg_icon_soft)
            val params = ViewGroup.MarginLayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            params.setMargins(0, 0, 12, 12)
            chip.layoutParams = params
            return chip
        }

        item.category?.let { holder.chipLayout.addView(makeChip(holder.itemView.context, it)) }
        item.skill_area?.let { holder.chipLayout.addView(makeChip(holder.itemView.context, it)) }

        holder.stepsCount.text = "Steps available"

        // FIXED: Better date display with fallback
        val displayDate = when {
            item.created_at != null && item.created_at.isNotBlank() -> "Created: ${formatDateForDisplay(item.created_at)}"
            item.updated_at != null && item.updated_at.isNotBlank() -> "Updated: ${formatDateForDisplay(item.updated_at)}"
            else -> "Date not available"
        }
        holder.updatedAt.text = displayDate

        holder.openButton.setOnClickListener { onOpen(item) }
        holder.editButton.setOnClickListener { onEdit(item) }
    }

    override fun getItemCount(): Int = items.size

    fun updateList(newList: List<SkillChecklist>) {
        items = newList
        notifyDataSetChanged()
    }

    // Helper function to format date for display
    private fun formatDateForDisplay(dateString: String): String {
        return try {
            // Simple formatting - you can customize this
            if (dateString.contains("T")) {
                // ISO format: 2024-01-15T10:30:00
                dateString.split("T")[0]
            } else {
                // Simple date string
                dateString.substring(0, minOf(10, dateString.length))
            }
        } catch (e: Exception) {
            dateString
        }
    }
}


/* ============================================================
 *  4) FRAGMENT USING skill_mastery_list.xml
 * ============================================================ */

class SkillMasteryListFragment : Fragment() {

    private lateinit var rv: RecyclerView
    private lateinit var adapter: SkillChecklistAdapter

    private lateinit var etSearch: EditText
    private lateinit var dropdownWard: AutoCompleteTextView
    private lateinit var btnNewChecklist: MaterialButton

    private var allItems = listOf<SkillChecklist>()

    // State - Consistent with other fragments
    private var facultyDbId: Int = -1  // Numeric database ID from login.php

    // Use API root; endpoint is defined in the interface (@GET)
    private val BASE_URL = "https://nursync.online/api/v1/skill_mastery_checklist/"

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.skill_mastery_list, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        // Get faculty ID using the same method as other fragments
        facultyDbId = getCurrentFacultyId(requireContext())

        if (facultyDbId == -1) {
            Toast.makeText(
                requireContext(),
                "Error: No user session found. Please log in again.",
                Toast.LENGTH_LONG
            ).show()
            parentFragmentManager.popBackStack()
            return
        }

        // ENHANCED LOGGING: Dump entire session
        dumpSessionInfo(requireContext())

        Log.d("SKILL_MASTERY", "=== DEBUG INFO ===")
        Log.d("SKILL_MASTERY", "Faculty DB ID: $facultyDbId")
        Log.d("SKILL_MASTERY", "BASE_URL: $BASE_URL")
        Log.d("SKILL_MASTERY", "Expected full URL: ${BASE_URL}Skill_Mastery_Checklist.php?action=view&faculty_id=$facultyDbId")
        Log.d("SKILL_MASTERY", "==================")

        rv = view.findViewById(R.id.rvSkillChecklists)
        etSearch = view.findViewById(R.id.etSkillSearch)
        dropdownWard = view.findViewById(R.id.dropdownSkillWard)

        rv.layoutManager = LinearLayoutManager(requireContext())
        btnNewChecklist = view.findViewById(R.id.btnNewChecklist)

        btnNewChecklist.setOnClickListener {
            openNewChecklist()
        }

        adapter = SkillChecklistAdapter(
            listOf(),
            onOpen = { checklist ->
                openChecklistDetail(checklist.id)
            },
            onEdit = { checklist ->
                openChecklistEdit(checklist.id)
            }
        )

        rv.adapter = adapter

        loadFilters()
        loadChecklists()
        setupSearch()
    }

    /* ------------------------------------------------------ */
    /*  ENHANCED: DUMP ENTIRE SESSION FOR DEBUGGING          */
    /* ------------------------------------------------------ */

    private fun dumpSessionInfo(context: Context) {
        val prefs = context.getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)
        val allEntries = prefs.all

        Log.d("SKILL_MASTERY", "=== FULL SESSION DUMP ===")
        Log.d("SKILL_MASTERY", "Total keys in session: ${allEntries.size}")

        allEntries.forEach { (key, value) ->
            Log.d("SKILL_MASTERY", "  $key = $value (${value?.javaClass?.simpleName})")
        }

        // Also check for any user-related keys
        val userKeys = allEntries.keys.filter {
            it.contains("user", ignoreCase = true) ||
                    it.contains("id", ignoreCase = true) ||
                    it.contains("faculty", ignoreCase = true)
        }

        Log.d("SKILL_MASTERY", "=== USER-RELATED KEYS ===")
        userKeys.forEach { key ->
            val value = allEntries[key]
            Log.d("SKILL_MASTERY", "  $key = $value")
        }
        Log.d("SKILL_MASTERY", "=========================")
    }

    /* ------------------------------------------------------ */
    /*  SAFE HELPER FUNCTION - SAME AS OTHER FRAGMENTS       */
    /* ------------------------------------------------------ */

    private fun getCurrentFacultyId(context: Context): Int {
        val prefs = context.getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)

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
                Log.e("SKILL_MASTERY", "Error getting $key: ${e.message}")
                default
            }
        }

        Log.d("SKILL_MASTERY", "=== Getting faculty ID ===")

        // First priority: userId (database ID - e.g., 63)
        val userId = safeGetInt("userId", -1)
        if (userId > 0) {
            Log.d("SKILL_MASTERY", "✓ Using userId: $userId")
            return userId
        }

        val user_id = safeGetInt("user_id", -1)
        if (user_id > 0) {
            Log.d("SKILL_MASTERY", "✓ Using user_id: $user_id")
            return user_id
        }

        val keyUserId = safeGetInt("KEY_USER_ID", -1)
        if (keyUserId > 0) {
            Log.d("SKILL_MASTERY", "✓ Using KEY_USER_ID: $keyUserId")
            return keyUserId
        }

        // Second priority: faculty_id
        val faculty_id = safeGetInt("faculty_id", -1)
        if (faculty_id > 0) {
            Log.d("SKILL_MASTERY", "✓ Using faculty_id: $faculty_id")
            return faculty_id
        }

        // Last resort: facultyId (employee number - e.g., "252008")
        val facultyId = safeGetInt("facultyId", -1)
        if (facultyId > 0) {
            Log.d("SKILL_MASTERY", "✓ Using facultyId (employee number): $facultyId")
            return facultyId
        }

        Log.e("SKILL_MASTERY", "✗ No valid faculty ID found")
        return -1
    }

    /* ------------------------------------------------------------
     * Navigation methods
     * ------------------------------------------------------------ */

    private fun openChecklistDetail(checklistId: Int) {
        try {
            val fragment = SkillChecklistDetailFragment.newInstance(checklistId)

            parentFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, fragment)
                .addToBackStack(null)
                .commit()
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(
                requireContext(),
                "Cannot open checklist detail: ${e.message}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun openChecklistEdit(checklistId: Int) {
        try {
            val fragment = SkillMasteryChecklistEdit.newInstance(checklistId)

            parentFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, fragment)
                .addToBackStack(null)
                .commit()
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(
                requireContext(),
                "Cannot edit checklist: ${e.message}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun openNewChecklist() {
        try {
            val fragment = SkillMasteryChecklistNew.newInstance()

            parentFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, fragment)
                .addToBackStack(null)
                .commit()
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(
                requireContext(),
                "Cannot create new checklist: ${e.message}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    /* ------------------------------------------------------------
     * Load category + ward dropdowns
     * ------------------------------------------------------------ */

    private fun loadFilters() {
        val wards = listOf("All Wards", "ER", "ICU", "DR", "MS", "PEDIA")
        dropdownWard.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, wards)
        )
    }

    /* ------------------------------------------------------------
     * Search bar filter
     * ------------------------------------------------------------ */
    private fun setupSearch() {
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                filterList()
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })
    }

    /* ------------------------------------------------------------
     * Local filter combining search + category
     * ------------------------------------------------------------ */
    private fun filterList() {
        val q = etSearch.text.toString().lowercase()
        val selectedWard = dropdownWard.text.toString()

        val filtered = allItems.filter { item ->
            val matchesText =
                item.title.lowercase().contains(q) ||
                        (item.summary ?: "").lowercase().contains(q)

            val matchesWard = selectedWard == "All Wards" || item.skill_area == selectedWard

            matchesText && matchesWard
        }

        adapter.updateList(filtered)
    }

    /* ------------------------------------------------------------
     * Load from API (scoped by MyAppPref) - FIXED
     * ------------------------------------------------------------ */
    private fun loadChecklists() {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }

        val client = OkHttpClient.Builder()
            .addInterceptor(logging)
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .client(client)
            .build()

        val api = retrofit.create(SkillChecklistApi::class.java)

        Log.d("SKILL_MASTERY", "Loading checklists for faculty ID: $facultyDbId")
        Log.d("SKILL_MASTERY", "Full URL will be: ${BASE_URL}Skill_Mastery_Checklist.php?action=view&faculty_id=$facultyDbId")

        // FIXED: Use faculty_id parameter (matches PHP)
        val call = api.getChecklists(
            faculty_id = facultyDbId  // Changed from facultyId to faculty_id
        )

        // Log the actual request URL
        Log.d("SKILL_MASTERY", "Actual request URL: ${call.request().url}")

        call.enqueue(object : Callback<SkillChecklistResponse> {
            override fun onResponse(
                call: Call<SkillChecklistResponse>,
                response: Response<SkillChecklistResponse>
            ) {
                Log.d("SKILL_MASTERY", "Response received: ${response.code()}")
                Log.d("SKILL_MASTERY", "Response headers: ${response.headers()}")

                if (response.isSuccessful) {
                    val body = response.body()
                    Log.d("SKILL_MASTERY", "Response body ok: ${body?.ok}")
                    Log.d("SKILL_MASTERY", "Response list size: ${body?.list?.size ?: 0}")

                    // DEBUG: Log the actual JSON structure received
                    try {
                        val rawResponse = response.raw().peekBody(1024).string()
                        Log.d("SKILL_MASTERY", "Raw response preview: $rawResponse")
                    } catch (e: Exception) {
                        Log.e("SKILL_MASTERY", "Could not read raw response", e)
                    }

                    if (body?.ok == true) {
                        allItems = body.list ?: listOf()
                        adapter.updateList(allItems)

                        Log.d("SKILL_MASTERY", "Successfully loaded ${allItems.size} checklists")

                        if (allItems.isEmpty()) {
                            Toast.makeText(
                                requireContext(),
                                "No skill checklists found for your account.",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            // Show first item's details for debugging
                            allItems.firstOrNull()?.let { firstItem ->
                                Log.d("SKILL_MASTERY", "First checklist: ID=${firstItem.id}, Title='${firstItem.title}'")
                                Log.d("SKILL_MASTERY", "First checklist created_at: ${firstItem.created_at}")
                                Log.d("SKILL_MASTERY", "First checklist pre_procedure exists: ${firstItem.pre_procedure != null}")
                                Log.d("SKILL_MASTERY", "First checklist post_procedure exists: ${firstItem.post_procedure != null}")
                            }
                        }
                    } else {
                        val errorMsg = "API returned ok=false"
                        Toast.makeText(requireContext(), errorMsg, Toast.LENGTH_SHORT).show()
                        Log.e("SKILL_MASTERY", errorMsg)
                        Log.e("SKILL_MASTERY", "Full response: ${response.body()}")
                    }
                } else {
                    val errorMsg = "Server error: ${response.code()}"
                    Toast.makeText(requireContext(), errorMsg, Toast.LENGTH_SHORT).show()
                    Log.e("SKILL_MASTERY", errorMsg)

                    // Try to read error body
                    try {
                        val errorBody = response.errorBody()?.string()
                        Log.e("SKILL_MASTERY", "Error body: $errorBody")
                        Log.e("SKILL_MASTERY", "Error headers: ${response.headers()}")
                    } catch (e: Exception) {
                        Log.e("SKILL_MASTERY", "Could not read error body: ${e.message}")
                    }
                }
            }

            override fun onFailure(call: Call<SkillChecklistResponse>, t: Throwable) {
                val errorMsg = "Network error: ${t.message}"
                Toast.makeText(requireContext(), errorMsg, Toast.LENGTH_LONG).show()
                Log.e("SKILL_MASTERY", errorMsg, t)
                Log.e("SKILL_MASTERY", "Request that failed: ${call.request().url}")
            }
        })
    }
}