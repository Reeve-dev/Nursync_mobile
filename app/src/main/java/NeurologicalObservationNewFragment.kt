@file:Suppress("SetTextI18n")

package com.example.nursync.chartings

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.view.View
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

/* ---------------- Response model (matches PHP) ---------------- */

data class NeuroPostResponse(
    val success: Boolean,
    val message: String?
)

/* ---------------- Retrofit API (create only) ---------------- */

interface NeurologicalCreateApi {

    @FormUrlEncoded
    @POST("Neurological.php")
    suspend fun createNeurological(
        @Field("patient_id") patientId: Int,
        @Field("faculty_id") facultyId: Int,
        @Field("gcs_eye") gcsEye: Int?,
        @Field("gcs_verbal") gcsVerbal: Int?,
        @Field("gcs_motor") gcsMotor: Int?,

        // Match PHP field names exactly:
        // pupil_left_size, pupil_left_reaction,
        // pupil_right_size, pupil_right_reaction
        @Field("pupil_left_size") pupilLeftSize: String?,
        @Field("pupil_left_reaction") pupilLeftReaction: String?,
        @Field("pupil_right_size") pupilRightSize: String?,
        @Field("pupil_right_reaction") pupilRightReaction: String?,

        @Field("motor_strength") motorStrength: String?,
        @Field("sensation") sensation: String?,
        @Field("orientation_status") orientationStatus: String?,
        @Field("notes") notes: String?,
        @Field("assessment_time") assessmentTime: String
    ): NeuroPostResponse
}

/* ---------------- Fragment ---------------- */

