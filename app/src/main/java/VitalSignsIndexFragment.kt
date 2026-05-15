package com.example.nursync.chartings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.ImageView
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.isVisible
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

class VitalSignsIndexFragment : Fragment(R.layout.fragment_vital_signs_index) {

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
        private const val ARG_ADMITTING_DIAGNOSIS = "arg_admitting_diagnosis"

        fun newInstance(
            patientId: Int,
            facultyId: Int,
            name: String,
            mrn: String,
            ageSex: String,
            ward: String,
            bedNo: String,
            admission: String,
            contact: String,
            attending: String,
            address: String,
            status: String,
            admittingDx: String
        ): VitalSignsIndexFragment {
            return VitalSignsIndexFragment().apply {
                arguments = Bundle().apply {
                    putInt(ARG_PATIENT_ID, patientId)
                    putInt(ARG_FACULTY_ID, facultyId)

                    putString(ARG_NAME, name)
                    putString(ARG_MRN, mrn)
                    putString(ARG_AGE_SEX, ageSex)
                    putString(ARG_WARD, ward)
                    putString(ARG_BED_NO, bedNo)
                    putString(ARG_ADMISSION_DATE, admission)
                    putString(ARG_CONTACT, contact)
                    putString(ARG_ADDRESS, address)
                    putString(ARG_ATTENDING, attending)
                    putString(ARG_STATUS, status)
                    putString(ARG_ADMITTING_DIAGNOSIS, admittingDx)
                }
            }
        }
    }

    // One row from chartings_vitals
    data class VitalRow(
        val id: Int,
        val takenAtRaw: String,
        val tempC: String?,
        val pulse: String?,
        val resp: String?,
        val bpSys: String?,
        val bpDia: String?,
        val spo2: String?,
        val weightKg: String?,
        val heightCm: String?,
        val bmiValue: String?,
        val bmiClass: String?,
        val bsaValue: String?,
        val painScore: String?,
        val note: String?,
        val status: String
    )

    private val apiUrl = "https://nursync.online/api/v1/chartings/vitals.php"

    private lateinit var progress: ProgressBar
    private lateinit var tvEmpty: TextView
    private lateinit var recyclerVitals: RecyclerView

    private val apiSdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    private val uiSdf = SimpleDateFormat("MMM d, yyyy · hh:mma", Locale.getDefault())

    private val vitalItems = mutableListOf<VitalRow>()
    private lateinit var vitalsAdapter: VitalSignsAdapter

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val patientId = arguments?.getInt(ARG_PATIENT_ID) ?: 0
        val facultyId = arguments?.getInt(ARG_FACULTY_ID) ?: 0

        // Header views
        val btnBack: MaterialButton = view.findViewById(R.id.btnBackToPatient)

        val tvName: TextView = view.findViewById(R.id.tvPatientName)
        val tvMrnAgeSex: TextView = view.findViewById(R.id.tvMrnAgeSex)
        val tvUnitWard: TextView = view.findViewById(R.id.tvUnitBedHeader)
        val tvBedNo: TextView = view.findViewById(R.id.tvBedNoHeader)
        val tvAdmissionDate: TextView = view.findViewById(R.id.tvAdmissionDateHeader)
        val tvContact: TextView = view.findViewById(R.id.tvContactHeader)
        val tvAttending: TextView = view.findViewById(R.id.tvAttendingHeader)
        val tvAddress: TextView = view.findViewById(R.id.tvAddressHeader)
        val chipStatus: TextView = view.findViewById(R.id.chipStatusHeader)
        val tvAvatarInitial: TextView = view.findViewById(R.id.tvAvatarInitial)
        val tvAdmittingDx: TextView = view.findViewById(R.id.tvAdmittingDx)

        progress = view.findViewById(R.id.progressVitals)
        tvEmpty = view.findViewById(R.id.tvEmptyVitals)
        recyclerVitals = view.findViewById(R.id.recyclerVitals)

        recyclerVitals.layoutManager = LinearLayoutManager(requireContext())
        vitalsAdapter = VitalSignsAdapter(vitalItems, apiSdf, uiSdf)
        recyclerVitals.adapter = vitalsAdapter

        // Populate header
        val name = arguments?.getString(ARG_NAME).orEmpty()
        val mrn = arguments?.getString(ARG_MRN).orEmpty()
        val ageSex = arguments?.getString(ARG_AGE_SEX).orEmpty()
        val ward = arguments?.getString(ARG_WARD).orEmpty()
        val bedNo = arguments?.getString(ARG_BED_NO).orEmpty()
        val admission = arguments?.getString(ARG_ADMISSION_DATE).orEmpty()
        val contact = arguments?.getString(ARG_CONTACT).orEmpty()
        val attending = arguments?.getString(ARG_ATTENDING).orEmpty()
        val address = arguments?.getString(ARG_ADDRESS).orEmpty()
        val status = arguments?.getString(ARG_STATUS).orEmpty()
        val admittingDx = arguments?.getString(ARG_ADMITTING_DIAGNOSIS).orEmpty()

        tvName.text = name
        tvMrnAgeSex.text = "$mrn • $ageSex"
        tvUnitWard.text = ward
        tvBedNo.text = bedNo
        tvAdmissionDate.text = admission
        tvContact.text = contact
        tvAttending.text = attending
        tvAddress.text = address
        tvAdmittingDx.text =
            if (admittingDx.isBlank() || admittingDx == "Not specified") {
                "Admitting Diagnosis: Not specified"
            } else {
                " $admittingDx"
            }

        // Convert patient status to lowercase and use directly
        val headerStatus = status.lowercase(Locale.getDefault())

