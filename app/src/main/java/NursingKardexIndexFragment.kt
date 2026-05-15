package com.example.nursync.chartings

import android.os.Bundle
import android.view.View
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.ViewGroup
import android.view.LayoutInflater
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.nursync.R
import com.google.android.material.button.MaterialButton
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

/* ------------------------------------------------------------------
   Retrofit models + API
   ------------------------------------------------------------------ */

data class KardexDto(
    val id: Int?,
    val patient_id: Int?,
    val faculty_id: Int?,
    val updated_for: String?,
    val diagnosis: String?,
    val allergies: String?,
    val diet: String?,
    val activity: String?,
    val iv_fluids: String?,
    val procedures: String?,
    val medications: String?,
    val nursing_orders: String?,
    val labs_monitoring: String?,
    val isolation_prec: String?,
    val notes: String?,
    val created_at: String?,
    val updated_at: String?
)

data class KardexGetResponse(
    val status: String,
    val message: String? = null,
    val data: KardexDto? = null
)

interface NursingKardexGetApi {
    @GET("api/v1/chartings/Nursing_Kardex.php")
    suspend fun fetchKardex(
        @Query("patient_id") patientId: Int,
        @Query("faculty_id") facultyId: Int
    ): KardexGetResponse
}

/* ------------------------------------------------------------------
   UI model for RecyclerView
   ------------------------------------------------------------------ */

data class NursingKardexItem(
    val headerUpdatedText: String,
    val ordersText: String,
    val medsText: String,
    val dietActivityText: String,
    val remarksText: String,
    val footerUpdatedText: String,
    var isExpanded: Boolean = false
)

/* ------------------------------------------------------------------
   Fragment
   ------------------------------------------------------------------ */

