package com.example.nursync.chartings

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.RecyclerView
import com.example.nursync.IndexPatientAssessmentFragment
import com.example.nursync.IoListFragment
import com.example.nursync.IoNewFragment
import com.example.nursync.NewNursesNoteFragment
import com.example.nursync.R
import com.google.android.material.button.MaterialButton
import java.net.HttpURLConnection
import java.net.URL

// ---------------------------------------------------------------------
// DATA MODEL
// ---------------------------------------------------------------------
data class ChartingPatient(
    val id: Int,
    val name: String,
    val mrnLabel: String,
    val ageSex: String,
    val ward: String,
    val bedNo: String,
    val admissionDate: String,
    val contactNo: String,
    val address: String,
    val attending: String,
    val admittingDiagnosis: String,
    val status: Status,
    val updatedLabel: String
) {
    enum class Status { ACTIVE, DISCHARGED }

    // Helpful computed field for filtering + UI
    val unitBed: String get() = "$ward — $bedNo"
}

// ---------------------------------------------------------------------
// ADAPTER
// ---------------------------------------------------------------------
class ChartingsAdapter(
    private var items: List<ChartingPatient>,
    private val listener: Listener
) : RecyclerView.Adapter<ChartingsAdapter.VH>() {

    interface Listener {
        fun onRecords(patient: ChartingPatient)
        fun onEdit(patient: ChartingPatient)
        fun onArchive(patient: ChartingPatient)
    }

    fun submitList(newItems: List<ChartingPatient>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = android.view.LayoutInflater.from(parent.context)
            .inflate(R.layout.item_charting_patient, parent, false)
        return VH(v, listener)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(items[position])
    }

    class VH(
        itemView: View,
        private val listener: Listener
    ) : RecyclerView.ViewHolder(itemView) {

        private val tvName: TextView = itemView.findViewById(R.id.tvName)
        private val tvSubInfo: TextView = itemView.findViewById(R.id.tvSubInfo)
        private val tvUnitBed: TextView = itemView.findViewById(R.id.tvUnitBed)
        private val tvAdmitted: TextView = itemView.findViewById(R.id.tvAdmitted)
        private val tvAttending: TextView = itemView.findViewById(R.id.tvAttending)
        private val tvUpdated: TextView = itemView.findViewById(R.id.tvUpdated)

        // ward + status as TextView “chips”
        private val chipWard: TextView = itemView.findViewById(R.id.chipWard)
        private val chipStatus: TextView = itemView.findViewById(R.id.chipStatus)

        private val btnRecords: MaterialButton = itemView.findViewById(R.id.btnRecords)
        private val btnEdit: MaterialButton = itemView.findViewById(R.id.btnEdit)
        private val btnArchive: MaterialButton = itemView.findViewById(R.id.btnArchive)

        private fun makeRoundedBgSolid(bgColor: String): android.graphics.drawable.Drawable {
            val shape = android.graphics.drawable.GradientDrawable()
            shape.cornerRadius = 999f         // pill
            shape.setColor(Color.parseColor(bgColor))
            return shape
        }

        private fun makeRoundedBg(
            bgColor: String,
            strokeColor: String
        ): android.graphics.drawable.Drawable {
            val shape = android.graphics.drawable.GradientDrawable()
            shape.cornerRadius = 50f
            shape.setColor(Color.parseColor(bgColor))
            shape.setStroke(3, Color.parseColor(strokeColor))
            return shape
        }

        private fun styleWardChip(tv: TextView, ward: String) {
            tv.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_clinic_resize, 0, 0, 0)
            tv.compoundDrawablePadding = 12
            tv.setPadding(26, 12, 26, 12)
            tv.textSize = 12f
            tv.typeface = android.graphics.Typeface.DEFAULT_BOLD
            tv.background = makeRoundedBg("#EEF2FF", "#A5B4FC") // default indigo pill

            val w = ward.lowercase()

            when {
                // Pediatrics
                w.contains("pedia") -> {
                    tv.background = makeRoundedBgSolid("#E0F2FF")
                    tv.setTextColor(Color.parseColor("#0284C7"))
                    tv.compoundDrawableTintList =
                        ColorStateList.valueOf(Color.parseColor("#0284C7"))
                }

                // Delivery Room
                w.contains("dr") || w.contains("delivery") -> {
                    tv.background = makeRoundedBgSolid("#FFE4F0")
                    tv.setTextColor(Color.parseColor("#DB2777"))
                    tv.compoundDrawableTintList =
                        ColorStateList.valueOf(Color.parseColor("#DB2777"))
                }

                // NICU
                w.contains("nicu") -> {
                    tv.background = makeRoundedBgSolid("#F1F5F9")
                    tv.setTextColor(Color.parseColor("#475569"))
                    tv.compoundDrawableTintList =
                        ColorStateList.valueOf(Color.parseColor("#475569"))
                }

                // Default – indigo
                else -> {
                    tv.background = makeRoundedBgSolid("#EEF2FF")
                    tv.setTextColor(Color.parseColor("#4338CA"))
                    tv.compoundDrawableTintList =
                        ColorStateList.valueOf(Color.parseColor("#4338CA"))
                }
            }
        }

        private fun styleStatusPill(tv: TextView, status: String) {
            tv.setPadding(28, 12, 28, 12)
            tv.textSize = 12f
            tv.typeface = android.graphics.Typeface.DEFAULT_BOLD

            when (status.lowercase()) {
                "active" -> {
                    tv.text = "Active"
                    tv.setTextColor(Color.parseColor("#1D7A3A"))
                    tv.background = makeRoundedBg("#E6F8EC", "#34C759")
                }

                "discharged" -> {
                    tv.text = "Discharged"
                    tv.setTextColor(Color.parseColor("#075985"))
                    tv.background = makeRoundedBg("#E0F2FE", "#38BDF8")
                }

                else -> {
                    tv.text = "Archived"
                    tv.setTextColor(Color.parseColor("#D46321"))
                    tv.background = makeRoundedBg("#FFF6EC", "#F3B07B")
                }
            }
        }

        private fun formatDateTime(input: String): String {
            if (input.isBlank() || input == "—") return "—"

            return try {
                val inFmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
                val date = inFmt.parse(input)
                val outFmt =
                    java.text.SimpleDateFormat("MMM dd, yyyy • h:mm a", java.util.Locale.US)
                outFmt.format(date!!)
            } catch (e: Exception) {
                formatDate(input)
            }
        }

        private fun formatDate(input: String): String {
            if (input.isBlank() || input == "—") return "—"

            val patterns = listOf(
                "yyyy-MM-dd HH:mm:ss",
                "yyyy-MM-dd"
            )

            for (pattern in patterns) {
                try {
                    val sdf = java.text.SimpleDateFormat(pattern, java.util.Locale.US)
                    val date = sdf.parse(input)
                    val out = java.text.SimpleDateFormat("MMM dd, yyyy", java.util.Locale.US)
                    return out.format(date!!)
                } catch (_: Exception) {
                }
            }

            return input
        }

        private fun boldLabel(label: String, value: String): CharSequence {
            val full = "$label $value"
            val span = android.text.SpannableString(full)
            span.setSpan(
                android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                0,
                label.length,
                android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            return span
        }

        fun bind(p: ChartingPatient) {
            tvName.text = p.name
            tvSubInfo.text = "MRN ${p.mrnLabel} • ${p.ageSex}"
            tvUnitBed.text = boldLabel("Unit/Bed:", "${p.ward} — ${p.bedNo}")
            tvAdmitted.text = boldLabel("Admitted:", formatDateTime(p.admissionDate))
            tvAttending.text = boldLabel("Attending:", p.attending)
            tvUpdated.text = boldLabel("Updated:", p.updatedLabel)

            chipWard.text = p.ward.ifBlank { "—" }
            styleWardChip(chipWard, p.ward)

            styleStatusPill(chipStatus, p.status.name)

            btnRecords.setOnClickListener { listener.onRecords(p) }
            btnEdit.setOnClickListener { listener.onEdit(p) }
            btnArchive.setOnClickListener { listener.onArchive(p) }
        }
    }
}

