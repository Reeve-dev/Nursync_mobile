@file:Suppress("SetTextI18n")

package com.example.nursync.chartings

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.view.View
import android.widget.CheckBox
import android.widget.ImageButton
import android.widget.Toast
import androidx.core.os.bundleOf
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
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

/* ---------------- Retrofit payloads / API ---------------- */



interface SafetyFallriskApi {

    @FormUrlEncoded
    @POST("safety_fallrisk.php")
    suspend fun createSafetyFallrisk(
        @Field("patient_id") patientId: Int,
        @Field("faculty_id") facultyId: Int,
        @Field("fall_risk_score") fallRiskScore: String?,
        @Field("environment_check") environmentCheck: String?,
        @Field("restraints_in_use") restraintsInUse: Int,
        @Field("restraint_notes") restraintNotes: String?,
        @Field("safety_measures") safetyMeasures: String?,
        @Field("assessment_time") assessmentTime: String
    ): ApiSingleResponse<Any>
}


/* ---------------- Fragment ---------------- */

class SafetyFallRiskNewFragment : Fragment(R.layout.fragment_safety_fallrisk_new) {

    companion object {
        private const val ARG_PATIENT_ID = "arg_patient_id"
        private const val ARG_FACULTY_ID = "arg_faculty_id"
        private const val ARG_PATIENT_NAME = "arg_patient_name"

        private const val BASE_URL = "https://nursync.online/api/v1/chartings/"

        fun newInstance(
            patientId: Int,
            facultyId: Int,
            patientName: String
        ): SafetyFallRiskNewFragment {
            val f = SafetyFallRiskNewFragment()
            f.arguments = Bundle().apply {
                putInt(ARG_PATIENT_ID, patientId)
                putInt(ARG_FACULTY_ID, facultyId)
                putString(ARG_PATIENT_NAME, patientName)
            }
            return f
        }
    }

    private lateinit var api: SafetyFallriskApi

    private lateinit var layoutCheckedAt: TextInputLayout
    private lateinit var inputCheckedAt: TextInputEditText

    private lateinit var layoutToolScale: TextInputLayout
    private lateinit var inputToolScale: TextInputEditText

    private lateinit var layoutRiskLevel: TextInputLayout
    private lateinit var inputRiskLevel: MaterialAutoCompleteTextView

    private lateinit var cbBedLow: CheckBox
    private lateinit var cbSideRails: CheckBox
    private lateinit var cbCallBell: CheckBox
    private lateinit var cbNonSlip: CheckBox
    private lateinit var cbEnvironment: CheckBox
    private lateinit var cbRestraints: CheckBox

    private lateinit var layoutInterventions: TextInputLayout
    private lateinit var inputInterventions: TextInputEditText

    private lateinit var layoutNotes: TextInputLayout
    private lateinit var inputNotes: TextInputEditText

    private lateinit var btnSave: MaterialButton
    private lateinit var btnCancel: MaterialButton


