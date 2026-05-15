@file:Suppress("SetTextI18n")

package com.example.nursync.chartings

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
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
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale

/* ------------------------------------------------------------------ */
/*  DATA MODEL                                                        */
/* ------------------------------------------------------------------ */

data class SafetyFallRiskRecord(
    val id: Int,
    val assessmentTimeRaw: String,
    val fallRiskScore: Int?,
    val environmentCheck: String?,
    val restraintsInUse: String?,
    val restraintNotes: String?,
    val safetyMeasures: String?
)

/* ------------------------------------------------------------------ */
/*  ADAPTER                                                           */
/* ------------------------------------------------------------------ */

class SafetyFallRiskAdapter(
    private var items: List<SafetyFallRiskRecord>
) : RecyclerView.Adapter<SafetyFallRiskAdapter.SafetyVH>() {

    // accordion state (only one open at a time)
    private var expandedId: Int? = null

    private val srcFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    private val displayFormat = SimpleDateFormat("MMM dd, yyyy · hh:mma", Locale.getDefault())

    fun submitList(newItems: List<SafetyFallRiskRecord>) {
        items = newItems
        expandedId = null
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SafetyVH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_safety_fallrisk, parent, false)
        return SafetyVH(view)
    }

    override fun onBindViewHolder(holder: SafetyVH, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class SafetyVH(itemView: View) : RecyclerView.ViewHolder(itemView) {

        private val layoutHeader: View = itemView.findViewById(R.id.layoutHeaderSafety)
        private val layoutDetails: View = itemView.findViewById(R.id.layoutDetailsSafety)

        private val tvHeaderDateTime: TextView =
            itemView.findViewById(R.id.tvHeaderDateTime)
        private val tvHeaderSummary: TextView =
            itemView.findViewById(R.id.tvHeaderSummary)
        private val tvEnvironmentCheck: TextView =
            itemView.findViewById(R.id.tvEnvironmentCheck)
        private val tvSafetyMeasures: TextView =
            itemView.findViewById(R.id.tvSafetyMeasures)
        private val tvCheckedAt: TextView =
            itemView.findViewById(R.id.tvCheckedAt)

        private val ivChevron: android.widget.ImageView =
            itemView.findViewById(R.id.ivChevronSafety)

        fun bind(record: SafetyFallRiskRecord) {

            // format time
            val displayTime = try {
                val d = srcFormat.parse(record.assessmentTimeRaw)
                if (d != null) displayFormat.format(d) else record.assessmentTimeRaw
            } catch (e: Exception) {
                record.assessmentTimeRaw
            }

            tvHeaderDateTime.text = displayTime

            val summary = when {
                !record.safetyMeasures.isNullOrBlank() -> record.safetyMeasures
                !record.environmentCheck.isNullOrBlank() -> record.environmentCheck
                else -> "No quick summary recorded for this shift."
            }
            tvHeaderSummary.text = summary

            tvEnvironmentCheck.text =
                record.environmentCheck?.takeIf { it.isNotBlank() }
                    ?: "Environment check not specified."
            val safetyText = buildString {
                if (record.fallRiskScore != null) {
                    append("Fall risk score: ${record.fallRiskScore}\n")
                }
                if (!record.safetyMeasures.isNullOrBlank()) {
                    append(record.safetyMeasures)
                } else if (isEmpty()) {
                    append("Safety measures not documented.")
                }
            }
            tvSafetyMeasures.text = safetyText.trimEnd()

            tvCheckedAt.text = "Checked: $displayTime"

            val isExpanded = expandedId == record.id
            layoutDetails.visibility = if (isExpanded) View.VISIBLE else View.GONE
            ivChevron.rotation = if (isExpanded) 180f else 0f

            layoutHeader.setOnClickListener {
                expandedId = if (isExpanded) null else record.id
                notifyDataSetChanged()
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/*  FRAGMENT                                                          */
/* ------------------------------------------------------------------ */

class SafetyFallRiskIndexFragment : Fragment(R.layout.fragment_safety_fallrisk_index) {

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

        private const val API_URL =
            "https://nursync.online/api/v1/chartings/safety_fallrisk.php"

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
            admittingDx: String?
        ): SafetyFallRiskIndexFragment {
            val f = SafetyFallRiskIndexFragment()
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

    private lateinit var adapter: SafetyFallRiskAdapter

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // IDs
        recycler = view.findViewById(R.id.recyclerSafety)
        progress = view.findViewById(R.id.progressSafety)
        tvEmpty = view.findViewById(R.id.tvEmptySafety)

        val tvPatientName: TextView = view.findViewById(R.id.tvPatientName)
        val tvMrnAgeSex: TextView = view.findViewById(R.id.tvMrnAgeSex)
        val tvUnitBed: TextView = view.findViewById(R.id.tvUnitBedHeader)
        val tvAdmissionDate: TextView = view.findViewById(R.id.tvAdmissionDateHeader)
        val tvBedNo: TextView = view.findViewById(R.id.tvBedNoHeader)
        val tvContact: TextView = view.findViewById(R.id.tvContactHeader)
        val tvAttending: TextView = view.findViewById(R.id.tvAttendingHeader)
        val tvAddress: TextView = view.findViewById(R.id.tvAddressHeader)
        val tvAdmittingDx: TextView = view.findViewById(R.id.tvAdmittingDx)
        val tvAvatarInitial: TextView = view.findViewById(R.id.tvAvatarInitial)
        val tvStatusHeader: TextView = view.findViewById(R.id.chipStatusHeader) // now TextView

        patientId = arguments?.getInt(ARG_PATIENT_ID) ?: 0
        facultyId = arguments?.getInt(ARG_FACULTY_ID) ?: 0

        val name = arguments?.getString(ARG_NAME).orEmpty()
        val mrn = arguments?.getString(ARG_MRN).orEmpty()
        val ageSex = arguments?.getString(ARG_AGE_SEX).orEmpty()
        val ward = arguments?.getString(ARG_WARD).orEmpty()
        val bedNo = arguments?.getString(ARG_BED_NO).orEmpty()
        val admissionDate = arguments?.getString(ARG_ADMISSION_DATE).orEmpty()
        val contact = arguments?.getString(ARG_CONTACT).orEmpty()
        val address = arguments?.getString(ARG_ADDRESS).orEmpty()
        val attending = arguments?.getString(ARG_ATTENDING).orEmpty()
        val rawStatus = arguments?.getString(ARG_STATUS).orEmpty()
        val admittingDx = arguments?.getString(ARG_ADMITTING_DX).orEmpty()

        // header bind
        tvPatientName.text = name
        tvMrnAgeSex.text = "$mrn • $ageSex"
        tvUnitBed.text = ward
        tvBedNo.text = bedNo
        tvAdmissionDate.text = admissionDate
        tvContact.text = contact
        tvAttending.text = attending
        tvAddress.text = address
        tvAdmittingDx.text =
            if (admittingDx.isNotBlank()) " $admittingDx"
            else "Admitting Diagnosis: Not specified"

        // ✅ unified pill-style status
        val effectiveStatus = if (rawStatus.isBlank()) "Active" else rawStatus
        styleStatusHeader(tvStatusHeader, effectiveStatus)

        tvAvatarInitial.text = name.firstOrNull()?.uppercaseChar()?.toString() ?: "?"

        // recycler
        adapter = SafetyFallRiskAdapter(emptyList())
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter

        // listen for refresh from "new" fragment (future)
        parentFragmentManager.setFragmentResultListener(
            "safety_fallrisk_saved",
            viewLifecycleOwner
        ) { _, bundle ->
            if (bundle.getBoolean("refresh", false)) {
                loadData()
            }
        }

        loadData()
    }

    private fun setLoading(isLoading: Boolean) {
        progress.visibility = if (isLoading) View.VISIBLE else View.GONE
    }

    private fun loadData() {
        if (patientId == 0 || facultyId == 0) {
            Toast.makeText(
                requireContext(),
                "Missing IDs to load safety records.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        setLoading(true)
        tvEmpty.visibility = View.GONE

        Thread {
            try {
                val urlStr = "$API_URL?patient_id=$patientId&faculty_id=$facultyId"
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 15000
                    readTimeout = 15000
                }

                val code = conn.responseCode
                val stream =
                    if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream.bufferedReader().use { it.readText() }
                conn.disconnect()

                if (code !in 200..299) {
                    showError("HTTP $code")
                    return@Thread
                }

                val root = JSONObject(body)
                if (!root.optBoolean("success", false)) {
                    showError(root.optString("error", "Failed to load safety checks."))
                    return@Thread
                }

                val dataArr: JSONArray = root.optJSONArray("data") ?: JSONArray()
                val list = mutableListOf<SafetyFallRiskRecord>()

                for (i in 0 until dataArr.length()) {
                    val obj = dataArr.optJSONObject(i) ?: continue

                    val record = SafetyFallRiskRecord(
                        id = obj.optInt("id", 0),
                        assessmentTimeRaw = obj.optString("assessment_time", ""),
                        fallRiskScore = if (!obj.isNull("fall_risk_score"))
                            obj.optInt("fall_risk_score")
                        else null,
                        environmentCheck = obj.optString("environment_check", null),
                        restraintsInUse = obj.optString("restraints_in_use", null),
                        restraintNotes = obj.optString("restraint_notes", null),
                        safetyMeasures = obj.optString("safety_measures", null)
                    )
                    list += record
                }

                requireActivity().runOnUiThread {
                    setLoading(false)
                    adapter.submitList(list)
                    tvEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
                }

            } catch (e: Exception) {
                e.printStackTrace()
                showError(e.localizedMessage ?: "Network error")
            }
        }.start()
    }

    private fun showError(msg: String) {
        requireActivity().runOnUiThread {
            setLoading(false)
            Toast.makeText(requireContext(), "Error: $msg", Toast.LENGTH_LONG).show()
            if (adapter.itemCount == 0) {
                tvEmpty.visibility = View.VISIBLE
            }
        }
    }

    /* ------------------------------------------------------------------ */
    /*  STATUS PILL HELPERS (shared look with other charting screens)     */
    /* ------------------------------------------------------------------ */

    private fun makeStatusBg(bgHex: String, strokeHex: String): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 999f   // fully pill-shaped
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
