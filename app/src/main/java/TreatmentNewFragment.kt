// TreatmentNewFragment.kt
@file:Suppress("SetTextI18n")

package com.example.nursync.chartings

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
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
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

/* ----------------------------------------------------------
 * API payloads / module
 * ---------------------------------------------------------- */

data class TreatmentCreateResponse(
    val status: String,
    val message: String? = null,
    val id: Int? = null,
    val errors: List<String>? = null,
)

interface TreatmentApi {

    @FormUrlEncoded
    @POST("api/v1/chartings/treatment_records.php")
    suspend fun createTreatment(
        @Field("action") action: String = "create",
        @Field("faculty_id") facultyId: Int,
        @Field("patient_id") patientId: Int,
        @Field("performed_at") performedAt: String,
        @Field("procedure_name") procedureName: String,
        @Field("indication") indication: String?,
        @Field("details") details: String?,
        @Field("outcome") outcome: String?,
        @Field("performed_by") performedBy: String?,
        @Field("observed_by") observedBy: String?,
        @Field("complications") complications: String?,
        @Field("iv_fluid") ivFluid: String?,
        @Field("iv_volume_ml") ivVolumeMl: String?,
        @Field("iv_duration_hours") ivDurationHours: String?,
        @Field("iv_pump_rate") ivPumpRate: String?,
        @Field("iv_drip_rate") ivDripRate: String?,
        @Field("iv_drop_factor") ivDropFactor: String?,
        @Field("iv_site") ivSite: String?,
        @Field("remarks") remarks: String?
    ): TreatmentCreateResponse

    @GET("api/v1/chartings/treatment_records.php")
    suspend fun listTreatments(
        @Query("action") action: String = "list",
        @Query("patient_id") patientId: Int,
        @Query("faculty_id") facultyId: Int
    ): TreatmentListResponse
}


object TreatmentModule {

    // TODO: point this to your real base URL (with trailing slash)
    private const val BASE_URL = "https://nursync.online/"

    fun api(context: Context): TreatmentApi {
        // Add logging
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }

        // You can add headers here if needed (tokens, etc.)
        val headerInterceptor = Interceptor { chain ->
            val request = chain.request()
                .newBuilder()
                .build()
            chain.proceed(request)
        }

        val client = OkHttpClient.Builder()
            .addInterceptor(logging)
            .addInterceptor(headerInterceptor)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        return retrofit.create(TreatmentApi::class.java)
    }
}

/* ----------------------------------------------------------
 * Fragment
 * ---------------------------------------------------------- */

class TreatmentNewFragment : Fragment() {

    companion object {
        private const val ARG_PATIENT_ID = "arg_patient_id"
        private const val ARG_FACULTY_ID = "arg_faculty_id"

        fun newInstance(patientId: Int, facultyId: Int): TreatmentNewFragment {
            return TreatmentNewFragment().apply {
                arguments = bundleOf(
                    ARG_PATIENT_ID to patientId,
                    ARG_FACULTY_ID to facultyId,
                )
            }
        }
    }

    // Args
    private var patientId: Int = 0
    private var facultyId: Int = 0

    // Views

    private lateinit var btnCancel: MaterialButton
    private lateinit var btnSave: MaterialButton

    private lateinit var tilPerformedAt: TextInputLayout
    private lateinit var etPerformedAt: TextInputEditText
    private lateinit var etProcedureName: TextInputEditText
    private lateinit var etIndication: TextInputEditText
    private lateinit var etDetails: TextInputEditText
    private lateinit var etOutcome: TextInputEditText
    private lateinit var etPerformedBy: TextInputEditText
    private lateinit var etObservedBy: TextInputEditText
    private lateinit var etComplications: TextInputEditText

    // IV fields
    private lateinit var etIvFluid: TextInputEditText
    private lateinit var etIvVolume: TextInputEditText
    private lateinit var etIvDuration: TextInputEditText
    private lateinit var etIvPumpRate: TextInputEditText
    private lateinit var etIvDripRate: TextInputEditText
    private lateinit var etIvDropFactor: TextInputEditText
    private lateinit var etIvSite: TextInputEditText

    // Remarks
    private lateinit var etRemarks: TextInputEditText

    // Calculator views
    private lateinit var etCalcVolume: TextInputEditText
    private lateinit var etCalcTime: TextInputEditText
    private lateinit var etCalcDropFactor: TextInputEditText
    private lateinit var tvPumpRateResult: TextView
    private lateinit var tvDripRateResult: TextView
    private lateinit var btnCalcUseInIv: MaterialButton
    private lateinit var btnCalcAppendRemarks: MaterialButton

    private lateinit var progressBar: ProgressBar
    private lateinit var contentRoot: View