class NursingKardexIndexFragment : Fragment(R.layout.fragment_nursing_kardex_index) {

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
        ): NursingKardexIndexFragment {
            val f = NursingKardexIndexFragment()
            f.arguments = bundleOf(
                ARG_PATIENT_ID to patientId,
                ARG_FACULTY_ID to facultyId,
                ARG_NAME to name,
                ARG_MRN to mrn,
                ARG_AGE_SEX to ageSex,
                ARG_WARD to ward,
                ARG_BED_NO to bedNo,
                ARG_ADMISSION_DATE to admissionDate,
                ARG_CONTACT to contact,
                ARG_ADDRESS to address,
                ARG_ATTENDING to attending,
                ARG_STATUS to status,
                ARG_ADMITTING_DX to admittingDx
            )
            return f
        }
    }

    // Args
    private var patientId: Int = 0
    private var facultyId: Int = 0

    // Patient header data
    private var name: String = ""
    private var mrn: String = ""
    private var ageSex: String = ""
    private var ward: String = ""
    private var bedNo: String = ""
    private var admissionDate: String = ""
    private var contact: String = ""
    private var address: String = ""
    private var attending: String = ""
    private var status: String = ""
    private var admittingDx: String = ""

    // Views
    private var tvPageTitle: TextView? = null
    private var tvPageSubtitle: TextView? = null

    private var tvPatientName: TextView? = null
    private var tvMrnAgeSex: TextView? = null
    private var tvUnitBedHeader: TextView? = null
    private var tvAdmissionDateHeader: TextView? = null
    private var tvBedNoHeader: TextView? = null
    private var tvContactHeader: TextView? = null
    private var tvAttendingHeader: TextView? = null
    private var tvAddressHeader: TextView? = null
    private var tvAdmittingDxView: TextView? = null
    private var tvStatusHeader: TextView? = null   // ← was Chip
    private var tvAvatarInitial: TextView? = null

    private var progressKardex: ProgressBar? = null
    private var tvEmptyKardex: TextView? = null
    private var recyclerKardex: RecyclerView? = null

    // Adapter + data
    private val items = mutableListOf<NursingKardexItem>()
    private lateinit var adapter: NursingKardexAdapter

    // Retrofit
    private lateinit var api: NursingKardexGetApi

    // Date formatting
    private val serverDateTime = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    private val prettyDateTime = SimpleDateFormat("MMM dd, yyyy · hh:mma", Locale.US)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val args = requireArguments()
        patientId = args.getInt(ARG_PATIENT_ID)
        facultyId = args.getInt(ARG_FACULTY_ID)

        name = args.getString(ARG_NAME, "")
        mrn = args.getString(ARG_MRN, "")
        ageSex = args.getString(ARG_AGE_SEX, "")
        ward = args.getString(ARG_WARD, "")
        bedNo = args.getString(ARG_BED_NO, "")
        admissionDate = args.getString(ARG_ADMISSION_DATE, "")
        contact = args.getString(ARG_CONTACT, "")
        address = args.getString(ARG_ADDRESS, "")
        attending = args.getString(ARG_ATTENDING, "")
        status = args.getString(ARG_STATUS, "Active")
        admittingDx = args.getString(ARG_ADMITTING_DX, "Not specified")

        setupApi()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        bindViews(view)
        bindPatientHeader()
        setupRecycler()
        loadKardex()
    }

    /* ------------------------------------------------------------------
       Retrofit setup
       ------------------------------------------------------------------ */

    private fun setupApi() {
        val baseUrl = "https://nursync.online/"

        val logger = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }

        val client = OkHttpClient.Builder()
            .addInterceptor(logger)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        api = retrofit.create(NursingKardexGetApi::class.java)
    }

    /* ------------------------------------------------------------------
       View binding
       ------------------------------------------------------------------ */

    private fun bindViews(view: View) {
        tvPageTitle = view.findViewById(R.id.tvPageTitle)
        tvPageSubtitle = view.findViewById(R.id.tvPageSubtitle)


        tvPatientName = view.findViewById(R.id.tvPatientName)
        tvMrnAgeSex = view.findViewById(R.id.tvMrnAgeSex)
        tvUnitBedHeader = view.findViewById(R.id.tvUnitBedHeader)
        tvAdmissionDateHeader = view.findViewById(R.id.tvAdmissionDateHeader)
        tvBedNoHeader = view.findViewById(R.id.tvBedNoHeader)
        tvContactHeader = view.findViewById(R.id.tvContactHeader)
        tvAttendingHeader = view.findViewById(R.id.tvAttendingHeader)
        tvAddressHeader = view.findViewById(R.id.tvAddressHeader)
        tvAdmittingDxView = view.findViewById(R.id.tvAdmittingDx)
        tvStatusHeader = view.findViewById(R.id.chipStatusHeader) // now TextView in XML
        tvAvatarInitial = view.findViewById(R.id.tvAvatarInitial)

        progressKardex = view.findViewById(R.id.progressKardex)
        tvEmptyKardex = view.findViewById(R.id.tvEmptyKardex)
        recyclerKardex = view.findViewById(R.id.recyclerKardex)

        tvPageTitle?.text = "Nursing Kardex"
        tvPageSubtitle?.text =
            "View summarized orders, medications, and activity snapshots for this patient."


    }

    private fun bindPatientHeader() {
        tvPatientName?.text = name
        tvMrnAgeSex?.text = "MRN: $mrn • $ageSex"
        tvUnitBedHeader?.text = ward
        tvAdmissionDateHeader?.text = admissionDate
        tvBedNoHeader?.text = bedNo
        tvContactHeader?.text = if (contact.isBlank()) "—" else contact
        tvAttendingHeader?.text = if (attending.isBlank()) "—" else attending
        tvAddressHeader?.text = if (address.isBlank()) "—" else address
        tvAdmittingDxView?.text = " $admittingDx"

        // ✅ Status pill styling
        val effectiveStatus = status.ifBlank { "Active" }
        val normalized = effectiveStatus.lowercase(Locale.getDefault())
        tvStatusHeader?.let { chip ->
            styleStatusHeader(chip, normalized)
        }

        val initial = name.trim().firstOrNull()?.uppercase() ?: '•'
        tvAvatarInitial?.text = initial.toString()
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
        adapter = NursingKardexAdapter(items)
        recyclerKardex?.layoutManager = LinearLayoutManager(requireContext())
        recyclerKardex?.adapter = adapter
    }

    /* ------------------------------------------------------------------
       Load Kardex from API
       ------------------------------------------------------------------ */

    private fun loadKardex() {
        progressKardex?.visibility = View.VISIBLE
        tvEmptyKardex?.visibility = View.GONE
        recyclerKardex?.visibility = View.GONE

        viewLifecycleOwner.lifecycleScope.launchWhenStarted {
            try {
                val resp = api.fetchKardex(patientId, facultyId)

                if (!resp.status.equals("success", ignoreCase = true)) {
                    showError(resp.message ?: "Unable to load Kardex.")
                    return@launchWhenStarted
                }

                items.clear()

                val dto = resp.data
                if (dto == null) {
                    // No Kardex yet
                    progressKardex?.visibility = View.GONE
                    tvEmptyKardex?.text = "No Nursing Kardex entry has been recorded yet."
                    tvEmptyKardex?.visibility = View.VISIBLE
                    recyclerKardex?.visibility = View.GONE
                    adapter.notifyDataSetChanged()
                    return@launchWhenStarted
                }

                val headerTime = formatUpdatedLabel(dto)
                val footerTime = formatFooterLabel(dto)

                val ordersText = buildString {
                    if (!dto.nursing_orders.isNullOrBlank()) append(dto.nursing_orders.trim())
                    if (!dto.procedures.isNullOrBlank()) {
                        if (isNotEmpty()) append("\n\n")
                        append("Procedures / special notes:\n${dto.procedures.trim()}")
                    }
                    if (!dto.labs_monitoring.isNullOrBlank()) {
                        if (isNotEmpty()) append("\n\n")
                        append("Labs / monitoring:\n${dto.labs_monitoring.trim()}")
                    }
                    if (isEmpty()) append("—")
                }

                val medsText = if (!dto.medications.isNullOrBlank()) {
                    dto.medications.trim()
                } else {
                    "—"
                }

                val dietActivityText = buildString {
                    if (!dto.diet.isNullOrBlank()) append(dto.diet.trim())
                    if (!dto.activity.isNullOrBlank()) {
                        if (isNotEmpty()) append(" • ")
                        append(dto.activity.trim())
                    }
                    if (isEmpty()) append("—")
                }

                val remarksText = if (!dto.notes.isNullOrBlank()) {
                    dto.notes.trim()
                } else {
                    "—"
                }

                items.add(
                    NursingKardexItem(
                        headerUpdatedText = headerTime,
                        ordersText = ordersText,
                        medsText = medsText,
                        dietActivityText = dietActivityText,
                        remarksText = remarksText,
                        footerUpdatedText = footerTime,
                        isExpanded = false
                    )
                )

                adapter.notifyDataSetChanged()

                progressKardex?.visibility = View.GONE
                recyclerKardex?.visibility = View.VISIBLE
                tvEmptyKardex?.visibility = View.GONE
            } catch (e: Exception) {
                e.printStackTrace()
                showError("Error: ${e.localizedMessage}")
            }
        }
    }

    private fun showError(msg: String) {
        progressKardex?.visibility = View.GONE
        tvEmptyKardex?.text = msg
        tvEmptyKardex?.visibility = View.VISIBLE
        recyclerKardex?.visibility = View.GONE
        Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
    }

    private fun formatUpdatedLabel(dto: KardexDto): String {
        // Prefer updated_at, fallback to created_at, then updated_for
        val raw = dto.updated_at ?: dto.created_at ?: dto.updated_for ?: ""
        if (raw.isBlank()) return "Updated —"
        val pretty = try {
            prettyDateTime.format(serverDateTime.parse(raw)!!)
        } catch (e: ParseException) {
            raw
        }
        return "Updated $pretty"
    }

    private fun formatFooterLabel(dto: KardexDto): String {
        val raw = dto.updated_at ?: dto.created_at ?: dto.updated_for ?: ""
        if (raw.isBlank()) return ""
        val pretty = try {
            prettyDateTime.format(serverDateTime.parse(raw)!!)
        } catch (e: ParseException) {
            raw
        }
        return "Last updated $pretty"
    }
}

