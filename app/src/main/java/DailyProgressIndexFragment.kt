@file:Suppress("SetTextI18n")

package com.example.nursync.chartings

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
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

/* ============================================================
 *  DATA MODELS (Index side only)
 * ============================================================
 */

data class DailyProgressRow(
    val id: Int,
    val patient_id: Int,
    val faculty_id: Int,
    val logged_at: String,
    val summary: String?,
    val plan: String?,
    val status: String?,
    val remarks: String?,
    val created_at: String?,
    val updated_at: String?
)

data class DailyProgressListResponse(
    val status: String,
    val message: String?,
    val items: List<DailyProgressRow>?
)

/* ============================================================
 *  RETROFIT API
 * ============================================================
 */

// interface DailyProgressApi { ... } // assumed already defined elsewhere

/* ============================================================
 *  RECYCLER VIEW ADAPTER (accordion)
 * ============================================================
 */

class DailyProgressIndexAdapter :
    ListAdapter<DailyProgressRow, DailyProgressIndexAdapter.DailyVH>(DiffCallback) {

    // track expanded cards by ID
    private val expandedIds = mutableSetOf<Int>()

    object DiffCallback : DiffUtil.ItemCallback<DailyProgressRow>() {
        override fun areItemsTheSame(oldItem: DailyProgressRow, newItem: DailyProgressRow) =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: DailyProgressRow, newItem: DailyProgressRow) =
            oldItem == newItem
    }

    inner class DailyVH(view: View) : RecyclerView.ViewHolder(view) {
        val headerRow: View = view.findViewById(R.id.headerRow)
        val iconToggle: ImageView = view.findViewById(R.id.iconToggle)
        val tvDate: TextView = view.findViewById(R.id.tvDate)

        val containerContent: View = view.findViewById(R.id.containerContent)
        val tvSummary: TextView = view.findViewById(R.id.tvSummary)
        val tvPlan: TextView = view.findViewById(R.id.tvPlan)
        val tvRemarks: TextView = view.findViewById(R.id.tvRemarks)
        val tvEntryDate: TextView = view.findViewById(R.id.tvEntryDate)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DailyVH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_daily_progress_index, parent, false)
        return DailyVH(v)
    }

    override fun onBindViewHolder(holder: DailyVH, position: Int) {
        val item = getItem(position)

        holder.tvDate.text = formatDate(item.logged_at) ?: item.logged_at
        holder.tvSummary.text = item.summary?.takeIf { it.isNotBlank() } ?: "—"
        holder.tvPlan.text = item.plan?.takeIf { it.isNotBlank() } ?: "—"
        holder.tvRemarks.text = item.remarks?.takeIf { it.isNotBlank() } ?: "—"

        val entryPretty = formatDate(item.created_at)
        holder.tvEntryDate.text = "Entry date: ${entryPretty ?: (item.created_at ?: "—")}"

        val expanded = expandedIds.contains(item.id)
        holder.containerContent.visibility = if (expanded) View.VISIBLE else View.GONE
        holder.iconToggle.rotation = if (expanded) 180f else 0f

        holder.headerRow.setOnClickListener {
            if (expanded) expandedIds.remove(item.id) else expandedIds.add(item.id)
            notifyItemChanged(holder.bindingAdapterPosition)
        }
    }

    private fun formatDate(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return try {
            val inFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
            val outFmt = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
            outFmt.format(inFmt.parse(raw)!!)
        } catch (_: Exception) {
            null
        }
    }
}

/* ============================================================
 *  FRAGMENT
 * ============================================================
 */

class DailyProgressIndexFragment : Fragment(R.layout.fragment_daily_progress_index) {

