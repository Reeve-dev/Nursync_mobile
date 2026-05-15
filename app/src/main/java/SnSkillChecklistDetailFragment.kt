package com.example.nursync.student.skills

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.toolbox.StringRequest
import com.android.volley.toolbox.Volley
import com.example.nursync.R
import org.json.JSONException
import org.json.JSONObject
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs
import org.json.JSONArray


/* ============================================================
 *  DATA MODELS
 * ============================================================ */

data class SnSkillStep(
    val stepNo: Int,
    val action: String,
    val rationale: String?,
    val safetyPoint: String?
)

/* ============================================================
 *  STEPS ADAPTER
 * ============================================================ */

class SnSkillStepsAdapter(
    private val items: List<SnSkillStep>
) : RecyclerView.Adapter<SnSkillStepsAdapter.StepViewHolder>() {

    inner class StepViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val txtStepNumber: TextView = view.findViewById(R.id.txtStepNumber)
        val txtStepTitle: TextView = view.findViewById(R.id.txtStepTitle)
        val txtStepRationaleLabel: TextView = view.findViewById(R.id.txtStepRationaleLabel)
        val txtStepRationale: TextView = view.findViewById(R.id.txtStepRationale)
        val layoutSafety: View = view.findViewById(R.id.layoutSafety)
        val txtSafetyPoint: TextView = view.findViewById(R.id.txtSafetyPoint)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StepViewHolder {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_sn_skill_step, parent, false)
        return StepViewHolder(v)
    }

    override fun onBindViewHolder(holder: StepViewHolder, position: Int) {
        val item = items[position]

        holder.txtStepNumber.text = item.stepNo.toString()
        holder.txtStepTitle.text = "Step ${item.stepNo}"

        if (item.rationale.isNullOrBlank()) {
            holder.txtStepRationaleLabel.visibility = View.GONE
            holder.txtStepRationale.visibility = View.GONE
        } else {
            // Show only one TextView with "Why: 123"
            holder.txtStepRationaleLabel.visibility = View.VISIBLE
            holder.txtStepRationale.visibility = View.GONE

            holder.txtStepRationaleLabel.text = "Why: ${item.rationale}"
        }




        if (item.safetyPoint.isNullOrBlank()) {
            holder.layoutSafety.visibility = View.GONE
        } else {
            holder.layoutSafety.visibility = View.VISIBLE
            holder.txtSafetyPoint.text = item.safetyPoint
        }
    }

    override fun getItemCount(): Int = items.size
}

/* ============================================================
 *  DETAIL FRAGMENT
 * ============================================================ */

class SnSkillChecklistDetailFragment : Fragment() {

