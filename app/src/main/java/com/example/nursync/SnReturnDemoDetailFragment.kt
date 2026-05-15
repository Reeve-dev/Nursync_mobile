package com.example.nursync

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.android.volley.Request
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import com.google.android.material.card.MaterialCardView
import org.json.JSONArray
import org.json.JSONObject

class SnReturnDemoDetailFragment : Fragment() {

    private lateinit var tvDetailTitle: TextView
    private lateinit var tvDetailDescription: TextView
    private lateinit var tvDetailWard: TextView
    private lateinit var tvDetailTotalSteps: TextView
    private lateinit var tvDetailHazards: TextView
    private lateinit var rvSteps: RecyclerView

    private lateinit var stepsAdapter: ReturnDemoStepAdapter
    private val steps = mutableListOf<ReturnDemoStep>()

    private var skillId: Int = 0
    private var skillTitle: String? = null

    companion object {
        private const val ARG_ID = "arg_skill_id"
        private const val ARG_TITLE = "arg_skill_title"

        // Same base as list fragment
        private const val BASE_URL =
            "https://nursync.online/api/v1/returndemo/returndemo_skills.php"

        fun newInstance(id: Int, title: String): SnReturnDemoDetailFragment {
            val frag = SnReturnDemoDetailFragment()
            frag.arguments = Bundle().apply {
                putInt(ARG_ID, id)
                putString(ARG_TITLE, title)
            }
            return frag
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            skillId = it.getInt(ARG_ID)
            skillTitle = it.getString(ARG_TITLE)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.sn_return_demo_detail, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        tvDetailTitle = view.findViewById(R.id.tvDetailTitle)
        tvDetailDescription = view.findViewById(R.id.tvDetailDescription)
        tvDetailWard = view.findViewById(R.id.tvDetailWard)
        tvDetailTotalSteps = view.findViewById(R.id.tvDetailTotalSteps)
        tvDetailHazards = view.findViewById(R.id.tvDetailHazards)
        rvSteps = view.findViewById(R.id.rvReturnDemoSteps)

        rvSteps.layoutManager = LinearLayoutManager(requireContext())
        stepsAdapter = ReturnDemoStepAdapter(steps) { step ->
            openStepVideo(step)
        }
        rvSteps.adapter = stepsAdapter

        // Show title early while loading
        tvDetailTitle.text = skillTitle ?: "Return Demo"

        loadDetail()
    }

    private fun loadDetail() {
        if (skillId <= 0) {
            Toast.makeText(requireContext(), "Invalid skill ID", Toast.LENGTH_SHORT).show()
            return
        }

        val url = "$BASE_URL?action=show&id=$skillId"
        val queue = Volley.newRequestQueue(requireContext())

        val req = JsonObjectRequest(
            Request.Method.GET,
            url,
            null,
            { res ->
                if (!res.optBoolean("success", false)) {
                    Toast.makeText(requireContext(), "Failed to load details", Toast.LENGTH_SHORT).show()
                    return@JsonObjectRequest
                }

                val data = res.optJSONObject("data") ?: return@JsonObjectRequest
                val skill = data.optJSONObject("skill") ?: JSONObject()
                val stepsArr = data.optJSONArray("steps") ?: JSONArray()

                bindSkill(skill)
                bindSteps(stepsArr)
            },
            { err ->
                err.printStackTrace()
                Toast.makeText(requireContext(), "Error: ${err.message}", Toast.LENGTH_SHORT).show()
            }
        )

        queue.add(req)
    }

    private fun bindSkill(skill: JSONObject) {
        tvDetailTitle.text =
            skill.optString("title", skillTitle ?: "Return Demo Procedure")

        tvDetailDescription.text =
            skill.optString("description", "")

        tvDetailWard.text =
            skill.optString("clinical_wards", "Ward not set")

        val totalSteps = skill.optInt("steps_count", steps.size)
        tvDetailTotalSteps.text = "$totalSteps steps"

        val hazards = skill.optString("hazards_text", "")
        if (hazards.isNotBlank()) {
            tvDetailHazards.visibility = View.VISIBLE
            tvDetailHazards.text = hazards
        } else {
            tvDetailHazards.visibility = View.GONE
        }
    }

    private fun bindSteps(arr: JSONArray) {
        steps.clear()

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue

            val step = ReturnDemoStep(
                id = obj.optInt("id"),
                stepNo = obj.optInt("step_no"),
                title = obj.optString("title"),
                body = obj.optString("body"),
                rationale = obj.optString("rationale"),
                caution = obj.optString("caution"),
                durationSeconds = obj.optInt("duration_seconds"),
                videoUrl = obj.optString("video_url", null),
                videoPath = obj.optString("video_path", null)
            )
            steps.add(step)
        }

        // Also update header total steps if backend didn’t send steps_count
        if (steps.isNotEmpty()) {
            tvDetailTotalSteps.text = "${steps.size} steps"
        }

        stepsAdapter.notifyDataSetChanged()
    }

