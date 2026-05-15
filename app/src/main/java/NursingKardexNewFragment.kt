package com.example.nursync.chartings

import android.app.DatePickerDialog
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.nursync.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

/* ---------------- Response model for POST ---------------- */

data class KardexPostResponse(
    val status: String,
    val message: String? = null,
    val mode: String? = null,
    val kardex_id: Int? = null
)

/* ---------------- Retrofit API ---------------- */

interface NursingKardexApi {

    @FormUrlEncoded
    @POST("api/v1/chartings/Nursing_Kardex.php")
    suspend fun createOrUpdateKardex(
        @Field("patient_id") patientId: Int,
        @Field("faculty_id") facultyId: Int,
        @Field("updated_for") updatedFor: String,
        @Field("diagnosis") diagnosis: String?,
        @Field("allergies") allergies: String?,
        @Field("diet") diet: String?,
        @Field("activity") activity: String?,
        @Field("iv_fluids") ivFluids: String?,
        @Field("procedures") procedures: String?,
        @Field("medications") medications: String?,
        @Field("nursing_orders") nursingOrders: String?,
        @Field("labs_monitoring") labsMonitoring: String?,
        @Field("isolation_prec") isolationPrec: String?,
        @Field("notes") notes: String?
    ): KardexPostResponse
}

/* ---------------- Fragment ---------------- */

class NursingKardexNewFragment : Fragment(R.layout.fragment_nursing_kardex_new) {

    companion object {
        private const val ARG_PATIENT_ID = "arg_patient_id"
        private const val ARG_FACULTY_ID = "arg_faculty_id"

        fun newInstance(patientId: Int, facultyId: Int): NursingKardexNewFragment {
            val f = NursingKardexNewFragment()
            f.arguments = bundleOf(
                ARG_PATIENT_ID to patientId,
                ARG_FACULTY_ID to facultyId
            )
            return f
        }
    }

    // Views
    private var etUpdatedFor: TextInputEditText? = null
    private var etDiagnosis: TextInputEditText? = null
    private var etDiet: TextInputEditText? = null
    private var etActivity: TextInputEditText? = null
    private var etMeds: TextInputEditText? = null
    private var etOrders: TextInputEditText? = null

    private var btnDxPattern: MaterialButton? = null
    private var btnMedsPattern: MaterialButton? = null

    private var chipDietRegular: MaterialButton? = null
    private var chipDietSoft: MaterialButton? = null
    private var chipDietNpo: MaterialButton? = null

    private var chipActivitySbr: MaterialButton? = null
    private var chipActivityBr: MaterialButton? = null
    private var chipActivityUpAdLib: MaterialButton? = null

    private var chipOrderRoutine: MaterialButton? = null
    private var chipOrderSafety: MaterialButton? = null
    private var chipOrderIo: MaterialButton? = null

    private var btnCancel: MaterialButton? = null
    private var btnSave: MaterialButton? = null

    // API
    private lateinit var api: NursingKardexApi
    private var patientId: Int = 0
    private var facultyId: Int = 0

    // Date formatter
    private val dateFormatter = SimpleDateFormat("MM/dd/yyyy", Locale.US)

    private val dateTimeFormatter = SimpleDateFormat("MM/dd/yyyy hh:mm a", Locale.US)

    override fun onAttach(context: Context) {
        super.onAttach(context)
        setupApiClient(context)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        patientId = arguments?.getInt(ARG_PATIENT_ID) ?: 0
        facultyId = arguments?.getInt(ARG_FACULTY_ID) ?: 0
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        bindViews(view)
        setupDatePicker()
        setupHelperButtons()
        setupActionButtons()
    }

