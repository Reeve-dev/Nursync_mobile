// TreatmentIndexFragment.kt
@file:Suppress("SetTextI18n")

package com.example.nursync.chartings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.nursync.R
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.Dispatchers
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import java.util.Locale
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/* ----------------------------------------------------------
 * Data models – must match your JSON fields
 * ---------------------------------------------------------- */

data class TreatmentRecord(
    val id: Int,
    val patient_id: Int,
    val faculty_id: Int,
    val procedure_name: String,
    val indication: String?,
    val details: String?,          // notes / steps
    val outcome: String?,
    val complications: String?,
    val performed_at_display: String?, // <- nullable
    val performed_by_label: String?    // <- nullable
)


data class TreatmentListResponse(
    val status: String,
    val message: String? = null,
    val items: List<TreatmentRecord>? = null
)

/* ----------------------------------------------------------
 * Fragment
 * ---------------------------------------------------------- */

class TreatmentIndexFragment : Fragment(R.layout.fragment_treatment_index) {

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
        ): TreatmentIndexFragment {
            return TreatmentIndexFragment().apply {
                arguments = Bundle().apply {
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
            }
        }
    }

    // uses the existing TreatmentModule / TreatmentApi defined in another file
    private val api by lazy { TreatmentModule.api(requireContext()) }

    // Args
    private var patientId: Int = 0
    private var facultyId: Int = 0

    // Header views
    private lateinit var tvPageTitle: TextView
    private lateinit var tvPageSubtitle: TextView


   private lateinit var chipStatusHeader: TextView
    private lateinit var tvAvatarInitial: TextView
    private lateinit var tvPatientName: TextView
    private lateinit var tvMrnAgeSex: TextView
    private lateinit var tvUnitBedHeader: TextView
    private lateinit var tvAdmissionDateHeader: TextView
    private lateinit var tvBedNoHeader: TextView
    private lateinit var tvContactHeader: TextView
    private lateinit var tvAttendingHeader: TextView
    private lateinit var tvAddressHeader: TextView
    private lateinit var tvAdmittingDx: TextView

    // List views
    private lateinit var recycler: RecyclerView
    private lateinit var progress: ProgressBar
    private lateinit var tvEmpty: TextView

    private val adapter = TreatmentIndexAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let { args ->
            patientId = args.getInt(ARG_PATIENT_ID)
            facultyId = args.getInt(ARG_FACULTY_ID)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        bindViews(view)
        bindHeaderFromArgs()
        setupRecycler()
        loadTreatments()
    }

    private fun bindViews(view: View) {
        tvPageTitle = view.findViewById(R.id.tvPageTitle)
        tvPageSubtitle = view.findViewById(R.id.tvPageSubtitle)


        chipStatusHeader = view.findViewById(R.id.chipStatusHeader)
        tvAvatarInitial = view.findViewById(R.id.tvAvatarInitial)
        tvPatientName = view.findViewById(R.id.tvPatientName)
        tvMrnAgeSex = view.findViewById(R.id.tvMrnAgeSex)
        tvUnitBedHeader = view.findViewById(R.id.tvUnitBedHeader)
        tvAdmissionDateHeader = view.findViewById(R.id.tvAdmissionDateHeader)
        tvBedNoHeader = view.findViewById(R.id.tvBedNoHeader)
        tvContactHeader = view.findViewById(R.id.tvContactHeader)
        tvAttendingHeader = view.findViewById(R.id.tvAttendingHeader)
        tvAddressHeader = view.findViewById(R.id.tvAddressHeader)
        tvAdmittingDx = view.findViewById(R.id.tvAdmittingDx)

        recycler = view.findViewById(R.id.recyclertreatment)
        progress = view.findViewById(R.id.progresstreatment)
        tvEmpty = view.findViewById(R.id.tvEmptytreatment)

        tvPageTitle.text = "Treatments / Procedures"
        tvPageSubtitle.text =
            "View recorded treatment and procedure notes documenting wound care, IV therapy, and other interventions."


    }

    private fun bindHeaderFromArgs() {
        val args = requireArguments()

        val name = args.getString(ARG_NAME, "Lastname, Firstname")
        val mrn = args.getString(ARG_MRN, "—")
        val ageSex = args.getString(ARG_AGE_SEX, "Age: — • Sex: —")
        val ward = args.getString(ARG_WARD, "—")
        val bedNo = args.getString(ARG_BED_NO, "—")
        val admission = args.getString(ARG_ADMISSION_DATE, "—")
        val contact = args.getString(ARG_CONTACT, "—")
        val address = args.getString(ARG_ADDRESS, "—")
        val attending = args.getString(ARG_ATTENDING, "—")
        val status = args.getString(ARG_STATUS, "Active")
        val admittingDx = args.getString(ARG_ADMITTING_DX, "Admitting Diagnosis: Not specified")

        // Avatar – first letter of name
        tvAvatarInitial.text = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"

        tvPatientName.text = name
        tvMrnAgeSex.text = "MRN: $mrn • $ageSex"
        tvUnitBedHeader.text = ward
        tvAdmissionDateHeader.text = admission
        tvBedNoHeader.text = bedNo
        tvContactHeader.text = contact
        tvAttendingHeader.text = attending
        tvAddressHeader.text = address
        tvAdmittingDx.text = admittingDx

// Normalize and style the status pill
        val headerStatus = status.lowercase(Locale.getDefault())
        styleStatusHeader(chipStatusHeader, headerStatus)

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

    private fun setupRecycler() {
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter
    }

    private fun loadTreatments() {
        progress.visibility = View.VISIBLE
        tvEmpty.visibility = View.GONE

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val resp = api.listTreatments(
                    patientId = patientId,
                    facultyId = facultyId
                )

                withContext(Dispatchers.Main) {
                    progress.visibility = View.GONE

                    if (resp.status == "ok") {
                        val items = resp.items.orEmpty()
                        if (items.isEmpty()) {
                            tvEmpty.text = "No treatment / procedure records yet."
                            tvEmpty.visibility = View.VISIBLE
                            adapter.submitList(emptyList())
                        } else {
                            tvEmpty.visibility = View.GONE
                            adapter.submitList(items)
                        }
                    } else {
                        tvEmpty.text = resp.message ?: "Unable to load treatment records."
                        tvEmpty.visibility = View.VISIBLE
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    progress.visibility = View.GONE
                    tvEmpty.text = "Network error: ${e.localizedMessage}"
                    tvEmpty.visibility = View.VISIBLE
                }
            }
        }
    }
}

