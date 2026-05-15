package com.example.nursync.emergency

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.core.view.isGone
import androidx.fragment.app.Fragment
import com.android.volley.Request
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import com.example.nursync.R
import com.google.android.flexbox.FlexboxLayout
import com.google.android.material.button.MaterialButton
import org.json.JSONArray
import org.json.JSONObject





class SnEmergencyProtocolDetailFragment : Fragment() {

    private var protocolId: Int = 0


    private lateinit var tvTitle: TextView
    private lateinit var tvSummary: TextView
    private lateinit var tvCategoryChip: TextView
    private lateinit var tvWardChip: TextView
    private lateinit var tvSeverityChip: TextView
    private lateinit var tvStatusChip: TextView
    private lateinit var tvViews: TextView
    private lateinit var tvUpdated: TextView
    private lateinit var tvOverview: TextView
    private lateinit var tagsLayout: FlexboxLayout
    private lateinit var stepsLayout: LinearLayout

    private val baseUrl = "https://nursync.online/api/v1/emergency/protocol_view.php"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        protocolId = arguments?.getInt(ARG_ID) ?: 0
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.sn_emergency_protocol_detail, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        tvTitle        = view.findViewById(R.id.tvEpTitle)
        tvSummary      = view.findViewById(R.id.tvEpSummary)
        tvCategoryChip = view.findViewById(R.id.tvEpCategoryChip)
        tvWardChip     = view.findViewById(R.id.tvEpWardChip)
        tvSeverityChip = view.findViewById(R.id.tvEpSeverityChip)
        tvStatusChip   = view.findViewById(R.id.tvEpStatusChip)
        tvViews        = view.findViewById(R.id.tvEpViews)
        tvUpdated      = view.findViewById(R.id.tvEpUpdated)
        tvOverview     = view.findViewById(R.id.tvEpOverview)
        tagsLayout     = view.findViewById(R.id.layoutEpTags)
        stepsLayout    = view.findViewById(R.id.layoutEpSteps)


        if (protocolId > 0) {
            loadDetails(protocolId)
        } else {
            Toast.makeText(requireContext(), "Protocol not found", Toast.LENGTH_SHORT).show()
        }
    }

    private fun loadDetails(id: Int) {
        val url = "$baseUrl?id=$id"

        val req = JsonObjectRequest(
            Request.Method.GET, url, null,
            { res ->
                if (!res.optString("status").equals("success", true)) {
                    Toast.makeText(requireContext(),
                        res.optString("message", "Failed to load protocol"),
                        Toast.LENGTH_LONG
                    ).show()
                    return@JsonObjectRequest
                }

                val data = res.optJSONObject("data") ?: JSONObject()
                val p    = data.optJSONObject("protocol") ?: JSONObject()
                val stepsArr = data.optJSONArray("steps") ?: JSONArray()
                val tagsArr  = data.optJSONArray("tags") ?: JSONArray()

                bindProtocol(p)
                bindTags(tagsArr)
                bindSteps(stepsArr)
            },
            { err ->
                Toast.makeText(requireContext(),
                    "Error loading protocol: ${err.message}", Toast.LENGTH_LONG
                ).show()
            }
        )

        Volley.newRequestQueue(requireContext()).add(req)
    }

    private fun bindProtocol(p: JSONObject) {
        tvTitle.text   = p.optString("title")
        tvSummary.text = p.optString("summary")

        val category = p.optString("category")
        val ward     = p.optString("ward")
        val severity = p.optString("severity")
        val status   = p.optString("status")
        val views    = p.optInt("view_count", 0)
        val updated  = p.optString("updated_at")

        tvCategoryChip.text = if (category.isNotBlank()) category else "Uncategorized"
        tvWardChip.text     = if (ward.isNotBlank()) ward else "Any ward"
        tvSeverityChip.text = severity.ifBlank { "Unspecified" }
        tvStatusChip.text   = status.ifBlank { "Draft" }

        tvViews.text = "$views views"
        tvUpdated.text = if (updated.isNotBlank()) "Updated $updated" else "Updated recently"

        // Use description as overview text for now
        val overview = p.optString("description")
        tvOverview.text = overview.ifBlank { "No overview provided." }
    }

    private fun bindTags(arr: JSONArray) {
        tagsLayout.removeAllViews()

        if (arr.length() == 0) {
            tagsLayout.isGone = true
            return
        }

        tagsLayout.isGone = false
        val inflater = LayoutInflater.from(requireContext())

        for (i in 0 until arr.length()) {
            val t = arr.optJSONObject(i) ?: continue
            val name = t.optString("name")
            if (name.isBlank()) continue

            // Simple pill TextView
            val chip = TextView(requireContext()).apply {
                text = name
                textSize = 12f
                setTextColor(0xFF0F172A.toInt())
                setPadding(dp(12), dp(6), dp(12), dp(6))
                background = resources.getDrawable(R.drawable.bg_ep_chip_neutral, null)

                val lp = FlexboxLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                lp.setMargins(0, 0, dp(8), dp(6))
                layoutParams = lp
            }

            tagsLayout.addView(chip)
        }
    }
    private fun renderTags(tagList: List<String>) {
        val container = view?.findViewById<FlexboxLayout>(R.id.layoutEpTags) ?: return
        container.removeAllViews()

        val inflater = LayoutInflater.from(requireContext())

        for (tag in tagList) {
            val chip = inflater.inflate(R.layout.ep_tag_item, container, false)

            val tvName = chip.findViewById<TextView>(R.id.tvTagName)
            val ivIcon = chip.findViewById<ImageView>(R.id.ivTagIcon)

            tvName.text = tag
            ivIcon.setImageResource(R.drawable.ic_layers)  // always layers icon

            container.addView(chip)
        }
    }

    private fun bindSteps(arr: JSONArray) {
        stepsLayout.removeAllViews()
        val inflater = LayoutInflater.from(requireContext())

        for (i in 0 until arr.length()) {
            val s = arr.optJSONObject(i) ?: continue

            val stepNo  = s.optInt("step_no", i + 1)
            val title   = s.optString("title")
            val desc    = s.optString("description")
            val expect  = s.optString("expected_action")

            val row = inflater.inflate(R.layout.item_ep_step, stepsLayout, false)

            val tvNumber  = row.findViewById<TextView>(R.id.tvStepNumber)
            val tvTitle   = row.findViewById<TextView>(R.id.tvStepTitle)
            val tvDesc    = row.findViewById<TextView>(R.id.tvStepDescription)
            val tvExpect  = row.findViewById<TextView>(R.id.tvStepExpected)

            tvNumber.text = stepNo.toString()
            tvTitle.text  = title
            tvDesc.text   = desc

            if (expect.isBlank()) {
                tvExpect.visibility = View.GONE
            } else {
                tvExpect.visibility = View.VISIBLE
                tvExpect.text = "Expected action: $expect"
                // or if you want just the raw text (label is already in UI):
                // tvExpect.text = expect
            }


            stepsLayout.addView(row)
        }
    }

    private fun dp(value: Int): Int {
        val density = resources.displayMetrics.density
        return (value * density).toInt()
    }

    companion object {
        private const val ARG_ID = "protocol_id"

        fun newInstance(id: Int): SnEmergencyProtocolDetailFragment {
            val f = SnEmergencyProtocolDetailFragment()
            f.arguments = Bundle().apply { putInt(ARG_ID, id) }
            return f
        }
    }
}
