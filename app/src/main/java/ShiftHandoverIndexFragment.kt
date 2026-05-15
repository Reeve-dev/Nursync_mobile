// ShiftHandoverIndexFragment.kt
package com.example.nursync.chartings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import java.util.Locale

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
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.text.SimpleDateFormat
import java.util.concurrent.TimeUnit

/* ---------- API models ---------- */

data class ShiftHandoverItem(
    val id: Int,
    val handed_over_at: String?,
    val shift: String?,
    val summary: String?,
    val pending_orders: String?,
    val tasks: String?,
    val remarks: String?,
    // local-only UI state
    var isExpanded: Boolean = false
)

data class ShiftHandoverListResponse(
    val status: String,
    val message: String? = null,
    val items: List<ShiftHandoverItem>? = null
)

interface ShiftHandoverIndexApi {
    @GET("shift_handover.php")
    suspend fun listHandovers(
        @Query("action") action: String = "list",
        @Query("patient_id") patientId: Int,
        @Query("faculty_id") facultyId: Int
    ): ShiftHandoverListResponse
}

/* ---------- Fragment ---------- */

class ShiftHandoverIndexFragment : Fragment(R.layout.fragment_shift_handover_index) {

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


        private const val BASE_URL = "https://nursync.online/api/v1/chartings/"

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
        ): ShiftHandoverIndexFragment {
            return ShiftHandoverIndexFragment().apply {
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

    private val patientId by lazy { requireArguments().getInt(ARG_PATIENT_ID) }
    private val facultyId by lazy { requireArguments().getInt(ARG_FACULTY_ID) }

    private val api: ShiftHandoverIndexApi by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }
        val client = OkHttpClient.Builder()
            .addInterceptor(logging)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()

        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ShiftHandoverIndexApi::class.java)
    }

    private lateinit var recycler: RecyclerView
    private lateinit var adapter: HandoverAdapter
    private lateinit var progress: ProgressBar
    private lateinit var tvEmpty: TextView

    private val items = mutableListOf<ShiftHandoverItem>()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        /* ---------- Header texts ---------- */

        val tvPageTitle: TextView = view.findViewById(R.id.tvPageTitle)
        val tvPageSubtitle: TextView = view.findViewById(R.id.tvPageSubtitle)


        tvPageTitle.text = "Shift Handover"
        tvPageSubtitle.text =
            "View SBAR-style handover notes, key points, and follow-up tasks for this patient."



        // Patient header card
        val tvStatusHeader: TextView = view.findViewById(R.id.chipStatusHeader) // TextView now
        val tvAvatarInitial: TextView = view.findViewById(R.id.tvAvatarInitial)
        val tvPatientName: TextView = view.findViewById(R.id.tvPatientName)
        val tvMrnAgeSex: TextView = view.findViewById(R.id.tvMrnAgeSex)
        val tvUnitBedHeader: TextView = view.findViewById(R.id.tvUnitBedHeader)
        val tvAdmissionDateHeader: TextView = view.findViewById(R.id.tvAdmissionDateHeader)
        val tvBedNoHeader: TextView = view.findViewById(R.id.tvBedNoHeader)
        val tvContactHeader: TextView = view.findViewById(R.id.tvContactHeader)
        val tvAttendingHeader: TextView = view.findViewById(R.id.tvAttendingHeader)
        val tvAddressHeader: TextView = view.findViewById(R.id.tvAddressHeader)
        val tvAdmittingDx: TextView = view.findViewById(R.id.tvAdmittingDx)

        val name = requireArguments().getString(ARG_NAME, "—")
        val mrn = requireArguments().getString(ARG_MRN, "MRN: —")
        val ageSex = requireArguments().getString(ARG_AGE_SEX, "Sex: — • Age: —")
        val ward = requireArguments().getString(ARG_WARD, "—")
        val bedNo = requireArguments().getString(ARG_BED_NO, "—")
        val admissionDate = requireArguments().getString(ARG_ADMISSION_DATE, "—")
        val contact = requireArguments().getString(ARG_CONTACT, "—")
        val address = requireArguments().getString(ARG_ADDRESS, "—")
        val attending = requireArguments().getString(ARG_ATTENDING, "—")

        val statusRaw = requireArguments().getString(ARG_STATUS, "Active")

