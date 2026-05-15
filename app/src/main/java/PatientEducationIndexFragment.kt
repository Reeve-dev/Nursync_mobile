@file:Suppress("SetTextI18n")

package com.example.nursync.chartings

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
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
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

/* ------------------------------------------------------------------
   CONFIG
   ------------------------------------------------------------------ */

private const val BASE_URL = "https://nursync.online/"

/* ------------------------------------------------------------------
   MODELS + API WRAPPERS
   ------------------------------------------------------------------ */

data class ApiListResponse<T>(
    val status: String,
    val message: String?,
    val data: T?
)

data class PatientEducationRecord(
    val id: Int?,
    val patient_id: Int?,
    val faculty_id: Int?,
    val topic: String?,
    val method_used: String?,
    val materials_used: String?,
    val session_notes: String?,
    val patient_understanding: String?,
    val follow_up_required: Int?,
    val follow_up_notes: String?
)

data class PatientEducationListItem(
    val id: Int,
    val topic: String?,
    val method_used: String?,
    val materials_used: String?,
    val session_notes: String?,
    val patient_understanding: String?,
    val follow_up_required: Int?,
    val follow_up_notes: String?,
    val created_at: String?
)


interface PatientEducationApi {

    // used by PatientEducationNewFragment
    @FormUrlEncoded
    @POST("api/v1/chartings/patient_education.php")
    suspend fun createEducation(
        @Field("action") action: String = "create",
        @Field("patient_id") patientId: Int,
        @Field("faculty_id") facultyId: Int,
        @Field("topic") topic: String,
        @Field("method_used") methodUsed: String?,
        @Field("materials_used") materialsUsed: String?,
        @Field("session_notes") sessionNotes: String?,
        @Field("patient_understanding") patientUnderstanding: String?,
        @Field("follow_up_required") followUpRequired: Int,
        @Field("follow_up_notes") followUpNotes: String?
    ): ApiSingleResponse<PatientEducationRecord>

    // used here in the index
    @GET("api/v1/chartings/patient_education.php")
    suspend fun listEducation(
        @Query("action") action: String = "list",
        @Query("patient_id") patientId: Int,
        @Query("faculty_id") facultyId: Int
    ): ApiListResponse<List<PatientEducationListItem>>
}

/* ------------------------------------------------------------------
   ADAPTER (ACCORDION)
   ------------------------------------------------------------------ */

class PatientEducationAdapter(
    private val items: MutableList<PatientEducationListItem>
) : RecyclerView.Adapter<PatientEducationAdapter.ViewHolder>() {

    inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val cardRoot: MaterialCardView = view.findViewById(R.id.cardRoot)
        val containerHeader: LinearLayout = view.findViewById(R.id.containerHeader)
        val containerDetails: LinearLayout = view.findViewById(R.id.containerDetails)
        val divider: View = view.findViewById(R.id.divider)
        val imgChevron: ImageView = view.findViewById(R.id.imgChevron)
        val tvDateTime: TextView = view.findViewById(R.id.tvDateTime)
        val tvTopicInline: TextView = view.findViewById(R.id.tvTopicInline)
        val tvSummary: TextView = view.findViewById(R.id.tvSummary)
        val tvTopicDetail: TextView = view.findViewById(R.id.tvTopicDetail)
        val tvMaterialsUsed: TextView = view.findViewById(R.id.tvMaterialsUsed)
        val tvSessionTime: TextView = view.findViewById(R.id.tvSessionTime)

        var isExpanded = false
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_patient_education_index, parent, false)
        return ViewHolder(v)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]

        val formatted = formatDateTime(item.created_at.orEmpty())
        holder.tvDateTime.text = formatted.ifBlank { item.created_at.orEmpty() }
        holder.tvSessionTime.text =
            if (formatted.isNotBlank()) "Session time: $formatted"
            else item.created_at.orEmpty()

        holder.tvTopicInline.text = item.topic.orEmpty()
        holder.tvTopicDetail.text = item.topic.orEmpty()
        holder.tvMaterialsUsed.text = item.materials_used.orEmpty()

        val summary = item.session_notes?.trim().orEmpty()
        holder.tvSummary.text =
            if (summary.isBlank()) "No notes recorded for this teaching session."
            else summary

        applyExpandedState(holder, holder.isExpanded)

        holder.containerHeader.setOnClickListener {
            holder.isExpanded = !holder.isExpanded
            applyExpandedState(holder, holder.isExpanded)
        }
    }

    private fun applyExpandedState(holder: ViewHolder, expanded: Boolean) {
        holder.containerDetails.visibility = if (expanded) View.VISIBLE else View.GONE
        holder.divider.visibility = if (expanded) View.VISIBLE else View.GONE
        holder.imgChevron.rotation = if (expanded) 180f else 0f
    }

    private fun formatDateTime(raw: String): String {
        if (raw.isBlank()) return ""
        return try {
            val inFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            val outFmt = SimpleDateFormat("MMM dd, yyyy · hh:mma", Locale.getDefault())
            val d = inFmt.parse(raw)
            if (d != null) outFmt.format(d) else ""
        } catch (_: Exception) {
            ""
        }
    }

    fun replaceAll(newItems: List<PatientEducationListItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }
}

/* ------------------------------------------------------------------
   FRAGMENT
   ------------------------------------------------------------------ */

