package com.example.nursync.student.wardorientation

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import com.example.nursync.R
import com.google.android.material.card.MaterialCardView
import org.json.JSONException

/* ============================================================
 *  DATA MODEL (each card in the grid)
 * ============================================================ */

data class WardSection(
    val key: String,          // "culture", "routines", etc.
    val iconRes: Int,
    val title: String,
    val subtitle: String,
    val body: String          // full text from backend
)

/* ============================================================
 *  ADAPTER
 * ============================================================ */

class WardSectionAdapter(
    private val items: List<WardSection>,
    private val onClick: (WardSection) -> Unit
) : RecyclerView.Adapter<WardSectionAdapter.SectionVH>() {

    inner class SectionVH(v: View) : RecyclerView.ViewHolder(v) {
        val icon: ImageView = v.findViewById(R.id.iconSection)
        val title: TextView = v.findViewById(R.id.txtSectionTitle)
        val subtitle: TextView = v.findViewById(R.id.txtSectionSubtitle)
        val card: MaterialCardView = v.findViewById(R.id.cardWardSection)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SectionVH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_sn_ward_orientation_detail, parent, false)
        return SectionVH(view)
    }

    override fun onBindViewHolder(holder: SectionVH, position: Int) {
        val item = items[position]
        holder.icon.setImageResource(item.iconRes)
        holder.title.text = item.title
        holder.subtitle.text = item.subtitle
        holder.card.setOnClickListener { onClick(item) }
    }

    override fun getItemCount(): Int = items.size
}

/* ============================================================
 *  FRAGMENT
 * ============================================================ */

class SnWardOrientationDetailFragment : Fragment() {

    companion object {
        private const val ARG_ID = "orientation_id"
        private const val ARG_TITLE = "orientation_title"
        private const val ARG_SUMMARY = "orientation_summary"
        private const val ARG_WARD_NAME = "orientation_ward_name"
        private const val ARG_DURATION = "orientation_duration"

        fun newInstance(
            id: Int,
            title: String,
            summary: String,
            wardName: String,
            durationLabel: String
        ): SnWardOrientationDetailFragment {
            val f = SnWardOrientationDetailFragment()
            val b = Bundle()
            b.putInt(ARG_ID, id)
            b.putString(ARG_TITLE, title)
            b.putString(ARG_SUMMARY, summary)
            b.putString(ARG_WARD_NAME, wardName)
            b.putString(ARG_DURATION, durationLabel)
            f.arguments = b
            return f
        }
    }

    // === Args ===
    private var orientationId: Int = 0
    private var orientationTitle: String = ""
    private var orientationSummary: String = ""
    private var orientationWardName: String = ""
    private var orientationDuration: String = ""

    // === Views ===
    private lateinit var txtDetailTitle: TextView
    private lateinit var txtDetailSummary: TextView
    private lateinit var txtChipWard: TextView
    private lateinit var txtChipDuration: TextView
    private lateinit var recyclerSections: RecyclerView

    // === Networking ===
    private lateinit var requestQueue: RequestQueue

    // IMPORTANT: this must point to the actual detail PHP that returns {"item":{...}}
    private val detailUrlBase =
        "https://nursync.online/api/v1/wards_orientations/ward_orient.php"

    // ward_code -> pretty name (same as list)
    private val wardNames = mapOf(
        "CHN" to "Community Health Nursing",
        "OB" to "Obstetrics",
        "DR" to "Delivery Room",
        "PEDIA" to "Pediatrics",
        "CDN" to "Community/Department of Nursing",
        "ONCO" to "Oncology",
        "MS" to "Medical-Surgical",
        "OR" to "Operating Room",
        "GERIA" to "Geriatric",
        "ORTHO" to "Orthopedic",
        "PSYCH" to "Psychiatric",
        "ICU" to "Intensive Care Unit",
        "ER" to "Emergency Room",
        "DN" to "Dialysis/Nephro",
        "MEDICINE" to "Medicine Ward",
        "SURGERY" to "Surgery Ward"
    )

    private lateinit var sectionAdapter: WardSectionAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        arguments?.let { args ->
            orientationId = args.getInt(ARG_ID)
            orientationTitle = args.getString(ARG_TITLE, "")
            orientationSummary = args.getString(ARG_SUMMARY, "")
            orientationWardName = args.getString(ARG_WARD_NAME, "")
            orientationDuration = args.getString(ARG_DURATION, "")
        }

        requestQueue = Volley.newRequestQueue(requireContext())
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val root = inflater.inflate(R.layout.sn_ward_orientation_detail, container, false)

        txtDetailTitle = root.findViewById(R.id.txtDetailTitle)
        txtDetailSummary = root.findViewById(R.id.txtDetailSummary)
        txtChipWard = root.findViewById(R.id.txtChipWard)
        txtChipDuration = root.findViewById(R.id.txtChipDuration)
        recyclerSections = root.findViewById(R.id.recyclerWardSections)

        // Bind header from args first (will be refined by backend later)
        bindHeader()

        // Fetch full detail from PHP
        fetchOrientationDetail()

