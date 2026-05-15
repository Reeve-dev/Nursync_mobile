// NewVitalSignsFragment.kt
package com.example.nursync.chartings

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Toast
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
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.pow
import kotlin.math.sqrt

/* -------------------------------------------------------------------
 * Retrofit payload / API
 * ------------------------------------------------------------------*/

data class ApiSingleResponse<T>(
    val status: String,
    val message: String,
    val data: T?
)

interface VitalsApi {
    @FormUrlEncoded
    @POST("v1/chartings/vitals.php")
    suspend fun createVital(
        @Field("action") action: String = "create",
        @Field("faculty_id") facultyId: Int,
        @Field("patient_id") patientId: Int,
        @Field("taken_at") takenAt: String,       // yyyy-MM-dd HH:mm:ss
        @Field("temp_c") tempC: String?,
        @Field("heart_rate_bpm") heartRate: String?,
        @Field("resp_rate_cpm") respRate: String?,
        @Field("bp_systolic") bpSys: String?,
        @Field("bp_diastolic") bpDia: String?,
        @Field("spo2_pct") spo2: String?,
        @Field("pain_score") painScore: String?,
        @Field("height_cm") heightCm: String?,
        @Field("weight_kg") weightKg: String?,
        @Field("bmi") bmi: String?,
        @Field("bsa_m2") bsa: String?,
        @Field("bmi_category") bmiCategory: String?,
        @Field("position") position: String?,
        @Field("remarks") remarks: String?
    ): ApiSingleResponse<Map<String, Int>>
}

private object NetVitals {
    private const val BASE = "https://nursync.online/api/"

    private val log = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
    }

    private val authInterceptor = Interceptor { chain ->
        val req = chain.request().newBuilder().build()
        chain.proceed(req)
    }

    private val client = OkHttpClient.Builder()
        .addInterceptor(log)
        .addInterceptor(authInterceptor)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    val api: VitalsApi = Retrofit.Builder()
        .baseUrl(BASE)
        .client(client)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(VitalsApi::class.java)
}

/* -------------------------------------------------------------------
 * Fragment
 * ------------------------------------------------------------------*/

class NewVitalSignsFragment : Fragment(R.layout.fragment_vital_signs_new) {

    companion object {
        private const val ARG_FACULTY = "faculty_id"
        private const val ARG_PATIENT = "patient_id"

        fun newInstance(facultyId: Int, patientId: Int): NewVitalSignsFragment =
            NewVitalSignsFragment().apply {
                arguments = Bundle().apply {
                    putInt(ARG_FACULTY, facultyId)
                    putInt(ARG_PATIENT, patientId)
                }
            }
    }