    private val calendar: Calendar = Calendar.getInstance()
    private val displayFormat = SimpleDateFormat("MMM dd, yyyy · hh:mma", Locale.getDefault())
    private val apiFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())

    private var selectedAssessmentTimeApi: String? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // ----- wire views -----
        layoutCheckedAt = view.findViewById(R.id.layoutCheckedAt)
        inputCheckedAt = view.findViewById(R.id.inputCheckedAt)

        layoutToolScale = view.findViewById(R.id.layoutToolScale)
        inputToolScale = view.findViewById(R.id.inputToolScale)

        layoutRiskLevel = view.findViewById(R.id.layoutRiskLevel)
        inputRiskLevel = view.findViewById(R.id.inputRiskLevel)

        cbBedLow = view.findViewById(R.id.cbBedLow)
        cbSideRails = view.findViewById(R.id.cbSideRails)
        cbCallBell = view.findViewById(R.id.cbCallBell)
        cbNonSlip = view.findViewById(R.id.cbNonSlip)
        cbEnvironment = view.findViewById(R.id.cbEnvironment)
        cbRestraints = view.findViewById(R.id.cbRestraints)

        layoutInterventions = view.findViewById(R.id.layoutInterventions)
        inputInterventions = view.findViewById(R.id.inputInterventions)

        layoutNotes = view.findViewById(R.id.layoutNotes)
        inputNotes = view.findViewById(R.id.inputNotes)

        btnSave = view.findViewById(R.id.btnSave)
        btnCancel = view.findViewById(R.id.btnCancel)


        // optional: include patient name in UI later if you add a TextView title
        val patientName = arguments?.getString(ARG_PATIENT_NAME).orEmpty()

        setupRetrofit()
        setupDateTimePicker()
        setupRiskLevelDropdown()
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

        api = retrofit.create(SafetyFallriskApi::class.java)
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
                            inputCheckedAt.setText(displayFormat.format(calendar.time))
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

        layoutCheckedAt.setEndIconOnClickListener { openPicker() }
        inputCheckedAt.setOnClickListener { openPicker() }
    }

    private fun setupRiskLevelDropdown() {
        val riskLevels = listOf(
            "Low",
            "Moderate",
            "High",
            "Very high"
        )

        val adapter = android.widget.ArrayAdapter(
            requireContext(),
            android.R.layout.simple_list_item_1,
            riskLevels
        )
        inputRiskLevel.setAdapter(adapter)

        // Placeholder text (like "Select severity" / "Select status")
        inputRiskLevel.setText("Select level", false)

        // Show dropdown when user taps the field
        inputRiskLevel.setOnClickListener {
            inputRiskLevel.showDropDown()
        }

        // Show dropdown when user taps the end icon
        layoutRiskLevel.setEndIconOnClickListener {
            inputRiskLevel.showDropDown()
        }

        // Clear error once user picks a level
        inputRiskLevel.setOnItemClickListener { _, _, _, _ ->
            layoutRiskLevel.error = null
        }
    }


    private fun setupButtons() {
        btnCancel.setOnClickListener { dismissSelf() }


        btnSave.setOnClickListener {
            submitForm()
        }
    }

    private fun submitForm() {
        // clear previous errors
        layoutCheckedAt.error = null
        layoutRiskLevel.error = null

        val patientId = arguments?.getInt(ARG_PATIENT_ID) ?: 0
        val facultyId = arguments?.getInt(ARG_FACULTY_ID) ?: 0

        if (patientId == 0 || facultyId == 0) {
            Toast.makeText(requireContext(), "Missing patient/faculty ID.", Toast.LENGTH_SHORT)
                .show()
            return
        }

        val assessmentTime = selectedAssessmentTimeApi
        if (assessmentTime.isNullOrBlank()) {
            layoutCheckedAt.error = "Please choose date & time checked."
            return
        }

        val riskLevel = inputRiskLevel.text?.toString()?.trim().orEmpty()
        if (riskLevel.isBlank()) {
            layoutRiskLevel.error = "Please select risk level."
            return
        }

        // Map risk level string into fall_risk_score column (your DB can store as text)
        val fallRiskScore = riskLevel

        // Pack safety items into a single summary string
        val safetyItems = mutableListOf<String>()
        if (cbBedLow.isChecked) safetyItems += "Bed in lowest position"
        if (cbSideRails.isChecked) safetyItems += "Side rails up as ordered"
        if (cbCallBell.isChecked) safetyItems += "Call bell within reach"
        if (cbNonSlip.isChecked) safetyItems += "Non-slip footwear"
        if (cbEnvironment.isChecked) safetyItems += "Environment free of clutter/spills"
        if (cbRestraints.isChecked) safetyItems += "Restraints in place as ordered"

        val environmentCheck = if (safetyItems.isNotEmpty())
            safetyItems.joinToString("; ")
        else
            null

        val restraintsInUse = if (cbRestraints.isChecked) 1 else 0

        val interventions =
            inputInterventions.text?.toString()?.trim().takeIf { !it.isNullOrBlank() }
        val notes =
            inputNotes.text?.toString()?.trim().takeIf { !it.isNullOrBlank() }

        setLoading(true)

        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            try {
                val res = api.createSafetyFallrisk(
                    patientId = patientId,
                    facultyId = facultyId,
                    fallRiskScore = fallRiskScore,
                    environmentCheck = environmentCheck,
                    restraintsInUse = restraintsInUse,
                    restraintNotes = notes,
                    safetyMeasures = interventions,
                    assessmentTime = assessmentTime
                )

                withContext(Dispatchers.Main) {
                    setLoading(false)

                    if (res.status.equals("success", ignoreCase = true)) {
                        Toast.makeText(
                            requireContext(),
                            res.message ?: "Safety / fall risk check saved.",
                            Toast.LENGTH_SHORT
                        ).show()

                        parentFragmentManager.setFragmentResult(
                            "safety_fallrisk_saved",
                            bundleOf("refresh" to true)
                        )

                        dismissSelf()
                    } else {
                        Toast.makeText(
                            requireContext(),
                            res.message ?: "Failed to save safety / fall risk check.",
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
