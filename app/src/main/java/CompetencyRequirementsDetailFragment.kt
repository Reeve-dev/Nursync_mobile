package com.example.nursync

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

/* ============================================================
 *   SIMPLE AUTH FUNCTIONS (ADD ONLY IF NOT ALREADY IN FILE)
 * ============================================================ */

// Add these ONLY if not already defined in the file
private fun getCurrentFacultyId(context: android.content.Context): Int {
    val prefs = context.getSharedPreferences("MyAppPref", android.content.Context.MODE_PRIVATE)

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
            default
        }
    }

    // First priority: userId (database ID)
    val userId = safeGetInt("userId", -1)
    if (userId > 0) {
        Log.d("COMPETENCY_DETAIL", "✓ Using userId: $userId")
        return userId
    }

    val user_id = safeGetInt("user_id", -1)
    if (user_id > 0) {
        Log.d("COMPETENCY_DETAIL", "✓ Using user_id: $user_id")
        return user_id
    }

    val keyUserId = safeGetInt("KEY_USER_ID", -1)
    if (keyUserId > 0) {
        Log.d("COMPETENCY_DETAIL", "✓ Using KEY_USER_ID: $keyUserId")
        return keyUserId
    }

    val faculty_id = safeGetInt("faculty_id", -1)
    if (faculty_id > 0) {
        Log.d("COMPETENCY_DETAIL", "✓ Using faculty_id: $faculty_id")
        return faculty_id
    }

    val facultyId = safeGetInt("facultyId", -1)
    if (facultyId > 0) {
        Log.d("COMPETENCY_DETAIL", "✓ Using facultyId (employee number): $facultyId")
        return facultyId
    }

    Log.e("COMPETENCY_DETAIL", "✗ No valid faculty ID found")
    return -1
}

private fun getAuthToken(context: android.content.Context): String? {
    val prefs = context.getSharedPreferences("MyAppPref", android.content.Context.MODE_PRIVATE)
    return prefs.getString("authToken", null)
}

/* ============================================================
 *   FRAGMENT
 * ============================================================ */

class CompetencyRequirementsDetailFragment : Fragment() {

    companion object {
        private const val ARG_COMPETENCY_ID = "competency_id"

        fun newInstance(id: Int): CompetencyRequirementsDetailFragment {
            val f = CompetencyRequirementsDetailFragment()
            f.arguments = Bundle().apply {
                putInt(ARG_COMPETENCY_ID, id)
            }
            return f
        }
    }

    private val BASE_URL =
        "https://nursync.online/api/v1/comp_requirements/competency_requirement.php"

    private lateinit var requestQueue: RequestQueue

    // views
    private lateinit var tvTitle: TextView
    private lateinit var tvCategoryChip: TextView
    private lateinit var tvUpdated: TextView
    private lateinit var tvWhatBody: TextView
    private lateinit var tvWhyBody: TextView
    private lateinit var layoutExplanationsContainer: LinearLayout

    private var competencyId: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestQueue = Volley.newRequestQueue(requireContext())
        competencyId = arguments?.getInt(ARG_COMPETENCY_ID, 0) ?: 0
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(
            R.layout.sncompetency_requirement_detail,
            container,
            false
        )
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        tvTitle = view.findViewById(R.id.tvDetailTitle)
        tvCategoryChip = view.findViewById(R.id.tvDetailCategoryChip)
        tvUpdated = view.findViewById(R.id.tvDetailUpdated)
        tvWhatBody = view.findViewById(R.id.tvWhatBody)
        tvWhyBody = view.findViewById(R.id.tvWhyBody)
        layoutExplanationsContainer = view.findViewById(R.id.layoutExplanationsContainer)

        if (competencyId == 0) {
            Toast.makeText(requireContext(), "No competency selected.", Toast.LENGTH_SHORT).show()
            return
        }