    /** faculty_id: from args or SharedPreferences fallback */
    private val facultyId: Int by lazy {
        arguments?.getInt(ARG_FACULTY)
            ?: requireContext()
                .getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)
                .getInt("faculty_id", 0)
    }

    /** patient_id is required (from selected patient card) */
    private val patientId: Int by lazy {
        arguments?.getInt(ARG_PATIENT) ?: 0
    }

    // --- Views ---
    private lateinit var etTakenAt: TextInputEditText
    private lateinit var etRemarks: TextInputEditText

    private lateinit var etTemp: TextInputEditText
    private lateinit var etHr: TextInputEditText
    private lateinit var etRr: TextInputEditText
    private lateinit var etSpo2: TextInputEditText
    private lateinit var etBpSys: TextInputEditText
    private lateinit var etBpDia: TextInputEditText
    private lateinit var etPain: TextInputEditText

    private lateinit var etWeight: TextInputEditText
    private lateinit var etHeight: TextInputEditText
    private lateinit var etBmi: TextInputEditText
    private lateinit var etBmiCategory: TextInputEditText
    private lateinit var etBsa: TextInputEditText

    // Calculator fields
    private lateinit var calcWeight: TextInputEditText
    private lateinit var calcHeight: TextInputEditText
    private lateinit var tvCalcBmi: android.widget.TextView
    private lateinit var tvCalcBsa: android.widget.TextView
    private lateinit var btnApplyBmiBsa: MaterialButton

    private lateinit var btnSave: MaterialButton
    private lateinit var btnCancel: MaterialButton
    private lateinit var progress: ProgressBar

    private val sdfApi = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    private val sdfUi = SimpleDateFormat("MM/dd/yyyy  hh:mm a", Locale.getDefault())

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Bind
        etTakenAt = view.findViewById(R.id.etTakenAt)
        etRemarks = view.findViewById(R.id.etRemarks)

        etTemp = view.findViewById(R.id.etTemp)
        etHr = view.findViewById(R.id.etHr)
        etRr = view.findViewById(R.id.etRr)
        etSpo2 = view.findViewById(R.id.etSpo2)
        etBpSys = view.findViewById(R.id.etBpSys)
        etBpDia = view.findViewById(R.id.etBpDia)
        etPain = view.findViewById(R.id.etPain)

        etWeight = view.findViewById(R.id.etWeight)
        etHeight = view.findViewById(R.id.etHeight)
        etBmi = view.findViewById(R.id.etBmi)
        etBmiCategory = view.findViewById(R.id.etBmiCategory)
        etBsa = view.findViewById(R.id.etBsa)

        calcWeight = view.findViewById(R.id.calcWeight)
        calcHeight = view.findViewById(R.id.calcHeight)
        tvCalcBmi = view.findViewById(R.id.calcBmi)
        tvCalcBsa = view.findViewById(R.id.calcBsa)
        btnApplyBmiBsa = view.findViewById(R.id.btnApplyBmiBsa)

        btnSave = view.findViewById(R.id.btnSave)
        btnCancel = view.findViewById(R.id.btnCancel)

        // Add a small progress indicator beside footer buttons
        val footerRow: LinearLayout = view.findViewById(R.id.footerRow) ?: run {
            // In case you didn't name it footerRow, fall back to parent of btnSave
            btnSave.parent as LinearLayout
        }
        progress = ProgressBar(requireContext()).apply {
            isIndeterminate = true
            visibility = View.GONE
        }
        footerRow.addView(progress, 0)

        // Default datetime
        val now = Date()
        etTakenAt.setText(sdfUi.format(now))
        etTakenAt.tag = now
        etTakenAt.isFocusable = false
        etTakenAt.isClickable = true

        etTakenAt.setOnClickListener { pickDateTime() }

        btnCancel.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        btnSave.setOnClickListener { submit() }

        btnApplyBmiBsa.setOnClickListener { applyCalculatorToFields() }
    }

    /* -------------------------------------------------------------
     * Date/time picker
     * ------------------------------------------------------------ */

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
                        etTakenAt.setText(sdfUi.format(dt))
                        etTakenAt.tag = dt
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

    /* -------------------------------------------------------------
     * Helpers: BMI/BSA
     * ------------------------------------------------------------ */

    private fun calcBmiValue(weightKg: Double, heightCm: Double): Double {
        val hM = heightCm / 100.0
        if (hM <= 0) return 0.0
        return weightKg / hM.pow(2.0)
    }

    private fun calcBsaValue(weightKg: Double, heightCm: Double): Double {
        if (weightKg <= 0 || heightCm <= 0) return 0.0
        return sqrt((heightCm * weightKg) / 3600.0)
    }

    private fun classifyBmi(bmi: Double): String {
        if (bmi <= 0.0) return ""
        return when {
            bmi < 18.5 -> "Underweight"
            bmi < 25.0 -> "Normal"
            bmi < 30.0 -> "Overweight"
            bmi < 35.0 -> "Obese I"
            bmi < 40.0 -> "Obese II"
            else -> "Obese III"
        }
    }

    private fun applyCalculatorToFields() {
        val w = calcWeight.text?.toString()?.trim()?.toDoubleOrNull()
        val h = calcHeight.text?.toString()?.trim()?.toDoubleOrNull()

        if (w == null || h == null || w <= 0 || h <= 0) {
            toast("Enter valid weight and height for BMI/BSA.")
            return
        }

        val bmiVal = calcBmiValue(w, h)
        val bsaVal = calcBsaValue(w, h)
        val bmiCat = classifyBmi(bmiVal)

        val bmiStr = String.format(Locale.US, "%.1f", bmiVal)
        val bsaStr = String.format(Locale.US, "%.2f", bsaVal)

        tvCalcBmi.text = "BMI: $bmiStr"
        tvCalcBsa.text = "BSA: $bsaStr"

        // Push to main fields
        etWeight.setText(String.format(Locale.US, "%.1f", w))
        etHeight.setText(String.format(Locale.US, "%.1f", h))
        etBmi.setText(bmiStr)
        etBsa.setText(bsaStr)
        etBmiCategory.setText(bmiCat)
    }

    /* -------------------------------------------------------------
     * Submit
     * ------------------------------------------------------------ */

    private fun submit() {
        if (patientId <= 0 || facultyId <= 0) {
            toast("Missing patient or faculty ID.")
            return
        }

        val takenDate = (etTakenAt.tag as? Date) ?: Date()

        // Raw inputs
        val tempStr = etTemp.text?.toString()?.trim().takeIf { !it.isNullOrEmpty() }
        val hrStr = etHr.text?.toString()?.trim().takeIf { !it.isNullOrEmpty() }
        val rrStr = etRr.text?.toString()?.trim().takeIf { !it.isNullOrEmpty() }
        val spo2Str = etSpo2.text?.toString()?.trim().takeIf { !it.isNullOrEmpty() }
        val bpSysStr = etBpSys.text?.toString()?.trim().takeIf { !it.isNullOrEmpty() }
        val bpDiaStr = etBpDia.text?.toString()?.trim().takeIf { !it.isNullOrEmpty() }
        val painStr = etPain.text?.toString()?.trim().takeIf { !it.isNullOrEmpty() }

        val weightStr = etWeight.text?.toString()?.trim().takeIf { !it.isNullOrEmpty() }
        val heightStr = etHeight.text?.toString()?.trim().takeIf { !it.isNullOrEmpty() }

        var bmiStr = etBmi.text?.toString()?.trim().takeIf { !it.isNullOrEmpty() }
        var bsaStr = etBsa.text?.toString()?.trim().takeIf { !it.isNullOrEmpty() }
        var bmiCatStr = etBmiCategory.text?.toString()?.trim().takeIf { !it.isNullOrEmpty() }

        val remarksStr = etRemarks.text?.toString()?.trim().takeIf { !it.isNullOrEmpty() }

        // Recalculate BMI/BSA if we have height & weight
        val w = weightStr?.toDoubleOrNull()
        val h = heightStr?.toDoubleOrNull()
        if (w != null && h != null && w > 0 && h > 0) {
            val bmiVal = calcBmiValue(w, h)
            val bsaVal = calcBsaValue(w, h)
            val bmiCat = classifyBmi(bmiVal)

            bmiStr = String.format(Locale.US, "%.1f", bmiVal)
            bsaStr = String.format(Locale.US, "%.2f", bsaVal)
            bmiCatStr = bmiCat

            // Update UI so user sees what will be saved
            etBmi.setText(bmiStr)
            etBsa.setText(bsaStr)
            etBmiCategory.setText(bmiCatStr)
        }

        setLoading(true)

        viewLifecycleOwner.lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) {
                try {
                    NetVitals.api.createVital(
                        facultyId = facultyId,
                        patientId = patientId,
                        takenAt = sdfApi.format(takenDate),
                        tempC = tempStr,
                        heartRate = hrStr,
                        respRate = rrStr,
                        bpSys = bpSysStr,
                        bpDia = bpDiaStr,
                        spo2 = spo2Str,
                        painScore = painStr,
                        heightCm = heightStr,
                        weightKg = weightStr,
                        bmi = bmiStr,
                        bsa = bsaStr,
                        bmiCategory = bmiCatStr,
                        position = null,       // you can add a field later if needed
                        remarks = remarksStr
                    )
                } catch (e: Exception) {
                    e.printStackTrace()
                    null
                }
            }

            setLoading(false)

            when {
                res == null -> toast("Network error while saving vitals.")
                res.status != "success" -> toast(res.message.ifEmpty { "Save failed" })
                else -> {
                    val newId = res.data?.get("id") ?: 0
                    toast("Vital signs saved (#$newId)")
                    requireActivity().onBackPressedDispatcher.onBackPressed()
                }
            }
        }
    }

    private fun setLoading(loading: Boolean) {
        progress.visibility = if (loading) View.VISIBLE else View.GONE
        btnSave.isEnabled = !loading
        btnCancel.isEnabled = !loading
    }

    private fun toast(msg: String) =
        Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
}
