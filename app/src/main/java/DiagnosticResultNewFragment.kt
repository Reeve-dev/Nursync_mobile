// DiagnosticResultNewFragment.kt
@file:Suppress("SetTextI18n")

package com.example.nursync.chartings

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.view.View
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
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

// ---------------------------------------------------------------------
// Retrofit payloads / API
// ---------------------------------------------------------------------


data class DiagnosticApiResponse<T>(
    val status: String,
    val message: String?,
    val data: T?
)

interface DiagnosticResultsApi {
    @FormUrlEncoded
    @POST("api/v1/chartings/diagnostic_results.php")
    suspend fun createDiagnosticResult(
        @Field("action") action: String = "create",
        @Field("patient_id") patientId: Int,
        @Field("faculty_id") facultyId: Int,
        @Field("result_type") resultType: String,
        @Field("result_title") resultTitle: String,
        @Field("result_date") resultDate: String,
        @Field("significant_findings") significantFindings: String,
        @Field("critical_values") criticalValues: String,
        @Field("interpretation_notes") interpretationNotes: String,
        @Field("actions_taken") actionsTaken: String,
        @Field("attachment_path") attachmentPath: String
    ): DiagnosticApiResponse<DiagnosticResult>
}

// ---------------------------------------------------------------------
// Fragment
// ---------------------------------------------------------------------

class DiagnosticResultNewFragment : Fragment(R.layout.fragment_diagnostic_result_new) {

    companion object {
        private const val ARG_PATIENT_ID = "arg_patient_id"
        private const val ARG_FACULTY_ID = "arg_faculty_id"

        fun newInstance(patientId: Int, facultyId: Int): DiagnosticResultNewFragment {
            val f = DiagnosticResultNewFragment()
            f.arguments = Bundle().apply {
                putInt(ARG_PATIENT_ID, patientId)
                putInt(ARG_FACULTY_ID, facultyId)
            }
            return f
        }
    }

    private val patientId: Int by lazy {
        requireArguments().getInt(ARG_PATIENT_ID, 0)
    }

    private val facultyId: Int by lazy {
        requireArguments().getInt(ARG_FACULTY_ID, 0)
    }

    private lateinit var api: DiagnosticResultsApi

    // Views
    private lateinit var layoutResultDateTime: TextInputLayout
    private lateinit var inputResultDateTime: TextInputEditText
    private lateinit var layoutResultType: TextInputLayout
    private lateinit var inputResultType: TextInputEditText
    private lateinit var layoutResultTitle: TextInputLayout
    private lateinit var inputResultTitle: TextInputEditText
    private lateinit var layoutSignificantFindings: TextInputLayout
    private lateinit var inputSignificantFindings: TextInputEditText
    private lateinit var layoutCriticalValues: TextInputLayout
    private lateinit var inputCriticalValues: TextInputEditText
    private lateinit var layoutInterpretation: TextInputLayout
    private lateinit var inputInterpretation: TextInputEditText
    private lateinit var layoutActionsTaken: TextInputLayout
    private lateinit var inputActionsTaken: TextInputEditText
    private lateinit var layoutAttachmentPath: TextInputLayout
    private lateinit var inputAttachmentPath: TextInputEditText
    private lateinit var btnCancel: MaterialButton
    private lateinit var btnSave: MaterialButton
    private lateinit var btnClose: ImageButton

    // Date/time formats
    private val displayFormat = SimpleDateFormat("MM/dd/yyyy hh:mm a", Locale.getDefault())
    private val apiFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    private var apiResultDateTime: String? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Init Retrofit
        api = buildRetrofit().create(DiagnosticResultsApi::class.java)

        // Bind views
        layoutResultDateTime = view.findViewById(R.id.layoutResultDateTime)
        inputResultDateTime = view.findViewById(R.id.inputResultDateTime)
        layoutResultType = view.findViewById(R.id.layoutResultType)
        inputResultType = view.findViewById(R.id.inputResultType)
        layoutResultTitle = view.findViewById(R.id.layoutResultTitle)
        inputResultTitle = view.findViewById(R.id.inputResultTitle)
        layoutSignificantFindings = view.findViewById(R.id.layoutSignificantFindings)
        inputSignificantFindings = view.findViewById(R.id.inputSignificantFindings)
        layoutCriticalValues = view.findViewById(R.id.layoutCriticalValues)
        inputCriticalValues = view.findViewById(R.id.inputCriticalValues)
        layoutInterpretation = view.findViewById(R.id.layoutInterpretation)
        inputInterpretation = view.findViewById(R.id.inputInterpretation)
        layoutActionsTaken = view.findViewById(R.id.layoutActionsTaken)
        inputActionsTaken = view.findViewById(R.id.inputActionsTaken)
        layoutAttachmentPath = view.findViewById(R.id.layoutAttachmentPath)
        inputAttachmentPath = view.findViewById(R.id.inputAttachmentPath)
        btnCancel = view.findViewById(R.id.btnCancel)
        btnSave = view.findViewById(R.id.btnSave)
        btnClose = view.findViewById(R.id.btnClose)

