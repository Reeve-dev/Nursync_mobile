package com.example.nursync.student.assessment

import android.os.Bundle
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

class SNassessmentGuideDetailFragment : Fragment() {

    companion object {
        private const val ARG_GUIDE_ID = "guide_id"
        private const val ARG_TITLE = "guide_title"
        private const val ARG_SUMMARY = "guide_summary"
        private const val ARG_STATUS = "guide_status"
        private const val ARG_UPDATED_AT = "guide_updated_at"

        // Same base URL as list; update to your real domain/path
        private const val ASS_GUIDES_URL =
            "https://nursync.online/api/v1/assessments/ass_guides.php"

        fun newInstance(
            id: Int,
            title: String,
            summary: String,
            status: String,
            updatedAt: String
        ): SNassessmentGuideDetailFragment {
            val f = SNassessmentGuideDetailFragment()
            f.arguments = Bundle().apply {
                putInt(ARG_GUIDE_ID, id)
                putString(ARG_TITLE, title)
                putString(ARG_SUMMARY, summary)
                putString(ARG_STATUS, status)
                putString(ARG_UPDATED_AT, updatedAt)
            }
            return f
        }
    }

    private var guideId: Int = -1
    private var initialTitle: String = ""
    private var initialSummary: String = ""
    private var initialStatus: String = ""
    private var initialUpdatedAt: String = ""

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

        tvTitle = view.findViewById(R.id.tvTitle)
        tvSummary = view.findViewById(R.id.tvSummary)
        tvStatusChip = view.findViewById(R.id.tvStatusChip)
        tvUpdatedChip = view.findViewById(R.id.tvUpdatedChip)
        tvRubricBody = view.findViewById(R.id.tvRubricBody)
        tvDocumentationBody = view.findViewById(R.id.tvDocumentationBody)
        tvTipsBody = view.findViewById(R.id.tvTipsBody)
        tvMistakesBody = view.findViewById(R.id.tvMistakesBody)
        btnBack = view.findViewById(R.id.btnBackToGuides)

        // Show initial info immediately for snappy feel
        tvTitle.text = initialTitle.ifBlank { "Assessment guide" }
        tvSummary.text = initialSummary
        tvStatusChip.text = if (initialStatus == "published") "Published guide"
        else initialStatus.replaceFirstChar { it.uppercase() } + " guide"
        tvUpdatedChip.text = buildUpdatedChipText(initialUpdatedAt)

        btnBack.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        // Load full content from API
        if (guideId != -1) {
            fetchDetails(guideId)
        } else {
            Toast.makeText(requireContext(), "Invalid guide id", Toast.LENGTH_SHORT).show()
        }

        return view
    }

    private fun fetchDetails(id: Int) {
        val ctx = requireContext().applicationContext
        val queue = Volley.newRequestQueue(ctx)

        val url = "$ASS_GUIDES_URL?id=$id"

        val req = JsonObjectRequest(
            Request.Method.GET,
            url,
            null,
            { response ->
                try {
                    val success = response.optBoolean("success", false)
                    if (!success) {
                        Toast.makeText(requireContext(), "Failed to load guide.", Toast.LENGTH_SHORT).show()
                        return@JsonObjectRequest
                    }

                    val obj = response.getJSONObject("data")

                    val title = obj.optString("title", initialTitle)
                    val summary = obj.optString("summary", initialSummary)
                    val status = obj.optString("status", initialStatus)
                    val updatedAt = obj.optString("updated_at", initialUpdatedAt)

                    val rubric = obj.optString("content_rubric", "")
                    val documentation = obj.optString("content_documentation", "")
                    val tips = obj.optString("content_tips", "")
                    val mistakes = obj.optString("content_mistakes", "")

                    tvTitle.text = title
                    tvSummary.text = summary
                    tvStatusChip.text = if (status == "published") "Published guide"
                    else status.replaceFirstChar { it.uppercase() } + " guide"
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
                    Toast.makeText(requireContext(), "Parse error.", Toast.LENGTH_SHORT).show()
                }
            },
            { error ->
                error.printStackTrace()
                Toast.makeText(
                    requireContext(),
                    "Network error: ${error.localizedMessage ?: "Unknown"}",
                    Toast.LENGTH_SHORT
                ).show()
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
        sdf.timeZone = TimeZone.getTimeZone("UTC") // adjust if needed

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
