package com.example.nursync.chartings

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.*
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.nursync.R
import com.google.android.material.button.MaterialButton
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
import java.util.Locale
import java.util.concurrent.TimeUnit

/* ------------ API models & service ------------ */

data class NursesNoteItem(
    val id: Int,
    val patient_id: Int,
    val faculty_id: Int,
    val logged_at: String,
    val note_type: String,
    val subjective: String?,
    val objective: String?,
    val assessment: String?,
    val plan: String?,
    val note: String?,
    val status: String
)

data class NotesListData(
    val items: List<NursesNoteItem> = emptyList(),
    val page: Int = 1,
    val limit: Int = 20,
    val total: Int = 0
)

data class NotesListResponse(
    val status: String,
    val message: String,
    val data: NotesListData?
)

interface NursesNotesListApi {
    @GET("v1/chartings/nurses_notes.php")
    suspend fun listNotes(
        @Query("action") action: String = "list",
        @Query("faculty_id") facultyId: Int,
        @Query("patient_id") patientId: Int,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 50
    ): NotesListResponse
}

private object NursesNotesNet {
    private const val BASE = "https://nursync.online/api/"

    private val log = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
    }

    private val client = OkHttpClient.Builder()
        .addInterceptor(log)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    val api: NursesNotesListApi = Retrofit.Builder()
        .baseUrl(BASE)
        .client(client)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(NursesNotesListApi::class.java)
}

/* ------------ Fragment ------------ */

class NursesNotesIndexFragment : Fragment(R.layout.fragment_nurses_notes_index) {

    companion object {
        private const val ARG_PATIENT_ID = "arg_patient_id"
        private const val ARG_FACULTY_ID = "arg_faculty_id"
        private const val ARG_NAME = "arg_name"
        private const val ARG_MRN = "arg_mrn"
        private const val ARG_AGE_SEX = "arg_age_sex"
        private const val ARG_WARD = "arg_ward"
        private const val ARG_BED_NO = "arg_bed_no"
        private const val ARG_ADMISSION = "arg_admission"
        private const val ARG_CONTACT = "arg_contact"
        private const val ARG_ATTENDING = "arg_attending"
        private const val ARG_ADDRESS = "arg_address"
        private const val ARG_STATUS = "arg_status"
        private const val ARG_ADMIT_DX = "arg_admit_dx"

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
            attending: String,
            address: String,
            status: String,
            admittingDx: String
        ): NursesNotesIndexFragment {
            val f = NursesNotesIndexFragment()
            f.arguments = Bundle().apply {
                putInt(ARG_PATIENT_ID, patientId)
                putInt(ARG_FACULTY_ID, facultyId)
                putString(ARG_NAME, name)
                putString(ARG_MRN, mrn)
                putString(ARG_AGE_SEX, ageSex)
                putString(ARG_WARD, ward)
                putString(ARG_BED_NO, bedNo)
                putString(ARG_ADMISSION, admission)
                putString(ARG_CONTACT, contact)
                putString(ARG_ATTENDING, attending)
                putString(ARG_ADDRESS, address)
                putString(ARG_STATUS, status)
                putString(ARG_ADMIT_DX, admittingDx)
            }
            return f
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

    // ids
    private val patientId: Int by lazy { arguments?.getInt(ARG_PATIENT_ID) ?: 0 }
    private val facultyId: Int by lazy {
        val fromArgs = arguments?.getInt(ARG_FACULTY_ID) ?: 0
        if (fromArgs != 0) fromArgs
        else requireContext()
            .getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)
            .getInt("faculty_id", 0)
    }

    // header views
    private lateinit var btnBack: MaterialButton
    private lateinit var tvPatientName: TextView
    private lateinit var tvMrnAgeSex: TextView
    private lateinit var tvUnitWard: TextView
    private lateinit var tvAdmission: TextView
    private lateinit var tvBedNo: TextView
    private lateinit var tvContact: TextView
    private lateinit var tvAttending: TextView
    private lateinit var tvAddress: TextView
    private lateinit var tvAdmittingDx: TextView
    private lateinit var chipStatusH: TextView   // ✅ header status pill only
    private lateinit var tvAvatarInitial: TextView