    private val api by lazy { TreatmentModule.api(requireContext()) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        patientId = requireArguments().getInt(ARG_PATIENT_ID)
        facultyId = requireArguments().getInt(ARG_FACULTY_ID)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        return inflater.inflate(R.layout.fragment_treatment_new, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        bindViews(view)
        setupPerformedAtPicker()
        setupCalculator()
        setupButtons()
    }

    private fun bindViews(view: View) {
        contentRoot = view.findViewById(R.id.rootScroll)
        progressBar = ProgressBar(requireContext()).apply {
            isIndeterminate = true
            isVisible = false
        }

        // Close + footer

        btnCancel = view.findViewById(R.id.btnCancel)
        btnSave = view.findViewById(R.id.btnSave)

        tilPerformedAt = view.findViewById(R.id.tilPerformedAt)
        etPerformedAt = view.findViewById(R.id.etPerformedAt)
        etProcedureName = view.findViewById(R.id.etProcedureName)
        etIndication = view.findViewById(R.id.etIndication)
        etDetails = view.findViewById(R.id.etDetails)
        etOutcome = view.findViewById(R.id.etOutcome)
        etPerformedBy = view.findViewById(R.id.etPerformedBy)
        etObservedBy = view.findViewById(R.id.etObservedBy)
        etComplications = view.findViewById(R.id.etComplications)

        etIvFluid = view.findViewById(R.id.etIvFluid)
        etIvVolume = view.findViewById(R.id.etIvVolume)
        etIvDuration = view.findViewById(R.id.etIvDuration)
        etIvPumpRate = view.findViewById(R.id.etIvPumpRate)
        etIvDripRate = view.findViewById(R.id.etIvDripRate)
        etIvDropFactor = view.findViewById(R.id.etIvDropFactor)
        etIvSite = view.findViewById(R.id.etIvSite)

        etRemarks = view.findViewById(R.id.etRemarks)

        etCalcVolume = view.findViewById(R.id.etCalcVolume)
        etCalcTime = view.findViewById(R.id.etCalcTime)
        etCalcDropFactor = view.findViewById(R.id.etCalcDropFactor)
        tvPumpRateResult = view.findViewById(R.id.tvPumpRateResult)
        tvDripRateResult = view.findViewById(R.id.tvDripRateResult)
        btnCalcUseInIv = view.findViewById(R.id.btnCalcUseInIv)
        btnCalcAppendRemarks = view.findViewById(R.id.btnCalcAppendRemarks)
    }

    /* ----------------------------------------------------------
     * Date/time picker
     * ---------------------------------------------------------- */

    private fun setupPerformedAtPicker() {
        etPerformedAt.setOnClickListener { openDateTimePicker() }
        tilPerformedAt.setEndIconMode(TextInputLayout.END_ICON_CUSTOM)
        tilPerformedAt.endIconDrawable = resources.getDrawable(
            android.R.drawable.ic_menu_today,
            requireContext().theme
        )
        tilPerformedAt.setEndIconOnClickListener { openDateTimePicker() }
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

                        // Display in friendly format
                        val displayFormat =
                            SimpleDateFormat("MM/dd/yyyy hh:mm a", Locale.getDefault())
                        etPerformedAt.setText(displayFormat.format(cal.time))
                        etPerformedAt.error = null
                        // Tag actual DB value
                        val dbFormat =
                            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                        etPerformedAt.setTag(R.id.etPerformedAt, dbFormat.format(cal.time))
                    },
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE),
                    false
                )
                timePicker.show()
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        )

        datePicker.show()
    }

    /* ----------------------------------------------------------
     * Calculator logic
     * ---------------------------------------------------------- */

    private fun setupCalculator() {
        btnCalcUseInIv.setOnClickListener {
            val (pump, drip) = computeRates()
            if (pump == null || drip == null) return@setOnClickListener

            // Fill result labels
            tvPumpRateResult.text = String.format(Locale.getDefault(), "%.1f mL/hr", pump)
            tvDripRateResult.text = String.format(Locale.getDefault(), "%.1f gtt/min", drip)

            // Push into IV fields (pump + drip)
            if (etIvPumpRate.text.isNullOrBlank()) {
                etIvPumpRate.setText(pump.toString())
            }
            if (etIvDripRate.text.isNullOrBlank()) {
                etIvDripRate.setText(drip.toString())
            }
            if (etIvVolume.text.isNullOrBlank()) {
                etIvVolume.setText(etCalcVolume.text?.toString() ?: "")
            }
            if (etIvDuration.text.isNullOrBlank()) {
                etIvDuration.setText(etCalcTime.text?.toString() ?: "")
            }
            if (etIvDropFactor.text.isNullOrBlank()) {
                etIvDropFactor.setText(etCalcDropFactor.text?.toString() ?: "")
            }
        }

        btnCalcAppendRemarks.setOnClickListener {
            val (pump, drip) = computeRates()
            if (pump == null || drip == null) return@setOnClickListener

            val note =
                "IV rate: ${String.format(Locale.getDefault(), "%.1f", pump)} mL/hr, " +
                        "${String.format(Locale.getDefault(), "%.1f", drip)} gtt/min."

            val current = etRemarks.text?.toString().orEmpty()
            etRemarks.setText(
                if (current.isBlank()) note else current.trimEnd() + "\n" + note
            )
        }
    }

    private fun computeRates(): Pair<Double?, Double?> {
        val vol = etCalcVolume.text?.toString()?.toDoubleOrNull()
        val timeHr = etCalcTime.text?.toString()?.toDoubleOrNull()
        val dropFactor = etCalcDropFactor.text?.toString()?.toDoubleOrNull()

        if (vol == null || timeHr == null || timeHr <= 0.0 || dropFactor == null) {
            Toast.makeText(
                requireContext(),
                "Enter Volume (mL), Time (hours), and Drop factor.",
                Toast.LENGTH_SHORT
            ).show()
            return Pair(null, null)
        }

        val pumpRate = vol / timeHr                      // mL/hr
        val dripRate = (vol * dropFactor) / (timeHr * 60) // gtt/min

        tvPumpRateResult.text = String.format(Locale.getDefault(), "%.1f mL/hr", pumpRate)
        tvDripRateResult.text = String.format(Locale.getDefault(), "%.1f gtt/min", dripRate)

        return Pair(pumpRate, dripRate)
    }

    /* ----------------------------------------------------------
     * Buttons / save
     * ---------------------------------------------------------- */

    private fun setupButtons() {

        btnCancel.setOnClickListener { dismissSelf() }

        btnSave.setOnClickListener {
            submitForm()
        }
    }

    private fun submitForm() {
        // Basic validation
        val rawPerformedAtDb = etPerformedAt.getTag(R.id.etPerformedAt) as? String
        val displayPerformedAt = etPerformedAt.text?.toString().orEmpty()
        val procedureName = etProcedureName.text?.toString()?.trim().orEmpty()

        var hasError = false

        if (rawPerformedAtDb.isNullOrBlank()) {
            etPerformedAt.error = "Required"
            hasError = true
        }
        if (procedureName.isBlank()) {
            etProcedureName.error = "Required"
            hasError = true
        }

        if (hasError) {
            Toast.makeText(requireContext(), "Please fill required fields.", Toast.LENGTH_SHORT)
                .show()
            return
        }

        // Gather all fields
        val indication = etIndication.text?.toString()?.trim().orEmpty().ifBlank { null }
        val details = etDetails.text?.toString()?.trim().orEmpty().ifBlank { null }
        val outcome = etOutcome.text?.toString()?.trim().orEmpty().ifBlank { null }
        val performedBy = etPerformedBy.text?.toString()?.trim().orEmpty().ifBlank { null }
        val observedBy = etObservedBy.text?.toString()?.trim().orEmpty().ifBlank { null }
        val complications =
            etComplications.text?.toString()?.trim().orEmpty().ifBlank { null }

        val ivFluid = etIvFluid.text?.toString()?.trim().orEmpty().ifBlank { null }
        val ivVolume = etIvVolume.text?.toString()?.trim().orEmpty().ifBlank { null }
        val ivDuration = etIvDuration.text?.toString()?.trim().orEmpty().ifBlank { null }
        val ivPumpRate = etIvPumpRate.text?.toString()?.trim().orEmpty().ifBlank { null }
        val ivDripRate = etIvDripRate.text?.toString()?.trim().orEmpty().ifBlank { null }
        val ivDropFactor = etIvDropFactor.text?.toString()?.trim().orEmpty().ifBlank { null }
        val ivSite = etIvSite.text?.toString()?.trim().orEmpty().ifBlank { null }
        val remarks = etRemarks.text?.toString()?.trim().orEmpty().ifBlank { null }

        setLoading(true)

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val resp = api.createTreatment(
                    facultyId = facultyId,
                    patientId = patientId,
                    performedAt = rawPerformedAtDb!!,
                    procedureName = procedureName,
                    indication = indication,
                    details = details,
                    outcome = outcome,
                    performedBy = performedBy,
                    observedBy = observedBy,
                    complications = complications,
                    ivFluid = ivFluid,
                    ivVolumeMl = ivVolume,
                    ivDurationHours = ivDuration,
                    ivPumpRate = ivPumpRate,
                    ivDripRate = ivDripRate,
                    ivDropFactor = ivDropFactor,
                    ivSite = ivSite,
                    remarks = remarks,
                )

                withContext(Dispatchers.Main) {
                    setLoading(false)
                    if (resp.status == "ok") {
                        Toast.makeText(
                            requireContext(),
                            "Treatment record saved.",
                            Toast.LENGTH_SHORT
                        ).show()
                        dismissSelf()
                    } else {
                        val errorMessage =
                            resp.message ?: resp.errors?.joinToString("\n") ?: "Save failed."
                        Toast.makeText(
                            requireContext(),
                            errorMessage,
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
                        "Network error: ${e.localizedMessage}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun setLoading(isLoading: Boolean) {
        btnSave.isEnabled = !isLoading
        btnCancel.isEnabled = !isLoading

        // you can also show a small overlay if you want
    }

    private fun dismissSelf() {
        // Remove this modal fragment – adjust depending on how you add it
        parentFragmentManager.beginTransaction()
            .remove(this)
            .commitAllowingStateLoss()
    }
}
