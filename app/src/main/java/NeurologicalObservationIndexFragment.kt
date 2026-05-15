@file:Suppress("SetTextI18n")

package com.example.nursync.chartings

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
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

/* ----------------------------------------------------------
 * API + models
 * ---------------------------------------------------------- */

data class NeurologicalRecord(
    val id: Int,
    val patient_id: Int,
    val faculty_id: Int,
    val gcs_eye: Int?,          // nullable – user may leave these blank
    val gcs_verbal: Int?,
    val gcs_motor: Int?,
    val notes: String?,
    val assessment_time: String, // "yyyy-MM-dd HH:mm:ss"
    val created_at: String?
    // other fields from DB (pupils, etc.) are ignored by Gson automatically
)

data class NeuroListResponse(
    val success: Boolean,
    val message: String?,
    val data: List<NeurologicalRecord>?
)

interface NeurologicalApi {
    @GET("Neurological.php")
    suspend fun listNeurological(
        @Query("patient_id") patientId: Int,
        @Query("faculty_id") facultyId: Int
    ): NeuroListResponse
}

/* ----------------------------------------------------------
 * Adapter
 * ---------------------------------------------------------- */

class NeurologicalAdapter(
    private var items: List<NeurologicalRecord>
) : RecyclerView.Adapter<NeurologicalAdapter.NeuroViewHolder>() {

    fun submitList(newItems: List<NeurologicalRecord>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): NeuroViewHolder {
        val view = android.view.LayoutInflater.from(parent.context)
            .inflate(R.layout.item_neurological_observation_index, parent, false)
        return NeuroViewHolder(view)
    }

    override fun onBindViewHolder(holder: NeuroViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class NeuroViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val layoutHeader: View = itemView.findViewById(R.id.layoutHeader)
        private val layoutDetails: View = itemView.findViewById(R.id.layoutDetails)
        private val imgToggle: ImageView = itemView.findViewById(R.id.imgToggle)

        private val tvHeaderDateTime: TextView =
            itemView.findViewById(R.id.tvHeaderDateTime)
        private val tvHeaderSummary: TextView =
            itemView.findViewById(R.id.tvHeaderSummary)
        private val tvEyeScore: TextView = itemView.findViewById(R.id.tvEyeScore)
        private val tvVerbalScore: TextView = itemView.findViewById(R.id.tvVerbalScore)
        private val tvMotorScore: TextView = itemView.findViewById(R.id.tvMotorScore)
        private val tvObservedAt: TextView = itemView.findViewById(R.id.tvObservedAt)

        private val serverFormat =
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        private val displayFormat =
            SimpleDateFormat("MMM dd, yyyy · hh:mma", Locale.getDefault())

        fun bind(rec: NeurologicalRecord) {
            // Date/time
            val dtDisplay = try {
                val d = serverFormat.parse(rec.assessment_time)
                if (d != null) displayFormat.format(d) else rec.assessment_time
            } catch (_: Exception) {
                rec.assessment_time
            }

            tvHeaderDateTime.text = dtDisplay
            tvObservedAt.text = "Observed: $dtDisplay"

            // If you want, later we can use notes or a mini summary here
            tvHeaderSummary.text = "No quick neurological summary recorded for this entry."

            val eyeText = rec.gcs_eye?.toString() ?: "–"
            val verbalText = rec.gcs_verbal?.toString() ?: "–"
            val motorText = rec.gcs_motor?.toString() ?: "–"

            tvEyeScore.text = "Eye (E): $eyeText"
            tvVerbalScore.text = "Verbal (V): $verbalText"
            tvMotorScore.text = "Motor (M): $motorText"

            // initial collapsed
            layoutDetails.visibility = View.GONE
            imgToggle.rotation = 0f

            layoutHeader.setOnClickListener {
                val expand = layoutDetails.visibility != View.VISIBLE
                toggleDetails(expand)
            }
        }

        private fun toggleDetails(expand: Boolean) {
            layoutDetails.visibility = if (expand) View.VISIBLE else View.GONE
            imgToggle.animate()
                .rotation(if (expand) 180f else 0f)
                .setDuration(180)
                .setInterpolator(AccelerateDecelerateInterpolator())
                .start()
        }
    }
}

/* ----------------------------------------------------------
 * Fragment
 * ---------------------------------------------------------- */

