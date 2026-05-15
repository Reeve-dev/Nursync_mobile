// NcpIndexFragment.kt
package com.example.nursync.chartings

import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable

import android.view.View
import android.view.animation.RotateAnimation
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.nursync.R
import com.google.android.material.button.MaterialButton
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

/* ---------------------------------------------------
 * Data models + API
 * --------------------------------------------------- */

data class NcpItem(
    val id: Int,
    val patient_id: Int,
    val faculty_id: Int,
    val started_at: String?,
    val reviewed_at: String?,
    val dx_primary: String?,
    val dx_related_to: String?,
    val dx_as_evidenced_by: String?,
    val goals: String?,
    val interventions: String?,
    val outcomes_evaluation: String?,
    val status: String?,
    var isExpanded: Boolean = false   // UI-only state
)

data class ApiNcpListResponse(
    val status: String,
    val items: List<NcpItem>?
)

interface NcpListApi {
    @GET("api/v1/chartings/ncp.php")
    suspend fun listNcp(
        @Query("action") action: String = "list",
        @Query("patient_id") patientId: Int,
        @Query("faculty_id") facultyId: Int
    ): ApiNcpListResponse
}

/* ---------------------------------------------------
 * Fragment
 * --------------------------------------------------- */

class NcpIndexFragment : Fragment(R.layout.fragment_ncp_index) {