// ---------------------------------------------------------------------
// PATIENT RECORDS FRAGMENT
// ---------------------------------------------------------------------
class PatientRecordsFragment : Fragment(R.layout.fragment_patient_records) {

    companion object {

        private const val ARG_ADMITTING_DIAGNOSIS = "arg_admitting_diagnosis"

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

        private const val ARG_STATUS_DISPLAY = "arg_status_display"

        fun newInstance(
            p: ChartingPatient,
            facultyId: Int,
            statusDisplay: String? = null
        ): PatientRecordsFragment {
            val f = PatientRecordsFragment()
            f.arguments = Bundle().apply {
                putInt(ARG_PATIENT_ID, p.id)
                putInt(ARG_FACULTY_ID, facultyId)

                putString(ARG_NAME, p.name)
                putString(ARG_MRN, p.mrnLabel)
                putString(ARG_AGE_SEX, p.ageSex)
                putString(ARG_WARD, p.ward)
                putString(ARG_BED_NO, p.bedNo)
                putString(ARG_ADMISSION_DATE, p.admissionDate)
                putString(ARG_CONTACT, p.contactNo)
                putString(ARG_ADDRESS, p.address)
                putString(ARG_ATTENDING, p.attending)
                putString(ARG_STATUS, p.status.name)
                putString(ARG_ADMITTING_DIAGNOSIS, p.admittingDiagnosis)
                putString(ARG_STATUS_DISPLAY, statusDisplay)
            }
            return f
        }
    }

