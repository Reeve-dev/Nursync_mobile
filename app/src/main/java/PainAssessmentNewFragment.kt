@file:Suppress("SetTextI18n")

package com.example.nursync.chartings

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.view.View
import android.widget.ImageButton
import android.widget.Toast
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.nursync.R
import com.google.android.material.button.MaterialButton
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
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

/* ---------------- Retrofit payloads / API ---------------- */

/* ---------------- Retrofit payloads / API ---------------- */

// Response type just for Pain Assessment to avoid any name conflicts
data class PainAssessmentRecord(
    val id: Int? = null,
    val patient_id: Int? = null,
    val faculty_id: Int? = null,
    val pain_score: Int? = null,
    val location: String? = null,
    val characteristics: String? = null,
    val aggravating_factors: String? = null,
    val relieving_factors: String? = null,
    val interventions: String? = null,
    val response_to_intervention: String? = null,
    val assessment_time: String? = null,
    val scale_used: String? = null
)

data class PainAssessmentResponse(
    val success: Boolean = false,         // <-- matches res.success below
    val message: String? = null,
    val data: PainAssessmentRecord? = null
)

interface PainAssessmentApi {

    @FormUrlEncoded
    @POST("pain_assessment.php")
    suspend fun createPainAssessment(
        @Field("patient_id") patientId: Int,
        @Field("faculty_id") facultyId: Int,
        @Field("pain_score") painScore: Int,
        @Field("location") location: String?,
        @Field("characteristics") characteristics: String?,
        @Field("aggravating_factors") aggravating: String?,
        @Field("relieving_factors") relieving: String?,
        @Field("interventions") interventions: String?,
        @Field("response_to_intervention") response: String?,
        @Field("assessment_time") assessmentTime: String,
        // optional – only used if your PHP backend supports it
        @Field("scale_used") scaleUsed: String? = null
    ): PainAssessmentResponse
}


/* ---------------- Fragment ---------------- */

class PainAssessmentNewFragment : Fragment(R.layout.fragment_pain_assessment_new) {

    companion object {
        private const val ARG_PATIENT_ID = "arg_patient_id"
        private const val ARG_FACULTY_ID = "arg_faculty_id"
        private const val ARG_PATIENT_NAME = "arg_patient_name"

        private const val BASE_URL = "https://nursync.online/api/v1/chartings/"

        fun newInstance(
            patientId: Int,
            facultyId: Int,
            patientName: String
        ): PainAssessmentNewFragment {
            val f = PainAssessmentNewFragment()
            f.arguments = Bundle().apply {
                putInt(ARG_PATIENT_ID, patientId)
                putInt(ARG_FACULTY_ID, facultyId)
                putString(ARG_PATIENT_NAME, patientName)
            }
            return f
        }
    }

    private lateinit var api: PainAssessmentApi

    private lateinit var inputAssessedAt: TextInputEditText
    private lateinit var layoutAssessedAt: TextInputLayout

    private lateinit var inputPainScore: TextInputEditText
    private lateinit var layoutPainScore: TextInputLayout

    private lateinit var inputScale: TextInputEditText
    private lateinit var layoutScale: TextInputLayout

    private lateinit var inputLocation: TextInputEditText
    private lateinit var layoutLocation: TextInputLayout

    private lateinit var inputCharacteristics: TextInputEditText
    private lateinit var layoutCharacteristics: TextInputLayout

    private lateinit var inputAggravating: TextInputEditText
    private lateinit var layoutAggravating: TextInputLayout

    private lateinit var inputRelieving: TextInputEditText
    private lateinit var layoutRelieving: TextInputLayout

    private lateinit var inputInterventions: TextInputEditText
    private lateinit var layoutInterventions: TextInputLayout

    private lateinit var inputResponse: TextInputEditText
    private lateinit var layoutResponse: TextInputLayout

    private lateinit var btnSave: MaterialButton
    private lateinit var btnCancel: MaterialButton

