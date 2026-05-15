package com.example.nursync.chartings

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.ImageButton
import android.widget.Toast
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
import org.json.JSONObject
import java.io.BufferedWriter
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class AllergiesReactionNewFragment :
    Fragment(R.layout.fragment_allergies_reaction_new) {

    companion object {
        private const val ARG_PATIENT_ID = "arg_patient_id"
        private const val ARG_FACULTY_ID = "arg_faculty_id"

        // same path as index fragment – change domain only
        private const val ALLERGIES_API_URL =
            "https://nursync.online/api/v1/chartings/allergies_reaction.php"

        // Result key (optional) if parent wants to listen
        const val RESULT_KEY_SAVED = "allergies_new_saved"

        fun newInstance(patientId: Int, facultyId: Int): AllergiesReactionNewFragment {
            val f = AllergiesReactionNewFragment()
            f.arguments = Bundle().apply {
                putInt(ARG_PATIENT_ID, patientId)
                putInt(ARG_FACULTY_ID, facultyId)
            }
            return f
        }
    }

    private var patientId: Int = -1
    private var facultyId: Int = -1

    // Views
    private lateinit var tilAllergen: TextInputLayout
    private lateinit var tilSeverity: TextInputLayout

    private lateinit var tilReaction: TextInputLayout
    private lateinit var tilObservedAt: TextInputLayout

    private lateinit var etAllergen: TextInputEditText
    private lateinit var etObservedAt: TextInputEditText
    private lateinit var etReaction: TextInputEditText
    private lateinit var etSeverity: MaterialAutoCompleteTextView
    private lateinit var etActionsTaken: TextInputEditText
    private lateinit var etNotes: TextInputEditText

    private lateinit var btnCancel: MaterialButton
    private lateinit var btnSave: MaterialButton

    // internal date value for backend (yyyy-MM-dd)
    private var backendDateObserved: String? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        patientId = requireArguments().getInt(ARG_PATIENT_ID)
        facultyId = requireArguments().getInt(ARG_FACULTY_ID)

        bindViews(view)
        setupSeverityDropdown()
        setupDateTimePicker()
        setupButtons()
    }

    private fun bindViews(view: View) {
        tilAllergen = view.findViewById(R.id.layoutAllergen)
        tilReaction = view.findViewById(R.id.layoutReaction)
        tilObservedAt = view.findViewById(R.id.layoutObservedAt)
        tilSeverity = view.findViewById(R.id.layoutSeverity)

        etAllergen = view.findViewById(R.id.inputAllergen)
        etObservedAt = view.findViewById(R.id.inputObservedAt)
        etReaction = view.findViewById(R.id.inputReaction)
        etSeverity = view.findViewById(R.id.inputSeverity)
        etActionsTaken = view.findViewById(R.id.inputActionsTaken)
        etNotes = view.findViewById(R.id.inputNotes)

        btnCancel = view.findViewById(R.id.btnCancel)
        btnSave = view.findViewById(R.id.btnSaveAllergy)

    }

    private fun setupSeverityDropdown() {
        val items = listOf("Mild", "Moderate", "Severe", "Anaphylaxis")

        val adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_list_item_1,
            items
        )
        etSeverity.setAdapter(adapter)

        // Placeholder text like in the screenshot
        etSeverity.setText("Select severity", false)

        // Tapping the field shows the dropdown
        etSeverity.setOnClickListener {
            etSeverity.showDropDown()
        }

        // Tapping the end icon also shows the dropdown
        tilSeverity.setEndIconOnClickListener {
            etSeverity.showDropDown()
        }
    }


    private fun setupDateTimePicker() {
        val clickListener = View.OnClickListener {
            val cal = Calendar.getInstance()

            val datePicker = DatePickerDialog(
                requireContext(),
                { _, year, month, dayOfMonth ->
                    cal.set(Calendar.YEAR, year)
                    cal.set(Calendar.MONTH, month)
                    cal.set(Calendar.DAY_OF_MONTH, dayOfMonth)

                    // time picker next
                    val timePicker = TimePickerDialog(
                        requireContext(),
                        { _, hourOfDay, minute ->
                            cal.set(Calendar.HOUR_OF_DAY, hourOfDay)
                            cal.set(Calendar.MINUTE, minute)

                            // display as mm/dd/yyyy hh:mm a
                            val displayFormat =
                                SimpleDateFormat("MM/dd/yyyy hh:mm a", Locale.getDefault())
                            etObservedAt.setText(displayFormat.format(cal.time))

                            // backend uses date only (yyyy-MM-dd)
                            val backendFormat =
                                SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                            backendDateObserved = backendFormat.format(cal.time)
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

        etObservedAt.setOnClickListener(clickListener)
        tilObservedAt.setEndIconOnClickListener(clickListener)
    }

    private fun setupButtons() {
        val closeAction = {
            parentFragmentManager.popBackStack()
        }

        btnCancel.setOnClickListener { closeAction() }
        btnSave.setOnClickListener { onSaveClicked() }
    }

    private fun onSaveClicked() {
        // Clear previous errors
        tilAllergen.error = null
        tilReaction.error = null

        val allergen = etAllergen.text?.toString()?.trim().orEmpty()
        val reaction = etReaction.text?.toString()?.trim().orEmpty()
        val severity = etSeverity.text?.toString()?.trim().orEmpty()
        val actionsTaken = etActionsTaken.text?.toString()?.trim().orEmpty()
        val notes = etNotes.text?.toString()?.trim().orEmpty()

        // Validation
        var hasError = false
        if (allergen.isEmpty()) {
            tilAllergen.error = "Required"
            hasError = true
        }
        if (reaction.isEmpty()) {
            tilReaction.error = "Required"
            hasError = true
        }
        if (hasError) return

        // If no date selected, default to today (backend will also do this, but we can be explicit)
        if (backendDateObserved == null) {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            backendDateObserved = fmt.format(Calendar.getInstance().time)
        }

        // Disable button to avoid double taps
        btnSave.isEnabled = false
        btnSave.text = "Saving..."

        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val url = URL(ALLERGIES_API_URL)
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        doInput = true
                        doOutput = true
                        connectTimeout = 10000
                        readTimeout = 10000
                        setRequestProperty(
                            "Content-Type",
                            "application/x-www-form-urlencoded; charset=UTF-8"
                        )
                    }

                    val postData = buildString {
                        append("action=store")
                        append("&faculty_id=").append(facultyId)
                        append("&patient_id=").append(patientId)
                        append("&allergen=").append(encode(allergen))
                        append("&reaction=").append(encode(reaction))
                        append("&severity=").append(encode(severity))
                        append("&date_observed=").append(encode(backendDateObserved ?: ""))
                        append("&notes=").append(encode(notes))
                        append("&action_taken=").append(encode(actionsTaken))
                    }

                    BufferedWriter(OutputStreamWriter(conn.outputStream, "UTF-8")).use { writer ->
                        writer.write(postData)
                        writer.flush()
                    }

                    val code = conn.responseCode
                    val stream =
                        if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
                    val response = stream.bufferedReader().use { it.readText() }
                    conn.disconnect()

                    code to response
                } catch (e: Exception) {
                    -1 to (e.message ?: "Unknown error")
                }
            }

            btnSave.isEnabled = true
            btnSave.text = "Save Allergy"

            val (code, body) = result
            if (code == -1) {
                Toast.makeText(requireContext(), "Network error: $body", Toast.LENGTH_LONG).show()
                return@launch
            }

            try {
                val json = JSONObject(body)
                val ok = json.optBoolean("status", false)
                val message = json.optString("message", "Unable to save allergy.")

                if (!ok) {
                    Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
                    return@launch
                }

                Toast.makeText(requireContext(), "Allergy saved.", Toast.LENGTH_SHORT).show()

                // Optional: notify parent that a new record was saved
                parentFragmentManager.setFragmentResult(
                    RESULT_KEY_SAVED,
                    Bundle().apply { putBoolean("saved", true) }
                )

                // Close modal
                parentFragmentManager.popBackStack()

            } catch (e: Exception) {
                Toast.makeText(
                    requireContext(),
                    "Response error: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8")
}