class NeurologicalObservationNewFragment :
    Fragment(R.layout.fragment_neurological_observation_new) {

    companion object {
        private const val ARG_PATIENT_ID = "arg_patient_id"
        private const val ARG_FACULTY_ID = "arg_faculty_id"
        private const val ARG_PATIENT_NAME = "arg_patient_name"

        private const val BASE_URL = "https://nursync.online/api/v1/chartings/"

        fun newInstance(
            patientId: Int,
            facultyId: Int,
            patientName: String
        ): NeurologicalObservationNewFragment {
            val f = NeurologicalObservationNewFragment()
            f.arguments = Bundle().apply {
                putInt(ARG_PATIENT_ID, patientId)
                putInt(ARG_FACULTY_ID, facultyId)
                putString(ARG_PATIENT_NAME, patientName)
            }
            return f
        }
    }

    private lateinit var api: NeurologicalCreateApi

    // Logged at
    private lateinit var layoutLoggedAt: TextInputLayout
    private lateinit var inputLoggedAt: TextInputEditText

    // LOC / Orientation (reusing Author field)
    private lateinit var layoutAuthor: TextInputLayout
    private lateinit var inputAuthor: TextInputEditText

    // GCS
    private lateinit var layoutGcsEye: TextInputLayout
    private lateinit var inputGcsEye: TextInputEditText

    private lateinit var layoutGcsVerbal: TextInputLayout
    private lateinit var inputGcsVerbal: TextInputEditText

    private lateinit var layoutGcsMotor: TextInputLayout
    private lateinit var inputGcsMotor: TextInputEditText

    // Pupils
    private lateinit var layoutPupilLeft: TextInputLayout
    private lateinit var inputPupilLeft: TextInputEditText

    private lateinit var layoutPupilRight: TextInputLayout
    private lateinit var inputPupilRight: TextInputEditText

    // Motor / Sensation
    private lateinit var layoutMotorFunction: TextInputLayout
    private lateinit var inputMotorFunction: TextInputEditText

    private lateinit var layoutSensation: TextInputLayout
    private lateinit var inputSensation: TextInputEditText

    // Notes (reuse ProgressNotes)
    private lateinit var layoutProgressNotes: TextInputLayout
    private lateinit var inputProgressNotes: TextInputEditText

    // Buttons
    private lateinit var btnSave: MaterialButton
    private lateinit var btnCancel: MaterialButton

    private val calendar: Calendar = Calendar.getInstance()
    private val displayFormat = SimpleDateFormat("MMM dd, yyyy · hh:mma", Locale.getDefault())
    private val apiFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())

    private var selectedAssessmentTimeApi: String? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // --- wire views (IDs kept from your XML) ---
        layoutLoggedAt = view.findViewById(R.id.layoutLoggedAt)
        inputLoggedAt = view.findViewById(R.id.inputLoggedAt)

        layoutAuthor = view.findViewById(R.id.layoutAuthor)
        inputAuthor = view.findViewById(R.id.inputAuthor)

        layoutGcsEye = view.findViewById(R.id.layoutGcsEye)
        inputGcsEye = view.findViewById(R.id.inputGcsEye)

        layoutGcsVerbal = view.findViewById(R.id.layoutGcsVerbal)
        inputGcsVerbal = view.findViewById(R.id.inputGcsVerbal)

        layoutGcsMotor = view.findViewById(R.id.layoutGcsMotor)
        inputGcsMotor = view.findViewById(R.id.inputGcsMotor)

        layoutPupilLeft = view.findViewById(R.id.layoutPupilLeft)
        inputPupilLeft = view.findViewById(R.id.inputPupilLeft)

        layoutPupilRight = view.findViewById(R.id.layoutPupilRight)
        inputPupilRight = view.findViewById(R.id.inputPupilRight)

        layoutMotorFunction = view.findViewById(R.id.layoutMotorFunction)
        inputMotorFunction = view.findViewById(R.id.inputMotorFunction)

        layoutSensation = view.findViewById(R.id.layoutSensation)
        inputSensation = view.findViewById(R.id.inputSensation)

        layoutProgressNotes = view.findViewById(R.id.layoutProgressNotes)
        inputProgressNotes = view.findViewById(R.id.inputProgressNotes)

        btnSave = view.findViewById(R.id.btnSave)
        btnCancel = view.findViewById(R.id.btnCancel)

        // optional title tweak with patient name (if you add a TextView later)
        val patientName = arguments?.getString(ARG_PATIENT_NAME).orEmpty()
        if (patientName.isNotBlank()) {
            // e.g.:
            // view.findViewById<TextView>(R.id.txtTitle)?.text =
            //     "New Neuro Observation – $patientName"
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

        api = retrofit.create(NeurologicalCreateApi::class.java)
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
                            inputLoggedAt.setText(displayFormat.format(calendar.time))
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

        layoutLoggedAt.setEndIconOnClickListener { openPicker() }
        inputLoggedAt.setOnClickListener { openPicker() }
    }

    private fun setupButtons() {
        btnCancel.setOnClickListener { dismissSelf() }

        btnSave.setOnClickListener {
            submitForm()
        }
    }

    private fun submitForm() {
        // clear previous errors
        layoutLoggedAt.error = null
        layoutGcsEye.error = null
        layoutGcsVerbal.error = null
        layoutGcsMotor.error = null

        val patientId = arguments?.getInt(ARG_PATIENT_ID) ?: 0
        val facultyId = arguments?.getInt(ARG_FACULTY_ID) ?: 0

        if (patientId == 0 || facultyId == 0) {
            Toast.makeText(requireContext(), "Missing patient/faculty ID.", Toast.LENGTH_SHORT)
                .show()
            return
        }

        val assessmentTime = selectedAssessmentTimeApi
        if (assessmentTime.isNullOrBlank()) {
            layoutLoggedAt.error = "Please choose date & time."
            return
        }

        // GCS – optional but range-checked if present
        val eyeRaw = inputGcsEye.text?.toString()?.trim().orEmpty()
        val verbalRaw = inputGcsVerbal.text?.toString()?.trim().orEmpty()
        val motorRaw = inputGcsMotor.text?.toString()?.trim().orEmpty()

        val gcsEye = eyeRaw.toIntOrNull()
        val gcsVerbal = verbalRaw.toIntOrNull()
        val gcsMotor = motorRaw.toIntOrNull()

        if (eyeRaw.isNotEmpty() && (gcsEye == null || gcsEye !in 1..4)) {
            layoutGcsEye.error = "Eye score must be 1–4."
            return
        }
        if (verbalRaw.isNotEmpty() && (gcsVerbal == null || gcsVerbal !in 1..5)) {
            layoutGcsVerbal.error = "Verbal score must be 1–5."
            return
        }
        if (motorRaw.isNotEmpty() && (gcsMotor == null || gcsMotor !in 1..6)) {
            layoutGcsMotor.error = "Motor score must be 1–6."
            return
        }

        val orientationStatus =
            inputAuthor.text?.toString()?.trim().takeIf { it?.isNotBlank() == true }

        val pupilLeft =
            inputPupilLeft.text?.toString()?.trim().takeIf { it?.isNotBlank() == true }

        val pupilRight =
            inputPupilRight.text?.toString()?.trim().takeIf { it?.isNotBlank() == true }

        val motorFunction =
            inputMotorFunction.text?.toString()?.trim().takeIf { it?.isNotBlank() == true }

        val sensation =
            inputSensation.text?.toString()?.trim().takeIf { it?.isNotBlank() == true }

        val notes =
            inputProgressNotes.text?.toString()?.trim().takeIf { it?.isNotBlank() == true }

        setLoading(true)

        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            try {
                val res = api.createNeurological(
                    patientId = patientId,
                    facultyId = facultyId,
                    gcsEye = gcsEye,
                    gcsVerbal = gcsVerbal,
                    gcsMotor = gcsMotor,

                    // map single pupil inputs to *size* fields; reactions left null for now
                    pupilLeftSize = pupilLeft,
                    pupilLeftReaction = null,
                    pupilRightSize = pupilRight,
                    pupilRightReaction = null,

                    motorStrength = motorFunction,
                    sensation = sensation,
                    orientationStatus = orientationStatus,
                    notes = notes,
                    assessmentTime = assessmentTime
                )

                withContext(Dispatchers.Main) {
                    setLoading(false)
                    if (res.success) {
                        Toast.makeText(
                            requireContext(),
                            res.message ?: "Neuro observation saved.",
                            Toast.LENGTH_SHORT
                        ).show()

                        parentFragmentManager.setFragmentResult(
                            "neurological_saved",
                            bundleOf("refresh" to true)
                        )
                        dismissSelf()
                    } else {
                        Toast.makeText(
                            requireContext(),
                            res.message ?: "Failed to save neuro observation.",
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
