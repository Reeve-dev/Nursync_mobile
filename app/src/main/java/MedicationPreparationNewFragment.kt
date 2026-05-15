@file:Suppress("SetTextI18n")

package com.example.nursync.chartings

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.nursync.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.checkbox.MaterialCheckBox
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


data class MedPrepCreated(
    val id: Int?,
    val patient_id: Int?,
    val faculty_id: Int?,
    val medication_name: String?,
    val dose: String?,
    val route: String?,
    val preparation_steps: String?,
    val double_checked_by: String?,
    val safety_checks_completed: String?,
    val time_prepared: String?,
    val remarks: String?
)

interface MedicationPrepApi {
    @FormUrlEncoded
    @POST("api/v1/chartings/med_prep.php")
    suspend fun createPreparation(
        @Field("action") action: String = "create",
        @Field("patient_id") patientId: Int,
        @Field("faculty_id") facultyId: Int,
        @Field("medication_name") medicationName: String,
        @Field("dose") dose: String,
        @Field("route") route: String,
        @Field("preparation_steps") preparationSteps: String?,
        @Field("double_checked_by") doubleCheckedBy: String?,
        @Field("safety_checks_completed") safetyChecksCompleted: String?,
        @Field("time_prepared") timePrepared: String,
        @Field("remarks") remarks: String?
    ): ApiSingleResponse<MedPrepCreated>
}

/* ---------------- Fragment implementation ---------------- */

