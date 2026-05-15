package com.example.nursync.student.competency

import android.os.Bundle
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
import com.example.nursync.R
import org.json.JSONArray
import org.json.JSONObject

class SNcompetencyRequirementDetailFragment : Fragment() {

    companion object {
        private const val ARG_COMPETENCY_ID = "competency_id"

        fun newInstance(id: Int): SNcompetencyRequirementDetailFragment {
            val f = SNcompetencyRequirementDetailFragment()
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

        // headings + helper texts + right-side card are already static in XML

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
            val sdf = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
            sdf.timeZone = java.util.TimeZone.getTimeZone("Asia/Manila")
            val past = sdf.parse(dateString) ?: return "Updated recently"
            val now = java.util.Date()

            val diff = now.time - past.time

            val minutes = java.util.concurrent.TimeUnit.MILLISECONDS.toMinutes(diff)
            val hours = java.util.concurrent.TimeUnit.MILLISECONDS.toHours(diff)
            val days = java.util.concurrent.TimeUnit.MILLISECONDS.toDays(diff)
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
        val url = "$BASE_URL?id=$competencyId"

        val req = JsonObjectRequest(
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
                Toast.makeText(requireContext(), "Failed to load detail", Toast.LENGTH_SHORT)
                    .show()
            }
        )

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
            explanations = explanations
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

        // right-side "How this affects your future as a nurse" card is static
        // (all text defined in XML, no need to touch here)
    }
}
