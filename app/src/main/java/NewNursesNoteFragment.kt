// NewNursesNoteFragment.kt
package com.example.nursync

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.nursync.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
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
import retrofit2.http.POST
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

/* ---------------- Retrofit payloads / API ---------------- */

data class ApiSingleResponse<T>(
    val status: String,
    val message: String,
    val data: T?
)

interface NursesNotesApi {
    @FormUrlEncoded
    @POST("v1/chartings/nurses_notes.php")
    suspend fun createNote(
        @Field("action") action: String = "create",
        @Field("faculty_id") facultyId: Int,
        @Field("patient_id") patientId: Int,
        @Field("logged_at") loggedAt: String,    // yyyy-MM-dd HH:mm:ss
        @Field("note_type") noteType: String,    // Narrative | SOAP | DAR | PIE | Focus
        @Field("status") status: String,         // draft | final
        @Field("subjective") subjective: String?,
        @Field("objective") objective: String?,
        @Field("assessment") assessment: String?,
        @Field("plan") plan: String?,
        @Field("note") note: String?
    ): ApiSingleResponse<Map<String, Int>>
}

private object Net {
    private const val BASE = "https://nursync.online/api/"

    private val log = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
    }

    private val authInterceptor = Interceptor { chain ->
        val req = chain.request().newBuilder()
            // .addHeader("Authorization", "Bearer " + tokenIfYouHaveOne)
            .build()
        chain.proceed(req)
    }

    private val client = OkHttpClient.Builder()
        .addInterceptor(log)
        .addInterceptor(authInterceptor)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    val api: NursesNotesApi = Retrofit.Builder()
        .baseUrl(BASE)
        .client(client)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(NursesNotesApi::class.java)
}

/* ---------------- Fragment ---------------- */

class NewNursesNoteFragment : Fragment(R.layout.fragment_new_nurses_note) {

    companion object {
        private const val ARG_FACULTY = "faculty_id"
        private const val ARG_PATIENT = "patient_id"

        fun newInstance(
            facultyId: Int,
            patientId: Int
        ): NewNursesNoteFragment =
            NewNursesNoteFragment().apply {
                arguments = Bundle().apply {
                    putInt(ARG_FACULTY, facultyId)
                    putInt(ARG_PATIENT, patientId)
                }
            }
    }

