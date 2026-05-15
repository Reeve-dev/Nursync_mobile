package com.example.nursync

import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import java.util.Locale

import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.nursync.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.text.SimpleDateFormat
import java.util.concurrent.TimeUnit

/* -------------------------------------------------------------
 * API payload models
 * ------------------------------------------------------------- */

data class ApiListResponse<T>(
    val status: String,
    val message: String? = null,
    val items: List<T>? = null
)

data class PatientAssessmentItem(
    val id: Int,
    val patient_id: Int,
    val faculty_id: Int,
    val assessed_at: String,
    val assessment_type: String?,
    val chief_complaint: String?,
    val subjective: String?,
    val objective: String?,
    val assessment: String?,
    val plan: String?,
    val notes: String?
)

/* -------------------------------------------------------------
 * Retrofit interface
 * ------------------------------------------------------------- */

interface PatientAssessmentApi {
    @GET("chartings/patient_records.php")
    suspend fun listAssessments(
        @Query("action") action: String = "list",
        @Query("patient_id") patientId: Int,
        @Query("faculty_id") facultyId: Int
    ): ApiListResponse<PatientAssessmentItem>
}

/* -------------------------------------------------------------
 * Fragment
 * ------------------------------------------------------------- */

class IndexPatientAssessmentFragment :
    Fragment(R.layout.fragment_patients_assessment_index) {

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

        private const val BASE_URL = "https://nursync.online/api/v1/"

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
        ): IndexPatientAssessmentFragment {
            val f = IndexPatientAssessmentFragment()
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

    // header views
    private lateinit var tvPageTitle: TextView
    private lateinit var tvPageSubtitle: TextView


    // patient header card
    private lateinit var tvAvatarInitial: TextView
    private lateinit var tvPatientName: TextView
    private lateinit var tvMrnAgeSex: TextView
    private lateinit var chipStatusHeader: TextView      // ⬅️ changed from Chip to TextView
    private lateinit var tvUnitBedHeader: TextView
    private lateinit var tvAdmissionDateHeader: TextView
    private lateinit var tvBedNoHeader: TextView
    private lateinit var tvContactHeader: TextView
    private lateinit var tvAttendingHeader: TextView
    private lateinit var tvAddressHeader: TextView
    private lateinit var tvAdmittingDx: TextView

    // list + loading
    private lateinit var recyclerAssessment: RecyclerView
    private lateinit var progressAssessment: ProgressBar
    private lateinit var tvEmptyAssessment: TextView

    private lateinit var api: PatientAssessmentApi
    private lateinit var adapter: AssessmentAdapter

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // read args
        patientId = arguments?.getInt(ARG_PATIENT_ID, 0) ?: 0
        facultyId = arguments?.getInt(ARG_FACULTY_ID, 0) ?: 0

        if (patientId == 0 || facultyId == 0) {
            Toast.makeText(requireContext(), "Missing patient/faculty ID", Toast.LENGTH_LONG).show()
            requireActivity().onBackPressedDispatcher.onBackPressed()
            return
        }

        bindViews(view)
        bindPatientHeaderFromArgs()
        setupRetrofit()
        setupRecycler()

        loadAssessments()
    }

    /* -------------------- view binding -------------------- */

    private fun bindViews(view: View) {
        tvPageTitle = view.findViewById(R.id.tvPageTitle)
        tvPageSubtitle = view.findViewById(R.id.tvPageSubtitle)


        tvAvatarInitial = view.findViewById(R.id.tvAvatarInitial)
        tvPatientName = view.findViewById(R.id.tvPatientName)
        tvMrnAgeSex = view.findViewById(R.id.tvMrnAgeSex)
        chipStatusHeader = view.findViewById(R.id.chipStatusHeader)   // ⬅️ TextView lookup
        tvUnitBedHeader = view.findViewById(R.id.tvUnitBedHeader)
        tvAdmissionDateHeader = view.findViewById(R.id.tvAdmissionDateHeader)
        tvBedNoHeader = view.findViewById(R.id.tvBedNoHeader)
        tvContactHeader = view.findViewById(R.id.tvContactHeader)
        tvAttendingHeader = view.findViewById(R.id.tvAttendingHeader)
        tvAddressHeader = view.findViewById(R.id.tvAddressHeader)
        tvAdmittingDx = view.findViewById(R.id.tvAdmittingDx)

        recyclerAssessment = view.findViewById(R.id.recyclerAssessment)
        progressAssessment = view.findViewById(R.id.progressAssessment)
        tvEmptyAssessment = view.findViewById(R.id.tvEmptyAssessment)

        // customize page title/subtitle for assessments
        tvPageTitle.text = "Patient Assessments"
        tvPageSubtitle.text =
            "View recorded nursing assessments (findings, plan, and notes) for this patient."
    }

    private fun bindPatientHeaderFromArgs() {
        val name = arguments?.getString(ARG_NAME).orEmpty()
        val mrn = arguments?.getString(ARG_MRN).orEmpty()
        val ageSex = arguments?.getString(ARG_AGE_SEX).orEmpty()
        val ward = arguments?.getString(ARG_WARD).orEmpty()
        val bedNo = arguments?.getString(ARG_BED_NO).orEmpty()
        val admissionDate = arguments?.getString(ARG_ADMISSION_DATE).orEmpty()
        val contact = arguments?.getString(ARG_CONTACT).orEmpty()
        val address = arguments?.getString(ARG_ADDRESS).orEmpty()
        val attending = arguments?.getString(ARG_ATTENDING).orEmpty()
        val statusRaw = arguments?.getString(ARG_STATUS).orEmpty()
        val diagnosis: String = arguments?.getString(ARG_ADMITTING_DX).orEmpty().trim()

        tvPatientName.text = name
        tvMrnAgeSex.text = "$mrn • $ageSex"

        tvAvatarInitial.text =
            name.trim().takeIf { it.isNotEmpty() }?.first()?.uppercase() ?: "P"

        // ✅ Normalize status + apply pill styling
        val effectiveStatus = statusRaw.ifEmpty { "Active" }
        val headerStatus = effectiveStatus.lowercase(Locale.getDefault())
        styleStatusHeader(chipStatusHeader, headerStatus)

        tvUnitBedHeader.text = if (bedNo.isNotEmpty()) "$ward • Bed $bedNo" else ward
        tvAdmissionDateHeader.text = admissionDate
        tvBedNoHeader.text = bedNo.ifEmpty { "—" }
        tvContactHeader.text = contact.ifEmpty { "—" }
        tvAttendingHeader.text = attending.ifEmpty { "—" }
        tvAddressHeader.text = address.ifEmpty { "—" }

        // Only the value; label is already in XML
        tvAdmittingDx.text = if (diagnosis.isEmpty()) "Not specified" else diagnosis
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





    /* -------------------- retrofit setup -------------------- */

    private fun setupRetrofit() {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }

        val clientBuilder = OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .addInterceptor(logging)

        clientBuilder.addInterceptor(Interceptor { chain ->
            val req = chain.request().newBuilder().build()
            chain.proceed(req)
        })

        val retrofit = Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(clientBuilder.build())
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        api = retrofit.create(PatientAssessmentApi::class.java)
    }

    /* -------------------- recycler & adapter -------------------- */

    private fun setupRecycler() {
        adapter = AssessmentAdapter()
        recyclerAssessment.layoutManager = LinearLayoutManager(requireContext())
        recyclerAssessment.adapter = adapter
    }

    private fun loadAssessments() {
        progressAssessment.visibility = View.VISIBLE
        tvEmptyAssessment.visibility = View.GONE

        lifecycleScope.launch {
            val resp = withContext(Dispatchers.IO) {
                try {
                    api.listAssessments(
                        patientId = patientId,
                        facultyId = facultyId
                    )
                } catch (e: Exception) {
                    e.printStackTrace()
                    null
                }
            }

            progressAssessment.visibility = View.GONE

            if (resp == null) {
                Toast.makeText(requireContext(), "Network error", Toast.LENGTH_LONG).show()
                return@launch
            }

            if (resp.status != "ok") {
                Toast.makeText(
                    requireContext(),
                    resp.message ?: "Failed to load assessments",
                    Toast.LENGTH_LONG
                ).show()
                return@launch
            }

            val list = resp.items ?: emptyList()
            if (list.isEmpty()) {
                tvEmptyAssessment.text = "No assessments have been recorded yet."
                tvEmptyAssessment.visibility = View.VISIBLE
            }

            adapter.submitList(list)
        }
    }

    /* -------------------------------------------------------------
     * RecyclerView Adapter + ViewHolder (accordion)
     * ------------------------------------------------------------- */

    private inner class AssessmentAdapter :
        RecyclerView.Adapter<AssessmentAdapter.AssessmentViewHolder>() {

        private val items = mutableListOf<PatientAssessmentItem>()
        private val expandedIds = mutableSetOf<Int>() // track expanded item ids

        inner class AssessmentViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val card: MaterialCardView =
                itemView.findViewById(R.id.cardAssessmentItem)
            private val headerRow: LinearLayout =
                itemView.findViewById(R.id.headerRow)
            private val containerDetails: LinearLayout =
                itemView.findViewById(R.id.containerDetails)
            private val imgChevron: ImageView =
                itemView.findViewById(R.id.imgChevron)
            private val tvHeaderDateTime: TextView =
                itemView.findViewById(R.id.tvHeaderDateTime)
            private val tvFindings: TextView =
                itemView.findViewById(R.id.tvFindings)
            private val tvPlan: TextView =
                itemView.findViewById(R.id.tvPlan)
            private val tvNotes: TextView =
                itemView.findViewById(R.id.tvNotes)
            private val tvAssessedMeta: TextView =
                itemView.findViewById(R.id.tvAssessedMeta)

            fun bind(item: PatientAssessmentItem) {
                val formatted = formatDateTime(item.assessed_at)
                tvHeaderDateTime.text = formatted
                tvAssessedMeta.text = "Assessed $formatted"

                // For now: FINDINGS = assessment text (clinical impression)
                tvFindings.text = item.assessment?.takeIf { it.isNotBlank() } ?: "—"
                tvPlan.text = item.plan?.takeIf { it.isNotBlank() } ?: "—"
                tvNotes.text = item.notes?.takeIf { it.isNotBlank() } ?: "—"

                val expanded = expandedIds.contains(item.id)
                containerDetails.visibility = if (expanded) View.VISIBLE else View.GONE
                imgChevron.rotation = if (expanded) 180f else 0f

                val toggle: (View) -> Unit = {
                    val currentlyExpanded = expandedIds.contains(item.id)
                    if (currentlyExpanded) {
                        expandedIds.remove(item.id)
                        containerDetails.visibility = View.GONE
                        imgChevron.rotation = 0f
                    } else {
                        expandedIds.add(item.id)
                        containerDetails.visibility = View.VISIBLE
                        imgChevron.rotation = 180f
                    }
                }

                headerRow.setOnClickListener(toggle)
                card.setOnClickListener(toggle)
            }
        }

        override fun onCreateViewHolder(
            parent: android.view.ViewGroup,
            viewType: Int
        ): AssessmentViewHolder {
            val view = android.view.LayoutInflater.from(parent.context)
                .inflate(R.layout.item_patients_assessment_index, parent, false)
            return AssessmentViewHolder(view)
        }

        override fun onBindViewHolder(holder: AssessmentViewHolder, position: Int) {
            holder.bind(items[position])
        }

        override fun getItemCount(): Int = items.size

        fun submitList(newItems: List<PatientAssessmentItem>) {
            items.clear()
            items.addAll(newItems)
            expandedIds.clear()
            notifyDataSetChanged()
        }
    }

    /* -------------------- helpers -------------------- */

    private fun formatDateTime(raw: String?): String {
        if (raw.isNullOrBlank()) return "—"
        return try {
            val inFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            val date = inFmt.parse(raw)
            val outFmt = SimpleDateFormat("MMM dd, yyyy · hh:mma", Locale.getDefault())
            outFmt.format(date!!).lowercase()
                .replace("am", "am")
                .replace("pm", "pm")
        } catch (e: Exception) {
            raw
        }
    }
}
