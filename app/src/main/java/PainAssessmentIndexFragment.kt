package com.example.nursync.chartings

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.nursync.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
// ⛔ removed: import com.google.android.material.chip.Chip
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale

// ------------------------------------------------------------
// Data model
// ------------------------------------------------------------
data class PainAssessment(
    val id: Int,
    val painScore: Int,
    val location: String,
    val characteristics: String,
    val aggravating: String,
    val relieving: String,
    val interventions: String,
    val response: String,
    val assessedDisplay: String,   // "Nov 28, 2025 · 03:41pm"
    val assessedRaw: String        // original timestamp from DB
)

// ------------------------------------------------------------
// Adapter with accordion-style expand/collapse
// ------------------------------------------------------------
class PainAssessmentAdapter(
    private var items: List<PainAssessment>
) : RecyclerView.Adapter<PainAssessmentAdapter.PainViewHolder>() {

    // keep track of currently expanded item (by position)
    private var expandedPosition: Int = RecyclerView.NO_POSITION

    fun submitList(newItems: List<PainAssessment>) {
        items = newItems
        expandedPosition = RecyclerView.NO_POSITION
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PainViewHolder {
        val view = View.inflate(parent.context, R.layout.item_pain_assessment, null)
        return PainViewHolder(view)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: PainViewHolder, position: Int) {
        holder.bind(items[position], position == expandedPosition)

        holder.headerRow.setOnClickListener {
            val oldExpanded = expandedPosition
            expandedPosition = if (position == expandedPosition) {
                RecyclerView.NO_POSITION
            } else {
                position
            }
            if (oldExpanded != RecyclerView.NO_POSITION) {
                notifyItemChanged(oldExpanded)
            }
            notifyItemChanged(position)
        }
    }

    inner class PainViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val headerRow: View = itemView.findViewById(R.id.headerRow)
        private val tvAssessmentDateTime: TextView =
            itemView.findViewById(R.id.tvAssessmentDateTime)
        private val tvHeaderLocation: TextView = itemView.findViewById(R.id.tvHeaderLocation)
        private val tvPainBadge: TextView = itemView.findViewById(R.id.tvPainBadge)
        private val imgToggle: View = itemView.findViewById(R.id.imgToggle)

        private val containerDetails: View = itemView.findViewById(R.id.containerDetails)
        private val tvPainScore: TextView = itemView.findViewById(R.id.tvPainScore)
        private val tvLocation: TextView = itemView.findViewById(R.id.tvLocation)
        private val tvAggravating: TextView = itemView.findViewById(R.id.tvAggravating)
        private val tvRelieving: TextView = itemView.findViewById(R.id.tvRelieving)
        private val tvInterventions: TextView = itemView.findViewById(R.id.tvInterventions)
        private val tvResponse: TextView = itemView.findViewById(R.id.tvResponse)
        private val tvAssessedAt: TextView = itemView.findViewById(R.id.tvAssessedAt)
        private val tvPainScoreFooter: TextView = itemView.findViewById(R.id.tvPainScoreFooter)

        fun bind(item: PainAssessment, expanded: Boolean) {
            val scoreClamped = item.painScore.coerceIn(0, 10)
            val scoreText = "$scoreClamped/10"

            tvAssessmentDateTime.text = item.assessedDisplay
            tvHeaderLocation.text =
                if (item.location.isNotBlank()) "Location: ${item.location}" else "Location: —"
            tvPainBadge.text = "Pain: $scoreText"

            tvPainScore.text = scoreText
            tvLocation.text = item.location.ifBlank { "—" }
            tvAggravating.text = item.aggravating.ifBlank { "—" }
            tvRelieving.text = item.relieving.ifBlank { "—" }
            tvInterventions.text = item.interventions.ifBlank { "—" }
            tvResponse.text = item.response.ifBlank { "—" }
            tvAssessedAt.text = "Assessed: ${item.assessedDisplay}"
            tvPainScoreFooter.text = "Pain score: $scoreText"

            containerDetails.visibility = if (expanded) View.VISIBLE else View.GONE
            imgToggle.rotation = if (expanded) 180f else 0f
        }
    }
}

