package com.example.nursync.student.assessment

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.android.volley.Request
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import com.example.nursync.R
import org.json.JSONException
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

class AssessmentGuideDetailFragment : Fragment() {

    companion object {
        private const val ARG_GUIDE_ID = "guide_id"
        private const val ARG_TITLE = "guide_title"
        private const val ARG_SUMMARY = "guide_summary"
        private const val ARG_STATUS = "guide_status"
        private const val ARG_UPDATED_AT = "guide_updated_at"

        // Same base URL family as list/create/update
        private const val ASS_GUIDES_URL = "https://nursync.online/api/v1/assessments/CI_assessment_guides.php"

        fun newInstance(
            id: Int,
            title: String,
            summary: String,
            status: String,
            updatedAt: String
        ): AssessmentGuideDetailFragment {
            val f = AssessmentGuideDetailFragment()
            f.arguments = Bundle().apply {
                putInt(ARG_GUIDE_ID, id)
                putString(ARG_TITLE, title)
                putString(ARG_SUMMARY, summary)
                putString(ARG_STATUS, status)
                putString(ARG_UPDATED_AT, updatedAt)
            }
            return f
        }

        // Alternative: newInstance with just ID
        fun newInstance(id: Int): AssessmentGuideDetailFragment {
            val f = AssessmentGuideDetailFragment()
            f.arguments = Bundle().apply {
                putInt(ARG_GUIDE_ID, id)
            }
            return f
        }
    }

    private var guideId: Int = -1
    private var initialTitle: String = ""
    private var initialSummary: String = ""
    private var initialStatus: String = ""
    private var initialUpdatedAt: String = ""

    // State - Consistent with other fragments
    private var facultyDbId: Int = -1  // Numeric database ID from login.php

