package com.example.nursync

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.toolbox.StringRequest
import com.android.volley.toolbox.Volley
import org.json.JSONException
import org.json.JSONObject
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

/* ============================================================
 *  DATA MODEL
 * ============================================================ */

data class SnSkillStep(
    val stepNo: Int,
    val action: String,
    val rationale: String?,
    val safetyPoint: String?
)

/* ============================================================
 *  ADAPTER FOR STEPS
 * ============================================================ */

class SnSkillStepsAdapter(
    private val steps: List<SnSkillStep>
) : RecyclerView.Adapter<SnSkillStepsAdapter.StepViewHolder>() {

    class StepViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val txtStepNumber: TextView = itemView.findViewById(R.id.txtStepNumber)
        val etStepTitle: EditText = itemView.findViewById(R.id.etStepTitle)
        val etStepRationale: EditText = itemView.findViewById(R.id.etStepRationale)
        val layoutSafety: LinearLayout = itemView.findViewById(R.id.layoutSafety)
        val etSafetyPoint: EditText = itemView.findViewById(R.id.etSafetyPoint)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StepViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_skill_step, parent, false)
        return StepViewHolder(view)
    }

    override fun onBindViewHolder(holder: StepViewHolder, position: Int) {
        val step = steps[position]

        holder.txtStepNumber.text = (position + 1).toString()
        holder.etStepTitle.setText(step.action)
        holder.etStepRationale.setText(step.rationale ?: "")
        holder.etStepTitle.isEnabled = false
        holder.etStepRationale.isEnabled = false
        holder.etSafetyPoint.isEnabled = false

        val safety = step.safetyPoint ?: ""
        if (safety.isBlank()) {
            holder.layoutSafety.visibility = View.GONE
        } else {
            holder.layoutSafety.visibility = View.VISIBLE
            holder.etSafetyPoint.setText(safety)
        }
    }

    override fun getItemCount(): Int = steps.size
}

/* ============================================================
 *  STANDARDIZED FACULTY ID HELPER
 * ============================================================ */

object AuthHelper {
    private const val PREFS_NAME = "MyAppPref"

    fun isLoggedIn(context: Context): Boolean {
        return getSharedPrefs(context).getBoolean("isLoggedIn", false)
    }

    fun getCurrentFacultyId(context: Context): Int {
        val prefs = getSharedPrefs(context)

        Log.d("AuthHelper", "=== Getting faculty ID ===")

        // Check login state first
        if (!isLoggedIn(context)) {
            Log.w("AuthHelper", "User not logged in")
            return -1
        }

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
                Log.e("AuthHelper", "Error getting $key: ${e.message}")
                default
            }
        }

        // Priority order for database ID retrieval
        val keysToTry = listOf(
            "userId",           // Primary key from sn_login
            "user_id",          // Alternative key
            "KEY_USER_ID",      // Constant key
            "faculty_id",       // Database faculty_id (if stored as int)
            "facultyId"         // Employee number (last resort)
        )

        for (key in keysToTry) {
            val value = safeGetInt(key, -1)
            if (value > 0) {
                Log.d("AuthHelper", "✓ Using $key: $value")
                return value
            }
        }

        Log.e("AuthHelper", "✗ No valid faculty ID found in preferences")
        Log.d("AuthHelper", "Available keys: ${prefs.all.keys.joinToString(", ")}")

        return -1
    }

    fun getUserType(context: Context): String {
        val prefs = getSharedPrefs(context)
        return prefs.getString("userType", "") ?: ""
    }

    fun getUserName(context: Context): String {
        val prefs = getSharedPrefs(context)
        return prefs.getString("userName", "") ?: ""
    }

    private fun getSharedPrefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}

/* ============================================================
 *  DETAIL FRAGMENT
 * ============================================================ */

class SkillChecklistDetailFragment : Fragment() {

    companion object {
        private const val ARG_CHECKLIST_ID = "checklist_id"
        private const val TAG = "SkillChecklistDetail"

        fun newInstance(checklistId: Int): SkillChecklistDetailFragment {
            val f = SkillChecklistDetailFragment()
            f.arguments = Bundle().apply { putInt(ARG_CHECKLIST_ID, checklistId) }
            return f
        }

        private fun formatRelativeUpdatedAt(raw: String?): String {
            if (raw.isNullOrBlank()) return ""
            return try {
                val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                sdf.timeZone = TimeZone.getTimeZone("UTC")
                val date = sdf.parse(raw) ?: return ""
                val now = Date()
                val diff = now.time - date.time
                val days = abs(diff / (1000 * 60 * 60 * 24))

                when {
                    days <= 0 -> "Updated today"
                    days == 1L -> "Updated 1 day ago"
                    days < 7L -> "Updated $days days ago"
                    else -> {
                        val out = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
                        "Updated " + out.format(date)
                    }
                }
            } catch (e: ParseException) {
                ""
            }
        }

        private fun formatCreatedAt(raw: String?): String {
            if (raw.isNullOrBlank()) return ""
            return try {
                val inFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                inFmt.timeZone = TimeZone.getTimeZone("UTC")
                val date = inFmt.parse(raw) ?: return ""
                val outFmt = SimpleDateFormat("MMM dd, yyyy · hh:mm a", Locale.getDefault())
                outFmt.format(date)
            } catch (e: ParseException) {
                raw
            }
        }
    }