    private fun openStepVideo(step: ReturnDemoStep) {
        val raw = when {
            !step.videoUrl.isNullOrBlank() -> step.videoUrl
            !step.videoPath.isNullOrBlank() -> step.videoPath
            else -> null
        }

        if (raw.isNullOrBlank()) {
            Toast.makeText(requireContext(), "No video for this step.", Toast.LENGTH_SHORT).show()
            return
        }

        // If it's a relative path (e.g. "/storage/…"), prefix with your base domain
        val full = if (raw.startsWith("http", ignoreCase = true)) {
            raw
        } else {
            // adjust if your real domain is nursync.online in production
            "https://nursync.online$raw"
        }

        val uri = Uri.parse(full)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "video/*")
        }

        if (intent.resolveActivity(requireContext().packageManager) != null) {
            startActivity(intent)
        } else {
            // Fallback: try without forcing video/*
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        }
    }
}

/* ---------- STEP DATA MODEL & ADAPTER ---------- */

data class ReturnDemoStep(
    val id: Int,
    val stepNo: Int,
    val title: String?,
    val body: String?,
    val rationale: String?,
    val caution: String?,
    val durationSeconds: Int,
    val videoUrl: String?,
    val videoPath: String?
)

class ReturnDemoStepAdapter(
    private val items: List<ReturnDemoStep>,
    private val onClick: (ReturnDemoStep) -> Unit
) : RecyclerView.Adapter<ReturnDemoStepAdapter.StepVH>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StepVH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_return_demo_step, parent, false)
        return StepVH(v)
    }

    override fun onBindViewHolder(holder: StepVH, position: Int) {
        holder.bind(items[position], onClick)
    }

    override fun getItemCount(): Int = items.size

    class StepVH(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val card: MaterialCardView = itemView as MaterialCardView
        private val tvStepNo: TextView = itemView.findViewById(R.id.tvStepNo)
        private val tvStepTitle: TextView = itemView.findViewById(R.id.tvStepTitle)
        private val tvStepBody: TextView = itemView.findViewById(R.id.tvStepBody)
        private val tvStepRationale: TextView = itemView.findViewById(R.id.tvStepRationale)
        private val tvStepCaution: TextView = itemView.findViewById(R.id.tvStepCaution)
        private val tvStepVideoHint: TextView = itemView.findViewById(R.id.tvStepVideoHint)

        fun bind(step: ReturnDemoStep, onClick: (ReturnDemoStep) -> Unit) {
            tvStepNo.text = step.stepNo.toString()
            tvStepTitle.text = step.title ?: ""
            tvStepBody.text = step.body ?: ""
            tvStepRationale.text =
                if (!step.rationale.isNullOrBlank()) "Rationale: ${step.rationale}" else ""
            tvStepCaution.text =
                if (!step.caution.isNullOrBlank()) "Caution: ${step.caution}" else ""

            val hasVideo = !step.videoUrl.isNullOrBlank() || !step.videoPath.isNullOrBlank()
            tvStepVideoHint.visibility = if (hasVideo) View.VISIBLE else View.GONE

            if (hasVideo) {
                card.isClickable = true
                card.setOnClickListener { onClick(step) }
            } else {
                card.setOnClickListener(null)
            }
        }
    }
}