    // ---------- header status pill helpers (TextView-based) ----------
    private fun makeStatusBg(
        bgColor: String,
        strokeColor: String
    ): android.graphics.drawable.Drawable {
        val shape = android.graphics.drawable.GradientDrawable()
        shape.cornerRadius = 50f
        shape.setColor(Color.parseColor(bgColor))
        shape.setStroke(3, Color.parseColor(strokeColor))
        return shape
    }

    private fun styleStatusHeader(tv: TextView, status: String) {
        tv.setPadding(28, 12, 28, 12)
        tv.textSize = 12f
        tv.typeface = android.graphics.Typeface.DEFAULT_BOLD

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
    // -----------------------------------------------------------------

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val hostId = (view.parent as? ViewGroup)?.id ?: 0

        val patientId = arguments?.getInt(ARG_PATIENT_ID) ?: 0
        val facultyId = arguments?.getInt(ARG_FACULTY_ID) ?: 0
        val admittingDx = arguments?.getString(ARG_ADMITTING_DIAGNOSIS).orEmpty()

        val tvTitleName: TextView = view.findViewById(R.id.tvPatientName)
        val tvMrnAgeSex: TextView = view.findViewById(R.id.tvMrnAgeSex)
        val tvUnitWard: TextView = view.findViewById(R.id.tvUnitBedHeader)
        val tvBedNo: TextView = view.findViewById(R.id.tvBedNoHeader)
        val tvAdmissionDate: TextView = view.findViewById(R.id.tvAdmissionDateHeader)
        val tvContact: TextView = view.findViewById(R.id.tvContactHeader)
        val tvAttending: TextView = view.findViewById(R.id.tvAttendingHeader)
        val tvAddress: TextView = view.findViewById(R.id.tvAddressHeader)
        val tvAdmittingDx: TextView = view.findViewById(R.id.tvAdmittingDxHeader)
        val chipStatus: TextView = view.findViewById(R.id.chipStatusHeader)
        val btnBack: MaterialButton = view.findViewById(R.id.btnBackToList)

        val name = arguments?.getString(ARG_NAME).orEmpty()
        val mrn = arguments?.getString(ARG_MRN).orEmpty()
        val ageSex = arguments?.getString(ARG_AGE_SEX).orEmpty()
        val ward = arguments?.getString(ARG_WARD).orEmpty()
        val bedNo = arguments?.getString(ARG_BED_NO).orEmpty()
        val admissionDate = arguments?.getString(ARG_ADMISSION_DATE).orEmpty()
        val contact = arguments?.getString(ARG_CONTACT).orEmpty()
        val attending = arguments?.getString(ARG_ATTENDING).orEmpty()
        val address = arguments?.getString(ARG_ADDRESS).orEmpty()
        val statusName = arguments?.getString(ARG_STATUS).orEmpty()

        val statusDisplay = arguments?.getString(ARG_STATUS_DISPLAY)
            ?: when (statusName) {
                ChartingPatient.Status.DISCHARGED.name -> "Discharged"
                else -> "Active"
            }

        tvTitleName.text = name
        tvMrnAgeSex.text = "$mrn • $ageSex"
        tvUnitWard.text = ward
        tvBedNo.text = bedNo
        tvAdmissionDate.text = admissionDate
        tvContact.text = contact
        tvAttending.text = attending
        tvAddress.text = address

        // ✅ show admitting diagnosis
        tvAdmittingDx.text = if (admittingDx.isBlank()) {
            "Admitting Diagnosis: —"
        } else {
            "Admitting Diagnosis: $admittingDx"
        }

        // ✅ style header status
        styleStatusHeader(chipStatus, statusDisplay)

        val tvAvatarInitial: TextView = view.findViewById(R.id.tvAvatarInitial)
        tvAvatarInitial.text = name.firstOrNull()?.uppercaseChar()?.toString() ?: "?"

        btnBack.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        // ------------------------------------------------------------
        // 1) Nurse's Notes
        // ------------------------------------------------------------
        val btnNursesNotesView: MaterialButton? = view.findViewById(R.id.btnNursesNotesView)
        val btnNursesNotesNew: MaterialButton? = view.findViewById(R.id.btnNursesNotesNew)

        btnNursesNotesView?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(requireContext(), "Missing IDs to open notes.", Toast.LENGTH_SHORT)
                    .show()
                return@setOnClickListener
            }