        return root
    }

    /* ---------------- Header binding ---------------- */

    private fun bindHeader() {
        txtDetailTitle.text = orientationTitle.ifBlank { "Ward Orientation" }
        txtDetailSummary.text = orientationSummary.ifBlank { "Nurse-led orientation overview" }
        txtChipWard.text = orientationWardName.ifBlank { "Ward" }
        txtChipDuration.text = orientationDuration.ifBlank { "~30 minutes" }
    }

    /* ---------------- Networking ---------------- */

    private fun fetchOrientationDetail() {
        if (orientationId <= 0) {
            setupSectionsRecycler(emptyList())
            return
        }

        val url = "$detailUrlBase?id=$orientationId"

        val request = JsonObjectRequest(
            Request.Method.GET,
            url,
            null,
            { response ->
                try {
                    val success = response.optBoolean("success", false)
                    if (!success) {
                        Toast.makeText(
                            requireContext(),
                            response.optString("message", "Failed to load orientation detail."),
                            Toast.LENGTH_SHORT
                        ).show()
                        setupSectionsRecycler(emptyList())
                        return@JsonObjectRequest
                    }

                    val obj = response.getJSONObject("item")

                    // Update header fields from backend (if provided)
                    orientationTitle = obj.optString("title", orientationTitle)
                    orientationSummary = obj.optString("summary", orientationSummary)

                    val minutes = if (obj.isNull("estimated_watch_minutes"))
                        null else obj.optInt("estimated_watch_minutes")
                    if (minutes != null) {
                        orientationDuration = "~$minutes minutes"
                    }

                    // Ward label from backend (try ward_code then wardCode just in case)
                    val wardCode = obj.optString(
                        "ward_code",
                        obj.optString("wardCode", "")
                    )

                    if (wardCode.isNotBlank()) {
                        orientationWardName = wardNames[wardCode] ?: wardCode
                    }

                    // Debug toast so you can confirm
                    Toast.makeText(
                        requireContext(),
                        "Ward from backend: ${wardCode.ifBlank { "EMPTY" }} → $orientationWardName",
                        Toast.LENGTH_SHORT
                    ).show()

                    bindHeader()

                    // --- Build sections from *_text columns (subtitle is DB text) ---
                    val cultureText      = obj.optString("culture_text", "")
                    val routinesText     = obj.optString("routines_text", "")
                    val casesText        = obj.optString("patient_cases_text", "")
                    val workloadText     = obj.optString("workload_text", "")
                    val emergenciesText  = obj.optString("emergencies_text", "")
                    val layoutText       = obj.optString("layout_locations_text", "")
                    val tipsText         = obj.optString("tips_text", "")

                    val sections = mutableListOf<WardSection>()

                    if (cultureText.isNotBlank()) {
                        sections.add(
                            WardSection(
                                key = "culture",
                                iconRes = R.drawable.ic_handheart,
                                title = "Ward culture & expectations",
                                subtitle = cultureText.trim(),
                                body = cultureText
                            )
                        )
                    }

                    if (workloadText.isNotBlank()) {
                        sections.add(
                            WardSection(
                                key = "workload",
                                iconRes = R.drawable.ic_layout,
                                title = "How nurses manage workload",
                                subtitle = workloadText.trim(),
                                body = workloadText
                            )
                        )
                    }

                    if (routinesText.isNotBlank()) {
                        sections.add(
                            WardSection(
                                key = "routines",
                                iconRes = R.drawable.ic_calendar,
                                title = "Daily routines",
                                subtitle = routinesText.trim(),
                                body = routinesText
                            )
                        )
                    }

                    if (emergenciesText.isNotBlank()) {
                        sections.add(
                            WardSection(
                                key = "emergencies",
                                iconRes = R.drawable.ic_warning,
                                title = "Common emergencies & responses",
                                subtitle = emergenciesText.trim(),
                                body = emergenciesText
                            )
                        )
                    }

                    if (casesText.isNotBlank()) {
                        sections.add(
                            WardSection(
                                key = "cases",
                                iconRes = R.drawable.ic_heart,
                                title = "Typical patient cases",
                                subtitle = casesText.trim(),
                                body = casesText
                            )
                        )
                    }

                    if (layoutText.isNotBlank()) {
                        sections.add(
                            WardSection(
                                key = "layout",
                                iconRes = R.drawable.ic_location,
                                title = "Layout, locations & who to approach",
                                subtitle = layoutText.trim(),
                                body = layoutText
                            )
                        )
                    }

                    if (tipsText.isNotBlank()) {
                        sections.add(
                            WardSection(
                                key = "tips",
                                iconRes = R.drawable.ic_stars,
                                title = "Practical tips for student nurses",
                                subtitle = tipsText.trim(),
                                body = tipsText
                            )
                        )
                    }

                    setupSectionsRecycler(sections)
                } catch (e: JSONException) {
                    e.printStackTrace()
                    Toast.makeText(requireContext(), "Parse error.", Toast.LENGTH_SHORT).show()
                    setupSectionsRecycler(emptyList())
                }
            },
            { error ->
                error.printStackTrace()
                Toast.makeText(
                    requireContext(),
                    "Volley error: $error",
                    Toast.LENGTH_LONG
                ).show()
                setupSectionsRecycler(emptyList())
            }
        )

        requestQueue.add(request)
    }

    /* ---------------- Sections grid ---------------- */

    private fun setupSectionsRecycler(items: List<WardSection>) {
        sectionAdapter = WardSectionAdapter(items) { section ->
            val preview = if (section.body.isBlank()) {
                "No content yet."
            } else {
                section.body.take(80) + if (section.body.length > 80) "..." else ""
            }

            Toast.makeText(
                requireContext(),
                "${section.title}\n\n$preview",
                Toast.LENGTH_LONG
            ).show()
        }

        recyclerSections.layoutManager = GridLayoutManager(requireContext(), 2)
        recyclerSections.adapter = sectionAdapter
    }
}
