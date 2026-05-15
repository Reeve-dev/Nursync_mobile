@file:Suppress("SetTextI18n")

package com.example.nursync.chartings

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.nursync.R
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
import java.util.Locale
import java.util.concurrent.TimeUnit

// ---------------------------------------------------------------------
// Retrofit models / API
// ---------------------------------------------------------------------

data class DiagnosticResult(
    val id: Long?,
    val patient_id: Long?,
    val faculty_id: Long?,
    val result_type: String?,
    val result_title: String?,
    val result_date: String?,
    val significant_findings: String?,
    val critical_values: String?,
    val interpretation_notes: String?,
    val actions_taken: String?,
    val attachment_path: String?,
    val is_archived: Int?,
    val created_at: String?,
    val updated_at: String?
)

data class DiagnosticResultListPayload(
    val items: List<DiagnosticResult>?,
    val limit: Int?,
    val offset: Int?
)

data class DiagnosticApiResponseList(
    val status: String,
    val message: String?,
    val data: DiagnosticResultListPayload?
)

interface DiagnosticResultsIndexApi {
    @GET("api/v1/chartings/diagnostic_results.php")
    suspend fun getDiagnosticResults(
        @Query("patient_id") patientId: Int,
        @Query("faculty_id") facultyId: Int,
        @Query("include_archived") includeArchived: Int = 0
    ): DiagnosticApiResponseList
}

// ---------------------------------------------------------------------
// Fragment
// ---------------------------------------------------------------------