    private fun bindViews(view: View) {
        etUpdatedFor = view.findViewById(R.id.etUpdatedFor)
        etDiagnosis = view.findViewById(R.id.etDiagnosis)
        etDiet = view.findViewById(R.id.etDiet)
        etActivity = view.findViewById(R.id.etActivity)
        etMeds = view.findViewById(R.id.etMeds)
        etOrders = view.findViewById(R.id.etOrders)

        btnDxPattern = view.findViewById(R.id.btnDxPattern)
        btnMedsPattern = view.findViewById(R.id.btnMedsPattern)

        chipDietRegular = view.findViewById(R.id.chipDietRegular)
        chipDietSoft = view.findViewById(R.id.chipDietSoft)
        chipDietNpo = view.findViewById(R.id.chipDietNpo)

        chipActivitySbr = view.findViewById(R.id.chipActivitySbr)
        chipActivityBr = view.findViewById(R.id.chipActivityBr)
        chipActivityUpAdLib = view.findViewById(R.id.chipActivityUpAdLib)

        chipOrderRoutine = view.findViewById(R.id.chipOrderRoutine)
        chipOrderSafety = view.findViewById(R.id.chipOrderSafety)
        chipOrderIo = view.findViewById(R.id.chipOrderIo)

        btnCancel = view.findViewById(R.id.btnCancel)
        btnSave = view.findViewById(R.id.btnSave)
    }

    /* ---------------- Retrofit client ---------------- */

    private fun setupApiClient(context: Context) {
        // TODO: replace with your actual base URL (Hostinger)
        // Example: "https://nursync.yourdomain.com/"
        val baseUrl = "https://nursync.online/"

        val logger = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }

        val okHttp = OkHttpClient.Builder()
            .addInterceptor(logger)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttp)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        api = retrofit.create(NursingKardexApi::class.java)
    }

    /* ---------------- Date Picker for Updated For ---------------- */

    private fun setupDatePicker() {
        etUpdatedFor?.setOnClickListener {
            showDatePickerDialog()
        }
    }

    private fun showDatePickerDialog() {
        val cal = Calendar.getInstance()
        val ctx = requireContext()

        DatePickerDialog(
            ctx,
            { _, year, month, dayOfMonth ->
                // Set chosen date
                cal.set(Calendar.YEAR, year)
                cal.set(Calendar.MONTH, month)
                cal.set(Calendar.DAY_OF_MONTH, dayOfMonth)

                // --- AFTER CHOOSING DATE → OPEN TIME PICKER ---
                showTimePicker(cal)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }
    private fun showTimePicker(cal: Calendar) {
        val picker = com.google.android.material.timepicker.MaterialTimePicker.Builder()
            .setTimeFormat(com.google.android.material.timepicker.TimeFormat.CLOCK_12H)
            .setHour(cal.get(Calendar.HOUR_OF_DAY))
            .setMinute(cal.get(Calendar.MINUTE))
            .setTitleText("Select time")
            .build()

        picker.addOnPositiveButtonClickListener {
            cal.set(Calendar.HOUR_OF_DAY, picker.hour)
            cal.set(Calendar.MINUTE, picker.minute)

            // Write formatted date+time into your TextInputEditText
            etUpdatedFor?.setText(dateTimeFormatter.format(cal.time))
        }

        picker.show(parentFragmentManager, "kardex_time_picker")
    }



    /* ---------------- Helper buttons logic ---------------- */

    private fun setupHelperButtons() {
        // Diagnosis pattern
        btnDxPattern?.setOnClickListener {
            val template = "Admitted for ___, with h/o ___; currently on IV/PO meds and routine monitoring."
            applyTemplateToField(etDiagnosis, template)
        }

        // Meds pattern
        btnMedsPattern?.setOnClickListener {
            val template = "Key meds: ___ (scheduled), ___ (PRN). IV fluids: ___ @ ___ mL/hr."
            applyTemplateToField(etMeds, template)
        }

        // Diet buttons
        chipDietRegular?.setOnClickListener {
            etDiet?.setText("Regular / house diet")
        }
        chipDietSoft?.setOnClickListener {
            etDiet?.setText("Soft diet; encourage oral intake as tolerated.")
        }
        chipDietNpo?.setOnClickListener {
            etDiet?.setText("NPO as ordered; clarify schedule and pre-procedure instructions.")
        }

        // Activity buttons
        chipActivitySbr?.setOnClickListener {
            etActivity?.setText("Strict bed rest with ROM exercises; fall precautions in place.")
        }
        chipActivityBr?.setOnClickListener {
            etActivity?.setText("Bed rest with assist to chair/CR; encourage mobilization with supervision.")
        }
        chipActivityUpAdLib?.setOnClickListener {
            etActivity?.setText("Up ad lib; advise slow ambulation and safety awareness.")
        }

        // Nursing orders buttons
        chipOrderRoutine?.setOnClickListener {
            appendLineToOrders("• VS q4h, pain scale monitoring, strict I&O, daily weight as ordered.")
        }
        chipOrderSafety?.setOnClickListener {
            appendLineToOrders("• Safety: side rails up, bed in low position, fall risk band, call bell within reach.")
        }
        chipOrderIo?.setOnClickListener {
            appendLineToOrders("• Monitor intake and output, turning q2h, skin integrity checks, document accordingly.")
        }
    }

    private fun applyTemplateToField(field: TextInputEditText?, template: String) {
        val current = field?.text?.toString()?.trim().orEmpty()
        if (current.isEmpty()) {
            field?.setText(template)
        } else {
            field?.setText("$current\n$template")
        }
        field?.setSelection(field.text?.length ?: 0)
    }

    private fun appendLineToOrders(line: String) {
        val current = etOrders?.text?.toString()?.trim().orEmpty()
        val newText = if (current.isEmpty()) line else current + "\n" + line
        etOrders?.setText(newText)
        etOrders?.setSelection(newText.length)
    }

    /* ---------------- Buttons: Cancel / Save ---------------- */

    private fun setupActionButtons() {
        btnCancel?.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        btnSave?.setOnClickListener {
            submitForm()
        }
    }

    private fun submitForm() {
        val updatedFor = etUpdatedFor?.text?.toString()?.trim().orEmpty()
        val diagnosis = etDiagnosis?.text?.toString()?.trim().orEmpty()
        val diet = etDiet?.text?.toString()?.trim().orEmpty()
        val activity = etActivity?.text?.toString()?.trim().orEmpty()
        val medsText = etMeds?.text?.toString()?.trim().orEmpty()
        val ordersText = etOrders?.text?.toString()?.trim().orEmpty()

        if (updatedFor.isEmpty()) {
            Toast.makeText(requireContext(), "Please select 'Updated For' date.", Toast.LENGTH_SHORT).show()
            return
        }
        if (patientId == 0 || facultyId == 0) {
            Toast.makeText(requireContext(), "Missing patient or faculty information.", Toast.LENGTH_SHORT).show()
            return
        }

        setLoading(true)

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val resp = withContext(Dispatchers.IO) {
                    api.createOrUpdateKardex(
                        patientId = patientId,
                        facultyId = facultyId,
                        updatedFor = updatedFor,
                        diagnosis = diagnosis.ifEmpty { null },
                        allergies = null,          // not in this UI yet
                        diet = diet.ifEmpty { null },
                        activity = activity.ifEmpty { null },
                        ivFluids = null,           // you can split IV later if you want
                        procedures = null,
                        medications = medsText.ifEmpty { null },
                        nursingOrders = ordersText.ifEmpty { null },
                        labsMonitoring = null,
                        isolationPrec = null,
                        notes = null
                    )
                }

                if (resp.status.equals("success", ignoreCase = true)) {
                    val modeText = when (resp.mode) {
                        "created" -> "Kardex created."
                        "updated" -> "Kardex updated."
                        else -> "Kardex saved."
                    }
                    Toast.makeText(
                        requireContext(),
                        resp.message ?: modeText,
                        Toast.LENGTH_SHORT
                    ).show()
                    parentFragmentManager.popBackStack()
                } else {
                    Toast.makeText(
                        requireContext(),
                        resp.message ?: "Unable to save Kardex.",
                        Toast.LENGTH_LONG
                    ).show()
                    setLoading(false)
                }
            } catch (e: Exception) {
                e.printStackTrace()
                Toast.makeText(
                    requireContext(),
                    "Error: ${e.localizedMessage}",
                    Toast.LENGTH_LONG
                ).show()
                setLoading(false)
            }
        }
    }

    private fun setLoading(isLoading: Boolean) {
        btnSave?.isEnabled = !isLoading
        btnCancel?.isEnabled = !isLoading
        // Add a ProgressBar later if you want visual feedback
    }
}