    companion object {
        private const val BASE_URL = "https://nursync.online/api/v1/"

        private const val ARG_PATIENT_ID = "arg_patient_id"
        private const val ARG_FACULTY_ID = "arg_faculty_id"

        private const val ARG_NAME = "arg_name"
        private const val ARG_MRN = "arg_mrn"
        private const val ARG_AGE_SEX = "arg_age_sex"
        private const val ARG_WARD = "arg_ward"
        private const val ARG_BED_NO = "arg_bed_no"
        private const val ARG_ADMISSION = "arg_admission"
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
            admission: String,
            contact: String,
            address: String,
            attending: String,
            status: String,
            admittingDx: String
        ): DailyProgressIndexFragment {
            return DailyProgressIndexFragment().apply {
                arguments = Bundle().apply {
                    putInt(ARG_PATIENT_ID, patientId)
                    putInt(ARG_FACULTY_ID, facultyId)
                    putString(ARG_NAME, name)
                    putString(ARG_MRN, mrn)
                    putString(ARG_AGE_SEX, ageSex)
                    putString(ARG_WARD, ward)
                    putString(ARG_BED_NO, bedNo)
                    putString(ARG_ADMISSION, admission)
                    putString(ARG_CONTACT, contact)
                    putString(ARG_ADDRESS, address)
                    putString(ARG_ATTENDING, attending)
                    putString(ARG_STATUS, status)
                    putString(ARG_ADMITTING_DX, admittingDx)
                }
            }
        }
    }

    private var patientId: Int = 0
    private var facultyId: Int = 0

    private lateinit var adapter: DailyProgressIndexAdapter

    private val httpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }
        OkHttpClient.Builder()
            .addInterceptor(logging as Interceptor)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private val retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(httpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    private val api by lazy { retrofit.create(DailyProgressApi::class.java) }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        patientId = arguments?.getInt(ARG_PATIENT_ID) ?: 0
        facultyId = arguments?.getInt(ARG_FACULTY_ID) ?: 0

        // Page header
        val tvPageTitle = view.findViewById<TextView>(R.id.tvPageTitle)
        val tvPageSubtitle = view.findViewById<TextView>(R.id.tvPageSubtitle)
        tvPageTitle.text = "Daily Progress / Summary"
        tvPageSubtitle.text =
            "View daily progress notes, plans, and remarks recorded for this patient."

        // Patient header card
        val tvPatientName = view.findViewById<TextView>(R.id.tvPatientName)
        val tvMrnAgeSex = view.findViewById<TextView>(R.id.tvMrnAgeSex)
        val tvUnitBed = view.findViewById<TextView>(R.id.tvUnitBedHeader)
        val tvAdmission = view.findViewById<TextView>(R.id.tvAdmissionDateHeader)
        val tvBedNo = view.findViewById<TextView>(R.id.tvBedNoHeader)
        val tvContact = view.findViewById<TextView>(R.id.tvContactHeader)
        val tvAddress = view.findViewById<TextView>(R.id.tvAddressHeader)
        val tvAttending = view.findViewById<TextView>(R.id.tvAttendingHeader)
        val tvStatusHeader = view.findViewById<TextView>(R.id.chipStatusHeader) // ← now TextView
        val tvAvatarInitial = view.findViewById<TextView>(R.id.tvAvatarInitial)
        val tvAdmittingDx = view.findViewById<TextView>(R.id.tvAdmittingDx)

        val name = arguments?.getString(ARG_NAME).orEmpty()
        val mrn = arguments?.getString(ARG_MRN).orEmpty()
        val ageSex = arguments?.getString(ARG_AGE_SEX).orEmpty()
        val ward = arguments?.getString(ARG_WARD).orEmpty()
        val bedNo = arguments?.getString(ARG_BED_NO).orEmpty()
        val admission = arguments?.getString(ARG_ADMISSION).orEmpty()
        val contact = arguments?.getString(ARG_CONTACT).orEmpty()
        val address = arguments?.getString(ARG_ADDRESS).orEmpty()
        val attending = arguments?.getString(ARG_ATTENDING).orEmpty()
        val status = arguments?.getString(ARG_STATUS).orEmpty()

        tvPatientName.text = name
        tvMrnAgeSex.text = "$mrn • $ageSex"
        tvUnitBed.text = ward
        tvAdmission.text = admission
        tvBedNo.text = bedNo
        tvContact.text = contact.ifBlank { "—" }
        tvAddress.text = address.ifBlank { "—" }
        tvAttending.text = attending.ifBlank { "—" }
        tvAvatarInitial.text = name.firstOrNull()?.uppercaseChar()?.toString() ?: "?"

        val admittingDx = arguments?.getString(ARG_ADMITTING_DX).orEmpty().trim()
        tvAdmittingDx.text =
            if (admittingDx.isBlank()) "Admitting Diagnosis: Not specified"
            else " $admittingDx"

        // ✨ Pill-style status header
        val effectiveStatus = status.ifBlank { "Active" }
        styleStatusHeader(tvStatusHeader, effectiveStatus)

        // Recycler + states
        val recycler = view.findViewById<RecyclerView>(R.id.recyclerDaily)
        val progress = view.findViewById<ProgressBar>(R.id.progressDaily)
        val tvEmpty = view.findViewById<TextView>(R.id.tvEmptyDaily)

        adapter = DailyProgressIndexAdapter()
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter

        // --------------------------------------------------------
        // Load Daily Progress list from API
        // --------------------------------------------------------
        progress.visibility = View.VISIBLE
        tvEmpty.visibility = View.GONE

        lifecycleScope.launch {
            try {
                val response: DailyProgressListResponse = withContext(Dispatchers.IO) {
                    api.listDailyProgress(
                        patientId = patientId,
                        facultyId = facultyId
                    )
                }

                progress.visibility = View.GONE

                if (response.status != "ok") {
                    tvEmpty.text = response.message ?: "Unable to load daily progress."
                    tvEmpty.visibility = View.VISIBLE
                    return@launch
                }

                val rows = response.items ?: emptyList()
                if (rows.isEmpty()) {
                    tvEmpty.text = "No daily progress records yet."
                    tvEmpty.visibility = View.VISIBLE
                } else {
                    tvEmpty.visibility = View.GONE
                    adapter.submitList(rows)
                }
            } catch (e: Exception) {
                progress.visibility = View.GONE
                tvEmpty.text = "Failed to load data. Please try again."
                tvEmpty.visibility = View.VISIBLE
                e.printStackTrace()
            }
        }
    }

    /* ------------------------------------------------------------
       Status pill helpers (chipStatusHeader)
       ------------------------------------------------------------ */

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