class DiagnosticResultsIndexFragment :
    Fragment(R.layout.fragment_diagnostic_result_index) {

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
        ): DiagnosticResultsIndexFragment {
            val f = DiagnosticResultsIndexFragment()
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

    private val patientId: Int by lazy { requireArguments().getInt(ARG_PATIENT_ID, 0) }
    private val facultyId: Int by lazy { requireArguments().getInt(ARG_FACULTY_ID, 0) }

    private lateinit var api: DiagnosticResultsIndexApi
    private lateinit var adapter: DiagnosticResultsAdapter

    // Patient header views
    private lateinit var tvPageSubtitle: TextView
    private lateinit var tvPatientName: TextView
    private lateinit var tvMrnAgeSex: TextView
    private lateinit var tvUnitBedHeader: TextView
    private lateinit var tvAdmissionDateHeader: TextView
    private lateinit var tvBedNoHeader: TextView
    private lateinit var tvContactHeader: TextView
    private lateinit var tvAttendingHeader: TextView
    private lateinit var tvAddressHeader: TextView
    private lateinit var tvAdmittingDx: TextView
    private lateinit var tvAvatarInitial: TextView
    private lateinit var tvStatusHeader: TextView   // TextView badge

    // List views
    private lateinit var progressResult: ProgressBar
    private lateinit var tvEmptyResult: TextView
    private lateinit var recyclerResult: RecyclerView

    private val apiInputFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    private val apiInputFormatShort = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val displayFormat = SimpleDateFormat("MMM dd, yyyy · hh:mma", Locale.getDefault())

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Build Retrofit client
        api = buildRetrofit().create(DiagnosticResultsIndexApi::class.java)

        // Bind patient header views
        tvPageSubtitle = view.findViewById(R.id.tvPageSubtitle)
        tvPatientName = view.findViewById(R.id.tvPatientName)
        tvMrnAgeSex = view.findViewById(R.id.tvMrnAgeSex)
        tvUnitBedHeader = view.findViewById(R.id.tvUnitBedHeader)
        tvAdmissionDateHeader = view.findViewById(R.id.tvAdmissionDateHeader)
        tvBedNoHeader = view.findViewById(R.id.tvBedNoHeader)
        tvContactHeader = view.findViewById(R.id.tvContactHeader)
        tvAttendingHeader = view.findViewById(R.id.tvAttendingHeader)
        tvAddressHeader = view.findViewById(R.id.tvAddressHeader)
        tvAdmittingDx = view.findViewById(R.id.tvAdmittingDx)
        tvAvatarInitial = view.findViewById(R.id.tvAvatarInitial)
        tvStatusHeader = view.findViewById(R.id.chipStatusHeader)  // id reused, now TextView

        // Bind list views
        progressResult = view.findViewById(R.id.progressResult)
        tvEmptyResult = view.findViewById(R.id.tvEmptyResult)
        recyclerResult = view.findViewById(R.id.recyclerResult)

        // Setup static text tweaks
        view.findViewById<TextView>(R.id.tvPageTitle)?.text = "Diagnostic Results"
        tvPageSubtitle.text =
            "View recorded imaging and laboratory results, key findings, and nursing interpretation for this patient."
        tvEmptyResult.text = "No diagnostic results have been recorded yet."



        // Fill patient info from arguments (with pill styling)
        bindPatientHeaderFromArgs()

        // Setup RecyclerView
        adapter = DiagnosticResultsAdapter(emptyList())
        recyclerResult.layoutManager = LinearLayoutManager(requireContext())
        recyclerResult.adapter = adapter

        // Load data
        loadDiagnosticResults()
    }

    // -----------------------------------------------------------------
    // Retrofit builder
    // -----------------------------------------------------------------

    private fun buildRetrofit(): Retrofit {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }

        val headerInterceptor = Interceptor { chain ->
            val original = chain.request()
            val builder = original.newBuilder()
                .header("X-Requested-With", "XMLHttpRequest")
            chain.proceed(builder.build())
        }

        val client = OkHttpClient.Builder()
            .addInterceptor(logging)
            .addInterceptor(headerInterceptor)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()

        val baseUrl = getString(R.string.api_base_url) // must end with "/"
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    // -----------------------------------------------------------------
    // Patient header binding
    // -----------------------------------------------------------------

    private fun bindPatientHeaderFromArgs() {
        val name = requireArguments().getString(ARG_NAME, "Lastname, Firstname")
        val mrn = requireArguments().getString(ARG_MRN, "MRN: —")
        val ageSex = requireArguments().getString(ARG_AGE_SEX, "Sex: — • Age: —")
        val ward = requireArguments().getString(ARG_WARD, "—")
        val bedNo = requireArguments().getString(ARG_BED_NO, "—")
        val admission = requireArguments().getString(ARG_ADMISSION_DATE, "—")
        val contact = requireArguments().getString(ARG_CONTACT, "—")
        val address = requireArguments().getString(ARG_ADDRESS, "—")
        val attending = requireArguments().getString(ARG_ATTENDING, "—")
        val status = requireArguments().getString(ARG_STATUS, "Active")
        val admittingDx = requireArguments().getString(ARG_ADMITTING_DX, "").trim()

        tvPatientName.text = name
        tvMrnAgeSex.text = "$mrn • $ageSex"
        tvUnitBedHeader.text = ward
        tvAdmissionDateHeader.text = admission
        tvBedNoHeader.text = bedNo
        tvContactHeader.text = contact
        tvAttendingHeader.text = attending
        tvAddressHeader.text = address

        tvAdmittingDx.text =
            if (admittingDx.isBlank()) "Admitting Diagnosis: Not specified"
            else " $admittingDx"

        // ✨ Apply pill styling instead of plain text
        val effectiveStatus = status.ifBlank { "Active" }
        val normalized = effectiveStatus.lowercase(Locale.getDefault())
        styleStatusHeader(tvStatusHeader, normalized)

        val initial = name.trim().firstOrNull()?.uppercaseChar() ?: 'P'
        tvAvatarInitial.text = initial.toString()
    }

    // -----------------------------------------------------------------
    // Load & bind diagnostic results
    // -----------------------------------------------------------------

    private fun loadDiagnosticResults() {
        if (patientId <= 0 || facultyId <= 0) {
            Toast.makeText(
                requireContext(),
                "Missing patient or faculty information.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        progressResult.visibility = View.VISIBLE
        tvEmptyResult.visibility = View.GONE

        lifecycleScope.launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    api.getDiagnosticResults(patientId, facultyId, includeArchived = 0)
                }

                if (response.status == "success") {
                    val items = response.data?.items ?: emptyList()
                    if (items.isEmpty()) {
                        adapter.updateItems(emptyList())
                        tvEmptyResult.visibility = View.VISIBLE
                    } else {
                        adapter.updateItems(items)
                        tvEmptyResult.visibility = View.GONE
                    }
                } else {
                    val msg = response.message ?: "Unable to load diagnostic results."
                    Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                Toast.makeText(
                    requireContext(),
                    "Network error: ${e.localizedMessage}",
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                progressResult.visibility = View.GONE
            }
        }
    }

    // -----------------------------------------------------------------
    // Adapter / ViewHolder for accordion list
    // -----------------------------------------------------------------

    inner class DiagnosticResultsAdapter(
        private var items: List<DiagnosticResult>
    ) : RecyclerView.Adapter<DiagnosticResultsAdapter.DiagnosticViewHolder>() {

        private val expandedIds = mutableSetOf<Long>()

        inner class DiagnosticViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            val containerHeader: View = itemView.findViewById(R.id.containerHeader)
            val containerExpanded: View = itemView.findViewById(R.id.containerExpanded)
            val imgExpand: View = itemView.findViewById(R.id.imgExpand)
            val txtDateTime: TextView = itemView.findViewById(R.id.txtDateTime)
            val txtSummary: TextView = itemView.findViewById(R.id.txtSummary)
            val tvResultType: TextView = itemView.findViewById(R.id.chipResultType)
            val txtTypeValue: TextView = itemView.findViewById(R.id.txtTypeValue)
            val txtCollectedLogged: TextView = itemView.findViewById(R.id.txtCollectedLogged)
            val txtResultTypeFooter: TextView = itemView.findViewById(R.id.txtResultTypeFooter)
        }

        override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): DiagnosticViewHolder {
            val v = android.view.LayoutInflater.from(parent.context)
                .inflate(R.layout.item_diagnostic_result_index, parent, false)
            return DiagnosticViewHolder(v)
        }

        override fun onBindViewHolder(holder: DiagnosticViewHolder, position: Int) {
            val item = items[position]
            val id = item.id ?: position.toLong()

            val rawDate = item.result_date ?: item.created_at
            val displayDate = rawDate?.let { fmtResultDate(it) } ?: "—"

            holder.txtDateTime.text = displayDate

            val summary = item.significant_findings?.takeIf { it.isNotBlank() }
                ?: "No summary entered."
            holder.txtSummary.text = summary

            val type = item.result_type?.ifBlank { "N/A" } ?: "N/A"
            holder.tvResultType.text = type.uppercase(Locale.getDefault())
            holder.txtTypeValue.text = type
            holder.txtResultTypeFooter.text = "Result type: $type"

            holder.txtCollectedLogged.text = "Collected / logged $displayDate"

            val expanded = expandedIds.contains(id)
            holder.containerExpanded.visibility = if (expanded) View.VISIBLE else View.GONE
            holder.imgExpand.rotation = if (expanded) 180f else 0f

            holder.containerHeader.setOnClickListener {
                if (expanded) expandedIds.remove(id) else expandedIds.add(id)
                notifyItemChanged(position)
            }
        }

        override fun getItemCount(): Int = items.size

        fun updateItems(newItems: List<DiagnosticResult>) {
            items = newItems
            expandedIds.clear()
            notifyDataSetChanged()
        }
    }

    private fun fmtResultDate(raw: String): String {
        return try {
            val dt = try {
                apiInputFormat.parse(raw)
            } catch (_: Exception) {
                apiInputFormatShort.parse(raw)
            }
            if (dt != null) displayFormat.format(dt) else raw
        } catch (e: Exception) {
            raw
        }
    }

    /* -----------------------------------------------------------------
       Status pill helpers (chipStatusHeader)
       ----------------------------------------------------------------- */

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