// ------------------------------------------------------------
// PainAssessmentIndexFragment
// ------------------------------------------------------------
class PainAssessmentIndexFragment :
    Fragment(R.layout.fragment_pain_assessment_index) {

    companion object {
        private const val ARG_PATIENT_ID = "arg_patient_id"
        private const val ARG_FACULTY_ID = "arg_faculty_id"

        private const val ARG_NAME = "arg_name"
        private const val ARG_MRN = "arg_mrn"
        private const val ARG_AGE_SEX = "arg_age_sex"
        private const val ARG_WARD = "arg_ward"
        private const val ARG_BED_NO = "arg_bed_no"
        private const val ARG_ADMISSION_DATE = "arg_admission_date"
        private const val ARG_CONTACT = "arg_contact"
        private const val ARG_ADDRESS = "arg_address"
        private const val ARG_ATTENDING = "arg_attending"
        private const val ARG_STATUS = "arg_status"
        private const val ARG_ADMITTING_DX = "arg_admitting_dx"

        // API endpoint
        private const val API_URL =
            "https://nursync.online/api/v1/chartings/pain_assessment.php"

        fun newInstance(
            patientId: Int,
            facultyId: Int,
            name: String,
            mrn: String,
            ageSex: String,
            ward: String,
            bedNo: String,
            admissionDate: String,
            contact: String,
            address: String,
            attending: String,
            status: String,
            admittingDx: String
        ): PainAssessmentIndexFragment {
            val f = PainAssessmentIndexFragment()
            f.arguments = Bundle().apply {
                putInt(ARG_PATIENT_ID, patientId)
                putInt(ARG_FACULTY_ID, facultyId)
                putString(ARG_NAME, name)
                putString(ARG_MRN, mrn)
                putString(ARG_AGE_SEX, ageSex)
                putString(ARG_WARD, ward)
                putString(ARG_BED_NO, bedNo)
                putString(ARG_ADMISSION_DATE, admissionDate)
                putString(ARG_CONTACT, contact)
                putString(ARG_ADDRESS, address)
                putString(ARG_ATTENDING, attending)
                putString(ARG_STATUS, status)
                putString(ARG_ADMITTING_DX, admittingDx)
            }
            return f
        }
    }

    private var patientId: Int = 0
    private var facultyId: Int = 0

    private lateinit var recycler: RecyclerView
    private lateinit var progress: ProgressBar
    private lateinit var tvEmpty: TextView

    private lateinit var adapter: PainAssessmentAdapter

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        patientId = arguments?.getInt(ARG_PATIENT_ID) ?: 0
        facultyId = arguments?.getInt(ARG_FACULTY_ID) ?: 0

        // Header + patient info
        val tvPageTitle: TextView = view.findViewById(R.id.tvPageTitle)
        val tvPageSubtitle: TextView = view.findViewById(R.id.tvPageSubtitle)

        tvPageTitle.text = "Pain Assessment"
        tvPageSubtitle.text =
            "View recorded pain scores, locations, and interventions for this patient."

        bindPatientHeader(view)

        // List + loading state
        recycler = view.findViewById(R.id.recyclerPain)
        progress = view.findViewById(R.id.progressPain)
        tvEmpty = view.findViewById(R.id.tvEmptyPain)

        adapter = PainAssessmentAdapter(emptyList())
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter

        fetchPainAssessments()
    }

    private fun bindPatientHeader(view: View) {
        val name = arguments?.getString(ARG_NAME).orEmpty()
        val mrn = arguments?.getString(ARG_MRN).orEmpty()
        val ageSex = arguments?.getString(ARG_AGE_SEX).orEmpty()
        val ward = arguments?.getString(ARG_WARD).orEmpty()
        val bedNo = arguments?.getString(ARG_BED_NO).orEmpty()
        val admissionDate = arguments?.getString(ARG_ADMISSION_DATE).orEmpty()
        val contact = arguments?.getString(ARG_CONTACT).orEmpty()
        val address = arguments?.getString(ARG_ADDRESS).orEmpty()
        val attending = arguments?.getString(ARG_ATTENDING).orEmpty()
        val statusName = arguments?.getString(ARG_STATUS).orEmpty()
        val admittingDx = arguments?.getString(ARG_ADMITTING_DX).orEmpty()

        val tvAvatarInitial: TextView = view.findViewById(R.id.tvAvatarInitial)
        val tvPatientName: TextView = view.findViewById(R.id.tvPatientName)
        val tvMrnAgeSex: TextView = view.findViewById(R.id.tvMrnAgeSex)
        val tvUnitBedHeader: TextView = view.findViewById(R.id.tvUnitBedHeader)
        val tvAdmissionDateHeader: TextView = view.findViewById(R.id.tvAdmissionDateHeader)
        val tvBedNoHeader: TextView = view.findViewById(R.id.tvBedNoHeader)
        val tvContactHeader: TextView = view.findViewById(R.id.tvContactHeader)
        val tvAttendingHeader: TextView = view.findViewById(R.id.tvAttendingHeader)
        val tvAddressHeader: TextView = view.findViewById(R.id.tvAddressHeader)
        val tvAdmittingDx: TextView = view.findViewById(R.id.tvAdmittingDx)
        val tvStatusHeader: TextView = view.findViewById(R.id.chipStatusHeader) // now TextView

        tvAvatarInitial.text = name.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
        tvPatientName.text = name
        tvMrnAgeSex.text = "$mrn • $ageSex"
        tvUnitBedHeader.text = ward
        tvAdmissionDateHeader.text = admissionDate
        tvBedNoHeader.text = bedNo
        tvContactHeader.text = contact
        tvAttendingHeader.text = attending
        tvAddressHeader.text = address
        tvAdmittingDx.text =
            if (admittingDx.isNotBlank()) " $admittingDx"
            else "Admitting Diagnosis: Not specified"

        // ✅ Unified pill styling for status
        val effectiveStatus = if (statusName.isBlank()) "Active" else statusName
        styleStatusHeader(tvStatusHeader, effectiveStatus)
    }

    // ------------------------------------------------------------
    // Networking
    // ------------------------------------------------------------
    private fun fetchPainAssessments() {
        if (patientId == 0 || facultyId == 0) {
            Toast.makeText(
                requireContext(),
                "Missing IDs to load pain assessments.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        progress.visibility = View.VISIBLE
        tvEmpty.visibility = View.GONE

        Thread {
            try {
                val urlStr =
                    "$API_URL?action=list&faculty_id=$facultyId&patient_id=$patientId&page=1&per_page=50"
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10000
                    readTimeout = 10000
                }

                val code = conn.responseCode
                val stream =
                    if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
                val body = stream.bufferedReader().use { it.readText() }
                conn.disconnect()

                if (code !in 200..299) {
                    showError("HTTP $code")
                    return@Thread
                }

                val root = JSONObject(body)
                if (!root.optBoolean("success", false)) {
                    showError(root.optString("error", "Failed to load pain assessments"))
                    return@Thread
                }

                val dataArray: JSONArray = root.optJSONArray("data") ?: JSONArray()
                val list = mutableListOf<PainAssessment>()
                val parserDb = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                val formatterDisplay =
                    SimpleDateFormat("MMM dd, yyyy · hh:mma", Locale.getDefault())

                for (i in 0 until dataArray.length()) {
                    val obj = dataArray.optJSONObject(i) ?: continue

                    val id = obj.optInt("id", 0)
                    val scoreStr = obj.optString("pain_score", "0")
                    val score = scoreStr.toIntOrNull() ?: 0

                    val location = obj.optString("location", "")
                    val characteristics = obj.optString("characteristics", "")
                    val aggravating = obj.optString("aggravating_factors", "")
                    val relieving = obj.optString("relieving_factors", "")
                    val interventions = obj.optString("interventions", "")
                    val response = obj.optString("response_to_intervention", "")
                    val assessedRaw = obj.optString("assessment_time", "")

                    val assessedDisplay = try {
                        val date = parserDb.parse(assessedRaw)
                        if (date != null) formatterDisplay.format(date) else assessedRaw
                    } catch (e: ParseException) {
                        assessedRaw
                    }

                    list += PainAssessment(
                        id = id,
                        painScore = score,
                        location = location,
                        characteristics = characteristics,
                        aggravating = aggravating,
                        relieving = relieving,
                        interventions = interventions,
                        response = response,
                        assessedDisplay = assessedDisplay,
                        assessedRaw = assessedRaw
                    )
                }

                requireActivity().runOnUiThread {
                    progress.visibility = View.GONE
                    adapter.submitList(list)
                    tvEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
                    if (list.isEmpty()) {
                        tvEmpty.text = "No pain assessments have been recorded yet."
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                showError(e.message ?: "Unexpected error")
            }
        }.start()
    }

    private fun showError(msg: String) {
        activity?.runOnUiThread {
            progress.visibility = View.GONE
            Toast.makeText(requireContext(), "Error: $msg", Toast.LENGTH_LONG).show()
        }
    }

    // ------------------------------------------------------------
    // Shared status pill styling
    // ------------------------------------------------------------

    // Pill background with rounded corners + stroke
    private fun makeStatusBg(bgHex: String, strokeHex: String): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 999f     // fully pill-shaped
            setColor(Color.parseColor(bgHex))
            setStroke(2, Color.parseColor(strokeHex))
        }
    }

    private fun styleStatusHeader(tv: TextView, status: String) {
        tv.setPadding(28, 12, 28, 12)
        tv.textSize = 12f
        tv.typeface = Typeface.DEFAULT_BOLD

        when (status.lowercase(Locale.getDefault())) {
            "active" -> {
                tv.text = "Active"
                tv.setTextColor(Color.parseColor("#1D7A3A"))
                tv.background = makeStatusBg("#E6F8EC", "#34C759")
            }

            "discharged" -> {
                tv.text = "Discharged"
                tv.setTextColor(Color.parseColor("#075985"))
                tv.background = makeStatusBg("#E0F2FE", "#38BDF8")
            }

            else -> {
                tv.text = "Archived"
                tv.setTextColor(Color.parseColor("#D46321"))
                tv.background = makeStatusBg("#FFF6EC", "#F3B07B")
            }
        }
    }
}
