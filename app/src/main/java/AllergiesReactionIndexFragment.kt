package com.example.nursync.chartings

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.nursync.R
import com.google.android.material.card.MaterialCardView
// ⛔ removed: import com.google.android.material.chip.Chip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Allergies & Reaction index (accordion style)
 *
 * Layout: fragment_allergies_reaction_index.xml
 * Item:   item_allergies_reaction_index.xml
 */
class AllergiesReactionIndexFragment : Fragment(R.layout.fragment_allergies_reaction_index) {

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

        private const val ALLERGIES_API_URL =
            "https://nursync.online/api/v1/chartings/allergies_reaction.php"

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
        ): AllergiesReactionIndexFragment {
            val f = AllergiesReactionIndexFragment()
            f.arguments = bundleOf(
                ARG_PATIENT_ID to patientId,
                ARG_FACULTY_ID to facultyId,
                ARG_NAME to name,
                ARG_MRN to mrn,
                ARG_AGE_SEX to ageSex,
                ARG_WARD to ward,
                ARG_BED_NO to bedNo,
                ARG_ADMISSION_DATE to admissionDate,
                ARG_CONTACT to contact,
                ARG_ADDRESS to address,
                ARG_ATTENDING to attending,
                ARG_STATUS to status,
                ARG_ADMITTING_DX to admittingDx
            )
            return f
        }
    }

    // -----------------------------
    // Data model
    // -----------------------------
    data class AllergyReactionItem(
        val id: Int,
        val allergen: String,
        val reaction: String,
        val severity: String,
        val dateObservedRaw: String?,
        val notes: String,
        val actionTaken: String,
        val isArchived: Boolean,
        val createdAtRaw: String?,
        var isExpanded: Boolean = false
    ) {
        fun formattedDateObserved(): String {
            if (dateObservedRaw.isNullOrBlank()) return "—"
            return try {
                val src = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                val dst = SimpleDateFormat("MMM dd, yyyy", Locale.US)
                dst.format(src.parse(dateObservedRaw)!!)
            } catch (_: Exception) {
                dateObservedRaw
            }
        }

        fun formattedRecordedAt(): String {
            if (createdAtRaw.isNullOrBlank()) return ""
            return try {
                val src = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                val dst = SimpleDateFormat("MMM dd, yyyy", Locale.US)
                dst.format(src.parse(createdAtRaw)!!)
            } catch (_: Exception) {
                createdAtRaw
            }
        }
    }

    // -----------------------------
    // Adapter + ViewHolder
    // -----------------------------
    class AllergiesReactionAdapter(
        private val items: MutableList<AllergyReactionItem>
    ) : RecyclerView.Adapter<AllergiesReactionAdapter.AllergyVH>() {

        inner class AllergyVH(view: View) : RecyclerView.ViewHolder(view) {
            val card: MaterialCardView = view.findViewById(R.id.cardAllergy)
            val tvAllergenTitle: TextView = view.findViewById(R.id.tvAllergenTitle)
            val tvSeverityChip: TextView = view.findViewById(R.id.tvSeverityChip)
            val tvDateObserved: TextView = view.findViewById(R.id.tvDateObserved)
            val tvReactionShort: TextView = view.findViewById(R.id.tvReactionShort)

            val imgExpand: View = view.findViewById(R.id.imgExpand)
            val viewDivider: View = view.findViewById(R.id.viewDivider)
            val layoutDetails: View = view.findViewById(R.id.layoutDetails)

            val tvAllergenDetail: TextView = view.findViewById(R.id.tvAllergenDetail)
            val tvDateObservedDetail: TextView = view.findViewById(R.id.tvDateObservedDetail)
            val tvReactionDetail: TextView = view.findViewById(R.id.tvReactionDetail)
            val tvActionsTaken: TextView = view.findViewById(R.id.tvActionsTaken)
            val tvNotes: TextView = view.findViewById(R.id.tvNotes)
            val tvSeverityDetail: TextView = view.findViewById(R.id.tvSeverityDetail)
            val tvRecordedAt: TextView = view.findViewById(R.id.tvRecordedAt)

            val headerLayout: View = view.findViewById(R.id.layoutHeader)
        }

        override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): AllergyVH {
            val view = android.view.LayoutInflater.from(parent.context)
                .inflate(R.layout.item_allergies_reaction_index, parent, false)
            return AllergyVH(view)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: AllergyVH, position: Int) {
            val item = items[position]

            holder.tvAllergenTitle.text = item.allergen.ifBlank { "Unnamed allergen" }
            holder.tvReactionShort.text = item.reaction.ifBlank { "—" }
            holder.tvDateObserved.text = item.formattedDateObserved()

            holder.tvAllergenDetail.text = item.allergen.ifBlank { "—" }
            holder.tvDateObservedDetail.text = item.formattedDateObserved()
            holder.tvReactionDetail.text = item.reaction.ifBlank { "—" }
            holder.tvActionsTaken.text = item.actionTaken.ifBlank { "—" }
            holder.tvNotes.text = item.notes.ifBlank { "—" }
            holder.tvSeverityDetail.text = item.severity.ifBlank { "Not specified" }
            val recordedAt = item.formattedRecordedAt()
            holder.tvRecordedAt.text =
                if (recordedAt.isNotBlank()) "Recorded: $recordedAt" else ""

            styleSeverity(holder.tvSeverityChip, holder.tvSeverityDetail, item.severity)

            // Expanded / collapsed state
            if (item.isExpanded) {
                holder.layoutDetails.visibility = View.VISIBLE
                holder.viewDivider.visibility = View.VISIBLE
                holder.imgExpand.animate()
                    .rotation(180f)
                    .setDuration(150)
                    .setInterpolator(AccelerateDecelerateInterpolator())
                    .start()
            } else {
                holder.layoutDetails.visibility = View.GONE
                holder.viewDivider.visibility = View.GONE
                holder.imgExpand.animate()
                    .rotation(0f)
                    .setDuration(150)
                    .setInterpolator(AccelerateDecelerateInterpolator())
                    .start()
            }

            val toggleListener = View.OnClickListener {
                item.isExpanded = !item.isExpanded
                notifyItemChanged(position)
            }

            holder.headerLayout.setOnClickListener(toggleListener)
            holder.card.setOnClickListener(toggleListener)
            holder.imgExpand.setOnClickListener(toggleListener)
        }

        private fun styleSeverity(chip: TextView, label: TextView, severityRaw: String) {
            val sev = severityRaw.trim().lowercase(Locale.getDefault())
            val (bgColor, textColor) = when {
                sev.contains("severe") || sev.contains("anaphyl") ->
                    0xFFFEE2E2.toInt() to 0xFFB91C1C.toInt()
                sev.contains("moderate") ->
                    0xFFFFF7ED.toInt() to 0xFFC05621.toInt()
                sev.contains("mild") || sev.contains("low") ->
                    0xFFEFF6FF.toInt() to 0xFF1D4ED8.toInt()
                else ->
                    0xFFF3F4F6.toInt() to 0xFF4B5563.toInt()
            }

            chip.setBackgroundColor(bgColor)
            chip.setTextColor(textColor)
            chip.typeface = Typeface.DEFAULT_BOLD

            label.setTextColor(textColor)
            label.typeface = Typeface.DEFAULT_BOLD
        }

        fun replaceAll(newItems: List<AllergyReactionItem>) {
            items.clear()
            items.addAll(newItems)
            notifyDataSetChanged()
        }
    }

    // -----------------------------
    // Fragment fields
    // -----------------------------
    private var patientId: Int = -1
    private var facultyId: Int = -1

    private lateinit var recycler: RecyclerView
    private lateinit var adapter: AllergiesReactionAdapter
    private lateinit var progress: ProgressBar
    private lateinit var tvEmpty: TextView

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Arguments
        val args = requireArguments()
        patientId = args.getInt(ARG_PATIENT_ID)
        facultyId = args.getInt(ARG_FACULTY_ID)

        val name = args.getString(ARG_NAME).orEmpty()
        val mrn = args.getString(ARG_MRN).orEmpty()
        val ageSex = args.getString(ARG_AGE_SEX).orEmpty()
        val ward = args.getString(ARG_WARD).orEmpty()
        val bedNo = args.getString(ARG_BED_NO).orEmpty()
        val admissionDate = args.getString(ARG_ADMISSION_DATE).orEmpty()
        val contact = args.getString(ARG_CONTACT).orEmpty()
        val address = args.getString(ARG_ADDRESS).orEmpty()
        val attending = args.getString(ARG_ATTENDING).orEmpty()
        val status = args.getString(ARG_STATUS).orEmpty()
        val admittingDx = args.getString(ARG_ADMITTING_DX).orEmpty()

        // Page header
        view.findViewById<TextView>(R.id.tvPageTitle).text = "Allergies & Reactions"
        view.findViewById<TextView>(R.id.tvPageSubtitle).text =
            "Review documented allergen triggers, reactions, severity, and actions taken for this patient."

        // Patient header
        val tvStatusHeader: TextView = view.findViewById(R.id.chipStatusHeader)
        val effectiveStatus = status.ifBlank { "Active" }
        styleStatusHeader(tvStatusHeader, effectiveStatus)

        view.findViewById<TextView>(R.id.tvPatientName).text = name
        view.findViewById<TextView>(R.id.tvMrnAgeSex).text =
            "MRN: $mrn • $ageSex"
        view.findViewById<TextView>(R.id.tvUnitBedHeader).text =
            if (bedNo.isNotBlank()) "$ward • Bed $bedNo" else ward
        view.findViewById<TextView>(R.id.tvAdmissionDateHeader).text = admissionDate
        view.findViewById<TextView>(R.id.tvBedNoHeader).text = bedNo
        view.findViewById<TextView>(R.id.tvContactHeader).text =
            if (contact.isNotBlank()) contact else "—"
        view.findViewById<TextView>(R.id.tvAttendingHeader).text =
            if (attending.isNotBlank()) attending else "—"
        view.findViewById<TextView>(R.id.tvAddressHeader).text =
            if (address.isNotBlank()) address else "—"

        view.findViewById<TextView>(R.id.tvAdmittingDx).text =
            if (admittingDx.isNotBlank())
                " $admittingDx"
            else
                "Admitting Diagnosis: Not specified"

        // Avatar initial
        val tvAvatarInitial: TextView = view.findViewById(R.id.tvAvatarInitial)
        tvAvatarInitial.text = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "P"

        // Recycler + loading/empty
        recycler = view.findViewById(R.id.recyclerAllergies)
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.setHasFixedSize(false)
        recycler.isNestedScrollingEnabled = false

        adapter = AllergiesReactionAdapter(mutableListOf())
        recycler.adapter = adapter

        progress = view.findViewById(R.id.progressAllergies)
        tvEmpty = view.findViewById(R.id.tvEmptyAllergies)
        tvEmpty.text = "No allergies or reactions have been recorded yet."

        // Finally, load data
        fetchAllergies()
    }

    private fun fetchAllergies() {
        progress.visibility = View.VISIBLE
        tvEmpty.visibility = View.GONE

        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val urlStr =
                        "$ALLERGIES_API_URL?faculty_id=$facultyId&patient_id=$patientId&include_archived=0"
                    val url = URL(urlStr)
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 10000
                        readTimeout = 10000
                    }

                    val code = conn.responseCode
                    val reader = if (code in 200..299) {
                        BufferedReader(InputStreamReader(conn.inputStream))
                    } else {
                        BufferedReader(InputStreamReader(conn.errorStream ?: conn.inputStream))
                    }
                    val sb = StringBuilder()
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        sb.append(line)
                    }
                    reader.close()
                    conn.disconnect()

                    code to sb.toString()
                } catch (e: Exception) {
                    -1 to (e.message ?: "Unknown error")
                }
            }

            progress.visibility = View.GONE

            val (statusCode, body) = result
            if (statusCode == -1) {
                Toast.makeText(requireContext(), "Network error: $body", Toast.LENGTH_LONG).show()
                tvEmpty.visibility = View.VISIBLE
                return@launch
            }

            try {
                val json = JSONObject(body)
                val ok = json.optBoolean("status", false)
                if (!ok) {
                    val msg = json.optString("message", "Failed to load allergies.")
                    Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
                    tvEmpty.visibility = View.VISIBLE
                    return@launch
                }

                val dataArr: JSONArray = json.optJSONArray("data") ?: JSONArray()
                val list = mutableListOf<AllergyReactionItem>()
                for (i in 0 until dataArr.length()) {
                    val o = dataArr.getJSONObject(i)
                    val item = AllergyReactionItem(
                        id = o.optInt("id"),
                        allergen = o.optString("allergen"),
                        reaction = o.optString("reaction"),
                        severity = o.optString("severity"),
                        dateObservedRaw = o.optString("date_observed"),
                        notes = o.optString("notes"),
                        actionTaken = o.optString("action_taken"),
                        isArchived = o.optInt("is_archived", 0) == 1,
                        createdAtRaw = o.optString("created_at")
                    )
                    list.add(item)
                }

                if (list.isEmpty()) {
                    tvEmpty.visibility = View.VISIBLE
                } else {
                    tvEmpty.visibility = View.GONE
                }
                adapter.replaceAll(list)

            } catch (e: Exception) {
                Toast.makeText(
                    requireContext(),
                    "Parse error: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
                tvEmpty.visibility = View.VISIBLE
            }
        }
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