    companion object {
        private const val ARG_CHECKLIST_ID = "checklist_id"

        fun newInstance(checklistId: Int): SnSkillChecklistDetailFragment {
            val f = SnSkillChecklistDetailFragment()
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

    // header views
    private lateinit var txtTitle: TextView
    private lateinit var txtSummary: TextView
    private lateinit var txtUpdatedAt: TextView
    private lateinit var chipStatus: com.google.android.material.chip.Chip
    private lateinit var chipCategory: com.google.android.material.chip.Chip
    private lateinit var chipArea: com.google.android.material.chip.Chip

    // overview
    private lateinit var txtOverviewCategory: TextView
    private lateinit var txtOverviewArea: TextView
    private lateinit var txtOverviewCreated: TextView

    // text sections
    private lateinit var txtBeforeSkill: TextView
    private lateinit var txtAfterSkill: TextView
    private lateinit var txtSafetyNotes: TextView

    // steps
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
        return inflater.inflate(R.layout.sn_skill_checklist_detail, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        if (checklistId <= 0) {
            Toast.makeText(requireContext(), "Missing checklist id.", Toast.LENGTH_SHORT).show()
            requireActivity().onBackPressedDispatcher.onBackPressed()
            return
        }

        requestQueue = Volley.newRequestQueue(requireContext())

        // bind views
        txtTitle = view.findViewById(R.id.txtChecklistTitle)
        txtSummary = view.findViewById(R.id.txtChecklistSummary)
        txtUpdatedAt = view.findViewById(R.id.txtChecklistUpdatedAt)
        chipStatus = view.findViewById(R.id.chipStatus)
        chipCategory = view.findViewById(R.id.chipCategory)
        chipArea = view.findViewById(R.id.chipArea)

        txtOverviewCategory = view.findViewById(R.id.txtOverviewCategory)
        txtOverviewArea = view.findViewById(R.id.txtOverviewArea)
        txtOverviewCreated = view.findViewById(R.id.txtOverviewCreated)

        txtBeforeSkill = view.findViewById(R.id.txtBeforeSkill)
        txtAfterSkill = view.findViewById(R.id.txtAfterSkill)
        txtSafetyNotes = view.findViewById(R.id.txtSafetyNotes)

        rvSteps = view.findViewById(R.id.rvSkillSteps)
        rvSteps.layoutManager = LinearLayoutManager(requireContext())

        fetchChecklistDetail()
    }

    private fun fetchChecklistDetail() {
        val url =
            "https://nursync.online/api/v1/skill_mastery_checklist/skill_checklist.php?id=$checklistId"
        Log.d("SN_SKILL_DETAIL", "Requesting: $url")

        val request = StringRequest(
            Request.Method.GET,
            url,
            { response ->
                try {
                    // In case there is BOM or stray HTML before JSON
                    val start = response.indexOf('{')
                    if (start == -1) {
                        Toast.makeText(requireContext(), "Invalid response", Toast.LENGTH_SHORT).show()
                        return@StringRequest
                    }

                    val json = JSONObject(response.substring(start))
                    Log.d("SN_SKILL_DETAIL", "Response JSON: $json")

                    if (!json.optBoolean("success", false)) {
                        Toast.makeText(
                            requireContext(),
                            json.optString("message", "Failed to load checklist."),
                            Toast.LENGTH_SHORT
                        ).show()
                        return@StringRequest
                    }

                    if (!json.has("data") || json.isNull("data")) {
                        Toast.makeText(requireContext(), "No data returned.", Toast.LENGTH_SHORT).show()
                        return@StringRequest
                    }

                    // ✅ data is now an OBJECT { "checklist": {..}, "steps": [..] }
                    val data = json.getJSONObject("data")

                    if (!data.has("checklist") || data.isNull("checklist")) {
                        Toast.makeText(requireContext(), "Checklist not found.", Toast.LENGTH_SHORT).show()
                        return@StringRequest
                    }

                    val checklist = data.getJSONObject("checklist")

                    val title = checklist.optString("title", "")
                    val summary = checklist.optString("summary", "")
                    val status = checklist.optString("status", "")
                    val category = checklist.optString("category", "")
                    val area = checklist.optString("skill_area", "")
                    val created = checklist.optString("created_at", "")
                    val updated = checklist.optString("updated_at", "")

                    val pre = checklist.optString("pre_procedure", "")
                    val post = checklist.optString("post_procedure", "")
                    val safety = checklist.optString("safety_notes", "")

                    // Bind header + sections
                    bindHeader(title, summary, status, category, area, updated)
                    bindOverview(category, area, created)
                    bindSections(pre, post, safety)

                    // ✅ Parse steps array
                    val steps = mutableListOf<SnSkillStep>()
                    if (data.has("steps") && !data.isNull("steps")) {
                        val arr = data.getJSONArray("steps")
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            steps.add(
                                SnSkillStep(
                                    stepNo = o.optInt("step_no", i + 1),
                                    action = o.optString("action", ""),
                                    rationale = o.optString("rationale", null),
                                    safetyPoint = o.optString("safety_point", null)
                                )
                            )
                        }
                    }

                    rvSteps.adapter = SnSkillStepsAdapter(steps)

                } catch (e: JSONException) {
                    Toast.makeText(requireContext(), "Parse error", Toast.LENGTH_SHORT).show()
                    Log.e("SN_SKILL_DETAIL", "JSON parse error", e)
                }
            },
            { error ->
                Toast.makeText(
                    requireContext(),
                    "Network error: ${error.message}",
                    Toast.LENGTH_SHORT
                ).show()
                Log.e("SN_SKILL_DETAIL", "Volley error", error)
            }
        )

        requestQueue.add(request)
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
        txtSummary.text = if (summary.isBlank()) "Short Summary" else summary
        txtUpdatedAt.text = formatRelativeUpdatedAt(updatedAt)

        // status chip
        chipStatus.text = if (status.equals("published", true)) "Published" else status

        // category chip
        if (category.isBlank()) {
            chipCategory.visibility = View.GONE
        } else {
            chipCategory.visibility = View.VISIBLE
            chipCategory.text = category
        }

        // area chip
        if (area.isBlank()) {
            chipArea.visibility = View.GONE
        } else {
            chipArea.visibility = View.VISIBLE
            chipArea.text = area
        }
    }

    private fun bindOverview(category: String, area: String, created: String?) {
        txtOverviewCategory.text = if (category.isBlank()) "—" else category
        txtOverviewArea.text = if (area.isBlank()) "—" else area
        txtOverviewCreated.text = if (created.isNullOrBlank()) "—" else formatCreatedAt(created)
    }

    private fun bindSections(pre: String, post: String, safety: String) {
        txtBeforeSkill.text = if (pre.isBlank()) "No notes for this section." else pre
        txtAfterSkill.text = if (post.isBlank()) "No notes for this section." else post
        txtSafetyNotes.text = if (safety.isBlank()) "No specific safety notes listed." else safety
    }

    override fun onDestroyView() {
        super.onDestroyView()
        if (::requestQueue.isInitialized) {
            requestQueue.cancelAll { true }
        }
    }
}