            val frag = NursesNotesIndexFragment.newInstance(
                patientId = patientId,
                facultyId = facultyId,
                name = name,
                mrn = mrn,
                ageSex = ageSex,
                ward = ward,
                bedNo = bedNo,
                admission = admissionDate,
                contact = contact,
                attending = attending,
                address = address,
                status = statusName,
                admittingDx = admittingDx
            )

            parentFragmentManager.beginTransaction()
                .replace(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        btnNursesNotesNew?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(requireContext(), "Missing IDs to create note.", Toast.LENGTH_SHORT)
                    .show()
                return@setOnClickListener
            }

            val frag = NewNursesNoteFragment.newInstance(
                facultyId = facultyId,
                patientId = patientId
            )

            parentFragmentManager.beginTransaction()
                .replace(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        // ------------------------------------------------------------
        // 2) Vital Signs
        // ------------------------------------------------------------
        val btnVitalSignsView: MaterialButton? = view.findViewById(R.id.btnVitalSignsView)
        val btnVitalSignsNew: MaterialButton? = view.findViewById(R.id.btnVitalSignsNew)

        btnVitalSignsView?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to open vital signs.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = VitalSignsIndexFragment.newInstance(
                patientId = patientId,
                facultyId = facultyId,
                name = name,
                mrn = mrn,
                ageSex = ageSex,
                ward = ward,
                bedNo = bedNo,
                admission = admissionDate,
                contact = contact,
                attending = attending,
                address = address,
                status = statusName,
                admittingDx = admittingDx
            )

            parentFragmentManager.beginTransaction()
                .replace(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        btnVitalSignsNew?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to record vitals.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = NewVitalSignsFragment.newInstance(
                facultyId = facultyId,
                patientId = patientId
            )

            parentFragmentManager.beginTransaction()
                .replace(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        // ------------------------------------------------------------
        // 3) Intake & Output
        // ------------------------------------------------------------
        val btnIOView: MaterialButton? = view.findViewById(R.id.btnIOView)
        val btnIONew: MaterialButton? = view.findViewById(R.id.btnIONew)

        btnIOView?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to open I&O records.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = IoListFragment.newInstance(
                facultyId = facultyId,
                patientId = patientId,
                patientName = name,
                unitLabel = ward,          // or "$ward • Bed $bedNo"
                admittingDx = admittingDx,
                contact = contact,
                status = statusName        // 👈 this is what shows in tvHeaderStatus
            )



            parentFragmentManager.beginTransaction()
                .replace(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        btnIONew?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to create I&O.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = IoNewFragment.newInstance(
                facultyId = facultyId,
                encounterId = 0,
                patientId = patientId
            )

            parentFragmentManager.beginTransaction()
                .replace(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        // ------------------------------------------------------------
        // 4) MAR
        // ------------------------------------------------------------
        val btnMarView: MaterialButton? = view.findViewById(R.id.btnMarView)
        val btnMarNew: MaterialButton? = view.findViewById(R.id.btnMarNew)

        btnMarView?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to open MAR.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = MarListFragment.newInstance(
                patientId = patientId,
                facultyId = facultyId,
                name = name,
                mrn = mrn,
                ageSex = ageSex,
                ward = ward,
                bedNo = bedNo,
                admission = admissionDate,
                contact = contact,
                attending = attending,
                address = address,
                status = statusName,
                admittingDx = admittingDx
            )

            parentFragmentManager.beginTransaction()
                .replace(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        btnMarNew?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to create MAR.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = MarNewFragment.newInstance(
                facultyId = facultyId,
                patientId = patientId
            )

            parentFragmentManager.beginTransaction()
                .replace(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        // ------------------------------------------------------------
        // 5) Nursing Care Plan (NCP)
        // ------------------------------------------------------------
        val btnNcpView: MaterialButton? = view.findViewById(R.id.btnNcpView)
        val btnNcpNew: MaterialButton? = view.findViewById(R.id.btnNcpNew)

        btnNcpView?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to open care plans.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = NcpIndexFragment.newInstance(
                patientId = patientId,
                facultyId = facultyId,
                name = name,
                mrn = mrn,
                ageSex = ageSex,
                ward = ward,
                bedNo = bedNo,
                admissionDate = admissionDate,
                contact = contact,
                address = address,
                attending = attending,
                status = chipStatus.text.toString(),
                admittingDx = admittingDx

            )

            parentFragmentManager.beginTransaction()
                .replace(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        btnNcpNew?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to create care plan.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = NcpNewFragment.newInstance(
                patientId = patientId,
                facultyId = facultyId
            )

            parentFragmentManager.beginTransaction()
                .replace(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        // ------------------------------------------------------------
        // 6) Treatment / Procedure
        // ------------------------------------------------------------
        val btnTreatmentView: MaterialButton? = view.findViewById(R.id.btnTreatmentView)
        val btnTreatmentNew: MaterialButton? = view.findViewById(R.id.btnTreatmentNew)

        btnTreatmentView?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to open treatments / procedures.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = TreatmentIndexFragment.newInstance(
                patientId = patientId,
                facultyId = facultyId,
                name = name,
                mrn = mrn,
                ageSex = ageSex,
                ward = ward,
                bedNo = bedNo,
                admissionDate = admissionDate,
                contact = contact,
                address = address,
                attending = attending,
                status = statusName,
                admittingDx = admittingDx
            )

            parentFragmentManager.beginTransaction()
                .replace(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        btnTreatmentNew?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to create treatment / procedure.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = TreatmentNewFragment.newInstance(
                facultyId = facultyId,
                patientId = patientId
            )

            parentFragmentManager.beginTransaction()
                .replace(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        // ------------------------------------------------------------
        // 7) Patient Assessment
        // ------------------------------------------------------------
        val btnAssessmentView: MaterialButton? = view.findViewById(R.id.btnAssessmentView)
        val btnAssessmentNew: MaterialButton? = view.findViewById(R.id.btnAssessmentNew)

        btnAssessmentView?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to open patient assessments.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = IndexPatientAssessmentFragment.newInstance(
                patientId = patientId,
                facultyId = facultyId,
                name = name,
                mrn = mrn,
                ageSex = ageSex,
                ward = ward,
                bedNo = bedNo,
                admissionDate = admissionDate,
                contact = contact,
                address = address,
                attending = attending,
                status = statusName,
                admittingDx = admittingDx
            )

            parentFragmentManager.beginTransaction()
                .replace(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        btnAssessmentNew?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to create patient assessment.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = NewPatientAssessmentFragment.newInstance(
                facultyId = facultyId,
                patientId = patientId
            )

            parentFragmentManager.beginTransaction()
                .replace(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        // ------------------------------------------------------------
        // Shift Handover
        // ------------------------------------------------------------
        val btnHandoverView: MaterialButton? = view.findViewById(R.id.btnHandoverView)
        val btnHandoverNew: MaterialButton? = view.findViewById(R.id.btnHandoverNew)

        btnHandoverView?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to open shift handovers.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = ShiftHandoverIndexFragment.newInstance(
                patientId = patientId,
                facultyId = facultyId,
                name = name,
                mrn = mrn,
                ageSex = ageSex,
                ward = ward,
                bedNo = bedNo,
                admissionDate = admissionDate,
                contact = contact,
                address = address,
                attending = attending,
                status = statusName,
                admittingDx = admittingDx

            )

            parentFragmentManager.beginTransaction()
                .replace(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        btnHandoverNew?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to create shift handover.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = ShiftHandoverNewFragment.newInstance(
                patientId = patientId,
                facultyId = facultyId
            )

            parentFragmentManager.beginTransaction()
                .add(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        // ------------------------------------------------------------
        // Nursing Kardex
        // ------------------------------------------------------------
        val btnKardexView: MaterialButton? = view.findViewById(R.id.btnKardexView)
        val btnKardexNew: MaterialButton? = view.findViewById(R.id.btnKardexNew)

        btnKardexView?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to open Nursing Kardex.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = NursingKardexIndexFragment.newInstance(
                patientId = patientId,
                facultyId = facultyId,
                name = name,
                mrn = mrn,
                ageSex = ageSex,
                ward = ward,
                bedNo = bedNo,
                admissionDate = admissionDate,
                contact = contact,
                address = address,
                attending = attending,
                status = statusName,
                admittingDx = admittingDx
            )

            parentFragmentManager.beginTransaction()
                .replace(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        btnKardexNew?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to create Nursing Kardex entry.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = NursingKardexNewFragment.newInstance(
                facultyId = facultyId,
                patientId = patientId
            )

            parentFragmentManager.beginTransaction()
                .add(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        // ------------------------------------------------------------
        // Daily Progress / Summary
        // ------------------------------------------------------------
        val btnDailyProgressView: MaterialButton? = view.findViewById(R.id.btnDailyProgressView)
        val btnDailyProgressNew: MaterialButton? = view.findViewById(R.id.btnDailyProgressNew)

        btnDailyProgressView?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to open Daily Progress.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = DailyProgressIndexFragment.newInstance(
                patientId = patientId,
                facultyId = facultyId,
                name = name,
                mrn = mrn,
                ageSex = ageSex,
                ward = ward,
                bedNo = bedNo,
                admission = admissionDate,
                contact = contact,
                address = address,
                attending = attending,
                status = statusName,
                admittingDx = admittingDx
            )

            parentFragmentManager.beginTransaction()
                .replace(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        btnDailyProgressNew?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to create Daily Progress.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = DailyProgressNewFragment.newInstance(
                facultyId = facultyId,
                patientId = patientId,
                patientName = name
            )

            parentFragmentManager.beginTransaction()
                .add(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        // ------------------------------------------------------------
        // Diagnostic Results
        // ------------------------------------------------------------
        val btnDiagnosticsView: MaterialButton? = view.findViewById(R.id.btnDiagnosticsView)
        val btnDiagnosticsNew: MaterialButton? = view.findViewById(R.id.btnDiagnosticsNew)

        btnDiagnosticsView?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to open Diagnostic Results.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = DiagnosticResultsIndexFragment.newInstance(
                patientId = patientId,
                facultyId = facultyId,
                name = name,
                mrn = mrn,
                ageSex = ageSex,
                ward = ward,
                bedNo = bedNo,
                admissionDate = admissionDate,
                contact = contact,
                address = address,
                attending = attending,
                status = statusName,
                admittingDx = admittingDx
            )

            parentFragmentManager.beginTransaction()
                .replace(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        btnDiagnosticsNew?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to create Diagnostic Result.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = DiagnosticResultNewFragment.newInstance(
                patientId = patientId,
                facultyId = facultyId
            )

            parentFragmentManager.beginTransaction()
                .add(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        // ------------------------------------------------------------
        // Patient Education
        // ------------------------------------------------------------
        val btnEducationView: MaterialButton? = view.findViewById(R.id.btnEducationView)
        val btnEducationNew: MaterialButton? = view.findViewById(R.id.btnEducationNew)

        btnEducationView?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to open Patient Education sessions.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = PatientEducationIndexFragment.newInstance(
                patientId = patientId,
                facultyId = facultyId,
                name = name,
                mrn = mrn,
                ageSex = ageSex,
                ward = ward,
                bedNo = bedNo,
                admissionDate = admissionDate,
                contact = contact,
                address = address,
                attending = attending,
                status = statusName,
                admittingDx = admittingDx
            )

            parentFragmentManager.beginTransaction()
                .replace(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        btnEducationNew?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to create Patient Education entry.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = PatientEducationNewFragment.newInstance(
                patientId = patientId,
                facultyId = facultyId
            )

            parentFragmentManager.beginTransaction()
                .add(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        // ------------------------------------------------------------
        // Medication Preparation
        // ------------------------------------------------------------
        val btnMedPrepView: MaterialButton? = view.findViewById(R.id.btnMedPrepView)
        val btnMedPrepNew: MaterialButton? = view.findViewById(R.id.btnMedPrepNew)

        btnMedPrepView?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to open Medication Preparations.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = MedicationPreparationIndexFragment.newInstance(
                patientId = patientId,
                facultyId = facultyId,
                name = name,
                mrn = mrn,
                ageSex = ageSex,
                ward = ward,
                bedNo = bedNo,
                admissionDate = admissionDate,
                contact = contact,
                address = address,
                attending = attending,
                status = statusName,
                admittingDx = admittingDx
            )

            parentFragmentManager.beginTransaction()
                .replace(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        btnMedPrepNew?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to create Medication Preparation.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = MedicationPreparationNewFragment.newInstance(
                patientId = patientId,
                facultyId = facultyId
            )

            parentFragmentManager.beginTransaction()
                .replace(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        // ------------------------------------------------------------
        // Allergies & Reactions
        // ------------------------------------------------------------
        val btnAllergyView: MaterialButton? = view.findViewById(R.id.btnAllergyView)
        val btnAllergyNew: MaterialButton? = view.findViewById(R.id.btnAllergyNew)

        btnAllergyView?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to open Allergy & Reaction records.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = AllergiesReactionIndexFragment.newInstance(
                patientId = patientId,
                facultyId = facultyId,
                name = name,
                mrn = mrn,
                ageSex = ageSex,
                ward = ward,
                bedNo = bedNo,
                admissionDate = admissionDate,
                contact = contact,
                address = address,
                attending = attending,
                status = statusName,
                admittingDx = admittingDx
            )

            parentFragmentManager.beginTransaction()
                .replace(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        btnAllergyNew?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to create Allergy / Reaction record.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = AllergiesReactionNewFragment.newInstance(
                patientId = patientId,
                facultyId = facultyId
            )

            parentFragmentManager.beginTransaction()
                .add(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        // ------------------------------------------------------------
        // Pain Assessment
        // ------------------------------------------------------------
        val btnPainView: MaterialButton? = view.findViewById(R.id.btnPainView)
        val btnPainNew: MaterialButton? = view.findViewById(R.id.btnPainNew)

        btnPainView?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to open Pain Assessments.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = PainAssessmentIndexFragment.newInstance(
                patientId = patientId,
                facultyId = facultyId,
                name = name,
                mrn = mrn,
                ageSex = ageSex,
                ward = ward,
                bedNo = bedNo,
                admissionDate = admissionDate,
                contact = contact,
                address = address,
                attending = attending,
                status = statusName,
                admittingDx = admittingDx
            )

            parentFragmentManager.beginTransaction()
                .replace(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        btnPainNew?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to create Pain Assessment.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = PainAssessmentNewFragment.newInstance(
                patientId = patientId,
                facultyId = facultyId,
                patientName = name
            )

            parentFragmentManager.beginTransaction()
                .add(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        // ------------------------------------------------------------
        // Safety & Fall Risk
        // ------------------------------------------------------------
        val btnSafetyView: MaterialButton? = view.findViewById(R.id.btnSafetyView)
        val btnSafetyNew: MaterialButton? = view.findViewById(R.id.btnSafetyNew)

        btnSafetyView?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to open Safety / Fall Risk records.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = SafetyFallRiskIndexFragment.newInstance(
                patientId = patientId,
                facultyId = facultyId,
                name = name,
                mrn = mrn,
                ageSex = ageSex,
                ward = ward,
                bedNo = bedNo,
                admissionDate = admissionDate,
                contact = contact,
                address = address,
                attending = attending,
                status = statusName,
                admittingDx = admittingDx
            )

            parentFragmentManager.beginTransaction()
                .replace(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        btnSafetyNew?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to create Safety / Fall Risk check.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = SafetyFallRiskNewFragment.newInstance(
                patientId = patientId,
                facultyId = facultyId,
                patientName = name
            )

            parentFragmentManager.beginTransaction()
                .add(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        // ------------------------------------------------------------
        // Neurological Observation
        // ------------------------------------------------------------
        val btnNeuroView: MaterialButton? = view.findViewById(R.id.btnNeuroView)
        val btnNeuroNew: MaterialButton? = view.findViewById(R.id.btnNeuroNew)

        btnNeuroView?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to open Neurological Observations.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = NeurologicalObservationIndexFragment.newInstance(
                patientId = patientId,
                facultyId = facultyId,
                name = name,
                mrn = mrn,
                ageSex = ageSex,
                ward = ward,
                bedNo = bedNo,
                admissionDate = admissionDate,
                contact = contact,
                attending = attending,
                address = address,
                status = statusName,
                admittingDx = admittingDx
            )

            parentFragmentManager.beginTransaction()
                .replace(hostId, frag)
                .addToBackStack(null)
                .commit()
        }

        btnNeuroNew?.setOnClickListener {
            if (hostId == 0 || patientId == 0 || facultyId == 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing IDs to create Neurological Observation.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frag = NeurologicalObservationNewFragment.newInstance(
                facultyId = facultyId,
                patientId = patientId,
                patientName = name
            )

            parentFragmentManager.beginTransaction()
                .add(hostId, frag)
                .addToBackStack(null)
                .commit()
        }
    }
}