    private var checklistId: Int = 0
    private lateinit var requestQueue: RequestQueue

    // Header views
    private lateinit var txtTitle: TextView
    private lateinit var txtSummary: TextView
    private lateinit var txtUpdatedAt: TextView
    private lateinit var txtStatusChip: TextView
    private lateinit var txtCategoryChip: TextView
    private lateinit var txtAreaChip: TextView

    // Overview
    private lateinit var txtOverviewCategory: TextView
    private lateinit var txtOverviewArea: TextView
    private lateinit var txtOverviewCreated: TextView

    // Text sections
    private lateinit var txtBeforeSkill: TextView
    private lateinit var txtAfterSkill: TextView
    private lateinit var txtSafetyNotes: TextView

    // Steps
    private lateinit var rvSteps: RecyclerView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        checklistId = arguments?.getInt(ARG_CHECKLIST_ID) ?: 0
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.skill_checklist_detail, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Validate checklist ID
        if (checklistId <= 0) {
            Toast.makeText(requireContext(), "Missing checklist ID.", Toast.LENGTH_SHORT).show()
            requireActivity().onBackPressedDispatcher.onBackPressed()
            return
        }

        // Check authentication
        if (!AuthHelper.isLoggedIn(requireContext())) {
            Toast.makeText(
                requireContext(),
                "Session expired. Please log in again.",
                Toast.LENGTH_LONG
            ).show()
            requireActivity().finish()
            return
        }

        // Get faculty ID using standardized helper
        val facultyDbId = AuthHelper.getCurrentFacultyId(requireContext())
        if (facultyDbId == -1) {
            Toast.makeText(
                requireContext(),
                "Unable to verify user identity. Please log in again.",
                Toast.LENGTH_LONG
            ).show()
            requireActivity().finish()
            return
        }

        Log.d(TAG, "=== Debug Info ===")
        Log.d(TAG, "Checklist ID: $checklistId")
        Log.d(TAG, "Faculty DB ID: $facultyDbId")
        Log.d(TAG, "==================")

        requestQueue = Volley.newRequestQueue(requireContext())

        // Bind views
        bindViews(view)