// Normalize + apply pill styling
        val effectiveStatus = statusRaw.ifBlank { "Active" }
        val headerStatus = effectiveStatus.lowercase(Locale.getDefault())
        styleStatusHeader(tvStatusHeader, headerStatus)


        tvPatientName.text = name
        tvMrnAgeSex.text = "$mrn • $ageSex"
        tvAvatarInitial.text = name.firstOrNull()?.uppercaseChar()?.toString() ?: "P"
        tvUnitBedHeader.text = "$ward • Bed $bedNo"
        tvAdmissionDateHeader.text = admissionDate
        tvBedNoHeader.text = bedNo
        tvContactHeader.text = contact
        tvAttendingHeader.text = attending
        tvAddressHeader.text = address
  // ← just text now

        val admittingDx = requireArguments().getString(ARG_ADMITTING_DX, "")
        tvAdmittingDx.text = admittingDx.ifBlank { "Not specified" }


        /* ---------- Recycler / loading ---------- */

        recycler = view.findViewById(R.id.recyclerhandover)
        progress = view.findViewById(R.id.progresshandover)
        tvEmpty = view.findViewById(R.id.tvEmptyhandover)

        adapter = HandoverAdapter(items)
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter

        // Make the empty text specific to handover
        tvEmpty.text = "No handovers have been recorded yet."

        loadHandovers()
    }

    private fun loadHandovers() {
        progress.visibility = View.VISIBLE
        tvEmpty.visibility = View.GONE

        lifecycleScope.launch {
            val response = try {
                withContext(Dispatchers.IO) {
                    api.listHandovers(
                        patientId = patientId,
                        facultyId = facultyId
                    )
                }
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }

            progress.visibility = View.GONE

            if (response == null) {
                Toast.makeText(
                    requireContext(),
                    "Unable to load handover records. Please check your connection.",
                    Toast.LENGTH_LONG
                ).show()
                if (items.isEmpty()) tvEmpty.visibility = View.VISIBLE
                return@launch
            }

            if (response.status != "success") {
                Toast.makeText(
                    requireContext(),
                    response.message ?: "Failed to load handover records.",
                    Toast.LENGTH_LONG
                ).show()
                if (items.isEmpty()) tvEmpty.visibility = View.VISIBLE
                return@launch
            }

            items.clear()
            items.addAll(response.items ?: emptyList())
            adapter.notifyDataSetChanged()

            tvEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        }
    }

    /* ---------- RecyclerView Adapter ---------- */

    private class HandoverAdapter(
        private val data: List<ShiftHandoverItem>
    ) : RecyclerView.Adapter<HandoverAdapter.HandoverViewHolder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HandoverViewHolder {
            val v = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_shift_handover_index, parent, false)
            return HandoverViewHolder(v)
        }

        override fun onBindViewHolder(holder: HandoverViewHolder, position: Int) {
            val item = data[position]
            holder.bind(item)
        }

        override fun getItemCount(): Int = data.size

        inner class HandoverViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            private val headerRow: View = view.findViewById(R.id.headerRow)
            private val imgChevron: View = view.findViewById(R.id.imgChevron)
            private val layoutExpanded: View = view.findViewById(R.id.layoutExpanded)
            private val tvKeyPoints: TextView = view.findViewById(R.id.tvKeyPoints)
            private val tvTasks: TextView = view.findViewById(R.id.tvTasks)
            private val tvRemarks: TextView = view.findViewById(R.id.tvRemarks)
            private val tvShiftDate: TextView = view.findViewById(R.id.tvShiftDate)

            fun bind(item: ShiftHandoverItem) {
                tvKeyPoints.text = item.summary.orDash()
                // show tasks from tasks field if present, else from pending_orders
                val tasksText = item.tasks.takeIf { !it.isNullOrBlank() } ?: item.pending_orders
                tvTasks.text = tasksText.orDash()
                tvRemarks.text = item.remarks.orDash()
                tvShiftDate.text = "Shift date: ${formatShiftDate(item.handed_over_at, item.shift)}"

                layoutExpanded.visibility = if (item.isExpanded) View.VISIBLE else View.GONE
                imgChevron.rotation = if (item.isExpanded) 180f else 0f

                headerRow.setOnClickListener {
                    item.isExpanded = !item.isExpanded
                    notifyItemChanged(bindingAdapterPosition)
                }
            }

            private fun String?.orDash(): String =
                if (this.isNullOrBlank()) "—" else this

            private fun formatShiftDate(raw: String?, shift: String?): String {
                if (raw.isNullOrBlank()) return shift ?: "—"
                return try {
                    val src = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                    val dest = SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault())
                    val dt = src.parse(raw)
                    val base = if (dt != null) dest.format(dt) else raw
                    if (!shift.isNullOrBlank()) "$base ($shift)" else base
                } catch (e: Exception) {
                    if (!shift.isNullOrBlank()) "$raw ($shift)" else raw
                }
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

}