class MedicationPreparationNewFragment :
    Fragment(R.layout.fragment_medication_preparation_new) {

    companion object {
        private const val ARG_PATIENT_ID = "arg_patient_id"
        private const val ARG_FACULTY_ID = "arg_faculty_id"

        // TODO: change this to your real base URL (same as other charting modules)
        private const val BASE_URL = "https://nursync.online/"

        fun newInstance(patientId: Int, facultyId: Int): MedicationPreparationNewFragment {
            val f = MedicationPreparationNewFragment()
            f.arguments = Bundle().apply {
                putInt(ARG_PATIENT_ID, patientId)
                putInt(ARG_FACULTY_ID, facultyId)
            }
            return f
        }
    }

    // Views
    private lateinit var tilMedicationName: TextInputLayout
    private lateinit var etMedicationName: TextInputEditText
    private lateinit var tilDose: TextInputLayout
    private lateinit var etDose: TextInputEditText
    private lateinit var tilRoute: TextInputLayout
    private lateinit var etRoute: TextInputEditText
    private lateinit var tilTimePrepared: TextInputLayout
    private lateinit var etTimePrepared: TextInputEditText
    private lateinit var tilPreparationSteps: TextInputLayout
    private lateinit var etPreparationSteps: TextInputEditText
    private lateinit var tilDoubleCheckedBy: TextInputLayout
    private lateinit var etDoubleCheckedBy: TextInputEditText
    private lateinit var cbSafetyChecks: MaterialCheckBox
    private lateinit var tilRemarks: TextInputLayout
    private lateinit var etRemarks: TextInputEditText
    private lateinit var btnCancel: MaterialButton
    private lateinit var btnSave: MaterialButton

    private var patientId: Int = 0
    private var facultyId: Int = 0

    private val displayFormat =
        SimpleDateFormat("MM/dd/yyyy HH:mm", Locale.getDefault())
    private val apiFormat =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    private var selectedCal: Calendar? = null

    private val api: MedicationPrepApi by lazy {
        createApi(requireContext())
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        patientId = requireArguments().getInt(ARG_PATIENT_ID)
        facultyId = requireArguments().getInt(ARG_FACULTY_ID)

        bindViews(view)
        setupTimePicker()
        setupButtons()
    }

    private fun bindViews(view: View) {
        tilMedicationName = view.findViewById(R.id.tilMedicationName)
        etMedicationName = view.findViewById(R.id.etMedicationName)
        tilDose = view.findViewById(R.id.tilDose)
        etDose = view.findViewById(R.id.etDose)
        tilRoute = view.findViewById(R.id.tilRoute)
        etRoute = view.findViewById(R.id.etRoute)
        tilTimePrepared = view.findViewById(R.id.tilTimePrepared)
        etTimePrepared = view.findViewById(R.id.etTimePrepared)
        tilPreparationSteps = view.findViewById(R.id.tilPreparationSteps)
        etPreparationSteps = view.findViewById(R.id.etPreparationSteps)
        tilDoubleCheckedBy = view.findViewById(R.id.tilDoubleCheckedBy)
        etDoubleCheckedBy = view.findViewById(R.id.etDoubleCheckedBy)
        cbSafetyChecks = view.findViewById(R.id.cbSafetyChecksCompleted)
        tilRemarks = view.findViewById(R.id.tilRemarks)
        etRemarks = view.findViewById(R.id.etRemarks)
        btnCancel = view.findViewById(R.id.btnCancel)
        btnSave = view.findViewById(R.id.btnSavePreparation)
    }

    /* ---------------- Date & Time picker ---------------- */

    private fun setupTimePicker() {
        etTimePrepared.setOnClickListener { openDateTimePicker() }
        tilTimePrepared.setEndIconOnClickListener { openDateTimePicker() }
    }

    private fun openDateTimePicker() {
        val cal = Calendar.getInstance()

        val datePicker = DatePickerDialog(
            requireContext(),
            { _, year, month, dayOfMonth ->
                cal.set(Calendar.YEAR, year)
                cal.set(Calendar.MONTH, month)
                cal.set(Calendar.DAY_OF_MONTH, dayOfMonth)

                val timePicker = TimePickerDialog(
                    requireContext(),
                    { _, hourOfDay, minute ->
                        cal.set(Calendar.HOUR_OF_DAY, hourOfDay)
                        cal.set(Calendar.MINUTE, minute)
                        cal.set(Calendar.SECOND, 0)

                        selectedCal = cal

                        etTimePrepared.setText(displayFormat.format(cal.time))
                        tilTimePrepared.error = null
                    },
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE),
                    true
                )
                timePicker.show()
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        )

        datePicker.show()
    }

    /* ---------------- Buttons & validation ---------------- */

    private fun setupButtons() {
        btnCancel.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        btnSave.setOnClickListener {
            attemptSave()
        }
    }

    private fun attemptSave() {
        // Reset errors
        tilMedicationName.error = null
        tilDose.error = null
        tilRoute.error = null
        tilTimePrepared.error = null

        val medicationName = etMedicationName.text?.toString()?.trim().orEmpty()
        val dose = etDose.text?.toString()?.trim().orEmpty()
        val route = etRoute.text?.toString()?.trim().orEmpty()
        val prepSteps = etPreparationSteps.text?.toString()?.trim().takeIf { !it.isNullOrEmpty() }
        val doubleCheckedBy = etDoubleCheckedBy.text?.toString()?.trim().takeIf { !it.isNullOrEmpty() }
        val safetyChecksStr = if (cbSafetyChecks.isChecked) "1" else "0"
        val remarks = etRemarks.text?.toString()?.trim().takeIf { !it.isNullOrEmpty() }

        var isValid = true

        if (medicationName.isEmpty()) {
            tilMedicationName.error = "Required"
            isValid = false
        }
        if (dose.isEmpty()) {
            tilDose.error = "Required"
            isValid = false
        }
        if (route.isEmpty()) {
            tilRoute.error = "Required"
            isValid = false
        }

        val cal = selectedCal
        if (cal == null) {
            tilTimePrepared.error = "Select date and time"
            isValid = false
        }

        if (!isValid) return

        val timePreparedApi = apiFormat.format(cal!!.time)

        saveToServer(
            medicationName = medicationName,
            dose = dose,
            route = route,
            preparationSteps = prepSteps,
            doubleCheckedBy = doubleCheckedBy,
            safetyChecksCompleted = safetyChecksStr,
            timePrepared = timePreparedApi,
            remarks = remarks
        )
    }

    /* ---------------- Retrofit call ---------------- */

    private fun saveToServer(
        medicationName: String,
        dose: String,
        route: String,
        preparationSteps: String?,
        doubleCheckedBy: String?,
        safetyChecksCompleted: String?,
        timePrepared: String,
        remarks: String?
    ) {
        // Disable button to avoid double taps
        btnSave.isEnabled = false
        btnSave.text = "Saving…"

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val response = api.createPreparation(
                    patientId = patientId,
                    facultyId = facultyId,
                    medicationName = medicationName,
                    dose = dose,
                    route = route,
                    preparationSteps = preparationSteps,
                    doubleCheckedBy = doubleCheckedBy,
                    safetyChecksCompleted = safetyChecksCompleted,
                    timePrepared = timePrepared,
                    remarks = remarks
                )

                withContext(Dispatchers.Main) {
                    btnSave.isEnabled = true
                    btnSave.text = "Save Preparation"

                    if (response.status == "success") {
                        Toast.makeText(
                            requireContext(),
                            response.message ?: "Medication preparation saved.",
                            Toast.LENGTH_SHORT
                        ).show()

                        // Close fragment / go back to previous screen
                        requireActivity().onBackPressedDispatcher.onBackPressed()
                    } else {
                        Toast.makeText(
                            requireContext(),
                            response.message ?: "Failed to save record.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    btnSave.isEnabled = true
                    btnSave.text = "Save Preparation"

                    Toast.makeText(
                        requireContext(),
                        "Network error: ${e.localizedMessage}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    /* ---------------- Retrofit factory ---------------- */

    private fun createApi(context: Context): MedicationPrepApi {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }

        // If you’re already adding auth headers/cookies elsewhere,
        // mirror the same pattern here.
        val headerInterceptor = Interceptor { chain ->
            val original = chain.request()

            val newReq = original.newBuilder()
                .header("Accept", "application/json")
                // .header("Authorization", "Bearer " + tokenFromPrefs(context)) // if needed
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

        return retrofit.create(MedicationPrepApi::class.java)
    }
}