    /** faculty_id: from args or from SharedPreferences fallback */
    private val facultyId: Int by lazy {
        arguments?.getInt(ARG_FACULTY)
            ?: requireContext()
                .getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)
                .getInt("faculty_id", 0) // 🔁 match ChartingsFragment
    }

    /** patient_id is required now (comes from the selected patient card) */
    private val patientId: Int by lazy {
        arguments?.getInt(ARG_PATIENT) ?: 0
    }

    // --- Views (match modal XML) ---
    private lateinit var etLoggedAt: TextInputEditText
    private lateinit var spinnerType: Spinner
    private lateinit var spinnerStatus: Spinner

    private lateinit var etSubjective: TextInputEditText
    private lateinit var etObjective: TextInputEditText
    private lateinit var etAssessment: TextInputEditText
    private lateinit var etPlan: TextInputEditText
    private lateinit var etNarrative: TextInputEditText

    private lateinit var btnInsertSoap: MaterialButton
    private lateinit var btnInsertDar: MaterialButton
    private lateinit var btnVitalsSummary: MaterialButton
    private lateinit var btnIoSummary: MaterialButton
    private lateinit var btnMedsSummary: MaterialButton
    private lateinit var btnIvSummary: MaterialButton

    private lateinit var btnSave: MaterialButton
    private lateinit var btnCancel: MaterialButton
    private lateinit var progress: ProgressBar

    private val sdfApi = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    private val sdfUi = SimpleDateFormat("MM/dd/yyyy  hh:mm a", Locale.getDefault())

    private val noteTypes = listOf("Narrative", "SOAP", "DAR", "PIE", "Focus")
    private val statusItems = listOf("Draft", "Final")

    override fun onViewCreated(v: View, savedInstanceState: Bundle?) {
        super.onViewCreated(v, savedInstanceState)

        // Header / close


        // bind views from XML
        etLoggedAt = v.findViewById(R.id.etLoggedAt)
        spinnerType = v.findViewById(R.id.spinnerType)
        spinnerStatus = v.findViewById(R.id.spinnerStatus)

        etSubjective = v.findViewById(R.id.etSubjective)
        etObjective = v.findViewById(R.id.etObjective)
        etAssessment = v.findViewById(R.id.etAssessment)
        etPlan = v.findViewById(R.id.etPlan)
        etNarrative = v.findViewById(R.id.etNarrative)

        btnInsertSoap = v.findViewById(R.id.btnInsertSoap)
        btnInsertDar = v.findViewById(R.id.btnInsertDar)
        btnVitalsSummary = v.findViewById(R.id.btnVitalsSummary)
        btnIoSummary = v.findViewById(R.id.btnIoSummary)
        btnMedsSummary = v.findViewById(R.id.btnMedsSummary)
        btnIvSummary = v.findViewById(R.id.btnIvSummary)

        btnSave = v.findViewById(R.id.btnSave)
        btnCancel = v.findViewById(R.id.btnCancel)

        val actionsRow = v.findViewById<LinearLayout>(R.id.actionsRow)
        progress = ProgressBar(requireContext()).apply {
            isIndeterminate = true
            isVisible = false
        }
        actionsRow.addView(progress)

        // --- Setup spinners ---
        val typeAdapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            noteTypes
        )
        spinnerType.adapter = typeAdapter
        spinnerType.setSelection(0)

        val statusAdapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            statusItems
        )
        spinnerStatus.adapter = statusAdapter
        spinnerStatus.setSelection(0)

        // default datetime
        val now = Date()
        etLoggedAt.setText(sdfUi.format(now))
        etLoggedAt.tag = now

        etLoggedAt.setOnClickListener { pickDateTime() }

        // Quick insert helpers
        btnInsertSoap.setOnClickListener { insertSoapSkeleton() }
        btnInsertDar.setOnClickListener { insertDarSkeleton() }
        btnVitalsSummary.setOnClickListener { insertVitalsSummaryLine() }
        btnIoSummary.setOnClickListener { insertIoSummaryLine() }
        btnMedsSummary.setOnClickListener { insertMedsSummaryLine() }
        btnIvSummary.setOnClickListener { insertIvSummaryLine() }

        btnCancel.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        btnSave.setOnClickListener { submit() }
    }

    /* ---------------- Helpers: insert skeletons ---------------- */

    private fun appendToNarrative(line: String) {
        val current = etNarrative.text?.toString().orEmpty()
        val newText = if (current.isBlank()) {
            line
        } else {
            current.trimEnd() + "\n" + line
        }
        etNarrative.setText(newText)
        etNarrative.setSelection(newText.length)
    }

    private fun insertSoapSkeleton() {
        val skeleton = """
            S: 
            O: 
            A: 
            P: 
        """.trimIndent()
        appendToNarrative(skeleton)
    }

    private fun insertDarSkeleton() {
        val skeleton = """
            D (Data): 
            A (Action): 
            R (Response): 
        """.trimIndent()
        appendToNarrative(skeleton)
    }

    private fun insertVitalsSummaryLine() {
        val line =
            "Vitals: T ____ °C, PR ____ bpm, RR ____ cpm, BP ____/____ mmHg, SpO₂ ____%."
        appendToNarrative(line)
    }

    private fun insertIoSummaryLine() {
        val line =
            "I&O this shift — Intake: ____ ml (oral ___, IV ___, tube ___); Output: ____ ml (urine ___, stool ___, emesis ___, drains ___)."
        appendToNarrative(line)
    }

    private fun insertMedsSummaryLine() {
        val line =
            "Meds/MAR summary — Given: [drug] [dose] via [route] at [time]; effects/tolerance: ____________________."
        appendToNarrative(line)
    }

    private fun insertIvSummaryLine() {
        val line =
            "IV infusion — Solution: __________ at ____ ml/hr; site: [clean/intact/no redness]; remarks: ____________________."
        appendToNarrative(line)
    }

    /* ---------------- Date/time picker ---------------- */

    private fun pickDateTime() {
        val cal = Calendar.getInstance()
        DatePickerDialog(
            requireContext(),
            { _, y, m, d ->
                cal.set(y, m, d)
                TimePickerDialog(
                    requireContext(),
                    { _, hh, mm ->
                        cal.set(Calendar.HOUR_OF_DAY, hh)
                        cal.set(Calendar.MINUTE, mm)
                        val dt = cal.time
                        etLoggedAt.setText(sdfUi.format(dt))
                        etLoggedAt.tag = dt
                    },
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE),
                    false
                ).show()
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    /* ---------------- Submit ---------------- */

    private fun submit() {
        if (patientId <= 0) {
            toast("Missing patient ID")
            return
        }
        if (facultyId <= 0) {
            toast("Missing faculty ID")
            return
        }

        val loggedDate = (etLoggedAt.tag as? Date) ?: Date()

        val noteTypeUi = noteTypes.getOrNull(spinnerType.selectedItemPosition).orEmpty()
        val statusUi = statusItems.getOrNull(spinnerStatus.selectedItemPosition).orEmpty()

        val noteType = noteTypeUi.ifBlank { "Narrative" }
        val status = when (statusUi.lowercase(Locale.US)) {
            "final" -> "final"
            else -> "draft"
        }

        val subjective = etSubjective.text?.toString()?.trim().orEmpty().ifBlank { null }
        val objective = etObjective.text?.toString()?.trim().orEmpty().ifBlank { null }
        val assessment = etAssessment.text?.toString()?.trim().orEmpty().ifBlank { null }
        val plan = etPlan.text?.toString()?.trim().orEmpty().ifBlank { null }
        val note = etNarrative.text?.toString()?.trim().orEmpty().ifBlank { null }

        setLoading(true)

        viewLifecycleOwner.lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) {
                try {
                    Net.api.createNote(
                        facultyId = facultyId,
                        patientId = patientId,
                        loggedAt = sdfApi.format(loggedDate),
                        noteType = noteType,
                        status = status,
                        subjective = subjective,
                        objective = objective,
                        assessment = assessment,
                        plan = plan,
                        note = note
                    )
                } catch (e: Exception) {
                    e.printStackTrace()
                    null
                }
            }

            setLoading(false)

            when {
                res == null -> toast("Network error")
                res.status != "success" -> toast(res.message.ifEmpty { "Save failed" })
                else -> {
                    val newId = res.data?.get("id") ?: 0
                    toast("Saved (#$newId)")
                    requireActivity().onBackPressedDispatcher.onBackPressed()
                }
            }
        }
    }

    private fun setLoading(loading: Boolean) {
        progress.isVisible = loading
        btnSave.isEnabled = !loading
        btnCancel.isEnabled = !loading
    }

    private fun toast(msg: String) =
        Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
}
