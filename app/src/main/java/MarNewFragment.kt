package com.example.nursync.chartings

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.nursync.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.checkbox.MaterialCheckBox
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
import java.util.*
import java.util.concurrent.TimeUnit

/* -------- Retrofit payloads / API ---------- */

data class MarCreateData(
    val id: Int?
)

interface MarApi {
    @FormUrlEncoded
    @POST("v1/chartings/mar.php")
    suspend fun createMar(
        @Field("action") action: String = "create",
        @Field("faculty_id") facultyId: Int,
        @Field("patient_id") patientId: Int,
        @Field("drug_name") drugName: String,
        @Field("dose") dose: String?,
        @Field("route") route: String?,
        @Field("frequency") frequency: String?,
        @Field("scheduled_time") scheduledTime: String?,
        @Field("administered_at") administeredAt: String?,
        @Field("status") status: String?,
        @Field("given_by") givenBy: String?,
        @Field("indication") indication: String?,
        @Field("remarks") remarks: String?
    ): ApiSingleResponse<MarCreateData>
}

private object MarNet {
    private const val BASE = "https://nursync.online/api/"

    private val log: Interceptor = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
    }

    private val client: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(log)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    val api: MarApi = Retrofit.Builder()
        .baseUrl(BASE)
        .client(client)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(MarApi::class.java)
}

/* ---------------- Fragment ----------------- */

class MarNewFragment : Fragment(R.layout.fragment_mar_new) {

    companion object {
        private const val ARG_PATIENT_ID = "arg_patient_id"
        private const val ARG_FACULTY_ID = "arg_faculty_id"

        fun newInstance(patientId: Int, facultyId: Int): MarNewFragment {
            return MarNewFragment().apply {
                arguments = Bundle().apply {
                    putInt(ARG_PATIENT_ID, patientId)
                    putInt(ARG_FACULTY_ID, facultyId)
                }
            }
        }
    }

    private val patientId: Int by lazy { arguments?.getInt(ARG_PATIENT_ID) ?: 0 }
    private val facultyIdFromArgs: Int by lazy { arguments?.getInt(ARG_FACULTY_ID) ?: 0 }