/* ------------------------------------------------------------------
   RecyclerView Adapter
   ------------------------------------------------------------------ */

class NursingKardexAdapter(
    private val items: MutableList<NursingKardexItem>
) : RecyclerView.Adapter<NursingKardexAdapter.KardexViewHolder>() {

    inner class KardexViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val headerContainer: View = view.findViewById(R.id.headerContainer)
        val bodyContainer: View = view.findViewById(R.id.bodyContainer)
        val tvHeaderUpdated: TextView = view.findViewById(R.id.tvHeaderUpdated)
        val tvOrders: TextView = view.findViewById(R.id.tvOrders)
        val tvMeds: TextView = view.findViewById(R.id.tvMeds)
        val tvDietActivity: TextView = view.findViewById(R.id.tvDietActivity)
        val tvRemarks: TextView = view.findViewById(R.id.tvRemarks)
        val tvFooterUpdated: TextView = view.findViewById(R.id.tvFooterUpdated)
        val iconChevron: View = view.findViewById(R.id.iconChevron)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): KardexViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        val view = inflater.inflate(R.layout.item_nursing_kardex_index, parent, false)
        return KardexViewHolder(view)
    }

    override fun onBindViewHolder(holder: KardexViewHolder, position: Int) {
        val item = items[position]

        holder.tvHeaderUpdated.text = item.headerUpdatedText
        holder.tvOrders.text = item.ordersText
        holder.tvMeds.text = item.medsText
        holder.tvDietActivity.text = item.dietActivityText
        holder.tvRemarks.text = item.remarksText
        holder.tvFooterUpdated.text = item.footerUpdatedText

        // Expansion state
        holder.bodyContainer.visibility = if (item.isExpanded) View.VISIBLE else View.GONE
        holder.iconChevron.rotation = if (item.isExpanded) 180f else 0f

        holder.headerContainer.setOnClickListener {
            item.isExpanded = !item.isExpanded
            notifyItemChanged(position)
        }
    }

    override fun getItemCount(): Int = items.size
}