/* ----------------------------------------------------------
 * RecyclerView Adapter with accordion behavior
 * ---------------------------------------------------------- */

class TreatmentIndexAdapter :
    RecyclerView.Adapter<TreatmentIndexAdapter.TreatmentViewHolder>() {

    private val items: MutableList<TreatmentRecord> = mutableListOf()
    private val expandedPositions: MutableSet<Int> = mutableSetOf()

    fun submitList(newItems: List<TreatmentRecord>) {
        items.clear()
        items.addAll(newItems)
        expandedPositions.clear()
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TreatmentViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_treatment_index, parent, false)
        return TreatmentViewHolder(view)
    }

    override fun onBindViewHolder(holder: TreatmentViewHolder, position: Int) {
        val item = items[position]
        val isExpanded = expandedPositions.contains(position)
        holder.bind(item, isExpanded)

        holder.headerRow.setOnClickListener { toggleExpanded(position) }
        holder.cardRoot.setOnClickListener { toggleExpanded(position) }
    }

    override fun getItemCount(): Int = items.size

    private fun toggleExpanded(position: Int) {
        if (expandedPositions.contains(position)) {
            expandedPositions.remove(position)
        } else {
            expandedPositions.add(position)
        }
        notifyItemChanged(position)
    }

    inner class TreatmentViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val cardRoot: View = itemView.findViewById(R.id.cardRoot)
        val headerRow: View = itemView.findViewById(R.id.headerRow)
        private val ivExpand: ImageView = itemView.findViewById(R.id.ivExpand)

        private val tvProcedureName: TextView = itemView.findViewById(R.id.tvProcedureName)
        private val tvMeta: TextView = itemView.findViewById(R.id.tvMeta)
        private val tvIndication: TextView = itemView.findViewById(R.id.tvIndication)

        private val containerDetails: View = itemView.findViewById(R.id.containerDetails)
        private val tvNotes: TextView = itemView.findViewById(R.id.tvNotes)
        private val tvOutcome: TextView = itemView.findViewById(R.id.tvOutcome)
        private val tvComplications: TextView = itemView.findViewById(R.id.tvComplications)
        private val tvFooterPerformedAt: TextView = itemView.findViewById(R.id.tvFooterPerformedAt)
        private val tvFooterPerformedBy: TextView = itemView.findViewById(R.id.tvFooterPerformedBy)

        fun bind(item: TreatmentRecord, isExpanded: Boolean) {
            tvProcedureName.text = item.procedure_name
            tvIndication.text =
                if (item.indication.isNullOrBlank()) "Indication: —"
                else "Indication: ${item.indication}"

            val performedAt = item.performed_at_display
                ?.takeIf { it.isNotBlank() }
                ?: "Date/time not specified"

            val performedBy = item.performed_by_label
                ?.takeIf { it.isNotBlank() }
                ?: "—"

            tvMeta.text = "$performedAt  ·  By $performedBy"

            tvNotes.text = item.details?.takeIf { it.isNotBlank() } ?: "—"
            tvOutcome.text = item.outcome?.takeIf { it.isNotBlank() } ?: "—"
            tvComplications.text = item.complications?.takeIf { it.isNotBlank() } ?: "—"

            tvFooterPerformedAt.text = performedAt
            tvFooterPerformedBy.text = "Performed by: $performedBy"


            containerDetails.visibility = if (isExpanded) View.VISIBLE else View.GONE
            ivExpand.animate()
                .rotation(if (isExpanded) 180f else 0f)
                .setDuration(150)
                .start()
        }
    }
}
