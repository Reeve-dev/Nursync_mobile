package com.example.nursync.chartings

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.ProgressBar
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.nursync.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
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
import java.util.Locale
import java.util.Calendar
import java.util.concurrent.TimeUnit

/* ---------------- Retrofit payloads / API ---------------- */

data class AssessmentTypeOption(
    val label: String, // what user sees
    val value: String  // what API expects (enum)
)


interface PatientRecordsApi {
    @FormUrlEncoded
    @POST("chartings/patient_records.php")
    suspend fun createPatientAssessment(
        @Field("action") action: String,
        @Field("patient_id") patientId: Int,
        @Field("faculty_id") facultyId: Int,
        @Field("assessed_at") assessedAt: String,
        @Field("assessment_type") assessmentType: String,
        @Field("chief_complaint") chiefComplaint: String?,
        @Field("subjective") subjective: String?,
        @Field("objective") objective: String?,
        @Field("assessment") assessment: String?,
        @Field("plan") plan: String?,
        @Field("notes") notes: String?
    ): ApiSingleResponse<Any>
}

/* ---------------- Fragment ---------------- */

class NewPatientAssessmentFragment : Fragment(R.layout.fragment_patients_assessment_new) {

    companion object {
        private const val ARG_PATIENT_ID = "arg_patient_id"
        private const val ARG_FACULTY_ID = "arg_faculty_id"

        fun newInstance(patientId: Int, facultyId: Int): NewPatientAssessmentFragment {
            val f = NewPatientAssessmentFragment()
            f.arguments = Bundle().apply {
                putInt(ARG_PATIENT_ID, patientId)
                putInt(ARG_FACULTY_ID, facultyId)
            }
            return f
        }
    }

    private var patientId: Int = 0
    private var facultyId: Int = 0

    private lateinit var tilAssessedAt: TextInputLayout
    private lateinit var tilAssessmentType: TextInputLayout

    private lateinit var inputAssessedAt: TextInputEditText
    private lateinit var inputAssessmentType: MaterialAutoCompleteTextView
    private lateinit var inputChiefComplaint: TextInputEditText
    private lateinit var inputSubjective: TextInputEditText
    private lateinit var inputObjective: TextInputEditText
    private lateinit var inputAssessment: TextInputEditText
    private lateinit var inputPlan: TextInputEditText
    private lateinit var inputNotes: TextInputEditText
    private lateinit var btnSave: MaterialButton
    private lateinit var btnCancel: MaterialButton
    private lateinit var progressSave: ProgressBar

    // Helper panel buttons
    private lateinit var btnObjInitialHeadToToe: MaterialButton
    private lateinit var btnObjFocusedResp: MaterialButton
    private lateinit var btnObjFluidSnapshot: MaterialButton
    private lateinit var btnAssessStable: MaterialButton
    private lateinit var btnAssessPain: MaterialButton
    private lateinit var btnAssessRisk: MaterialButton
    private lateinit var btnPlanDiagnostics: MaterialButton
    private lateinit var btnPlanMeds: MaterialButton
    private lateinit var btnPlanTeaching: MaterialButton

    // Value for API (yyyy-MM-dd HH:mm:ss)
    private var assessedAtServer: String? = null

    // Retrofit
    private lateinit var api: PatientRecordsApi

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        patientId = arguments?.getInt(ARG_PATIENT_ID, 0) ?: 0
        facultyId = arguments?.getInt(ARG_FACULTY_ID, 0) ?: 0

        if (patientId == 0 || facultyId == 0) {
            Toast.makeText(requireContext(), "Missing patient/faculty ID", Toast.LENGTH_LONG).show()
            parentFragmentManager.popBackStack()
            return
        }