    private val facultyId: Int by lazy {
        if (facultyIdFromArgs != 0) facultyIdFromArgs
        else requireContext()
            .getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)
            .getInt("faculty_id", 0)
    }

    // form fields
    private lateinit var etDrugName: TextInputEditText
    private lateinit var etDose: TextInputEditText
    private lateinit var etRoute: TextInputEditText
    private lateinit var etFrequency: TextInputEditText
    private lateinit var etScheduledTime: TextInputEditText
    private lateinit var etAdministeredAt: TextInputEditText
    private lateinit var etStatus: MaterialAutoCompleteTextView
    private lateinit var etGivenBy: TextInputEditText
    private lateinit var etIndication: TextInputEditText
    private lateinit var etOmittedReason: TextInputEditText
    private lateinit var etEffects: TextInputEditText
    private lateinit var etRemarks: TextInputEditText
    private lateinit var cbPrn: MaterialCheckBox
    private lateinit var etPrnReason: TextInputEditText

    // calculator views
    private lateinit var etCalcOrderedDose: TextInputEditText
    private lateinit var etCalcStockStrength: TextInputEditText
    private lateinit var etCalcVolumePerStock: TextInputEditText
    private lateinit var tvResultMl: TextView
    private lateinit var tvResultTabs: TextView
    private lateinit var btnUseResultInDose: MaterialButton
    private lateinit var btnAppendNoteToRemarks: MaterialButton

    // footer buttons
    private lateinit var btnCancelMar: MaterialButton
    private lateinit var btnSaveMar: MaterialButton
    private lateinit var btnCloseMar: ImageButton

    // dropdown options
    private val statusOptions = arrayOf(
        "Given",
        "Held",
        "Missed",
        "Refused",
        "Scheduled"
    )

    private val apiSdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    private val uiSdf = SimpleDateFormat("MMM d, yyyy · hh:mma", Locale.getDefault())

    private var scheduledTimeRaw: String? = null
    private var administeredAtRaw: String? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // bind views with IDs from XML
        etDrugName = view.findViewById(R.id.etDrugName)
        etDose = view.findViewById(R.id.etDose)
        etRoute = view.findViewById(R.id.etRoute)
        etFrequency = view.findViewById(R.id.etFrequency)
        etScheduledTime = view.findViewById(R.id.etScheduledTime)
        etAdministeredAt = view.findViewById(R.id.etAdministeredAt)
        etStatus = view.findViewById(R.id.etStatus)
        etGivenBy = view.findViewById(R.id.etGivenBy)
        etIndication = view.findViewById(R.id.etIndication)
        cbPrn = view.findViewById(R.id.cbPrn)
        etPrnReason = view.findViewById(R.id.etPrnReason)
        etOmittedReason = view.findViewById(R.id.etOmittedReason)
        etEffects = view.findViewById(R.id.etEffects)
        etRemarks = view.findViewById(R.id.etRemarks)

        etCalcOrderedDose = view.findViewById(R.id.etCalcOrderedDose)
        etCalcStockStrength = view.findViewById(R.id.etCalcStockStrength)
        etCalcVolumePerStock = view.findViewById(R.id.etCalcVolumePerStock)
        tvResultMl = view.findViewById(R.id.tvResultMl)
        tvResultTabs = view.findViewById(R.id.tvResultTabs)
        btnUseResultInDose = view.findViewById(R.id.btnUseResultInDose)
        btnAppendNoteToRemarks = view.findViewById(R.id.btnAppendNoteToRemarks)

        btnCancelMar = view.findViewById(R.id.btnCancelMar)
        btnSaveMar = view.findViewById(R.id.btnSaveMar)
        btnCloseMar = view.findViewById(R.id.btnCloseMar)

        // --------------------------
        // Status dropdown hook-up
        // --------------------------
        val statusAdapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_list_item_1,
            statusOptions
        )
        etStatus.setAdapter(statusAdapter)

        // Default to "Given" (or Scheduled — your choice)
        if (etStatus.text.isNullOrBlank()) {
            etStatus.setText("Given", false)
        }

        // Optionally, tweak behaviour based on chosen status
        etStatus.setOnItemClickListener { _, _, position, _ ->
            val value = statusOptions[position]
            when (value) {
                "Scheduled" -> {
                    // if scheduled only, clear given time
                    administeredAtRaw = null
                    etAdministeredAt.text = null
                }
                "Given" -> {
                    // nothing special, but could auto-require administeredAt, etc.
                }
                "Held", "Missed", "Refused" -> {
                    // these usually mean not given; you can clear administeredAt if you want
                    administeredAtRaw = null
                    etAdministeredAt.text = null
                }
            }
        }

        // PRN toggle: enable/disable reason field
        cbPrn.setOnCheckedChangeListener { _, isChecked ->
            etPrnReason.isEnabled = isChecked
            if (!isChecked) {
                etPrnReason.text = null
            }
        }

        // close / cancel just dismiss this modal fragment
        val closeAction: (View) -> Unit = {
            parentFragmentManager.popBackStack()
        }
        btnCancelMar.setOnClickListener(closeAction)
        btnCloseMar.setOnClickListener(closeAction)

        // date-time pickers
        etScheduledTime.setOnClickListener {
            showDateTimePicker { apiStr, uiStr ->
                scheduledTimeRaw = apiStr
                etScheduledTime.setText(uiStr)
            }
        }

        etAdministeredAt.setOnClickListener {
            showDateTimePicker { apiStr, uiStr ->
                administeredAtRaw = apiStr
                etAdministeredAt.setText(uiStr)
            }
        }

        // calculator behaviour
        btnUseResultInDose.setOnClickListener {
            val ordered = etCalcOrderedDose.text?.toString()?.trim()?.toDoubleOrNull()
            val stock = etCalcStockStrength.text?.toString()?.trim()?.toDoubleOrNull()
            val volume = etCalcVolumePerStock.text?.toString()?.trim()?.toDoubleOrNull()

            if (ordered == null || stock == null || stock == 0.0) {
                toast("Enter valid ordered dose and stock strength.")
                return@setOnClickListener
            }

            val tabs = ordered / stock
            val ml = if (volume != null) (ordered / stock) * volume else null

            tvResultTabs.text =
                String.format(Locale.getDefault(), "Result – Tablets: %.2f tabs", tabs)
            tvResultMl.text =
                if (ml != null)
                    String.format(Locale.getDefault(), "Result – Liquid draw: %.2f mL", ml)
                else
                    "Result – Liquid draw: — mL"

            // put main result into Dose field for quick use
            etDose.setText(
                if (ml != null)
                    String.format(Locale.getDefault(), "%.2f mL (≈ %.2f tabs)", ml, tabs)
                else
                    String.format(Locale.getDefault(), "%.2f tabs", tabs)
            )
        }

        btnAppendNoteToRemarks.setOnClickListener {
            val tabsText = tvResultTabs.text?.toString()?.trim().orEmpty()
            val mlText = tvResultMl.text?.toString()?.trim().orEmpty()
            if (!tabsText.contains("tabs") && !mlText.contains("mL")) {
                toast("Compute dose first.")
                return@setOnClickListener
            }
            val existing = etRemarks.text?.toString()?.trim().orEmpty()
            val note = "Dose calculation: $mlText | $tabsText"
            etRemarks.setText(
                if (existing.isBlank()) note else existing + "\n" + note
            )
        }

        btnSaveMar.setOnClickListener {
            attemptSubmit()
        }

        if (patientId == 0 || facultyId == 0) {
            toast("Missing patient or faculty id for MAR.")
            btnSaveMar.isEnabled = false
        }
    }

    /* -------- date & time picker helper -------- */

    private fun showDateTimePicker(onResult: (apiStr: String, uiStr: String) -> Unit) {
        val cal = Calendar.getInstance()

        val dp = DatePickerDialog(
            requireContext(),
            { _, year, month, dayOfMonth ->
                cal.set(Calendar.YEAR, year)
                cal.set(Calendar.MONTH, month)
                cal.set(Calendar.DAY_OF_MONTH, dayOfMonth)

                val tp = TimePickerDialog(
                    requireContext(),
                    { _, hourOfDay, minute ->
                        cal.set(Calendar.HOUR_OF_DAY, hourOfDay)
                        cal.set(Calendar.MINUTE, minute)
                        cal.set(Calendar.SECOND, 0)

                        val apiStr = apiSdf.format(cal.time)
                        val uiStr = uiSdf.format(cal.time)
                        onResult(apiStr, uiStr)
                    },
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE),
                    false
                )
                tp.show()
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        )
        dp.show()
    }

    /* -------- validation + submit -------- */

    private fun attemptSubmit() {
        val drugName = etDrugName.text?.toString()?.trim().orEmpty()
        if (drugName.isEmpty()) {
            etDrugName.error = "Required"
            etDrugName.requestFocus()
            return
        }

        if (patientId == 0 || facultyId == 0) {
            toast("Missing IDs – cannot save MAR.")
            return
        }

        val dose = etDose.text?.toString()?.trim().nullIfBlank()
        val route = etRoute.text?.toString()?.trim().nullIfBlank()
        val freq = etFrequency.text?.toString()?.trim().nullIfBlank()
        val givenBy = etGivenBy.text?.toString()?.trim().nullIfBlank()
        val indication = etIndication.text?.toString()?.trim().nullIfBlank()
        var remarksBase = etRemarks.text?.toString()?.trim().orEmpty()

        val isPrn = cbPrn.isChecked
        val prnText = etPrnReason.text?.toString()?.trim().orEmpty()
        val omitted = etOmittedReason.text?.toString()?.trim().orEmpty()
        val effects = etEffects.text?.toString()?.trim().orEmpty()

        val extraChunks = mutableListOf<String>()
        if (isPrn) extraChunks += "PRN: Yes" + if (prnText.isNotBlank()) " – $prnText" else ""
        if (omitted.isNotBlank()) extraChunks += "Omitted reason: $omitted"
        if (effects.isNotBlank()) extraChunks += "Effects/Response: $effects"

        if (extraChunks.isNotEmpty()) {
            val extra = extraChunks.joinToString(" | ")
            remarksBase = if (remarksBase.isBlank()) extra else "$remarksBase\n\n$extra"
        }

        val scheduled = scheduledTimeRaw
        val administered = administeredAtRaw

        // derive effective status if user left it blank
        var status = etStatus.text?.toString()?.trim().nullIfBlank()
        if (status == null) {
            status = when {
                !administered.isNullOrBlank() -> "Given"
                !scheduled.isNullOrBlank() -> "Scheduled"
                else -> null
            }
        }

        setLoading(true)

        viewLifecycleOwner.lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) {
                try {
                    MarNet.api.createMar(
                        facultyId = facultyId,
                        patientId = patientId,
                        drugName = drugName,
                        dose = dose,
                        route = route,
                        frequency = freq,
                        scheduledTime = scheduled,
                        administeredAt = administered,
                        status = status,
                        givenBy = givenBy,
                        indication = indication,
                        remarks = remarksBase.nullIfBlank()
                    )
                } catch (e: Exception) {
                    e.printStackTrace()
                    null
                }
            }

            setLoading(false)

            if (res == null) {
                toast("Network error while saving MAR.")
                return@launch
            }

            if (!res.status.equals("success", ignoreCase = true)) {
                toast(res.message.ifBlank { "Unable to save MAR record." })
                return@launch
            }

            toast("Medication record saved.")
            parentFragmentManager.popBackStack()
        }
    }

    private fun setLoading(loading: Boolean) {
        btnSaveMar.isEnabled = !loading
        btnCancelMar.isEnabled = !loading
        btnCloseMar.isEnabled = !loading
    }

    /* -------- helpers -------- */

    private fun String?.nullIfBlank(): String? =
        if (this == null || this.isBlank()) null else this.trim()

    private fun toast(msg: String) =
        Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
}