// Apply the pill styling
        styleStatusHeader(chipStatus, headerStatus)


        tvAvatarInitial.text = name.firstOrNull()?.uppercaseChar()?.toString() ?: "?"

        btnBack.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        if (patientId == 0 || facultyId == 0) {
            Toast.makeText(requireContext(), "Missing IDs to load vitals.", Toast.LENGTH_SHORT)
                .show()
            return
        }

        loadVitalSigns(patientId, facultyId)
    }

    // ============================================================
    //   LOAD VITAL SIGNS (PHP backend → vitals.php?action=list)
    // ============================================================
    private fun loadVitalSigns(patientId: Int, facultyId: Int) {
        progress.isVisible = true
        tvEmpty.isVisible = false

        Thread {
            try {
                val fullUrl =
                    "$apiUrl?action=list&faculty_id=$facultyId&patient_id=$patientId&status=active&page=1&limit=50"

                val conn = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10000
                    readTimeout = 10000
                }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream.bufferedReader().use { it.readText() }
                conn.disconnect()

                if (code !in 200..299) {
                    showError("HTTP $code")
                    return@Thread
                }

                val root = JSONObject(body)
                val status = root.optString("status", "")
                if (status != "success") {
                    val msg = root.optString("message", "Failed to load vital signs")
                    showError(msg)
                    return@Thread
                }

                val dataObj = root.optJSONObject("data") ?: JSONObject()
                val itemsArr: JSONArray = dataObj.optJSONArray("items") ?: JSONArray()

                val rows = mutableListOf<VitalRow>()

                for (i in 0 until itemsArr.length()) {
                    val obj = itemsArr.optJSONObject(i) ?: continue

                    val id = obj.optInt("id", 0)
                    val takenAt = obj.optString("taken_at", "")

                    // map directly from vitals.php SELECT columns
                    val tempC     = obj.optString("temp_c", null)
                    val pulse     = obj.optString("heart_rate_bpm", null)
                    val resp      = obj.optString("resp_rate_cpm", null)
                    val bpSys     = obj.optString("bp_systolic", null)
                    val bpDia     = obj.optString("bp_diastolic", null)
                    val spo2      = obj.optString("spo2_pct", null)
                    val weightKg  = obj.optString("weight_kg", null)
                    val heightCm  = obj.optString("height_cm", null)
                    val bmiValue  = obj.optString("bmi", null)
                    val bsaValue  = obj.optString("bsa_m2", null)
                    val bmiClass  = obj.optString("bmi_category", null)
                    val painScore = obj.optString("pain_score", null)
                    val note      = obj.optString("remarks", null)

                    val rowStatus = "Recorded"

                    rows += VitalRow(
                        id = id,
                        takenAtRaw = takenAt,
                        tempC = tempC.nullIfBlank(),
                        pulse = pulse.nullIfBlank(),
                        resp = resp.nullIfBlank(),
                        bpSys = bpSys.nullIfBlank(),
                        bpDia = bpDia.nullIfBlank(),
                        spo2 = spo2.nullIfBlank(),
                        weightKg = weightKg.nullIfBlank(),
                        heightCm = heightCm.nullIfBlank(),
                        bmiValue = bmiValue.nullIfBlank(),
                        bmiClass = bmiClass.nullIfBlank(),
                        bsaValue = bsaValue.nullIfBlank(),
                        painScore = painScore.nullIfBlank(),
                        note = note.nullIfBlank(),
                        status = rowStatus
                    )
                }

                activity?.runOnUiThread {
                    progress.isVisible = false
                    renderVitalSigns(rows)
                }

            } catch (e: Exception) {
                e.printStackTrace()
                showError(e.message ?: "Unexpected error")
            }
        }.start()
    }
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

        when (status.lowercase()) {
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


    private fun renderVitalSigns(rows: List<VitalRow>) {
        vitalItems.clear()
        vitalItems.addAll(rows)
        vitalsAdapter.notifyDataSetChanged()

        tvEmpty.isVisible = rows.isEmpty()
        if (rows.isEmpty()) {
            tvEmpty.text = "No vital signs have been recorded yet."
        }
    }

    private fun buildSummaryLine(row: VitalRow): String {
        return buildString {
            if (!row.tempC.isNullOrBlank()) {
                append("Temp ${row.tempC}°C")
            }
            if (!row.pulse.isNullOrBlank()) {
                if (isNotEmpty()) append(" · ")
                append("HR ${row.pulse}")
            }
            if (!row.resp.isNullOrBlank()) {
                if (isNotEmpty()) append(" · ")
                append("RR ${row.resp}")
            }
            if (!row.bpSys.isNullOrBlank() && !row.bpDia.isNullOrBlank()) {
                if (isNotEmpty()) append(" · ")
                append("BP ${row.bpSys}/${row.bpDia}")
            }
            if (!row.spo2.isNullOrBlank()) {
                if (isNotEmpty()) append(" · ")
                append("SpO₂ ${row.spo2}%")
            }
        }
    }

    private fun formatDate(raw: String): String {
        if (raw.isBlank()) return "No time"
        return try {
            val d = apiSdf.parse(raw)
            if (d != null) uiSdf.format(d) else raw
        } catch (_: Exception) {
            raw
        }
    }

    private fun showError(msg: String) {
        activity?.runOnUiThread {
            progress.isVisible = false
            Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
            if (vitalItems.isEmpty()) {
                tvEmpty.text = "Unable to load vital signs."
                tvEmpty.isVisible = true
            }
        }
    }

    private fun String?.nullIfBlank(): String? =
        if (this == null || this.isBlank()) null else this
}