class NeurologicalObservationIndexFragment :
    Fragment(R.layout.fragment_neurological_observation_index) {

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
        private const val ARG_ADMITTING_DX = "arg_admitting_diagnosis"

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
            admittingDx: String?
        ): NeurologicalObservationIndexFragment {
            val f = NeurologicalObservationIndexFragment()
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
                putString(ARG_ADMITTING_DX, admittingDx ?: "")
            }
            return f
        }
    }

    private lateinit var api: NeurologicalApi
    private lateinit var adapter: NeurologicalAdapter

    // views
    private lateinit var recycler: RecyclerView
    private lateinit var progress: ProgressBar
    private lateinit var tvEmpty: TextView

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // --- wire patient header ---
        val tvPageTitle: TextView = view.findViewById(R.id.tvPageTitle)
        val tvPageSubtitle: TextView = view.findViewById(R.id.tvPageSubtitle)

        val tvPatientName: TextView = view.findViewById(R.id.tvPatientName)
        val tvMrnAgeSex: TextView = view.findViewById(R.id.tvMrnAgeSex)
        val tvUnitBed: TextView = view.findViewById(R.id.tvUnitBedHeader)
        val tvAdmission: TextView = view.findViewById(R.id.tvAdmissionDateHeader)
        val tvBedNo: TextView = view.findViewById(R.id.tvBedNoHeader)
        val tvContact: TextView = view.findViewById(R.id.tvContactHeader)
        val tvAttending: TextView = view.findViewById(R.id.tvAttendingHeader)
        val tvAddress: TextView = view.findViewById(R.id.tvAddressHeader)
        val tvAdmittingDx: TextView = view.findViewById(R.id.tvAdmittingDx)
        val tvAvatarInitial: TextView = view.findViewById(R.id.tvAvatarInitial)
        val tvStatusHeader: TextView = view.findViewById(R.id.chipStatusHeader) // now TextView

        recycler = view.findViewById(R.id.recyclerNeurological)
        progress = view.findViewById(R.id.progressNeurological)
        tvEmpty = view.findViewById(R.id.tvEmptyNeurological)

        tvPageTitle.text = "Neurological Observation"
        tvPageSubtitle.text = "View Glasgow Coma Scale and neurological observations for this patient."

        val name = arguments?.getString(ARG_NAME).orEmpty()
        val mrn = arguments?.getString(ARG_MRN).orEmpty()
        val ageSex = arguments?.getString(ARG_AGE_SEX).orEmpty()
        val ward = arguments?.getString(ARG_WARD).orEmpty()
        val bedNo = arguments?.getString(ARG_BED_NO).orEmpty()
        val admissionDate = arguments?.getString(ARG_ADMISSION_DATE).orEmpty()
        val contact = arguments?.getString(ARG_CONTACT).orEmpty()
        val attending = arguments?.getString(ARG_ATTENDING).orEmpty()
        val address = arguments?.getString(ARG_ADDRESS).orEmpty()
        val rawStatus = arguments?.getString(ARG_STATUS).orEmpty()
        val admittingDx = arguments?.getString(ARG_ADMITTING_DX).orEmpty()

        tvPatientName.text = name
        tvMrnAgeSex.text = "$mrn • $ageSex"
        tvUnitBed.text = ward
        tvAdmission.text = admissionDate
        tvBedNo.text = bedNo
        tvContact.text = contact
        tvAttending.text = attending
        tvAddress.text = address
        tvAdmittingDx.text =
            if (admittingDx.isBlank()) "Admitting Diagnosis: Not specified"
            else " $admittingDx"

        tvAvatarInitial.text = name.firstOrNull()?.uppercaseChar()?.toString() ?: "?"

        // status pill
        val effectiveStatus = if (rawStatus.isBlank()) "Active" else rawStatus
        styleStatusHeader(tvStatusHeader, effectiveStatus)

        // recycler + retrofit
        adapter = NeurologicalAdapter(emptyList())
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter

        setupRetrofit()
        loadNeurological()

        // refresh when new record is saved
        parentFragmentManager.setFragmentResultListener(
            "neurological_saved",
            viewLifecycleOwner
        ) { _, bundle ->
            if (bundle.getBoolean("refresh", false)) {
                loadNeurological()
            }
        }
    }

    private fun setupRetrofit() {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }

        val headerInterceptor = Interceptor { chain ->
            val req = chain.request()
                .newBuilder()
                .header("Accept", "application/json")
                .build()
            chain.proceed(req)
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

        api = retrofit.create(NeurologicalApi::class.java)
    }

    private fun loadNeurological() {
        val patientId = arguments?.getInt(ARG_PATIENT_ID) ?: 0
        val facultyId = arguments?.getInt(ARG_FACULTY_ID) ?: 0

        if (patientId == 0 || facultyId == 0) {
            Toast.makeText(
                requireContext(),
                "Missing IDs to load neurological records.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        progress.visibility = View.VISIBLE
        tvEmpty.visibility = View.GONE

        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            try {
                val res = api.listNeurological(patientId, facultyId)

                withContext(Dispatchers.Main) {
                    progress.visibility = View.GONE

                    if (res.success && res.data != null) {
                        val list = res.data

                        adapter.submitList(list)

                        tvEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
                        if (list.isEmpty()) {
                            tvEmpty.text = "No neurological observations have been recorded yet."
                        }
                    } else {
                        tvEmpty.visibility = View.VISIBLE
                        tvEmpty.text =
                            res.message ?: "Failed to load neurological observations."
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    progress.visibility = View.GONE
                    tvEmpty.visibility = View.VISIBLE
                    tvEmpty.text = "Error loading neurological observations."
                    Toast.makeText(
                        requireContext(),
                        "Error: ${e.localizedMessage ?: "network error"}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    /* ----------------------------------------------------------
     * Status pill helpers
     * ---------------------------------------------------------- */

    private fun makeStatusBg(bgHex: String, strokeHex: String): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 999f   // fully pill-shaped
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
