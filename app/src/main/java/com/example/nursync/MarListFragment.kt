package com.example.nursync.chartings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable

import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.nursync.R
import com.google.android.material.card.MaterialCardView
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale

class MarListFragment : Fragment(R.layout.fragment_mar_index) {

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
        ): MarListFragment {
            return MarListFragment().apply {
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

    // One row from chartings_mar
    data class MarRow(
        val id: Int,
        val scheduledTimeRaw: String?,
        val administeredAtRaw: String?,
        val drugName: String?,
        val dose: String?,
        val route: String?,
        val frequency: String?,
        val status: String?,
        val givenBy: String?,
        val indication: String?,
        val remarks: String?,
        val createdAtRaw: String?,
        val updatedAtRaw: String?
    )

    private val apiUrl = "https://nursync.online/api/v1/chartings/mar.php"

    private lateinit var progress: ProgressBar
    private lateinit var tvEmpty: TextView
    private lateinit var recyclerMar: RecyclerView

    private val apiSdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    private val uiSdfDateTime = SimpleDateFormat("MMM d, yyyy · hh:mma", Locale.getDefault())

    private val marItems = mutableListOf<MarRow>()
    private lateinit var marAdapter: MarAdapter

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val patientId = arguments?.getInt(ARG_PATIENT_ID) ?: 0
        val facultyId = arguments?.getInt(ARG_FACULTY_ID) ?: 0

        // Header views
        val tvPageTitle: TextView = view.findViewById(R.id.tvPageTitle)
        val tvPageSubtitle: TextView = view.findViewById(R.id.tvPageSubtitle)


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

        progress = view.findViewById(R.id.progressMar)
        tvEmpty = view.findViewById(R.id.tvEmptyMar)
        recyclerMar = view.findViewById(R.id.recyclerMar)

        // Page header labels
        tvPageTitle.text = "Medication Administration Record (MAR)"
        tvPageSubtitle.text =
            "View medication administration entries (dose, route, frequency, schedule, and status) for this patient."

        recyclerMar.layoutManager = LinearLayoutManager(requireContext())
        marAdapter = MarAdapter(marItems, apiSdf, uiSdfDateTime)
        recyclerMar.adapter = marAdapter

        // Populate patient header
        val name = arguments?.getString(ARG_NAME).orEmpty()
        val mrn = arguments?.getString(ARG_MRN).orEmpty()
        val ageSex = arguments?.getString(ARG_AGE_SEX).orEmpty()
        val ward = arguments?.getString(ARG_WARD).orEmpty()
        val bedNo = arguments?.getString(ARG_BED_NO).orEmpty()
        val admission = arguments?.getString(ARG_ADMISSION_DATE).orEmpty()
        val contact = arguments?.getString(ARG_CONTACT).orEmpty()
        val attending = arguments?.getString(ARG_ATTENDING).orEmpty()
        val address = arguments?.getString(ARG_ADDRESS).orEmpty()
        val admittingDx = arguments?.getString(ARG_ADMITTING_DIAGNOSIS).orEmpty()

        val status = arguments?.getString(ARG_STATUS).orEmpty()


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

// Use raw status string (Active / Discharged / Archived) and style it
        val headerStatus = status.lowercase(Locale.getDefault())
        styleStatusHeader(chipStatus, headerStatus)

        tvAvatarInitial.text = name.firstOrNull()?.uppercaseChar()?.toString() ?: "?"



        if (patientId == 0 || facultyId == 0) {
            Toast.makeText(requireContext(), "Missing IDs to load MAR.", Toast.LENGTH_SHORT).show()
            return
        }

        loadMar(patientId, facultyId)
    }

    // ============================================================
    //   LOAD MAR (PHP backend → mar.php?action=list)
    // ============================================================
    private fun loadMar(patientId: Int, facultyId: Int) {
        progress.isVisible = true
        tvEmpty.isVisible = false

        Thread {
            try {
                val fullUrl =
                    "$apiUrl?action=list&faculty_id=$facultyId&patient_id=$patientId&page=1&limit=50"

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
                    val msg = root.optString("message", "Failed to load MAR")
                    showError(msg)
                    return@Thread
                }

                val dataObj = root.optJSONObject("data") ?: JSONObject()
                val itemsArr: JSONArray = dataObj.optJSONArray("items") ?: JSONArray()

                val rows = mutableListOf<MarRow>()

                for (i in 0 until itemsArr.length()) {
                    val obj = itemsArr.optJSONObject(i) ?: continue

                    rows += MarRow(
                        id = obj.optInt("id", 0),
                        scheduledTimeRaw = obj.optString("scheduled_time", null).nullIfBlank(),
                        administeredAtRaw = obj.optString("administered_at", null).nullIfBlank(),
                        drugName = obj.optString("drug_name", null).nullIfBlank(),
                        dose = obj.optString("dose", null).nullIfBlank(),
                        route = obj.optString("route", null).nullIfBlank(),
                        frequency = obj.optString("frequency", null).nullIfBlank(),
                        status = obj.optString("status", null).nullIfBlank(),
                        givenBy = obj.optString("given_by", null).nullIfBlank(),
                        indication = obj.optString("indication", null).nullIfBlank(),
                        remarks = obj.optString("remarks", null).nullIfBlank(),
                        createdAtRaw = obj.optString("created_at", null).nullIfBlank(),
                        updatedAtRaw = obj.optString("updated_at", null).nullIfBlank()
                    )
                }

                activity?.runOnUiThread {
                    progress.isVisible = false
                    renderMar(rows)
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

    private fun renderMar(rows: List<MarRow>) {
        marItems.clear()
        marItems.addAll(rows)
        marAdapter.notifyDataSetChanged()

        tvEmpty.isVisible = rows.isEmpty()
        if (rows.isEmpty()) {
            tvEmpty.text = "No MAR records have been recorded yet."
        }
    }

    private fun showError(msg: String) {
        activity?.runOnUiThread {
            progress.isVisible = false
            Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
            if (marItems.isEmpty()) {
                tvEmpty.text = "Unable to load MAR records."
                tvEmpty.isVisible = true
            }
        }
    }

    private fun String?.nullIfBlank(): String? =
        if (this == null || this.isBlank()) null else this
}

/* ============================================================
 *   RecyclerView Adapter – accordion MAR rows
 * ============================================================
 */

private class MarAdapter(
    private val items: List<MarListFragment.MarRow>,
    private val apiSdf: SimpleDateFormat,
    private val uiSdf: SimpleDateFormat
) : RecyclerView.Adapter<MarAdapter.MarVH>() {

    // which rows are expanded
    private val expandedIds = mutableSetOf<Int>()

    inner class MarVH(view: View) : RecyclerView.ViewHolder(view) {
        val container: MaterialCardView = view as MaterialCardView

        val rowHeader: View = view.findViewById(R.id.rowHeader)
        val imgStatusIcon: ImageView = view.findViewById(R.id.imgStatusIcon)
        val imgToggle: ImageView = view.findViewById(R.id.imgToggle)

        val tvDrugLine: TextView = view.findViewById(R.id.tvDrugLine)
        val tvDoseMeta: TextView = view.findViewById(R.id.tvDoseMeta)

        // ✅ these are now TextView, not Chip
        val chipRoute: TextView = view.findViewById(R.id.chipRoute)
        val chipFrequency: TextView = view.findViewById(R.id.chipFrequency)
        val chipStatus: TextView = view.findViewById(R.id.chipStatus)

        val tvScheduleLine: TextView = view.findViewById(R.id.tvScheduleLine)

        val marBody: View = view.findViewById(R.id.marBody)
        val tvIndication: TextView = view.findViewById(R.id.tvIndication)
        val tvGivenBy: TextView = view.findViewById(R.id.tvGivenBy)
        val tvRemarks: TextView = view.findViewById(R.id.tvRemarks)
        val tvFooterUpdatedAt: TextView = view.findViewById(R.id.tvFooterUpdatedAt)
        val tvFooterStatus: TextView = view.findViewById(R.id.tvFooterStatus)
    }


    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MarVH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_mar_index, parent, false)
        return MarVH(v)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: MarVH, position: Int) {
        val row = items[position]

        // Main drug line
        val doseText = row.dose ?: ""
        val routeText = row.route ?: ""
        holder.tvDrugLine.text = buildString {
            if (doseText.isNotBlank()) append(doseText)
            if (routeText.isNotBlank()) {
                if (isNotEmpty()) append(" ")
                append(routeText.lowercase(Locale.getDefault()))
            }
            if (isBlank()) append("Medication")
        }

        // Dose meta – for now just show frequency if present
        holder.tvDoseMeta.text =
            if (!row.frequency.isNullOrBlank()) row.frequency else ""

        // Route / freq "chips" (now plain TextViews)
        holder.chipRoute.text = if (routeText.isNotBlank()) routeText else "—"
        holder.chipFrequency.text =
            if (!row.frequency.isNullOrBlank()) row.frequency else "—"

        // Status label
        val status = (row.status ?: "").ifBlank { "Unknown" }
        holder.chipStatus.text = status
        // If you want pill bg: holder.chipStatus.setBackgroundResource(R.drawable.bg_status_pill)

        // Schedule line
        val sched = formatDate(row.scheduledTimeRaw)
        val given = formatDate(row.administeredAtRaw)
        holder.tvScheduleLine.text = buildString {
            append("Scheduled: ")
            append(if (sched.isNotBlank()) sched else "—")
            append(" · Given: ")
            append(if (given.isNotBlank()) given else "—")
        }

        // Body content
        holder.tvIndication.text =
            if (!row.indication.isNullOrBlank()) row.indication else "—"
        holder.tvGivenBy.text =
            if (!row.givenBy.isNullOrBlank()) row.givenBy else "—"
        holder.tvRemarks.text =
            if (!row.remarks.isNullOrBlank()) row.remarks else "—"

        val updated = formatDate(row.updatedAtRaw)
        holder.tvFooterUpdatedAt.text =
            if (updated.isNotBlank())
                "Last updated $updated"
            else
                "Last updated —"

        holder.tvFooterStatus.text = "Administration status: $status"

        // Accordion state
        val expanded = expandedIds.contains(row.id)
        holder.marBody.isVisible = expanded
        holder.imgToggle.rotation = if (expanded) 0f else 180f

        holder.rowHeader.setOnClickListener {
            val nowExpanded = !expandedIds.contains(row.id)
            if (nowExpanded) expandedIds.add(row.id) else expandedIds.remove(row.id)

            holder.marBody.isVisible = nowExpanded
            holder.imgToggle.animate()
                .rotation(if (nowExpanded) 0f else 180f)
                .setDuration(200)
                .setInterpolator(AccelerateDecelerateInterpolator())
                .start()
        }
    }

    private fun formatDate(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return try {
            val d = apiSdf.parse(raw)
            if (d != null) uiSdf.format(d) else raw
        } catch (_: Exception) {
            raw
        }
    }
}