/* ============================================================
 *   RecyclerView Adapter – accordion rows
 * ============================================================
 */

private class VitalSignsAdapter(
    private val items: List<VitalSignsIndexFragment.VitalRow>,
    private val apiSdf: SimpleDateFormat,
    private val uiSdf: SimpleDateFormat
) : RecyclerView.Adapter<VitalSignsAdapter.VitalVH>() {

    // track which IDs are expanded
    private val expandedIds = mutableSetOf<Int>()

    inner class VitalVH(view: View) : RecyclerView.ViewHolder(view) {
        val rowHeader: View = view.findViewById(R.id.rowHeader)
        val vsBody: View = view.findViewById(R.id.vsBody)
        val imgToggle: ImageView = view.findViewById(R.id.imgToggle)

        val tvDateTime: TextView = view.findViewById(R.id.tvDateTime)
        val tvSummaryLine: TextView = view.findViewById(R.id.tvSummaryLine)
        val chipBmiSummary: TextView = view.findViewById(R.id.chipBmiSummary)
        val chipBsaSummary: TextView = view.findViewById(R.id.chipBsaSummary)
        val tvRemarksPreview: TextView = view.findViewById(R.id.tvRemarksPreview)

        val tvTemp: TextView = view.findViewById(R.id.tvTemp)
        val tvRespRate: TextView = view.findViewById(R.id.tvRespRate)
        val tvSpo2: TextView = view.findViewById(R.id.tvSpo2)
        val tvHeight: TextView = view.findViewById(R.id.tvHeight)
        val tvBmi: TextView = view.findViewById(R.id.tvBmi)
        val tvBsa: TextView = view.findViewById(R.id.tvBsa)
        val tvRemarksFull: TextView = view.findViewById(R.id.tvRemarksFull)

        val tvHeartRate: TextView = view.findViewById(R.id.tvHeartRate)
        val tvBloodPressure: TextView = view.findViewById(R.id.tvBloodPressure)
        val tvPainScore: TextView = view.findViewById(R.id.tvPainScore)
        val tvWeight: TextView = view.findViewById(R.id.tvWeight)
        val chipBmiCategory: TextView = view.findViewById(R.id.chipBmiCategory)

        val tvTakenAt: TextView = view.findViewById(R.id.tvTakenAt)
        val tvBmiClassificationFooter: TextView =
            view.findViewById(R.id.tvBmiClassificationFooter)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VitalVH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_vital_signs_index, parent, false)
        return VitalVH(v)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VitalVH, position: Int) {
        val row = items[position]

        val niceDate = try {
            val d = apiSdf.parse(row.takenAtRaw)
            if (d != null) uiSdf.format(d) else row.takenAtRaw
        } catch (_: Exception) {
            row.takenAtRaw
        }

        holder.tvDateTime.text = niceDate
        holder.tvSummaryLine.text = buildLocalSummary(row)

        // "Chip" summaries – now TextViews with pill backgrounds in dummy.xml
        val bmiSummary = buildString {
            if (!row.bmiValue.isNullOrBlank()) append("BMI ${row.bmiValue}")
            if (!row.bmiClass.isNullOrBlank()) {
                if (isNotEmpty()) append(" · ")
                append(row.bmiClass)
            }
        }.ifBlank { "BMI —" }
        holder.chipBmiSummary.text = bmiSummary

        holder.chipBsaSummary.text =
            if (!row.bsaValue.isNullOrBlank()) "BSA ${row.bsaValue} m²" else "BSA —"

        val remarkPreview = row.note?.take(40)?.let {
            if (it.length == 40) "$it…" else it
        }.orEmpty()
        holder.tvRemarksPreview.text =
            if (remarkPreview.isBlank()) "Remarks" else remarkPreview

        // left column
        holder.tvTemp.text = row.tempC?.let { "$it °C" } ?: "—"
        holder.tvRespRate.text = row.resp?.let { "$it cpm" } ?: "—"
        holder.tvSpo2.text = row.spo2?.let { "$it %" } ?: "—"
        holder.tvHeight.text = row.heightCm?.let { "$it cm" } ?: "—"
        holder.tvBmi.text = row.bmiValue?.let { "$it kg/m²" } ?: "—"
        holder.tvBsa.text = row.bsaValue?.let { "$it m²" } ?: "—"
        holder.tvRemarksFull.text = row.note ?: "—"

        // right column
        holder.tvHeartRate.text = row.pulse?.let { "$it bpm" } ?: "—"
        holder.tvBloodPressure.text =
            if (!row.bpSys.isNullOrBlank() && !row.bpDia.isNullOrBlank())
                "${row.bpSys}/${row.bpDia}"
            else
                "—"
        holder.tvPainScore.text = row.painScore ?: "—"
        holder.tvWeight.text = row.weightKg?.let { "$it kg" } ?: "—"
        holder.chipBmiCategory.text = row.bmiClass ?: "—"

        holder.tvTakenAt.text = "Taken at $niceDate"
        holder.tvBmiClassificationFooter.text =
            "BMI classification: ${row.bmiClass ?: "—"}"

        // accordion state
        val expanded = expandedIds.contains(row.id)
        holder.vsBody.isVisible = expanded
        holder.imgToggle.rotation = if (expanded) 0f else 180f

        holder.rowHeader.setOnClickListener {
            val nowExpanded = !expandedIds.contains(row.id)
            if (nowExpanded) expandedIds.add(row.id) else expandedIds.remove(row.id)

            holder.vsBody.isVisible = nowExpanded
            holder.imgToggle.animate()
                .rotation(if (nowExpanded) 0f else 180f)
                .setDuration(200)
                .setInterpolator(AccelerateDecelerateInterpolator())
                .start()
        }
    }

    private fun buildLocalSummary(row: VitalSignsIndexFragment.VitalRow): String {
        return buildString {
            if (!row.tempC.isNullOrBlank()) append("Temp ${row.tempC}°C")
            if (!row.pulse.isNullOrBlank()) {
                if (isNotEmpty()) append(" · ")
                append("HR ${row.pulse}")
            }
            if (!row.resp.isNullOrBlank()) {
                if (isNotEmpty()) append(" · ")
                append("RR ${row.resp}")
            }
            if (!row.bpSys.isNullOrBlank() && !row.bpDia.isNullOrBlank()) {
                if (isNotEmpty()) append(" · ")
                append("BP ${row.bpSys}/${row.bpDia}")
            }
            if (!row.spo2.isNullOrBlank()) {
                if (isNotEmpty()) append(" · ")
                append("SpO₂ ${row.spo2}%")
            }
        }
    }
}