        fetchDetail()
    }

    /** Converts "2025-02-18 14:30:00" → "Updated 11 days ago" */
    fun formatRelativeTime(dateString: String): String {
        if (dateString.isBlank()) return "Updated recently"

        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            sdf.timeZone = TimeZone.getTimeZone("Asia/Manila")
            val past = sdf.parse(dateString) ?: return "Updated recently"
            val now = Date()

            val diff = now.time - past.time

            val minutes = TimeUnit.MILLISECONDS.toMinutes(diff)
            val hours = TimeUnit.MILLISECONDS.toHours(diff)
            val days = TimeUnit.MILLISECONDS.toDays(diff)
            val months = days / 30
            val years = days / 365

            when {
                minutes < 1 -> "Updated just now"
                minutes < 60 -> "Updated $minutes minute(s) ago"
                hours < 24 -> "Updated $hours hour(s) ago"
                days < 30 -> "Updated $days day(s) ago"
                months < 12 -> "Updated $months month(s) ago"
                else -> "Updated $years year(s) ago"
            }
        } catch (e: Exception) {
            "Updated recently"
        }
    }

    private fun fetchDetail() {
        // 🔥 FIXED: Add faculty_id parameter to URL
        val facultyId = getCurrentFacultyId(requireContext())
        val url = if (facultyId > 0) {
            "$BASE_URL?id=$competencyId&faculty_id=$facultyId"
        } else {
            "$BASE_URL?id=$competencyId"
        }

        Log.d("COMPETENCY_DETAIL", "Fetching from: $url")

        val authToken = getAuthToken(requireContext())

        val req = object : JsonObjectRequest(
            Request.Method.GET,
            url,
            null,
            { response ->
                try {
                    bindDetail(response)
                } catch (e: Exception) {
                    e.printStackTrace()
                    Toast.makeText(requireContext(), "Parse error", Toast.LENGTH_SHORT).show()
                }
            },
            { error ->
                error.printStackTrace()

                // 🔥 FIXED: Handle authentication errors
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
                        "Failed to load detail: ${error.message?.take(50)}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        ) {
            // 🔥 FIXED: Add auth headers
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

    private fun bindDetail(json: JSONObject) {
        if (!json.optBoolean("ok", false)) {
            Toast.makeText(requireContext(), "Invalid response", Toast.LENGTH_SHORT).show()
            return
        }

        val obj = json.optJSONObject("item") ?: return

        // ---- map DB -> model (same fields as list) ----
        val explanations = mutableListOf<SnCompetencyExplanation>()
        val exArr = obj.optJSONArray("explanations") ?: JSONArray()
        for (i in 0 until exArr.length()) {
            val ex = exArr.optJSONObject(i) ?: continue
            explanations.add(
                SnCompetencyExplanation(
                    id = ex.optInt("id"),
                    title = ex.optString("title", ""),
                    content = ex.optString("content", "")
                )
            )
        }

        // 🔥 ADDED: Get creator ID from API response
        val createdByFacultyId = obj.optInt("created_by_faculty_id", -1)

        val item = SnCompetencyRequirement(
            id = obj.optInt("id"),
            categoryId = obj.optInt("category_id"),
            title = obj.optString("title", ""),
            description = obj.optString("description", ""),
            reason = obj.optString("reason", ""),
            status = obj.optString("status", ""),
            createdAt = obj.optString("created_at", ""),
            updatedAt = obj.optString("updated_at", ""),
            categoryLabel = obj.optString("category_label", "TEST"),
            domainLabel = obj.optString("domain_label", "Clinical competency"),
            explanations = explanations,
            createdByFacultyId = createdByFacultyId  // 🔥 ADDED
        )

        // ---- bind to UI ----

        // title + category chip from DB
        tvTitle.text = item.title.ifBlank { "Competency" }
        tvCategoryChip.text = item.categoryLabel

        // ⭐ updated_at -> "Updated X days ago" using your top-level helper
        tvUpdated.text = formatRelativeTime(item.updatedAt)

        // CARD 1: "What this competency means in practice"
        tvWhatBody.text = if (item.description.isNotBlank()) {
            item.description
        } else {
            "Description of the skill and its competencies."
        }

        // CARD 2: "Why nurses must master this competency"
        tvWhyBody.text = if (item.reason.isNotBlank()) {
            item.reason
        } else {
            "Reason why this competency is important to master."
        }

        // CARD 3: Nurse explanations (list)
        layoutExplanationsContainer.removeAllViews()
        val inflater = LayoutInflater.from(requireContext())

        if (item.explanations.isEmpty()) {
            val empty = TextView(requireContext()).apply {
                text = "No nurse explanations have been added yet."
                textSize = 12f
                setTextColor(ContextCompat.getColor(context, R.color.text_muted))
            }
            layoutExplanationsContainer.addView(empty)
        } else {
            item.explanations.forEach { ex ->
                val card = inflater.inflate(
                    R.layout.item_sn_competency_explanation,
                    layoutExplanationsContainer,
                    false
                )

                val tvExTitle: TextView = card.findViewById(R.id.tvExplanationTitle)
                val tvExContent: TextView = card.findViewById(R.id.tvExplanationContent)

                tvExTitle.text = ex.title.ifBlank { "Explanation" }
                tvExContent.text = ex.content.ifBlank { "No explanation content." }

                layoutExplanationsContainer.addView(card)
            }
        }

        // 🔥 OPTIONAL: Add debug info for ownership
        val currentUserId = getCurrentFacultyId(requireContext())
        if (createdByFacultyId != -1) {
            Log.d("COMPETENCY_DETAIL",
                "Item created by faculty ID: $createdByFacultyId, Current user ID: $currentUserId")

            if (createdByFacultyId != currentUserId) {
                Log.w("COMPETENCY_DETAIL",
                    "⚠️ Viewing competency created by different user (ID: $createdByFacultyId)")
            }
        }
    }
}