class PatientEducationIndexFragment : Fragment(R.layout.fragment_patient_education_index) {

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
        ): PatientEducationIndexFragment {
            val f = PatientEducationIndexFragment()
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

    // header
    private lateinit var tvPageTitle: TextView
    private lateinit var tvPageSubtitle: TextView


    // patient card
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

    // list
    private lateinit var progressEducation: View
    private lateinit var tvEmptyEducation: TextView
    private lateinit var recyclerEducation: RecyclerView
    private lateinit var adapter: PatientEducationAdapter

    private val api: PatientEducationApi by lazy { createApi() }

    override fun onAttach(context: Context) {
        super.onAttach(context)
        patientId = arguments?.getInt(ARG_PATIENT_ID, 0) ?: 0
        facultyId = arguments?.getInt(ARG_FACULTY_ID, 0) ?: 0
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // page header
        tvPageTitle = view.findViewById(R.id.tvPageTitle)
        tvPageSubtitle = view.findViewById(R.id.tvPageSubtitle)


        tvPageTitle.text = "Patient Education Sessions"
        tvPageSubtitle.text =
            "Review past teaching sessions, including topics covered, materials used, and follow-up notes."



        // patient card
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

        bindPatientHeader()

        // list + empty
        progressEducation = view.findViewById(R.id.progressEducation)
        tvEmptyEducation = view.findViewById(R.id.tvEmptyEducation)
        recyclerEducation = view.findViewById(R.id.recyclerEducation)

        tvEmptyEducation.text = "No patient education sessions have been recorded yet."

        adapter = PatientEducationAdapter(mutableListOf())
        recyclerEducation.layoutManager = LinearLayoutManager(requireContext())
        recyclerEducation.adapter = adapter

        loadEducation()
    }

    private fun bindPatientHeader() {
        val name = arguments?.getString(ARG_NAME).orEmpty()
        val mrn = arguments?.getString(ARG_MRN).orEmpty()
        val ageSex = arguments?.getString(ARG_AGE_SEX).orEmpty()
        val ward = arguments?.getString(ARG_WARD).orEmpty()
        val bedNo = arguments?.getString(ARG_BED_NO).orEmpty()
        val admissionDate = arguments?.getString(ARG_ADMISSION_DATE).orEmpty()
        val contact = arguments?.getString(ARG_CONTACT).orEmpty()
        val address = arguments?.getString(ARG_ADDRESS).orEmpty()
        val attending = arguments?.getString(ARG_ATTENDING).orEmpty()
        val status = arguments?.getString(ARG_STATUS).orEmpty()
        val admittingDx = arguments?.getString(ARG_ADMITTING_DX).orEmpty()

        tvPatientName.text = name
        tvAvatarInitial.text = name.trim().take(1).uppercase()

        val mrnPart = if (mrn.isBlank()) "MRN: —" else "MRN: $mrn"
        tvMrnAgeSex.text = "$mrnPart • $ageSex"

        tvUnitBedHeader.text = ward
        tvAdmissionDateHeader.text = admissionDate
        tvBedNoHeader.text = bedNo
        tvContactHeader.text = if (contact.isBlank()) "—" else contact
        tvAttendingHeader.text = if (attending.isBlank()) "—" else attending
        tvAddressHeader.text = if (address.isBlank()) "—" else address

        // value-only; label is handled in XML
        tvAdmittingDx.text = if (admittingDx.isBlank()) "Not specified" else admittingDx

        // ✨ pill-style status header
        val effectiveStatus = status.ifBlank { "Active" }
        styleStatusHeader(chipStatusHeader, effectiveStatus.lowercase(Locale.getDefault()))
    }

    private fun loadEducation() {
        if (patientId <= 0 || facultyId <= 0) {
            Toast.makeText(requireContext(), "Missing patient or faculty info.", Toast.LENGTH_LONG)
                .show()
            return
        }

        progressEducation.visibility = View.VISIBLE
        tvEmptyEducation.visibility = View.GONE
        recyclerEducation.visibility = View.GONE

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val resp = api.listEducation(patientId = patientId, facultyId = facultyId)

                withContext(Dispatchers.Main) {
                    progressEducation.visibility = View.GONE

                    val list: List<PatientEducationListItem> =
                        resp.data ?: emptyList()

                    if (list.isEmpty()) {
                        tvEmptyEducation.visibility = View.VISIBLE
                        recyclerEducation.visibility = View.GONE
                    } else {
                        tvEmptyEducation.visibility = View.GONE
                        recyclerEducation.visibility = View.VISIBLE
                        adapter.replaceAll(list)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    progressEducation.visibility = View.GONE
                    tvEmptyEducation.visibility = View.VISIBLE
                    recyclerEducation.visibility = View.GONE
                    Toast.makeText(
                        requireContext(),
                        "Error loading education sessions: ${e.localizedMessage}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun createApi(): PatientEducationApi {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }

        val headerInterceptor = Interceptor { chain ->
            val original = chain.request()
            val request = original.newBuilder()
                .header("Accept", "application/json")
                .method(original.method, original.body)
                .build()
            chain.proceed(request)
        }

        val client = OkHttpClient.Builder()
            .addInterceptor(logging)
            .addInterceptor(headerInterceptor)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()

        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(PatientEducationApi::class.java)
    }

    /* ------------------------------------------------------------------
       Status pill helpers (chipStatusHeader)
       ------------------------------------------------------------------ */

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
