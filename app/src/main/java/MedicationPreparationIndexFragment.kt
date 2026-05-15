@file:Suppress("SetTextI18n")

package com.example.nursync.chartings

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.nursync.R
import com.google.android.material.button.MaterialButton
// ⛔ removed: import com.google.android.material.chip.Chip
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
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

/* -------------------- API models / interface -------------------- */

data class MedPrepRecord(
    val id: Int,
    val patient_id: Int,
    val faculty_id: Int,
    val medication_name: String?,
    val dose: String?,
    val route: String?,
    val preparation_steps: String?,
    val double_checked_by: String?,
    val safety_checks_completed: String?,
    val time_prepared: String?,
    val remarks: String?,
    val is_archived: Int?
) {
    // local-only field for accordion state
    var isExpanded: Boolean = false
}

data class MedPrepListResponse(
    val status: String,
    val message: String?,
    val data: List<MedPrepRecord>?
)

interface MedicationPrepIndexApi {
    @GET("api/v1/chartings/med_prep.php")
    suspend fun listPreparations(
        @Query("patient_id") patientId: Int,
        @Query("faculty_id") facultyId: Int,
        @Query("include_archived") includeArchived: Int = 0
    ): MedPrepListResponse
}

/* -------------------- Fragment -------------------- */

class MedicationPreparationIndexFragment :
    Fragment(R.layout.fragment_medication_preparation_index) {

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
        ): MedicationPreparationIndexFragment {
            val f = MedicationPreparationIndexFragment()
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

    // Patient header views
    private lateinit var tvPageTitle: TextView
    private lateinit var tvPageSubtitle: TextView

    private lateinit var tvStatusHeader: TextView        // ← was Chip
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
    private lateinit var recyclerMedication: RecyclerView
    private lateinit var progressMedication: ProgressBar
    private lateinit var tvEmptyMedication: TextView

    private val api: MedicationPrepIndexApi by lazy { createApi(requireContext()) }
    private val adapter = MedicationPrepAdapter()

    private val apiInputFormat =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    private val displayFormat =
        SimpleDateFormat("MMM dd, yyyy • hh:mma", Locale.getDefault())

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        patientId = requireArguments().getInt(ARG_PATIENT_ID)
        facultyId = requireArguments().getInt(ARG_FACULTY_ID)

        bindViews(view)
        bindPatientHeader()
        setupRecycler()


        loadMedicationPreparations()
    }

    private fun bindViews(view: View) {
        tvPageTitle = view.findViewById(R.id.tvPageTitle)
        tvPageSubtitle = view.findViewById(R.id.tvPageSubtitle)

        tvStatusHeader = view.findViewById(R.id.chipStatusHeader) // id reused, now TextView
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

        recyclerMedication = view.findViewById(R.id.recyclerMedication)
        progressMedication = view.findViewById(R.id.progressMedication)
        tvEmptyMedication = view.findViewById(R.id.tvEmptyMedication)

        // Override title/subtitle text to match Medication Preparation
        tvPageTitle.text = "Medication Preparation Log"
        tvPageSubtitle.text =
            "View documented medication preparations for this patient before administration."
    }

    private fun bindPatientHeader() {
        val name = requireArguments().getString(ARG_NAME, "Patient")
        val mrn = requireArguments().getString(ARG_MRN, "—")
        val ageSex = requireArguments().getString(ARG_AGE_SEX, "Sex: — • Age: —")
        val ward = requireArguments().getString(ARG_WARD, "—")
        val bedNo = requireArguments().getString(ARG_BED_NO, "—")
        val admissionDate = requireArguments().getString(ARG_ADMISSION_DATE, "—")
        val contact = requireArguments().getString(ARG_CONTACT, "—")
        val address = requireArguments().getString(ARG_ADDRESS, "—")
        val attending = requireArguments().getString(ARG_ATTENDING, "—")
        val status = requireArguments().getString(ARG_STATUS, "Active")
        val admittingDx = requireArguments().getString(ARG_ADMITTING_DX, "Not specified")

        tvPatientName.text = name
        tvAvatarInitial.text = name.firstOrNull()?.uppercaseChar()?.toString() ?: "P"

        tvMrnAgeSex.text = "MRN: $mrn • $ageSex"
        tvUnitBedHeader.text = ward
        tvAdmissionDateHeader.text = admissionDate
        tvBedNoHeader.text = bedNo
        tvContactHeader.text = contact
        tvAttendingHeader.text = attending
        tvAddressHeader.text = address
        tvAdmittingDx.text = " $admittingDx"

        // ✨ Use pill styling instead of plain text
        val effectiveStatus = status ?: "Active"
        styleStatusHeader(tvStatusHeader, effectiveStatus)
    }

    private fun setupRecycler() {
        recyclerMedication.layoutManager = LinearLayoutManager(requireContext())
        recyclerMedication.adapter = adapter
    }



    private fun loadMedicationPreparations() {
        progressMedication.visibility = View.VISIBLE
        tvEmptyMedication.visibility = View.GONE

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val response = api.listPreparations(patientId, facultyId, includeArchived = 0)

                withContext(Dispatchers.Main) {
                    progressMedication.visibility = View.GONE

                    if (response.status != "success") {
                        Toast.makeText(
                            requireContext(),
                            response.message ?: "Failed to load medication preparations.",
                            Toast.LENGTH_LONG
                        ).show()
                        tvEmptyMedication.visibility = View.VISIBLE
                        return@withContext
                    }

                    val list = response.data.orEmpty()

                    if (list.isEmpty()) {
                        tvEmptyMedication.text = "No medication preparations have been recorded yet."
                        tvEmptyMedication.visibility = View.VISIBLE
                    } else {
                        tvEmptyMedication.visibility = View.GONE
                    }

                    list.forEach { record ->
                        record.isExpanded = false
                    }

                    adapter.submitList(list, ::formatDateTime)
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    progressMedication.visibility = View.GONE
                    tvEmptyMedication.text = "Unable to load data. Please try again."
                    tvEmptyMedication.visibility = View.VISIBLE

                    Toast.makeText(
                        requireContext(),
                        "Network error: ${e.localizedMessage}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun formatDateTime(raw: String?): String {
        if (raw.isNullOrBlank()) return "—"
        return try {
            val date = apiInputFormat.parse(raw)
            if (date != null) displayFormat.format(date) else raw
        } catch (e: ParseException) {
            raw
        }
    }

    /* -------------------- Retrofit factory -------------------- */

    private fun createApi(context: Context): MedicationPrepIndexApi {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }

        val headerInterceptor = Interceptor { chain ->
            val original = chain.request()
            val newReq = original.newBuilder()
                .header("Accept", "application/json")
                .build()
            chain.proceed(newReq)
        }

        val client = OkHttpClient.Builder()
            .addInterceptor(headerInterceptor)
            .addInterceptor(logging)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        return retrofit.create(MedicationPrepIndexApi::class.java)
    }

    /* -------------------- Status pill helpers (chipStatusHeader) -------------------- */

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

/* -------------------- RecyclerView Adapter -------------------- */

class MedicationPrepAdapter :
    RecyclerView.Adapter<MedicationPrepAdapter.MedPrepViewHolder>() {

    private val items = mutableListOf<MedPrepRecord>()
    private var formatter: ((String?) -> String)? = null

    fun submitList(newItems: List<MedPrepRecord>, dateFormatter: (String?) -> String) {
        items.clear()
        items.addAll(newItems)
        formatter = dateFormatter
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): MedPrepViewHolder {
        val view = android.view.LayoutInflater.from(parent.context)
            .inflate(R.layout.item_medication_preparation_index, parent, false)
        return MedPrepViewHolder(view)
    }

    override fun onBindViewHolder(holder: MedPrepViewHolder, position: Int) {
        holder.bind(items[position], formatter)
    }

    override fun getItemCount(): Int = items.size

    inner class MedPrepViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {

        private val containerHeader: View = itemView.findViewById(R.id.containerHeader)
        private val containerBody: View = itemView.findViewById(R.id.containerBody)
        private val viewDivider: View = itemView.findViewById(R.id.viewDivider)
        private val ivToggle: ImageView = itemView.findViewById(R.id.ivToggle)

        private val tvPrepDateTime: TextView = itemView.findViewById(R.id.tvPrepDateTime)
        private val tvMeta: TextView = itemView.findViewById(R.id.tvMeta)
        private val tvOrderedDose: TextView = itemView.findViewById(R.id.tvOrderedDose)
        private val tvOrderedDoseLabel: TextView = itemView.findViewById(R.id.tvOrderedDoseLabel)
        private val tvRouteLabel: TextView = itemView.findViewById(R.id.tvRouteLabel)
        private val tvRouteValue: TextView = itemView.findViewById(R.id.tvRouteValue)
        private val tvNotes: TextView = itemView.findViewById(R.id.tvNotes)
        private val tvPreparedFooter: TextView = itemView.findViewById(R.id.tvPreparedFooter)

        fun bind(item: MedPrepRecord, formatter: ((String?) -> String)?) {
            val displayDate = formatter?.invoke(item.time_prepared) ?: (item.time_prepared ?: "—")

            tvPrepDateTime.text = displayDate
            tvMeta.text = "Dose: ${item.dose ?: "—"}   •   Route: ${item.route ?: "—"}"

            tvOrderedDoseLabel.text = "Ordered Dose:"
            tvOrderedDose.text = item.dose ?: "—"

            tvRouteLabel.text = "Route: "
            tvRouteValue.text = item.route ?: "—"

            tvNotes.text = item.preparation_steps?.takeIf { it.isNotBlank() }
                ?: (item.remarks?.takeIf { it.isNotBlank() } ?: "—")

            tvPreparedFooter.text = "Prepared: $displayDate"

            // Set expansion state
            containerBody.visibility = if (item.isExpanded) View.VISIBLE else View.GONE
            viewDivider.visibility = if (item.isExpanded) View.VISIBLE else View.GONE
            ivToggle.setImageResource(
                if (item.isExpanded) R.drawable.ic_chevron_down else R.drawable.ic_chevron_down
            )

            containerHeader.setOnClickListener {
                item.isExpanded = !item.isExpanded
                notifyItemChanged(bindingAdapterPosition)
            }
        }
    }
}
