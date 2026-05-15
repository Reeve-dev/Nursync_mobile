// ShiftHandoverNewFragment.kt
package com.example.nursync.chartings

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.nursync.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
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

/* ---------------- Retrofit payloads / API ---------------- */

data class ShiftHandoverResponse(
    val status: String,
    val message: String? = null,
    val id: Long? = null,
    val errors: List<String>? = null
)

interface ShiftHandoverApi {
    @FormUrlEncoded
    @POST("shift_handover.php")
    suspend fun createShiftHandover(
        @Field("action") action: String = "create",
        @Field("patient_id") patientId: Int,
        @Field("faculty_id") facultyId: Int,
        @Field("handed_over_at") handedOverAt: String,
        @Field("shift") shift: String,
        @Field("from_nurse") fromNurse: String?,
        @Field("to_nurse") toNurse: String?,
        @Field("summary") summary: String?,
        @Field("pending_orders") pendingOrders: String?,
        @Field("tasks") tasks: String?,
        @Field("safety_risks") safetyRisks: String?,
        @Field("code_status") codeStatus: String?,
        @Field("remarks") remarks: String?
    ): ShiftHandoverResponse
}

/* ---------------- Fragment ---------------- */

class ShiftHandoverNewFragment : Fragment() {

    companion object {
        private const val ARG_PATIENT_ID = "arg_patient_id"
        private const val ARG_FACULTY_ID = "arg_faculty_id"

        // TODO: adjust to your actual base URL (must end with /api/v1/chartings/)
        private const val BASE_URL = "https://nursync.online/api/v1/chartings/"

        fun newInstance(patientId: Int, facultyId: Int): ShiftHandoverNewFragment {
            val f = ShiftHandoverNewFragment()
            f.arguments = Bundle().apply {
                putInt(ARG_PATIENT_ID, patientId)
                putInt(ARG_FACULTY_ID, facultyId)
            }
            return f
        }
    }

    private val patientId: Int by lazy { requireArguments().getInt(ARG_PATIENT_ID) }
    private val facultyId: Int by lazy { requireArguments().getInt(ARG_FACULTY_ID) }

