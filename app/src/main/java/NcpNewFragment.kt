// NcpNewFragment.kt
package com.example.nursync.chartings

import android.app.DatePickerDialog
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.ImageButton
import com.google.android.material.textfield.TextInputLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.nursync.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.MaterialAutoCompleteTextView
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
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

class NcpNewFragment : Fragment(R.layout.fragment_ncp_new) {

    companion object {
        private const val ARG_PATIENT_ID = "arg_patient_id"
        private const val ARG_FACULTY_ID = "arg_faculty_id"
        private const val BASE_URL = "https://nursync.online/"  // <-- change this


        // 👇 exact values from MySQL ENUM
        private val STATUS_OPTIONS = listOf(
            "Ongoing",
            "Met",
            "Revised",
            "Discontinued"
        )


        fun newInstance(patientId: Int, facultyId: Int): NcpNewFragment {
            val f = NcpNewFragment()
            f.arguments = Bundle().apply {
                putInt(ARG_PATIENT_ID, patientId)
                putInt(ARG_FACULTY_ID, facultyId)
            }
            return f
        }
    }

    /* ---------- Retrofit models / API ---------- */

    data class ApiBasicResponse(
        val status: String,
        val message: String? = null,
        val id: Long? = null
    )

    interface NcpApi {
        @FormUrlEncoded
        @POST("api/v1/chartings/ncp.php")
        suspend fun createNcp(
            @Field("action") action: String = "create",
            @Field("patient_id") patientId: Int,
            @Field("faculty_id") facultyId: Int,
            @Field("started_at") startedAt: String?,
            @Field("reviewed_at") reviewedAt: String?,
            @Field("dx_primary") dxPrimary: String?,
            @Field("dx_related_to") dxRelatedTo: String?,
            @Field("dx_as_evidenced_by") dxAeb: String?,
            @Field("goals") goals: String?,
            @Field("interventions") interventions: String?,
            @Field("outcomes_evaluation") outcomes: String?,
            @Field("status") status: String?
        ): ApiBasicResponse
    }

    private fun buildApi(context: Context): NcpApi {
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

        return retrofit.create(NcpApi::class.java)
    }

    /* ---------- Views ---------- */
    private lateinit var layoutStatus: TextInputLayout

    private lateinit var inputStartedAt: TextInputEditText
    private lateinit var inputReviewedAt: TextInputEditText
    private lateinit var inputStatus: MaterialAutoCompleteTextView
    private lateinit var inputDxPrimary: TextInputEditText
    private lateinit var inputDxRelatedTo: TextInputEditText
    private lateinit var inputDxAeb: TextInputEditText
    private lateinit var inputGoals: TextInputEditText
    private lateinit var inputInterventions: TextInputEditText
    private lateinit var inputOutcomes: TextInputEditText

    private lateinit var btnSave: MaterialButton
    private lateinit var btnCancel: MaterialButton


    // Helper panel buttons
    private lateinit var btnGoalPain: MaterialButton
    private lateinit var btnGoalFluid: MaterialButton
    private lateinit var btnGoalVitals: MaterialButton

    private lateinit var btnIntPain: MaterialButton
    private lateinit var btnIntFluidIo: MaterialButton
    private lateinit var btnIntMeds: MaterialButton

    private lateinit var btnEvalPain: MaterialButton
    private lateinit var btnEvalFluid: MaterialButton
    private lateinit var btnEvalVitals: MaterialButton

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Bind views
        inputStartedAt = view.findViewById(R.id.inputStartedAt)
        inputReviewedAt = view.findViewById(R.id.inputReviewedAt)
        inputStatus = view.findViewById(R.id.inputStatus)
        layoutStatus = view.findViewById(R.id.layoutStatus)
        inputDxPrimary = view.findViewById(R.id.inputDxPrimary)
        inputDxRelatedTo = view.findViewById(R.id.inputDxRelatedTo)
        inputDxAeb = view.findViewById(R.id.inputDxAeb)
        inputGoals = view.findViewById(R.id.inputGoals)
        inputInterventions = view.findViewById(R.id.inputInterventions)
        inputOutcomes = view.findViewById(R.id.inputOutcomes)




