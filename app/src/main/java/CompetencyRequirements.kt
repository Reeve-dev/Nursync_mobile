package com.example.nursync

import android.app.AlertDialog
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

/* ============================================================
 *   AUTH HELPER FUNCTIONS (SIMPLIFIED)
 * ============================================================ */

private const val AUTH_PREF_NAME = "MyAppPref"
private const val AUTH_KEY_IS_LOGGED_IN = "isLoggedIn"
private const val AUTH_KEY_USER_ID = "userId"
private const val AUTH_KEY_AUTH_TOKEN = "authToken"

private fun getSharedPreferences(context: Context): SharedPreferences {
    return context.getSharedPreferences(AUTH_PREF_NAME, Context.MODE_PRIVATE)
}

private fun isUserLoggedIn(context: Context): Boolean {
    val prefs = getSharedPreferences(context)
    return prefs.getBoolean(AUTH_KEY_IS_LOGGED_IN, false)
}

private fun getCurrentFacultyId(context: Context): Int {
    val prefs = getSharedPreferences(context)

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
            default
        }
    }

    Log.d("COMPETENCY_REQUIREMENTS", "=== Getting faculty ID ===")

    val userId = safeGetInt(AUTH_KEY_USER_ID, -1)
    if (userId > 0) {
        Log.d("COMPETENCY_REQUIREMENTS", "✓ Using DATABASE ID: $userId")
        return userId
    }

    val user_id = safeGetInt("user_id", -1)
    if (user_id > 0) {
        Log.d("COMPETENCY_REQUIREMENTS", "✓ Using user_id: $user_id")
        return user_id
    }

    val keyUserId = safeGetInt("KEY_USER_ID", -1)
    if (keyUserId > 0) {
        Log.d("COMPETENCY_REQUIREMENTS", "✓ Using KEY_USER_ID: $keyUserId")
        return keyUserId
    }

    Log.e("COMPETENCY_REQUIREMENTS", "✗ No valid faculty ID found")
    return -1
}

private fun getAuthToken(context: Context): String? {
    val prefs = getSharedPreferences(context)
    return prefs.getString(AUTH_KEY_AUTH_TOKEN, null)
}

/* ============================================================
 *   DATA MODELS
 * ============================================================ */

data class SnCompetencyExplanation(
    val id: Int,
    val title: String,
    val content: String
)

data class SnCompetencyRequirement(
    val id: Int,
    val categoryId: Int,
    val title: String,
    val description: String,
    val reason: String,
    val status: String,
    val createdAt: String,
    val updatedAt: String,
    val categoryLabel: String,
    val domainLabel: String,
    val explanations: List<SnCompetencyExplanation>,
    val createdByFacultyId: Int = -1
)

data class SnCompetencyCategory(
    val id: Int,
    val title: String
)

/* ============================================================
 *   JSON PARSER
 * ============================================================ */

fun parseCompetencyRequirements(json: JSONObject): List<SnCompetencyRequirement> {
    val itemsArr: JSONArray = when {
        json.optBoolean("ok", false) -> json.optJSONArray("items") ?: JSONArray()
        json.optBoolean("success", false) -> {
            val data = json.optJSONObject("data")
            data?.optJSONArray("items") ?: JSONArray()
        }
        else -> JSONArray()
    }

    val list = mutableListOf<SnCompetencyRequirement>()

    for (i in 0 until itemsArr.length()) {
        val obj = itemsArr.optJSONObject(i) ?: continue

        val explanationList = mutableListOf<SnCompetencyExplanation>()
        val exArr = obj.optJSONArray("explanations") ?: JSONArray()
        for (j in 0 until exArr.length()) {
            val ex = exArr.optJSONObject(j) ?: continue
            explanationList.add(
                SnCompetencyExplanation(
                    id = ex.optInt("id"),
                    title = ex.optString("title", ""),
                    content = ex.optString("content", "")
                )
            )
        }

        list.add(
            SnCompetencyRequirement(
                id = obj.optInt("id"),
                categoryId = obj.optInt("category_id"),
                title = obj.optString("title", ""),
                description = obj.optString("description", ""),
                reason = obj.optString("reason", ""),
                status = obj.optString("status", ""),
                createdAt = obj.optString("created_at", "").trim(),
                updatedAt = obj.optString("updated_at", "").trim(),
                categoryLabel = obj.optString("category_label", "Uncategorized"),
                domainLabel = obj.optString("domain_label", "Clinical competency"),
                explanations = explanationList,
                createdByFacultyId = obj.optInt("created_by_faculty_id", -1)
            )
        )
    }

    return list
}