    // list views
    private lateinit var recyclerNotes: RecyclerView
    private lateinit var tvEmpty: TextView
    private lateinit var progress: ProgressBar
    private val notesItems = mutableListOf<NursesNoteItem>()
    private lateinit var notesAdapter: NursesNotesAdapter

    private val sdfApi = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    private val sdfUi = SimpleDateFormat("MMM dd, yyyy · hh:mma", Locale.getDefault())

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // bind header
        btnBack = view.findViewById(R.id.btnBackToPatient)
        tvPatientName = view.findViewById(R.id.tvPatientName)
        tvMrnAgeSex = view.findViewById(R.id.tvMrnAgeSex)
        tvUnitWard = view.findViewById(R.id.tvUnitBedHeader)
        tvAdmission = view.findViewById(R.id.tvAdmissionDateHeader)
        tvBedNo = view.findViewById(R.id.tvBedNoHeader)
        tvContact = view.findViewById(R.id.tvContactHeader)
        tvAttending = view.findViewById(R.id.tvAttendingHeader)
        tvAddress = view.findViewById(R.id.tvAddressHeader)
        tvAdmittingDx = view.findViewById(R.id.tvAdmittingDx)
        chipStatusH = view.findViewById(R.id.chipStatusHeader)   // ✅ header only
        tvAvatarInitial = view.findViewById(R.id.tvAvatarInitial)

        // list bits
        recyclerNotes = view.findViewById(R.id.recyclerNotes)
        tvEmpty = view.findViewById(R.id.tvEmptyNotes)
        progress = view.findViewById(R.id.progressNotes)

        recyclerNotes.layoutManager = LinearLayoutManager(requireContext())
        notesAdapter = NursesNotesAdapter(notesItems, sdfApi, sdfUi)
        recyclerNotes.adapter = notesAdapter

        fillHeaderFromArgs()

        btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        if (patientId <= 0 || facultyId <= 0) {
            Toast.makeText(requireContext(), "Missing patient or faculty id.", Toast.LENGTH_SHORT)
                .show()
            return
        }

        loadNotes()
    }

    private fun fillHeaderFromArgs() {
        val name = arguments?.getString(ARG_NAME).orEmpty()
        val mrn = arguments?.getString(ARG_MRN).orEmpty()
        val ageSex = arguments?.getString(ARG_AGE_SEX).orEmpty()
        val ward = arguments?.getString(ARG_WARD).orEmpty()
        val bedNo = arguments?.getString(ARG_BED_NO).orEmpty()
        val admission = arguments?.getString(ARG_ADMISSION).orEmpty()
        val contact = arguments?.getString(ARG_CONTACT).orEmpty()
        val attending = arguments?.getString(ARG_ATTENDING).orEmpty()
        val address = arguments?.getString(ARG_ADDRESS).orEmpty()
        val status = arguments?.getString(ARG_STATUS).orEmpty()
        val admittingDx = arguments?.getString(ARG_ADMIT_DX).orEmpty()

        tvPatientName.text = name
        tvMrnAgeSex.text = "$mrn • $ageSex"
        tvUnitWard.text = ward
        tvBedNo.text = bedNo
        tvAdmission.text = admission
        tvContact.text = contact
        tvAttending.text = attending
        tvAddress.text = address
        tvAdmittingDx.text =
            if (admittingDx.isBlank()) "Admitting Diagnosis: Not specified"
            else " $admittingDx"

        // ✅ style the header pill based on patient status
        val safeStatus = if (status.isBlank()) "active" else status
        styleStatusHeader(chipStatusH, safeStatus)

        tvAvatarInitial.text = name.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    }

    /* -------- load notes from API ---------- */

    private fun setLoading(loading: Boolean) {
        progress.isVisible = loading
    }

    private fun loadNotes() {
        setLoading(true)
        tvEmpty.isVisible = false

        viewLifecycleOwner.lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) {
                try {
                    NursesNotesNet.api.listNotes(
                        facultyId = facultyId,
                        patientId = patientId,
                        page = 1,
                        limit = 50
                    )
                } catch (e: Exception) {
                    e.printStackTrace()
                    null
                }
            }

            setLoading(false)

            if (res == null) {
                toast("Network error loading notes.")
                return@launch
            }
            if (res.status != "success") {
                toast(res.message.ifBlank { "Failed to load notes." })
                return@launch
            }

            val items = res.data?.items ?: emptyList()
            notesItems.clear()
            notesItems.addAll(items)
            notesAdapter.notifyDataSetChanged()

            tvEmpty.isVisible = items.isEmpty()
        }
    }

    private fun toast(msg: String) =
        Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
}