        btnSave = view.findViewById(R.id.btnSave)
        btnCancel = view.findViewById(R.id.btnCancel)


        btnGoalPain = view.findViewById(R.id.btnGoalPain)
        btnGoalFluid = view.findViewById(R.id.btnGoalFluid)
        btnGoalVitals = view.findViewById(R.id.btnGoalVitals)

        btnIntPain = view.findViewById(R.id.btnIntPain)
        btnIntFluidIo = view.findViewById(R.id.btnIntFluidIo)
        btnIntMeds = view.findViewById(R.id.btnIntMeds)

        btnEvalPain = view.findViewById(R.id.btnEvalPain)
        btnEvalFluid = view.findViewById(R.id.btnEvalFluid)
        btnEvalVitals = view.findViewById(R.id.btnEvalVitals)

        setupStatusDropdown()

        setupDatePickers()
        setupHelperPanel()
        setupButtons()
    }

    /* ---------- UI helpers ---------- */

    private fun setupStatusDropdown() {
        val adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_list_item_1,
            STATUS_OPTIONS
        )
        inputStatus.setAdapter(adapter)

        // Default to 'Ongoing'
        inputStatus.setText("Ongoing", false)

        // Always show dropdown when the field is tapped
        inputStatus.setOnClickListener {
            inputStatus.showDropDown()
        }

        // Also when the end icon is tapped
        layoutStatus.setEndIconOnClickListener {
            inputStatus.showDropDown()
        }
    }



    private fun setupDatePickers() {
        val sdfDisplay = SimpleDateFormat("MM/dd/yyyy", Locale.getDefault())
        val sdfApi = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

        fun showPicker(target: TextInputEditText) {
            val cal = Calendar.getInstance()
            val dialog = DatePickerDialog(
                requireContext(),
                { _, year, month, dayOfMonth ->
                    cal.set(year, month, dayOfMonth, 0, 0, 0)
                    val display = sdfDisplay.format(cal.time)
                    val api = sdfApi.format(cal.time)

                    target.setText(display)
                    target.tag = api // store API format here
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
            )
            dialog.show()
        }

        inputStartedAt.setOnClickListener { showPicker(inputStartedAt) }
        inputReviewedAt.setOnClickListener { showPicker(inputReviewedAt) }
    }

    private fun setupHelperPanel() {
        // GOALS templates
        btnGoalPain.setOnClickListener {
            appendTemplate(
                inputGoals,
                "Patient will report pain reduced to ≤3/10 within 24 hours of nursing interventions."
            )
        }
        btnGoalFluid.setOnClickListener {
            appendTemplate(
                inputGoals,
                "Patient will maintain balanced fluid status as evidenced by stable vitals, adequate urine output, and absence of edema."
            )
        }
        btnGoalVitals.setOnClickListener {
            appendTemplate(
                inputGoals,
                "Patient will maintain vital signs within acceptable range for age and condition."
            )
        }

        // INTERVENTIONS templates
        btnIntPain.setOnClickListener {
            appendTemplate(
                inputInterventions,
                "Assess pain using a valid pain scale every 4 hours and before/after analgesic administration.\n" +
                        "Administer prescribed analgesics and evaluate effectiveness.\n" +
                        "Provide non-pharmacologic measures (e.g., positioning, relaxation, cold/heat as ordered)."
            )
        }
        btnIntFluidIo.setOnClickListener {
            appendTemplate(
                inputInterventions,
                "Monitor intake and output every shift; note urine color, amount, and specific gravity if ordered.\n" +
                        "Observe for signs of fluid overload or deficit (edema, crackles, dry mucous membranes, weight changes).\n" +
                        "Collaborate with physician for adjustments in IV fluids and diuretics as needed."
            )
        }
        btnIntMeds.setOnClickListener {
            appendTemplate(
                inputInterventions,
                "Verify medication orders using the 10 rights of medication administration.\n" +
                        "Monitor for therapeutic effects and adverse reactions; report concerns promptly.\n" +
                        "Provide teaching about purpose, schedule, and side effects of prescribed medications."
            )
        }

        // EVALUATION templates
        btnEvalPain.setOnClickListener {
            appendTemplate(
                inputOutcomes,
                "Patient verbalized pain reduced from 8/10 to 2/10 after interventions; appears relaxed and able to rest."
            )
        }
        btnEvalFluid.setOnClickListener {
            appendTemplate(
                inputOutcomes,
                "Fluid balance maintained as evidenced by stable vital signs, clear lungs, and urine output ≥0.5 mL/kg/hr."
            )
        }
        btnEvalVitals.setOnClickListener {
            appendTemplate(
                inputOutcomes,
                "Vital signs remained within target range; no episodes of hypotension, tachycardia, or respiratory distress observed."
            )
        }
    }

    private fun appendTemplate(target: TextInputEditText, template: String) {
        val current = target.text?.toString().orEmpty()
        val newText = if (current.isBlank()) {
            template
        } else {
            current.trimEnd() + "\n\n" + template
        }
        target.setText(newText)
        target.setSelection(newText.length)
    }

    private fun setupButtons() {
        btnCancel.setOnClickListener { closeSelf() }


        btnSave.setOnClickListener {
            saveNcp()
        }
    }

    private fun closeSelf() {
        parentFragmentManager.popBackStack()
    }

    /* ---------- Save to API ---------- */

    private fun saveNcp() {
        val patientId = arguments?.getInt(ARG_PATIENT_ID) ?: 0
        val facultyId = arguments?.getInt(ARG_FACULTY_ID) ?: 0

        if (patientId == 0 || facultyId == 0) {
            Toast.makeText(requireContext(), "Missing patient or faculty id", Toast.LENGTH_SHORT).show()
            return
        }

        val startedAtDisplay = inputStartedAt.text?.toString()?.trim().orEmpty()
        if (startedAtDisplay.isBlank()) {
            inputStartedAt.error = "Required"
            Toast.makeText(requireContext(), "Started At is required", Toast.LENGTH_SHORT).show()
            return
        }

        val dxPrimary = inputDxPrimary.text?.toString()?.trim().orEmpty()
        if (dxPrimary.isBlank()) {
            inputDxPrimary.error = "Required"
            Toast.makeText(requireContext(), "Nursing diagnosis is required", Toast.LENGTH_SHORT).show()
            return
        }

        val startedAtApi = (inputStartedAt.tag as? String) ?: startedAtDisplay
        val reviewedAtApi = (inputReviewedAt.tag as? String)
        val status = inputStatus.text?.toString()
            ?.takeIf { it.isNotBlank() }
            ?: "Ongoing"


        val dxRelatedTo = inputDxRelatedTo.text?.toString()?.trim()
        val dxAeb = inputDxAeb.text?.toString()?.trim()
        val goals = inputGoals.text?.toString()?.trim()
        val interventions = inputInterventions.text?.toString()?.trim()
        val outcomes = inputOutcomes.text?.toString()?.trim()

        btnSave.isEnabled = false
        btnSave.text = "Saving..."

        val api = buildApi(requireContext())

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val resp = api.createNcp(
                    patientId = patientId,
                    facultyId = facultyId,
                    startedAt = startedAtApi,
                    reviewedAt = reviewedAtApi,
                    dxPrimary = dxPrimary,
                    dxRelatedTo = dxRelatedTo,
                    dxAeb = dxAeb,
                    goals = goals,
                    interventions = interventions,
                    outcomes = outcomes,
                    status = status
                )

                withContext(Dispatchers.Main) {
                    btnSave.isEnabled = true
                    btnSave.text = "Save"

                    if (resp.status == "ok") {
                        Toast.makeText(requireContext(), "NCP saved", Toast.LENGTH_SHORT).show()
                        closeSelf()
                    } else {
                        Toast.makeText(
                            requireContext(),
                            resp.message ?: "Failed to save NCP",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    btnSave.isEnabled = true
                    btnSave.text = "Save"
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