        bindViews(view)
        setupAssessmentTypeDropdown()
        setupAssessedAtPicker()
        setupHelperPanel()
        setupRetrofit()
        setupButtons()
    }

    private fun bindViews(view: View) {
        tilAssessmentType = view.findViewById(R.id.tilAssessmentType)
        tilAssessedAt = view.findViewById(R.id.tilAssessedAt)
        inputAssessedAt = view.findViewById(R.id.inputAssessedAt)
        inputAssessmentType = view.findViewById(R.id.inputAssessmentType)
        inputChiefComplaint = view.findViewById(R.id.inputChiefComplaint)
        inputSubjective = view.findViewById(R.id.inputSubjective)
        inputObjective = view.findViewById(R.id.inputObjective)
        inputAssessment = view.findViewById(R.id.inputAssessment)
        inputPlan = view.findViewById(R.id.inputPlan)
        inputNotes = view.findViewById(R.id.inputNotes)
        btnSave = view.findViewById(R.id.btnSave)
        btnCancel = view.findViewById(R.id.btnCancel)
        progressSave = view.findViewById(R.id.progressSave)

        btnObjInitialHeadToToe = view.findViewById(R.id.btnObjInitialHeadToToe)
        btnObjFocusedResp = view.findViewById(R.id.btnObjFocusedResp)
        btnObjFluidSnapshot = view.findViewById(R.id.btnObjFluidSnapshot)
        btnAssessStable = view.findViewById(R.id.btnAssessStable)
        btnAssessPain = view.findViewById(R.id.btnAssessPain)
        btnAssessRisk = view.findViewById(R.id.btnAssessRisk)
        btnPlanDiagnostics = view.findViewById(R.id.btnPlanDiagnostics)
        btnPlanMeds = view.findViewById(R.id.btnPlanMeds)
        btnPlanTeaching = view.findViewById(R.id.btnPlanTeaching)
    }
    private val assessmentTypeOptions = listOf(
        AssessmentTypeOption("Focused", "focused"),
        AssessmentTypeOption("Initial", "initial"),
        AssessmentTypeOption("Head-to-Toe", "head_to_toe"),
        AssessmentTypeOption("Reassessment", "reassessment")
    )

    private fun setupAssessmentTypeDropdown() {
        val labels = assessmentTypeOptions.map { it.label }

        val adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_list_item_1,
            labels
        )
        inputAssessmentType.setAdapter(adapter)

        // default to Focused
        inputAssessmentType.setText("Focused", false)

        // tap field -> always show dropdown
        inputAssessmentType.setOnClickListener {
            inputAssessmentType.showDropDown()
        }

        // tap end icon -> also show dropdown
        tilAssessmentType.setEndIconOnClickListener {
            inputAssessmentType.showDropDown()
        }
    }


    private fun setupAssessedAtPicker() {
        inputAssessedAt.setOnClickListener { openDateTimePicker() }
        tilAssessedAt.setStartIconOnClickListener { openDateTimePicker() }
    }

    private fun openDateTimePicker() {
        val now = Calendar.getInstance()
        val datePicker = DatePickerDialog(
            requireContext(),
            { _, year, month, dayOfMonth ->
                val timePicker = TimePickerDialog(
                    requireContext(),
                    { _, hourOfDay, minute ->
                        val cal = Calendar.getInstance().apply {
                            set(year, month, dayOfMonth, hourOfDay, minute, 0)
                        }

                        // Show nice format to user
                        val displayFormat =
                            SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault())
                        inputAssessedAt.setText(displayFormat.format(cal.time))

                        // Store server format
                        val serverFormat =
                            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                        assessedAtServer = serverFormat.format(cal.time)
                    },
                    now.get(Calendar.HOUR_OF_DAY),
                    now.get(Calendar.MINUTE),
                    true
                )
                timePicker.show()
            },
            now.get(Calendar.YEAR),
            now.get(Calendar.MONTH),
            now.get(Calendar.DAY_OF_MONTH)
        )
        datePicker.show()
    }

    private fun setupHelperPanel() {
        btnObjInitialHeadToToe.setOnClickListener {
            appendTemplate(
                inputObjective,
                "Head-to-toe assessment done: neuro, respiratory, cardiovascular, GI/GU, skin, mobility, pain, vital signs and BMI reviewed."
            )
        }

        btnObjFocusedResp.setOnClickListener {
            appendTemplate(
                inputObjective,
                "Focused respiratory assessment: work of breathing, chest expansion, breath sounds, oxygen therapy, cough and sputum characteristics."
            )
        }

        btnObjFluidSnapshot.setOnClickListener {
            appendTemplate(
                inputObjective,
                "Fluid / I&O snapshot: oral and IV intake, urine output, drains, weight trend, and relevant lab values reviewed."
            )
        }

        btnAssessStable.setOnClickListener {
            appendTemplate(
                inputAssessment,
                "Hemodynamically stable with current vital signs and perfusion parameters within acceptable range."
            )
        }

        btnAssessPain.setOnClickListener {
            appendTemplate(
                inputAssessment,
                "Pain-related problem prioritized based on patient report and objective findings."
            )
        }

        btnAssessRisk.setOnClickListener {
            appendTemplate(
                inputAssessment,
                "At risk for falls/aspiration due to current clinical condition and mobility status."
            )
        }

        btnPlanDiagnostics.setOnClickListener {
            appendTemplate(
                inputPlan,
                "Diagnostics / monitoring: continue VS and pain monitoring, trend labs/imaging as ordered, evaluate response to interventions."
            )
        }

        btnPlanMeds.setOnClickListener {
            appendTemplate(
                inputPlan,
                "Meds & pain control: administer medications as ordered, monitor for therapeutic effect and adverse reactions."
            )
        }

        btnPlanTeaching.setOnClickListener {
            appendTemplate(
                inputPlan,
                "Teaching & follow-up: reinforce health teaching, safety precautions, and plan for follow-up care."
            )
        }
    }

    private fun appendTemplate(field: TextInputEditText, template: String) {
        val current = field.text?.toString()?.trim().orEmpty()
        val newText = if (current.isEmpty()) {
            template
        } else {
            "$current\n\n$template"
        }
        field.setText(newText)
        field.setSelection(newText.length)
    }

    private fun setupRetrofit() {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }

        val clientBuilder = OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .addInterceptor(logging)

        // You can add headers interceptor here if needed
        clientBuilder.addInterceptor(Interceptor { chain ->
            val req = chain.request().newBuilder()
                .build()
            chain.proceed(req)
        })

        val retrofit = Retrofit.Builder()
            .baseUrl("https://nursync.online/api/v1/") // adjust if different
            .client(clientBuilder.build())
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        api = retrofit.create(PatientRecordsApi::class.java)
    }

    private fun setupButtons() {
        btnCancel.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        btnSave.setOnClickListener {
            submitForm()
        }
    }

    private fun submitForm() {
        val assessedAt = assessedAtServer

        val selectedLabel = inputAssessmentType.text?.toString()?.trim().orEmpty()

        if (selectedLabel.isEmpty()) {
            inputAssessmentType.error = "Required"
            return
        }

// map UI label to enum value
        val selectedOption = assessmentTypeOptions.firstOrNull {
            it.label.equals(selectedLabel, ignoreCase = true)
        }

// fallback to focused if somehow not found
        val assessmentTypeValue = selectedOption?.value ?: "focused"


        if (assessedAt.isNullOrEmpty()) {
            tilAssessedAt.error = "Required"
            return
        } else {
            tilAssessedAt.error = null
        }


        val chiefComplaint = inputChiefComplaint.text?.toString()
        val subj = inputSubjective.text?.toString()
        val obj = inputObjective.text?.toString()
        val assess = inputAssessment.text?.toString()
        val plan = inputPlan.text?.toString()
        val notes = inputNotes.text?.toString()

        btnSave.isEnabled = false
        progressSave.visibility = View.VISIBLE

        lifecycleScope.launch {
            val resp = withContext(Dispatchers.IO) {
                try {
                    api.createPatientAssessment(
                        action = "create",
                        patientId = patientId,
                        facultyId = facultyId,
                        assessedAt = assessedAt,
                        assessmentType = assessmentTypeValue,
                        chiefComplaint = chiefComplaint,
                        subjective = subj,
                        objective = obj,
                        assessment = assess,
                        plan = plan,
                        notes = notes
                    )
                } catch (e: Exception) {
                    e.printStackTrace()
                    null
                }
            }

            btnSave.isEnabled = true
            progressSave.visibility = View.GONE

            if (resp == null) {
                Toast.makeText(requireContext(), "Network error", Toast.LENGTH_LONG).show()
                return@launch
            }

            if (resp.status == "ok") {
                Toast.makeText(requireContext(), "Assessment saved", Toast.LENGTH_SHORT).show()
                parentFragmentManager.popBackStack()
            } else {
                Toast.makeText(
                    requireContext(),
                    resp.message ?: "Error saving assessment",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}