    // API
    private val api: ShiftHandoverApi by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }
        val client = OkHttpClient.Builder()
            .addInterceptor(logging)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()

        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ShiftHandoverApi::class.java)
    }

    // Date/time
    private var handedOverAtApi: String? = null   // yyyy-MM-dd HH:mm:ss

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_shift_handover_new, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Header

        val btnCancel: MaterialButton = view.findViewById(R.id.btnCancel)
        val btnSave: MaterialButton = view.findViewById(R.id.btnSave)

        // Main inputs
        val layoutHandoverTime: TextInputLayout = view.findViewById(R.id.layoutHandoverTime)
        val inputHandoverTime: TextInputEditText = view.findViewById(R.id.inputHandoverTime)
        val inputShift: MaterialAutoCompleteTextView = view.findViewById(R.id.inputShift)
        val inputFromNurse: TextInputEditText = view.findViewById(R.id.inputFromNurse)
        val inputToNurse: TextInputEditText = view.findViewById(R.id.inputToNurse)
        val inputSummary: TextInputEditText = view.findViewById(R.id.inputSummary)
        val inputPendingOrders: TextInputEditText = view.findViewById(R.id.inputPendingOrders)

        // Helper chips
        val chipSbarTemplate: Chip = view.findViewById(R.id.chipSbarTemplate)
        val chipSummaryVitalsPain: Chip = view.findViewById(R.id.chipSummaryVitalsPain)
        val chipSummaryIoBalance: Chip = view.findViewById(R.id.chipSummaryIoBalance)
        val chipSummaryMedsGivenDue: Chip = view.findViewById(R.id.chipSummaryMedsGivenDue)
        val chipSummaryIvRunning: Chip = view.findViewById(R.id.chipSummaryIvRunning)
        val chipSummaryRisksPrecautions: Chip = view.findViewById(R.id.chipSummaryRisksPrecautions)
        val chipTasksLabsDiagnostics: Chip = view.findViewById(R.id.chipTasksLabsDiagnostics)
        val chipTasksMedsIv: Chip = view.findViewById(R.id.chipTasksMedsIv)
        val chipTasksNursingTeaching: Chip = view.findViewById(R.id.chipTasksNursingTeaching)

        // Close / cancel
        val closeAction: (View) -> Unit = {
            parentFragmentManager.popBackStack()
        }

        btnCancel.setOnClickListener(closeAction)

        /* -------- Shift dropdown -------- */
        val shifts = listOf("AM", "PM", "NOC")
        inputShift.setAdapter(
            ArrayAdapter(
                requireContext(),
                android.R.layout.simple_list_item_1,
                shifts
            )
        )
        if (inputShift.text.isNullOrBlank()) {
            inputShift.setText("AM", false)
        }

        /* -------- Date + time picker for handover time -------- */
        val timeClickListener = View.OnClickListener {
            showDateTimePicker { displayText, apiText ->
                inputHandoverTime.setText(displayText)
                handedOverAtApi = apiText
                layoutHandoverTime.error = null
            }
        }
        layoutHandoverTime.setEndIconOnClickListener(timeClickListener)
        inputHandoverTime.setOnClickListener(timeClickListener)

        /* -------- Helper chips behavior -------- */

        // Summary helpers insert into Summary box
        chipSbarTemplate.setOnClickListener {
            val template = "S: \nB: \nA: \nR: "
            appendOrReplace(inputSummary, template, newlineBefore = inputSummary.text?.isNotBlank() == true)
        }
        chipSummaryVitalsPain.setOnClickListener {
            appendOrReplace(inputSummary, "Vitals stable, pain score __/10.", true)
        }
        chipSummaryIoBalance.setOnClickListener {
            appendOrReplace(inputSummary, "I&O balance: net __ mL over last 24h.", true)
        }
        chipSummaryMedsGivenDue.setOnClickListener {
            appendOrReplace(inputSummary, "Key meds given/on-going; next due doses highlighted.", true)
        }
        chipSummaryIvRunning.setOnClickListener {
            appendOrReplace(inputSummary, "IV infusions running: __ at __ mL/hr.", true)
        }
        chipSummaryRisksPrecautions.setOnClickListener {
            appendOrReplace(inputSummary, "Risks/precautions: fall risk, aspiration risk, etc.", true)
        }

        // Pending tasks helpers insert into Pending Orders/Tasks
        chipTasksLabsDiagnostics.setOnClickListener {
            appendOrReplace(inputPendingOrders, "Pending labs/diagnostics: __.", true)
        }
        chipTasksMedsIv.setOnClickListener {
            appendOrReplace(inputPendingOrders, "Pending meds & IV tasks: __.", true)
        }
        chipTasksNursingTeaching.setOnClickListener {
            appendOrReplace(inputPendingOrders, "Pending nursing/teaching tasks: __.", true)
        }

        /* -------- Save button -------- */
        btnSave.setOnClickListener {
            val shift = inputShift.text?.toString()?.trim().orEmpty()
            val fromNurse = inputFromNurse.text?.toString()?.trim().orEmpty()
            val toNurse = inputToNurse.text?.toString()?.trim().orEmpty()
            val summary = inputSummary.text?.toString()?.trim().orEmpty()
            val pendingOrders = inputPendingOrders.text?.toString()?.trim().orEmpty()

            val errors = mutableListOf<String>()

            if (handedOverAtApi.isNullOrBlank()) {
                errors.add("Please pick handover time.")
                layoutHandoverTime.error = "Required"
            }

            if (shift.isBlank()) {
                errors.add("Shift is required.")
            }

            if (errors.isNotEmpty()) {
                Toast.makeText(requireContext(), errors.joinToString("\n"), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // Disable buttons while saving
            setButtonsEnabled(btnSave, btnCancel, false)

            lifecycleScope.launch {
                val result = try {
                    withContext(Dispatchers.IO) {
                        api.createShiftHandover(
                            patientId = patientId,
                            facultyId = facultyId,
                            handedOverAt = handedOverAtApi!!,
                            shift = shift,
                            fromNurse = fromNurse.ifBlank { null },
                            toNurse = toNurse.ifBlank { null },
                            summary = summary.ifBlank { null },
                            pendingOrders = pendingOrders.ifBlank { null },
                            tasks = null,
                            safetyRisks = null,
                            codeStatus = null,
                            remarks = null
                        )
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    null
                }

                setButtonsEnabled(btnSave, btnCancel, true)

                if (result == null) {
                    Toast.makeText(
                        requireContext(),
                        "Failed to save handover. Please check your connection.",
                        Toast.LENGTH_LONG
                    ).show()
                    return@launch
                }

                if (result.status == "success") {
                    Toast.makeText(
                        requireContext(),
                        result.message ?: "Shift handover saved.",
                        Toast.LENGTH_SHORT
                    ).show()

                    // Close modal and let parent refresh list
                    parentFragmentManager.popBackStack()
                } else {
                    val msg = buildString {
                        append(result.message ?: "Unable to save handover.")
                        if (!result.errors.isNullOrEmpty()) {
                            append("\n")
                            append(result.errors.joinToString("\n"))
                        }
                    }
                    Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    /* ---------------- Helpers ---------------- */

    private fun setButtonsEnabled(save: MaterialButton, cancel: MaterialButton, enabled: Boolean) {
        save.isEnabled = enabled
        cancel.isEnabled = enabled
        save.alpha = if (enabled) 1f else 0.6f
        cancel.alpha = if (enabled) 1f else 0.6f
    }

    private fun showDateTimePicker(onPicked: (display: String, api: String) -> Unit) {
        val calendar = Calendar.getInstance()

        val dateListener =
            DatePickerDialog.OnDateSetListener { _, year, month, dayOfMonth ->
                calendar.set(Calendar.YEAR, year)
                calendar.set(Calendar.MONTH, month)
                calendar.set(Calendar.DAY_OF_MONTH, dayOfMonth)

                val timeListener =
                    TimePickerDialog.OnTimeSetListener { _, hourOfDay, minute ->
                        calendar.set(Calendar.HOUR_OF_DAY, hourOfDay)
                        calendar.set(Calendar.MINUTE, minute)
                        calendar.set(Calendar.SECOND, 0)

                        val displayFmt =
                            SimpleDateFormat("MM/dd/yyyy hh:mm a", Locale.getDefault())
                        val apiFmt =
                            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())

                        onPicked(displayFmt.format(calendar.time), apiFmt.format(calendar.time))
                    }

                TimePickerDialog(
                    requireContext(),
                    timeListener,
                    calendar.get(Calendar.HOUR_OF_DAY),
                    calendar.get(Calendar.MINUTE),
                    false
                ).show()
            }

        DatePickerDialog(
            requireContext(),
            dateListener,
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun appendOrReplace(
        target: TextInputEditText,
        textToInsert: String,
        newlineBefore: Boolean
    ) {
        val current = target.text?.toString().orEmpty()
        val newText = if (current.isBlank()) {
            textToInsert
        } else {
            if (newlineBefore) "$current\n$textToInsert" else "$current$textToInsert"
        }
        target.setText(newText)
        target.setSelection(newText.length)
    }
}