    private val calendar: Calendar = Calendar.getInstance()
    private val displayFormat = SimpleDateFormat("MMM dd, yyyy · hh:mma", Locale.getDefault())
    private val apiFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())

    // value actually sent to backend
    private var selectedAssessmentTimeApi: String? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // --- wire views ---
        layoutAssessedAt = view.findViewById(R.id.layoutAssessedAt)
        inputAssessedAt = view.findViewById(R.id.inputAssessedAt)

        layoutPainScore = view.findViewById(R.id.layoutPainScore)
        inputPainScore = view.findViewById(R.id.inputPainScore)

        layoutScale = view.findViewById(R.id.layoutScale)
        inputScale = view.findViewById(R.id.inputScale)

        layoutLocation = view.findViewById(R.id.layoutLocation)
        inputLocation = view.findViewById(R.id.inputLocation)

        layoutCharacteristics = view.findViewById(R.id.layoutCharacteristics)
        inputCharacteristics = view.findViewById(R.id.inputCharacteristics)

        layoutAggravating = view.findViewById(R.id.layoutAggravating)
        inputAggravating = view.findViewById(R.id.inputAggravating)

        layoutRelieving = view.findViewById(R.id.layoutRelieving)
        inputRelieving = view.findViewById(R.id.inputRelieving)

        layoutInterventions = view.findViewById(R.id.layoutInterventions)
        inputInterventions = view.findViewById(R.id.inputInterventions)

        layoutResponse = view.findViewById(R.id.layoutResponse)
        inputResponse = view.findViewById(R.id.inputResponse)

        btnSave = view.findViewById(R.id.btnSave)
        btnCancel = view.findViewById(R.id.btnCancel)


        // small touch: include patient name in title if passed
        val patientName = arguments?.getString(ARG_PATIENT_NAME).orEmpty()
        if (patientName.isNotBlank()) {
            val title: TextInputEditText? = null
            // if you later add a TextView id for title, you can set "New Pain Assessment – $patientName"
        }

        setupRetrofit()
        setupDateTimePicker()
        setupButtons()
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

        api = retrofit.create(PainAssessmentApi::class.java)
    }

    private fun setupDateTimePicker() {
        fun openPicker() {
            val now = Calendar.getInstance()
            val dateDialog = DatePickerDialog(
                requireContext(),
                { _, year, month, dayOfMonth ->
                    calendar.set(Calendar.YEAR, year)
                    calendar.set(Calendar.MONTH, month)
                    calendar.set(Calendar.DAY_OF_MONTH, dayOfMonth)

                    val timeDialog = TimePickerDialog(
                        requireContext(),
                        { _, hourOfDay, minute ->
                            calendar.set(Calendar.HOUR_OF_DAY, hourOfDay)
                            calendar.set(Calendar.MINUTE, minute)
                            calendar.set(Calendar.SECOND, 0)

                            selectedAssessmentTimeApi = apiFormat.format(calendar.time)
                            inputAssessedAt.setText(displayFormat.format(calendar.time))
                        },
                        now.get(Calendar.HOUR_OF_DAY),
                        now.get(Calendar.MINUTE),
                        false
                    )
                    timeDialog.show()
                },
                now.get(Calendar.YEAR),
                now.get(Calendar.MONTH),
                now.get(Calendar.DAY_OF_MONTH)
            )
            dateDialog.show()
        }

        layoutAssessedAt.setEndIconOnClickListener { openPicker() }
        inputAssessedAt.setOnClickListener { openPicker() }
    }

    private fun setupButtons() {
        btnCancel.setOnClickListener { dismissSelf() }


        btnSave.setOnClickListener {
            submitForm()
        }
    }

    private fun submitForm() {
        // clear previous errors
        layoutAssessedAt.error = null
        layoutPainScore.error = null

        val patientId = arguments?.getInt(ARG_PATIENT_ID) ?: 0
        val facultyId = arguments?.getInt(ARG_FACULTY_ID) ?: 0

        if (patientId == 0 || facultyId == 0) {
            Toast.makeText(requireContext(), "Missing patient/faculty ID.", Toast.LENGTH_SHORT)
                .show()
            return
        }

        val assessmentTime = selectedAssessmentTimeApi
        if (assessmentTime.isNullOrBlank()) {
            layoutAssessedAt.error = "Please choose date & time."
            return
        }

        val painScoreRaw = inputPainScore.text?.toString()?.trim().orEmpty()
        val painScore = painScoreRaw.toIntOrNull()
        if (painScore == null || painScore !in 1..10) {
            layoutPainScore.error = "Pain score must be between 1 and 10."
            return
        }

        val scaleUsed = inputScale.text?.toString()?.trim().takeIf { it?.isNotBlank() == true }
        val location = inputLocation.text?.toString()?.trim().takeIf { it?.isNotBlank() == true }
        val characteristics =
            inputCharacteristics.text?.toString()?.trim().takeIf { it?.isNotBlank() == true }
        val aggravating =
            inputAggravating.text?.toString()?.trim().takeIf { it?.isNotBlank() == true }
        val relieving =
            inputRelieving.text?.toString()?.trim().takeIf { it?.isNotBlank() == true }
        val interventions =
            inputInterventions.text?.toString()?.trim().takeIf { it?.isNotBlank() == true }
        val response =
            inputResponse.text?.toString()?.trim().takeIf { it?.isNotBlank() == true }

        setLoading(true)

        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            try {
                val res = api.createPainAssessment(
                    patientId = patientId,
                    facultyId = facultyId,
                    painScore = painScore,
                    location = location,
                    characteristics = characteristics,
                    aggravating = aggravating,
                    relieving = relieving,
                    interventions = interventions,
                    response = response,
                    assessmentTime = assessmentTime,
                    scaleUsed = scaleUsed
                )

                withContext(Dispatchers.Main) {
                    setLoading(false)
                    if (res.success) {
                        Toast.makeText(
                            requireContext(),
                            res.message ?: "Pain assessment saved.",
                            Toast.LENGTH_SHORT
                        ).show()

                        // notify index fragment to refresh
                        parentFragmentManager.setFragmentResult(
                            "pain_assessment_saved",
                            bundleOf("refresh" to true)
                        )
                        dismissSelf()
                    } else {
                        Toast.makeText(
                            requireContext(),
                            res.message ?: "Failed to save pain assessment.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    setLoading(false)
                    Toast.makeText(
                        requireContext(),
                        "Error: ${e.localizedMessage ?: "network error"}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun setLoading(isLoading: Boolean) {
        btnSave.isEnabled = !isLoading
        btnCancel.isEnabled = !isLoading

    }

    private fun dismissSelf() {
        parentFragmentManager.popBackStack()
    }
}