    private lateinit var tvTitle: TextView
    private lateinit var tvSummary: TextView
    private lateinit var tvStatusChip: TextView
    private lateinit var tvUpdatedChip: TextView
    private lateinit var tvRubricBody: TextView
    private lateinit var tvDocumentationBody: TextView
    private lateinit var tvTipsBody: TextView
    private lateinit var tvMistakesBody: TextView
    private lateinit var btnBack: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            guideId = it.getInt(ARG_GUIDE_ID, -1)
            initialTitle = it.getString(ARG_TITLE, "")
            initialSummary = it.getString(ARG_SUMMARY, "")
            initialStatus = it.getString(ARG_STATUS, "published")
            initialUpdatedAt = it.getString(ARG_UPDATED_AT, "")
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.sn_assessment_guide_detail, container, false)

        // Get faculty ID using the same method as other fragments
        facultyDbId = getCurrentFacultyId(requireContext())

        if (facultyDbId == -1) {
            Toast.makeText(
                requireContext(),
                "Error: No user session found. Please log in again.",
                Toast.LENGTH_LONG
            ).show()
            parentFragmentManager.popBackStack()
            return view
        }

        Log.d("ASSESS_DETAIL", "=== DEBUG INFO ===")
        Log.d("ASSESS_DETAIL", "Guide ID: $guideId")
        Log.d("ASSESS_DETAIL", "Faculty DB ID: $facultyDbId")
        Log.d("ASSESS_DETAIL", "==================")

        tvTitle = view.findViewById(R.id.tvTitle)
        tvSummary = view.findViewById(R.id.tvSummary)
        tvStatusChip = view.findViewById(R.id.tvStatusChip)
        tvUpdatedChip = view.findViewById(R.id.tvUpdatedChip)
        tvRubricBody = view.findViewById(R.id.tvRubricBody)
        tvDocumentationBody = view.findViewById(R.id.tvDocumentationBody)
        tvTipsBody = view.findViewById(R.id.tvTipsBody)
        tvMistakesBody = view.findViewById(R.id.tvMistakesBody)
        btnBack = view.findViewById(R.id.btnBackToGuides)

        // Initial header content (for snappy feel)
        tvTitle.text = initialTitle.ifBlank { "Assessment guide" }
        tvSummary.text = initialSummary
        tvStatusChip.text = if (initialStatus == "published") {
            "Published guide"
        } else {
            initialStatus.replaceFirstChar { it.uppercase() } + " guide"
        }
        tvUpdatedChip.text = buildUpdatedChipText(initialUpdatedAt)

        btnBack.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        if (guideId != -1) {
            fetchDetails(guideId)
        } else {
            Toast.makeText(requireContext(), "Invalid guide id", Toast.LENGTH_SHORT).show()
        }

        return view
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
                Log.e("ASSESS_DETAIL", "Error getting $key: ${e.message}")
                default
            }
        }

        Log.d("ASSESS_DETAIL", "=== Getting faculty ID ===")

        // First priority: userId (database ID - e.g., 63)
        val userId = safeGetInt("userId", -1)
        if (userId > 0) {
            Log.d("ASSESS_DETAIL", "✓ Using userId: $userId")
            return userId
        }

        val user_id = safeGetInt("user_id", -1)
        if (user_id > 0) {
            Log.d("ASSESS_DETAIL", "✓ Using user_id: $user_id")
            return user_id
        }

        val keyUserId = safeGetInt("KEY_USER_ID", -1)
        if (keyUserId > 0) {
            Log.d("ASSESS_DETAIL", "✓ Using KEY_USER_ID: $keyUserId")
            return keyUserId
        }

        // Second priority: faculty_id
        val faculty_id = safeGetInt("faculty_id", -1)
        if (faculty_id > 0) {
            Log.d("ASSESS_DETAIL", "✓ Using faculty_id: $faculty_id")
            return faculty_id
        }

        // Last resort: facultyId (employee number - e.g., "252008")
        val facultyId = safeGetInt("facultyId", -1)
        if (facultyId > 0) {
            Log.d("ASSESS_DETAIL", "✓ Using facultyId (employee number): $facultyId")
            return facultyId
        }

        Log.e("ASSESS_DETAIL", "✗ No valid faculty ID found")
        return -1
    }

    private fun fetchDetails(id: Int) {
        val ctx = requireContext().applicationContext
        val queue = Volley.newRequestQueue(ctx)

        if (facultyDbId == -1) {
            Toast.makeText(requireContext(), "Faculty ID missing. Please log in again.", Toast.LENGTH_LONG).show()
            return
        }

        // Use numeric database ID for faculty_id parameter
        val url = "$ASS_GUIDES_URL?action=view&id=$id&faculty_id=$facultyDbId"
        Log.d("ASSESS_DETAIL", "Fetching from URL: $url")

        val req = JsonObjectRequest(
            Request.Method.GET,
            url,
            null,
            { response ->
                try {
                    Log.d("ASSESS_DETAIL", "Response: ${response.toString().take(500)}...")

                    // Check both "ok" and "status" fields
                    val ok = when {
                        response.has("ok") -> response.optBoolean("ok", false)
                        response.optString("status").equals("success", true) -> true
                        else -> false
                    }

                    if (!ok) {
                        val err = response.optString("error", response.optString("message", "Failed to load guide."))
                        Toast.makeText(requireContext(), err, Toast.LENGTH_SHORT).show()
                        return@JsonObjectRequest
                    }

                    // Get guide object from response
                    val guideObj = when {
                        response.has("guide") -> response.getJSONObject("guide")
                        response.has("data") && response.getJSONObject("data").has("guide") ->
                            response.getJSONObject("data").getJSONObject("guide")
                        else -> {
                            Toast.makeText(requireContext(), "No guide data found", Toast.LENGTH_SHORT).show()
                            return@JsonObjectRequest
                        }
                    }

                    val title = guideObj.optString("title", initialTitle)
                    val summary = guideObj.optString("summary", initialSummary)
                    val status = guideObj.optString("status", initialStatus)
                    val updatedAt = guideObj.optString("updated_at", initialUpdatedAt)

                    val rubric = guideObj.optString("content_rubric", "")
                    val documentation = guideObj.optString("content_documentation", "")
                    val tips = guideObj.optString("content_tips", "")
                    val mistakes = guideObj.optString("content_mistakes", "")

                    // Update UI
                    tvTitle.text = title
                    tvSummary.text = summary
                    tvStatusChip.text = if (status == "published") {
                        "Published guide"
                    } else {
                        status.replaceFirstChar { it.uppercase() } + " guide"
                    }
                    tvUpdatedChip.text = buildUpdatedChipText(updatedAt)

                    tvRubricBody.text =
                        if (rubric.isBlank()) "No rubric details provided yet." else rubric
                    tvDocumentationBody.text =
                        if (documentation.isBlank()) "No documentation notes yet." else documentation
                    tvTipsBody.text =
                        if (tips.isBlank()) "No tips added yet." else tips
                    tvMistakesBody.text =
                        if (mistakes.isBlank()) "No common mistakes recorded yet." else mistakes

                } catch (e: JSONException) {
                    e.printStackTrace()
                    Toast.makeText(requireContext(), "Parse error: ${e.message}", Toast.LENGTH_SHORT).show()
                    Log.e("ASSESS_DETAIL", "JSON parsing error: ${e.message}")
                }
            },
            { error ->
                error.printStackTrace()

                val errorMsg = error.localizedMessage ?: "Network error occurred"
                Toast.makeText(requireContext(), errorMsg, Toast.LENGTH_SHORT).show()
                Log.e("ASSESS_DETAIL", "Volley error: ${error.message}")

                // Try to get error response body
                if (error.networkResponse != null && error.networkResponse.data != null) {
                    val errorBody = String(error.networkResponse.data, Charsets.UTF_8)
                    Log.e("ASSESS_DETAIL", "Error body: $errorBody")
                }
            }
        )

        queue.add(req)
    }

    private fun buildUpdatedChipText(updatedAt: String): String {
        val rel = toRelativeTime(updatedAt)
        return if (rel != null) "Updated $rel" else "Updated at $updatedAt"
    }

    private fun toRelativeTime(serverDate: String): String? {
        if (serverDate.isBlank()) return null
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        sdf.timeZone = TimeZone.getTimeZone("UTC")

        return try {
            val date = sdf.parse(serverDate) ?: return null
            val now = Date()
            val diffMillis = now.time - date.time
            if (diffMillis <= 0) return "just now"

            val seconds = diffMillis / 1000
            val minutes = seconds / 60
            val hours = minutes / 60
            val days = hours / 24

            when {
                minutes < 1 -> "just now"
                minutes < 60 -> "$minutes minute${plural(minutes)} ago"
                hours < 24 -> "$hours hour${plural(hours)} ago"
                days < 7 -> "$days day${plural(days)} ago"
                days < 30 -> {
                    val weeks = days / 7
                    "$weeks week${plural(weeks)} ago"
                }
                else -> {
                    val months = days / 30
                    "$months month${plural(months)} ago"
                }
            }
        } catch (_: ParseException) {
            null
        }
    }

    private fun plural(value: Long): String = if (abs(value) == 1L) "" else "s"
}