/* ------------ RecyclerView Adapter ------------ */

private class NursesNotesAdapter(
    private val items: List<NursesNoteItem>,
    private val sdfApi: SimpleDateFormat,
    private val sdfUi: SimpleDateFormat
) : RecyclerView.Adapter<NursesNotesAdapter.NoteVH>() {

    // which note IDs are expanded
    private val expandedIds = mutableSetOf<Int>()

    inner class NoteVH(view: View) : RecyclerView.ViewHolder(view) {
        val rowHeader: View = view.findViewById(R.id.rowHeader)
        val noteBody: View = view.findViewById(R.id.noteBody)
        val imgToggle: ImageView = view.findViewById(R.id.imgToggle)

        val tvDateTime: TextView = view.findViewById(R.id.tvDateTime)
        val tvModeLabel: TextView = view.findViewById(R.id.tvModeLabel)
        val chipNoteType: TextView = view.findViewById(R.id.chipNoteType)
        val chipStatus: TextView = view.findViewById(R.id.chipStatus)   // ✅ row-level status
        val tvSubjective: TextView = view.findViewById(R.id.tvSubjective)
        val tvObjective: TextView = view.findViewById(R.id.tvObjective)
        val tvAssessment: TextView = view.findViewById(R.id.tvAssessment)
        val tvPlan: TextView = view.findViewById(R.id.tvPlan)
        val tvLoggedAt: TextView = view.findViewById(R.id.tvLoggedAt)
        val tvStatusFooter: TextView = view.findViewById(R.id.tvStatusFooter)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): NoteVH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_nurses_notes_index, parent, false)
        return NoteVH(v)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: NoteVH, position: Int) {
        val note = items[position]

        val niceDate = try {
            val d = sdfApi.parse(note.logged_at)
            if (d != null) sdfUi.format(d) else note.logged_at
        } catch (_: Exception) {
            note.logged_at
        }

        holder.tvDateTime.text = niceDate
        holder.chipNoteType.text = note.note_type.ifBlank { "SOAP" }

        val statusNice = when (note.status.lowercase(Locale.US)) {
            "final" -> "Final"
            "draft" -> "Draft"
            else -> note.status
        }
        holder.chipStatus.text = statusNice    // ✅ row chip only

        val sPreview = note.subjective?.take(60)?.let {
            if (it.length == 60) "$it…" else it
        }.orEmpty()
        holder.tvModeLabel.text =
            if (sPreview.isBlank()) "Nurse’s note entry recorded for this shift."
            else "S: $sPreview"

        holder.tvSubjective.text = note.subjective?.ifBlank { "—" } ?: "—"
        holder.tvObjective.text = note.objective?.ifBlank { "—" } ?: "—"
        holder.tvAssessment.text = note.assessment?.ifBlank { "—" } ?: "—"
        holder.tvPlan.text = note.plan?.ifBlank { "—" } ?: "—"

        holder.tvLoggedAt.text = "Logged at $niceDate"
        holder.tvStatusFooter.text = "Status: $statusNice"

        // --- accordion state ---
        val expanded = expandedIds.contains(note.id)
        holder.noteBody.isVisible = expanded
        holder.imgToggle.rotation = if (expanded) 0f else 180f

        holder.rowHeader.setOnClickListener {
            val nowExpanded = !expandedIds.contains(note.id)
            if (nowExpanded) {
                expandedIds.add(note.id)
            } else {
                expandedIds.remove(note.id)
            }

            holder.noteBody.isVisible = nowExpanded
            holder.imgToggle.animate()
                .rotation(if (nowExpanded) 0f else 180f)
                .setDuration(200)
                .setInterpolator(AccelerateDecelerateInterpolator())
                .start()
        }
    }
}