        fetchChecklistDetail(facultyDbId)
    }

    private fun bindViews(view: View) {
        txtTitle = view.findViewById(R.id.txtChecklistTitle)
        txtSummary = view.findViewById(R.id.txtChecklistSummary)
        txtUpdatedAt = view.findViewById(R.id.txtChecklistUpdatedAt)

        txtStatusChip = view.findViewById(R.id.txtStatusChip)
        txtCategoryChip = view.findViewById(R.id.txtCategoryChip)
        txtAreaChip = view.findViewById(R.id.txtAreaChip)

        txtOverviewCategory = view.findViewById(R.id.txtOverviewCategory)
        txtOverviewArea = view.findViewById(R.id.txtOverviewArea)
        txtOverviewCreated = view.findViewById(R.id.txtOverviewCreated)

        txtBeforeSkill = view.findViewById(R.id.txtBeforeSkill)
        txtAfterSkill = view.findViewById(R.id.txtAfterSkill)
        txtSafetyNotes = view.findViewById(R.id.txtSafetyNotes)

        rvSteps = view.findViewById(R.id.rvSkillSteps)
        rvSteps.layoutManager = LinearLayoutManager(requireContext())
    }

    private fun fetchChecklistDetail(facultyDbId: Int) {
        // Build URL with faculty ID for ownership verification
        val url = "https://nursync.online/api/v1/skill_mastery_checklist/Skill_Mastery_Checklist.php" +
                "?action=view" +
                "&id=$checklistId" +
                "&faculty_id=$facultyDbId"

        Log.d(TAG, "Request URL (without sensitive data): ${url.split("&faculty_id")[0]}...")

        val request = StringRequest(
            Request.Method.GET,
            url,
            { response ->
                handleResponse(response)
            },
            { error ->
                handleError(error)
            }
        )

        requestQueue.add(request)
    }

    private fun handleResponse(response: String) {
        try {
            val start = response.indexOf('{')
            if (start == -1) {
                Toast.makeText(requireContext(), "Invalid server response", Toast.LENGTH_SHORT).show()
                Log.e(TAG, "Invalid response format")
                return
            }

            val json = JSONObject(response.substring(start))
            Log.d(TAG, "Response received: ${json.toString(2)}")

            // Check API success status
            if (!json.optBoolean("ok", false)) {
                val errorMsg = json.optString("error", "Failed to load checklist")
                Toast.makeText(requireContext(), errorMsg, Toast.LENGTH_SHORT).show()
                Log.e(TAG, "API error: $errorMsg")
                return
            }

            // Validate checklist exists
            if (!json.has("checklist") || json.isNull("checklist")) {
                Toast.makeText(requireContext(), "Checklist not found", Toast.LENGTH_SHORT).show()
                return
            }

            val checklist = json.getJSONObject("checklist")

            // Extract data
            val title = checklist.optString("title", "")
            val summary = checklist.optString("summary", "")
            val category = checklist.optString("category", "")
            val area = checklist.optString("skill_area", "")
            val created = checklist.optString("created_at", "")
            val updated = checklist.optString("updated_at", "")
            val status = checklist.optString("status", "")
            val pre = checklist.optString("pre_procedure", "")
            val post = checklist.optString("post_procedure", "")
            val safety = checklist.optString("safety_notes", "")

            // Bind UI
            bindHeader(title, summary, status, category, area, updated)
            bindOverview(category, area, created)
            bindSections(pre, post, safety)

            // Bind steps
            bindSteps(json)

        } catch (e: JSONException) {
            Toast.makeText(requireContext(), "Error parsing server data", Toast.LENGTH_SHORT).show()
            Log.e(TAG, "JSON parse error", e)
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "Unexpected error: ${e.message}", Toast.LENGTH_SHORT).show()
            Log.e(TAG, "Unexpected error", e)
        }
    }

    private fun bindHeader(
        title: String,
        summary: String,
        status: String,
        category: String,
        area: String,
        updatedAt: String?
    ) {
        txtTitle.text = title
        txtSummary.text = if (summary.isBlank()) "No summary provided" else summary
        txtUpdatedAt.text = formatRelativeUpdatedAt(updatedAt)

        // Status chip
        txtStatusChip.text = when (status.lowercase(Locale.getDefault())) {
            "published" -> {
                txtStatusChip.setBackgroundResource(R.drawable.bg_icon_green)
                "Published"
            }
            "draft" -> {
                txtStatusChip.setBackgroundResource(R.drawable.bg_icon_soft)
                "Draft"
            }
            "archived" -> {
                txtStatusChip.setBackgroundResource(R.drawable.bg_icon_soft)
                "Archived"
            }
            else -> {
                txtStatusChip.setBackgroundResource(R.drawable.bg_icon_soft)
                status.ifBlank { "Unknown" }
            }
        }

        // Category chip
        if (category.isBlank()) {
            txtCategoryChip.visibility = View.GONE
        } else {
            txtCategoryChip.visibility = View.VISIBLE
            txtCategoryChip.text = category
        }

        // Area chip
        if (area.isBlank()) {
            txtAreaChip.visibility = View.GONE
        } else {
            txtAreaChip.visibility = View.VISIBLE
            txtAreaChip.text = area
        }
    }

    private fun bindOverview(category: String, area: String, created: String?) {
        txtOverviewCategory.text = if (category.isBlank()) "Category: —" else "Category: $category"
        txtOverviewArea.text = if (area.isBlank()) "Area: —" else "Area: $area"
        txtOverviewCreated.text = if (created.isNullOrBlank()) "Created: —" else "Created: ${formatCreatedAt(created)}"
    }

    private fun bindSections(pre: String, post: String, safety: String) {
        txtBeforeSkill.text = if (pre.isBlank()) "No pre-procedure notes." else pre
        txtAfterSkill.text = if (post.isBlank()) "No post-procedure notes." else post
        txtSafetyNotes.text = if (safety.isBlank()) "No specific safety notes." else safety
    }

    private fun bindSteps(json: JSONObject) {
        val stepsArr = json.optJSONArray("steps")
        val steps = mutableListOf<SnSkillStep>()

        if (stepsArr != null) {
            for (i in 0 until stepsArr.length()) {
                val stepObj = stepsArr.getJSONObject(i)
                steps.add(
                    SnSkillStep(
                        stepNo = stepObj.optInt("step_no", i + 1),
                        action = stepObj.optString("action", "Step ${i + 1}"),
                        rationale = stepObj.optString("rationale", null),
                        safetyPoint = stepObj.optString("safety_point", null)
                    )
                )
            }
        } else {
            // If no steps array, show a single placeholder
            steps.add(SnSkillStep(1, "No steps defined for this checklist", null, null))
        }

        rvSteps.adapter = SnSkillStepsAdapter(steps)
    }

    private fun handleError(error: com.android.volley.VolleyError) {
        Log.e(TAG, "Volley error", error)

        val errorMsg = when {
            error.networkResponse != null -> {
                when (error.networkResponse.statusCode) {
                    401 -> "Access denied. Please log in again."
                    403 -> "You don't have permission to view this checklist."
                    404 -> "Checklist not found."
                    500 -> "Server error. Please try again later."
                    else -> "Server error (${error.networkResponse.statusCode})"
                }
            }
            error.message?.contains("NoConnectionError") == true -> "No internet connection."
            error.message?.contains("TimeoutError") == true -> "Request timed out. Please try again."
            else -> "Network error: ${error.message?.take(50)}"
        }

        Toast.makeText(requireContext(), errorMsg, Toast.LENGTH_LONG).show()

        // If unauthorized, go back
        if (error.networkResponse?.statusCode in listOf(401, 403)) {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        if (::requestQueue.isInitialized) {
            requestQueue.cancelAll { true }
        }
    }
}