fun parseCompetencyCategories(json: JSONObject): List<SnCompetencyCategory> {
    val categoriesArr: JSONArray = when {
        json.optBoolean("ok", false) -> json.optJSONArray("categories") ?: JSONArray()
        json.optBoolean("success", false) ->
            json.optJSONObject("data")?.optJSONArray("categories") ?: JSONArray()
        else -> JSONArray()
    }

    val list = mutableListOf<SnCompetencyCategory>()
    for (i in 0 until categoriesArr.length()) {
        val obj = categoriesArr.optJSONObject(i) ?: continue
        list.add(
            SnCompetencyCategory(
                id = obj.optInt("id"),
                title = obj.optString("title", "Category")
            )
        )
    }
    return list
}

/* ============================================================
 *   CLICK ENUM + LISTENER
 * ============================================================ */

enum class ExplanationChipType { WHY, WHAT, REAL_WORLD }

interface OnCompetencyClickListener {
    fun onCompetencyClicked(item: SnCompetencyRequirement)
    fun onExplanationChipClicked(item: SnCompetencyRequirement, type: ExplanationChipType)
    fun onEditClicked(item: SnCompetencyRequirement)
}

/* ============================================================
 *   ADAPTER + VIEWHOLDER (SIMPLIFIED - EDIT ALWAYS VISIBLE)
 * ============================================================ */

class SNcompetencyOrientationListAdapter(
    private val context: Context,
    private var items: List<SnCompetencyRequirement>,
    private val listener: OnCompetencyClickListener? = null
) : RecyclerView.Adapter<SNcompetencyOrientationListAdapter.VH>() {

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        private val card: MaterialCardView = view.findViewById(R.id.cardCompetency)
        private val tvTitle: TextView = view.findViewById(R.id.tvTitle)
        private val tvReason: TextView = view.findViewById(R.id.tvReason)
        private val tvCategoryChip: TextView = view.findViewById(R.id.tvCategoryChip)
        private val tvAudienceChip: TextView = view.findViewById(R.id.tvAudienceChip)
        private val tvDomain: TextView = view.findViewById(R.id.tvDomain)
        private val tvUpdatedAt: TextView = view.findViewById(R.id.tvUpdatedAt)
        private val chipWhy: TextView = view.findViewById(R.id.chipWhy)
        private val chipWhat: TextView = view.findViewById(R.id.chipWhat)
        private val chipRealWorld: TextView = view.findViewById(R.id.chipRealWorld)
        private val tvFooterHint: TextView = view.findViewById(R.id.tvFooterHint)
        private val btnEdit: MaterialButton = view.findViewById(R.id.btnEditCompetency)

        private fun formatRelativeTime(dateString: String): String {
            if (dateString.isBlank()) return "Updated recently"

            return try {
                val formats = arrayOf(
                    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()),
                    SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault()),
                    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault()),
                    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS", Locale.getDefault()),
                    SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                )

                var past: Date? = null
                for (format in formats) {
                    format.timeZone = TimeZone.getTimeZone("Asia/Manila")
                    try {
                        past = format.parse(dateString)
                        if (past != null) break
                    } catch (e: Exception) {
                        continue
                    }
                }

                if (past == null) return "Updated recently"

                val now = Calendar.getInstance(TimeZone.getTimeZone("Asia/Manila")).time
                val diff = now.time - past.time

                val seconds = TimeUnit.MILLISECONDS.toSeconds(diff)
                val minutes = TimeUnit.MILLISECONDS.toMinutes(diff)
                val hours = TimeUnit.MILLISECONDS.toHours(diff)
                val days = TimeUnit.MILLISECONDS.toDays(diff)
                val months = days / 30
                val years = days / 365

                when {
                    seconds < 60 -> "Updated just now"
                    minutes < 60 -> "Updated $minutes minute(s) ago"
                    hours < 24 -> "Updated $hours hour(s) ago"
                    days < 30 -> "Updated $days day(s) ago"
                    months < 12 -> "Updated $months month(s) ago"
                    else -> "Updated $years year(s) ago"
                }
            } catch (e: Exception) {
                e.printStackTrace()
                "Updated recently"
            }
        }

        fun bind(item: SnCompetencyRequirement) {
            tvTitle.text = item.title.ifBlank { "Competency" }
            tvReason.text = item.reason.ifBlank { item.description }
            tvCategoryChip.text = item.categoryLabel

            when (item.status.lowercase()) {
                "draft" -> tvAudienceChip.text = "Draft"
                "published" -> tvAudienceChip.text = "Published"
                "archived" -> tvAudienceChip.text = "Archived"
                else -> tvAudienceChip.text = "For student nurses"
            }

            tvUpdatedAt.text = formatRelativeTime(item.updatedAt)
            tvDomain.text = item.domainLabel
            tvFooterHint.text =
                "Tap to see the breakdown, real-world explanation, and how this links to your duty experiences."

            card.setOnClickListener { listener?.onCompetencyClicked(item) }

            chipWhy.setOnClickListener { listener?.onExplanationChipClicked(item, ExplanationChipType.WHY) }
            chipWhat.setOnClickListener { listener?.onExplanationChipClicked(item, ExplanationChipType.WHAT) }
            chipRealWorld.setOnClickListener { listener?.onExplanationChipClicked(item, ExplanationChipType.REAL_WORLD) }

            // ✅ ALWAYS show edit button - backend will validate ownership
            btnEdit.visibility = View.VISIBLE
            btnEdit.setOnClickListener { listener?.onEditClicked(item) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_competency_requirements, parent, false)
        return VH(view)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    fun update(newItems: List<SnCompetencyRequirement>) {
        items = newItems
        notifyDataSetChanged()
    }
}