        // Title can be dynamic if you want (e.g., include patient name)
        view.findViewById<TextView>(R.id.txtTitle)?.text = "New Diagnostic Result"

        // Close handlers
        btnClose.setOnClickListener { dismissSelf() }
        btnCancel.setOnClickListener { dismissSelf() }

        // Date-time picker
        val dateClickListener = View.OnClickListener { showDateTimePicker() }
        layoutResultDateTime.setOnClickListener(dateClickListener)
        inputResultDateTime.setOnClickListener(dateClickListener)

        // Save
        btnSave.setOnClickListener {
            submitForm()
        }
    }

    // -----------------------------------------------------------------
    // Retrofit builder
    // -----------------------------------------------------------------

    private fun buildRetrofit(): Retrofit {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }

        val headerInterceptor = Interceptor { chain ->
            val original = chain.request()
            val builder = original.newBuilder()
                .header("X-Requested-With", "XMLHttpRequest")
            // TODO: Add auth cookies/headers here if your backend needs them
            chain.proceed(builder.build())
        }

        val client = OkHttpClient.Builder()
            .addInterceptor(logging)
            .addInterceptor(headerInterceptor)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()

        // Assume you have api_base_url in strings.xml (ending with /)
        val baseUrl = getString(R.string.api_base_url)

        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    // -----------------------------------------------------------------
    // Date & Time picker
    // -----------------------------------------------------------------

    private fun showDateTimePicker() {
        val cal = Calendar.getInstance()

        val dateListener = DatePickerDialog.OnDateSetListener { _, year, month, dayOfMonth ->
            cal.set(Calendar.YEAR, year)
            cal.set(Calendar.MONTH, month)
            cal.set(Calendar.DAY_OF_MONTH, dayOfMonth)

            val timeListener = TimePickerDialog.OnTimeSetListener { _, hourOfDay, minute ->
                cal.set(Calendar.HOUR_OF_DAY, hourOfDay)
                cal.set(Calendar.MINUTE, minute)
                cal.set(Calendar.SECOND, 0)

                apiResultDateTime = apiFormat.format(cal.time)
                inputResultDateTime.setText(displayFormat.format(cal.time))
                layoutResultDateTime.error = null
            }

            TimePickerDialog(
                requireContext(),
                timeListener,
                cal.get(Calendar.HOUR_OF_DAY),
                cal.get(Calendar.MINUTE),
                false
            ).show()
        }

        DatePickerDialog(
            requireContext(),
            dateListener,
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    // -----------------------------------------------------------------
    // Form + submit
    // -----------------------------------------------------------------

    private fun submitForm() {
        // Clear previous errors
        layoutResultDateTime.error = null
        layoutResultType.error = null
        layoutResultTitle.error = null

        val resultType = inputResultType.text?.toString()?.trim().orEmpty()
        val resultTitle = inputResultTitle.text?.toString()?.trim().orEmpty()
        val significantFindings = inputSignificantFindings.text?.toString()?.trim().orEmpty()
        val criticalValues = inputCriticalValues.text?.toString()?.trim().orEmpty()
        val interpretation = inputInterpretation.text?.toString()?.trim().orEmpty()
        val actionsTaken = inputActionsTaken.text?.toString()?.trim().orEmpty()
        val attachmentPath = inputAttachmentPath.text?.toString()?.trim().orEmpty()

        var hasError = false

        if (apiResultDateTime.isNullOrEmpty()) {
            layoutResultDateTime.error = "Required"
            hasError = true
        }
        if (resultType.isEmpty()) {
            layoutResultType.error = "Required"
            hasError = true
        }
        if (resultTitle.isEmpty()) {
            layoutResultTitle.error = "Required"
            hasError = true
        }
        if (patientId <= 0 || facultyId <= 0) {
            Toast.makeText(
                requireContext(),
                "Missing patient or faculty information.",
                Toast.LENGTH_LONG
            ).show()
            hasError = true
        }

        if (hasError) return

        btnSave.isEnabled = false
        btnCancel.isEnabled = false

        lifecycleScope.launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    api.createDiagnosticResult(
                        patientId = patientId,
                        facultyId = facultyId,
                        resultType = resultType,
                        resultTitle = resultTitle,
                        resultDate = apiResultDateTime ?: "",
                        significantFindings = significantFindings,
                        criticalValues = criticalValues,
                        interpretationNotes = interpretation,
                        actionsTaken = actionsTaken,
                        attachmentPath = attachmentPath
                    )
                }

                if (response.status == "success") {
                    Toast.makeText(
                        requireContext(),
                        "Diagnostic result saved.",
                        Toast.LENGTH_SHORT
                    ).show()
                    dismissSelf()
                } else {
                    val msg = response.message ?: "Unable to save diagnostic result."
                    Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                Toast.makeText(
                    requireContext(),
                    "Network error: ${e.localizedMessage}",
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                btnSave.isEnabled = true
                btnCancel.isEnabled = true
            }
        }
    }

    private fun dismissSelf() {
        parentFragmentManager.popBackStack()
    }
}