    companion object {
        private const val ARG_PATIENT_ID = "arg_patient_id"
        private const val ARG_FACULTY_ID = "arg_faculty_id"

        // Header meta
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

        private const val BASE_URL = "https://nursync.online/"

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
        ): NcpIndexFragment {
            return NcpIndexFragment().apply {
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

        private fun buildApi(): NcpListApi {
            val logging = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BODY
            }

            val headers = Interceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("Accept", "application/json")
                    .build()
                chain.proceed(req)
            }

            val client = OkHttpClient.Builder()
                .addInterceptor(headers)
                .addInterceptor(logging)
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .build()

            val retrofit = Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(GsonConverterFactory.create())
                .build()

            return retrofit.create(NcpListApi::class.java)
        }
    }

    private lateinit var recycler: RecyclerView
    private lateinit var progress: ProgressBar
    private lateinit var tvEmpty: TextView
    private lateinit var adapter: NcpAdapter

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        recycler = view.findViewById(R.id.recyclerNcp)
        progress = view.findViewById(R.id.progressNcp)
        tvEmpty = view.findViewById(R.id.tvEmptyNcp)

        setupHeader(view)
        setupRecycler()
        loadNcp()
    }

    private fun setupHeader(view: View) {
        val name = arguments?.getString(ARG_NAME) ?: ""
        val mrn = arguments?.getString(ARG_MRN) ?: ""
        val ageSex = arguments?.getString(ARG_AGE_SEX) ?: ""
        val ward = arguments?.getString(ARG_WARD) ?: ""
        val bedNo = arguments?.getString(ARG_BED_NO) ?: ""
        val admission = arguments?.getString(ARG_ADMISSION_DATE) ?: ""
        val contact = arguments?.getString(ARG_CONTACT) ?: ""
        val address = arguments?.getString(ARG_ADDRESS) ?: ""
        val attending = arguments?.getString(ARG_ATTENDING) ?: ""
        val status = arguments?.getString(ARG_STATUS) ?: "Active"

        val tvAdmittingDx: TextView = view.findViewById(R.id.tvAdmittingDx)
        val admittingDx = requireArguments().getString(ARG_ADMITTING_DX, "")

        // Page title + subtitle
        view.findViewById<TextView>(R.id.tvPageTitle)?.text = "Nursing Care Plan"
        view.findViewById<TextView>(R.id.tvPageSubtitle)?.text =
            "View recorded nursing care plans for this patient."

        // Header card fields
        view.findViewById<TextView>(R.id.tvPatientName)?.text = name
        view.findViewById<TextView>(R.id.tvMrnAgeSex)?.text = "$mrn • $ageSex"
        view.findViewById<TextView>(R.id.tvUnitBedHeader)?.text = "$ward • Bed $bedNo"
        view.findViewById<TextView>(R.id.tvAdmissionDateHeader)?.text = admission
        view.findViewById<TextView>(R.id.tvBedNoHeader)?.text = bedNo
        view.findViewById<TextView>(R.id.tvContactHeader)?.text = contact
        view.findViewById<TextView>(R.id.tvAddressHeader)?.text = address
        view.findViewById<TextView>(R.id.tvAttendingHeader)?.text = attending

        // Correct diagnosis usage
        tvAdmittingDx.text = if (admittingDx.isBlank()) {
            "Admitting Diagnosis: Not specified"
        } else {
            "Admitting Diagnosis: $admittingDx"
        }

        // Status header (now TextView)
        // Status header (TextView pill)
        val chipStatus = view.findViewById<TextView>(R.id.chipStatusHeader)
        val headerStatus = status.lowercase(Locale.getDefault())
        styleStatusHeader(chipStatus, headerStatus)



    }

    private fun setupRecycler() {
        adapter = NcpAdapter()
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter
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


    private fun loadNcp() {
        val patientId = arguments?.getInt(ARG_PATIENT_ID) ?: 0
        val facultyId = arguments?.getInt(ARG_FACULTY_ID) ?: 0

        if (patientId == 0 || facultyId == 0) {
            Toast.makeText(requireContext(), "Missing patient/faculty id", Toast.LENGTH_SHORT).show()
            return
        }

        progress.visibility = View.VISIBLE
        tvEmpty.visibility = View.GONE

        val api = buildApi()

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val resp = api.listNcp(patientId = patientId, facultyId = facultyId)

                withContext(Dispatchers.Main) {
                    progress.visibility = View.GONE
                    val items = resp.items ?: emptyList()

                    if (items.isEmpty()) {
                        tvEmpty.visibility = View.VISIBLE
                        adapter.submitList(mutableListOf())
                    } else {
                        tvEmpty.visibility = View.GONE
                        adapter.submitList(items.toMutableList())
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    progress.visibility = View.GONE
                    tvEmpty.visibility = View.VISIBLE
                    tvEmpty.text = "Unable to load care plans."
                    Toast.makeText(
                        requireContext(),
                        "Error: ${e.localizedMessage}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }
}

/* ---------------------------------------------------
 * RecyclerView Adapter
 * --------------------------------------------------- */

class NcpAdapter : RecyclerView.Adapter<NcpAdapter.NcpViewHolder>() {

    private val items = mutableListOf<NcpItem>()

    fun submitList(newItems: MutableList<NcpItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): NcpViewHolder {
        val v = android.view.LayoutInflater.from(parent.context)
            .inflate(R.layout.item_ncp_index, parent, false)
        return NcpViewHolder(v)
    }

    override fun onBindViewHolder(holder: NcpViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class NcpViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {

        private val tvDxPrimary: TextView = itemView.findViewById(R.id.tvDxPrimary)
        private val tvStatusChip: TextView = itemView.findViewById(R.id.tvStatusChip)
        private val tvStartedAtHeader: TextView = itemView.findViewById(R.id.tvStartedAtHeader)
        private val tvDxSummary: TextView = itemView.findViewById(R.id.tvDxSummary)

        private val containerDetails: View = itemView.findViewById(R.id.containerDetails)
        private val divider: View = itemView.findViewById(R.id.viewDivider)
        private val btnToggle: View = itemView.findViewById(R.id.btnToggle)

        private val tvGoals: TextView = itemView.findViewById(R.id.tvGoals)
        private val tvInterventions: TextView = itemView.findViewById(R.id.tvInterventions)
        private val tvEvaluation: TextView = itemView.findViewById(R.id.tvEvaluation)
        private val tvPlanStarted: TextView = itemView.findViewById(R.id.tvPlanStarted)
        private val tvStatusFooter: TextView = itemView.findViewById(R.id.tvStatusFooter)
        private val tvLastReviewed: TextView = itemView.findViewById(R.id.tvLastReviewed)

        private val sdfApi = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        private val sdfDisplay = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())

        fun bind(item: NcpItem) {
            tvDxPrimary.text = item.dx_primary ?: "Nursing diagnosis"
            val statusText = item.status ?: "Ongoing"
            tvStatusChip.text = statusText

            // Color chip based on status — using TextView backgrounds
            tvStatusChip.setBackgroundResource(R.drawable.bg_status_chip_neutral)

            val startedLabel = formatDateLabel("Started", item.started_at)
            tvStartedAtHeader.text = startedLabel

            val related = item.dx_related_to?.takeIf { it.isNotBlank() } ?: ""
            val aeb = item.dx_as_evidenced_by?.takeIf { it.isNotBlank() } ?: ""
            val summary = buildString {
                if (related.isNotEmpty()) append("r/t $related")
                if (aeb.isNotEmpty()) {
                    if (isNotEmpty()) append(" AEB ")
                    else append("AEB ")
                    append(aeb)
                }
            }
            tvDxSummary.text = if (summary.isNotBlank()) summary else "—"

            tvGoals.text = item.goals?.ifBlank { "—" } ?: "—"
            tvInterventions.text = item.interventions?.ifBlank { "—" } ?: "—"
            tvEvaluation.text = item.outcomes_evaluation?.ifBlank { "—" } ?: "—"

            tvPlanStarted.text = startedLabel.replace("Started", "Plan started")
            tvStatusFooter.text = "Status: $statusText"

            val reviewedLabel = formatDateLabel("Last reviewed", item.reviewed_at)
            tvLastReviewed.text = if (item.reviewed_at.isNullOrBlank()) "" else "• $reviewedLabel"

            // Expand / collapse
            setExpanded(item.isExpanded, animateArrow = false)

            itemView.setOnClickListener {
                toggleExpanded(item)
            }
            btnToggle.setOnClickListener {
                toggleExpanded(item)
            }
        }

        private fun toggleExpanded(item: NcpItem) {
            item.isExpanded = !item.isExpanded
            setExpanded(item.isExpanded, animateArrow = true)
        }

        private fun setExpanded(expanded: Boolean, animateArrow: Boolean) {
            containerDetails.visibility = if (expanded) View.VISIBLE else View.GONE
            divider.visibility = if (expanded) View.VISIBLE else View.GONE

            if (animateArrow) {
                val from = if (expanded) 0f else 180f
                val to = if (expanded) 180f else 0f
                val anim = RotateAnimation(
                    from,
                    to,
                    (btnToggle.width / 2).toFloat(),
                    (btnToggle.height / 2).toFloat()
                )
                anim.duration = 150
                anim.fillAfter = true
                btnToggle.startAnimation(anim)
            } else {
                btnToggle.rotation = if (expanded) 180f else 0f
            }
        }

        private fun formatDateLabel(prefix: String, raw: String?): String {
            if (raw.isNullOrBlank()) return prefix
            return try {
                val d = sdfApi.parse(raw)
                if (d != null) {
                    "$prefix ${sdfDisplay.format(d)}"
                } else prefix
            } catch (_: Exception) {
                "$prefix $raw"
            }
        }
    }
}