/* ============================================================
 *   FRAGMENT (SIMPLIFIED - NO PERMISSION CHECKS)
 * ============================================================ */

class CompetencyRequirementsFragment :
    Fragment(),
    OnCompetencyClickListener {

    private val COMPETENCY_URL =
        "https://nursync.online/api/v1/comp_requirements/CompetenciesRequirements.php"

    private lateinit var requestQueue: RequestQueue
    private lateinit var recyclerView: RecyclerView
    private lateinit var etSearch: EditText
    private lateinit var tvFilterCategory: TextView
    private lateinit var tvFilterStatus: TextView
    private lateinit var adapter: SNcompetencyOrientationListAdapter

    private val allItems = mutableListOf<SnCompetencyRequirement>()
    private val allCategories = mutableListOf<SnCompetencyCategory>()
    private var selectedCategoryId: Int? = null
    private var selectedStatus: String? = null
    private var currentUserId: Int = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (!isUserLoggedIn(requireContext())) {
            Toast.makeText(
                requireContext(),
                "Session expired. Please log in again.",
                Toast.LENGTH_LONG
            ).show()
            requireActivity().finish()
            return
        }

        currentUserId = getCurrentFacultyId(requireContext())
        if (currentUserId == -1) {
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
    ): View = inflater.inflate(R.layout.competency_requirements, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        recyclerView = view.findViewById(R.id.rvCompetencyRequirements)
        etSearch = view.findViewById(R.id.etSearch)
        tvFilterCategory = view.findViewById(R.id.tvFilterCategory)
        tvFilterStatus = view.findViewById(R.id.tvFilterStatus)
        val btnNew: MaterialButton = view.findViewById(R.id.btnAssessmentNew)

        // ✅ ALWAYS show New button - anyone logged in can create
        btnNew.visibility = View.VISIBLE
        btnNew.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, CompetencyRequirementsNewFragment())
                .addToBackStack(null)
                .commit()
        }

        adapter = SNcompetencyOrientationListAdapter(
            requireContext(),
            emptyList(),
            this
        )
        recyclerView.layoutManager = LinearLayoutManager(requireContext())
        recyclerView.adapter = adapter

        setupSearch()
        setupCategoryFilter()
        setupStatusFilter()
        fetchCategories()
        fetchCompetencies()
    }

    override fun onEditClicked(item: SnCompetencyRequirement) {
        // ✅ Just open edit - backend will validate ownership
        val editFragment = CompetencyRequirementsEditFragment.newInstance(item.id)
        parentFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, editFragment)
            .addToBackStack(null)
            .commit()
    }

    override fun onCompetencyClicked(item: SnCompetencyRequirement) {
        val detailFragment = CompetencyRequirementsDetailFragment.newInstance(item.id)
        parentFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, detailFragment)
            .addToBackStack(null)
            .commit()
    }

    override fun onExplanationChipClicked(item: SnCompetencyRequirement, type: ExplanationChipType) {
        val label = when (type) {
            ExplanationChipType.WHY -> "Why this matters"
            ExplanationChipType.WHAT -> "What this skill covers"
            ExplanationChipType.REAL_WORLD -> "Real-world nursing"
        }
        Toast.makeText(requireContext(), "$label for ${item.title}", Toast.LENGTH_SHORT).show()
    }

    /* ---------------- NETWORK ---------------- */

    private fun buildUrl(action: String, type: String, extra: Map<String, String?> = emptyMap()): String {
        val base = Uri.parse(COMPETENCY_URL).buildUpon()
            .appendQueryParameter("action", action)
            .appendQueryParameter("type", type)

        // Still send faculty_id for filtering
        if (currentUserId > 0) {
            base.appendQueryParameter("faculty_id", currentUserId.toString())
        }

        for ((k, v) in extra) {
            if (!v.isNullOrEmpty()) base.appendQueryParameter(k, v)
        }
        return base.build().toString()
    }

    private fun fetchCompetencies() {
        val url = buildUrl(
            action = "list",
            type = "item",
            extra = mapOf(
                "search" to etSearch.text?.toString()?.trim(),
                "category_id" to selectedCategoryId?.toString(),
                "status" to selectedStatus
            )
        )

        Log.d("COMPETENCY_REQUIREMENTS", "Fetching competencies from: $url")

        val authToken = getAuthToken(requireContext())

        val req = object : JsonObjectRequest(
            Request.Method.GET,
            url,
            null,
            { response ->
                try {
                    allItems.clear()
                    allItems.addAll(parseCompetencyRequirements(response))
                    adapter.update(allItems.toList())
                } catch (e: Exception) {
                    Log.e("COMPETENCY_REQUIREMENTS", "Parse error: ${e.message}")
                    Toast.makeText(requireContext(), "Error parsing data", Toast.LENGTH_SHORT).show()
                }
            },
            { error ->
                Log.e("COMPETENCY_REQUIREMENTS", "Network error: ${error.message}")

                if (error.networkResponse?.statusCode == 401) {
                    Toast.makeText(
                        requireContext(),
                        "Session expired. Please log in again.",
                        Toast.LENGTH_LONG
                    ).show()
                    requireActivity().finish()
                } else {
                    Toast.makeText(
                        requireContext(),
                        "Failed to load competencies",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        ) {
            override fun getHeaders(): MutableMap<String, String> {
                val headers = HashMap<String, String>()
                headers["Content-Type"] = "application/json"
                headers["Accept"] = "application/json"
                authToken?.let {
                    headers["Authorization"] = "Bearer $it"
                }
                return headers
            }
        }

        requestQueue.add(req)
    }

    private fun fetchCategories() {
        val url = buildUrl(action = "list", type = "category")
        val authToken = getAuthToken(requireContext())

        val req = object : JsonObjectRequest(
            Request.Method.GET,
            url,
            null,
            { response ->
                allCategories.clear()
                allCategories.addAll(parseCompetencyCategories(response))
                if (selectedCategoryId == null) {
                    tvFilterCategory.text = "All categories"
                }
            },
            { error ->
                Log.e("COMPETENCY_REQUIREMENTS", "Failed to load categories: ${error.message}")
            }
        ) {
            override fun getHeaders(): MutableMap<String, String> {
                val headers = HashMap<String, String>()
                headers["Content-Type"] = "application/json"
                headers["Accept"] = "application/json"
                authToken?.let {
                    headers["Authorization"] = "Bearer $it"
                }
                return headers
            }
        }

        requestQueue.add(req)
    }

    /* ---------------- SEARCH + FILTER ---------------- */

    private fun setupSearch() {
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                fetchCompetencies()
            }
        })
    }

    private fun setupCategoryFilter() {
        tvFilterCategory.setOnClickListener {
            val names = mutableListOf("All categories")
            names.addAll(allCategories.map { it.title })

            AlertDialog.Builder(requireContext())
                .setTitle("Filter by category")
                .setItems(names.toTypedArray()) { _, which ->
                    if (which == 0) {
                        selectedCategoryId = null
                        tvFilterCategory.text = "All categories"
                    } else {
                        val cat = allCategories[which - 1]
                        selectedCategoryId = cat.id
                        tvFilterCategory.text = cat.title
                    }
                    fetchCompetencies()
                }
                .show()
        }
    }

    private fun setupStatusFilter() {
        tvFilterStatus.setOnClickListener {
            val statusOptions = listOf(
                "All statuses",
                "Draft",
                "Published",
                "Archived"
            )

            AlertDialog.Builder(requireContext())
                .setTitle("Filter by status")
                .setItems(statusOptions.toTypedArray()) { _, which ->
                    when (which) {
                        0 -> { // All statuses
                            selectedStatus = null
                            tvFilterStatus.text = "All statuses"
                        }
                        1 -> { // Draft
                            selectedStatus = "draft"
                            tvFilterStatus.text = "Draft"
                        }
                        2 -> { // Published
                            selectedStatus = "published"
                            tvFilterStatus.text = "Published"
                        }
                        3 -> { // Archived
                            selectedStatus = "archived"
                            tvFilterStatus.text = "Archived"
                        }
                    }
                    fetchCompetencies()
                }
                .show()
        }
    }
}