package com.example.nursync.chartings

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.example.nursync.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import org.json.JSONObject
import java.io.BufferedWriter
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Calendar

class EditPatientRecordsFragment : Fragment() {

    companion object {
        private const val ARG_PATIENT = "arg_patient"
        private const val ARG_FACULTY_ID = "arg_faculty_id"

        fun newInstance(patient: ChartingPatient, facultyId: Int): EditPatientRecordsFragment {
            // Pack patient fields into a nested Bundle instead of Serializable
            val patientBundle = Bundle().apply {
                putInt("id", patient.id)
                putString("name", patient.name)
                putString("mrnLabel", patient.mrnLabel)
                putString("ageSex", patient.ageSex)
                putString("ward", patient.ward)
                putString("bedNo", patient.bedNo)
                putString("admissionDate", patient.admissionDate)
                putString("contactNo", patient.contactNo)
                putString("address", patient.address)
                putString("attending", patient.attending)
                putString("admittingDiagnosis", patient.admittingDiagnosis)
                putString("status", patient.status.name) // ACTIVE / DISCHARGED
                putString("updatedLabel", patient.updatedLabel)
            }

            return EditPatientRecordsFragment().apply {
                arguments = Bundle().apply {
                    putBundle(ARG_PATIENT, patientBundle)
                    putInt(ARG_FACULTY_ID, facultyId)
                }
            }
        }
    }

    // Endpoint for updating patient details
    private val updateUrl =
        "https://nursync.online/api/v1/chartings/chartings_patients_update.php"

    private lateinit var tvTitle: TextView
    private lateinit var subtitle: TextView

    private lateinit var tilHospitalNo: TextInputLayout
    private lateinit var etHospitalNo: TextInputEditText

    private lateinit var tilFirstName: TextInputLayout
    private lateinit var etFirstName: TextInputEditText

    private lateinit var tilWard: TextInputLayout
    private lateinit var autoWard: AutoCompleteTextView

    private lateinit var tilLastName: TextInputLayout
    private lateinit var etLastName: TextInputEditText

    private lateinit var tilSuffix: TextInputLayout
    private lateinit var etSuffix: TextInputEditText

    private lateinit var tilBedNo: TextInputLayout
    private lateinit var etBedNo: TextInputEditText

    private lateinit var tilMiddleName: TextInputLayout
    private lateinit var etMiddleName: TextInputEditText

    private lateinit var tilContact: TextInputLayout
    private lateinit var etContact: TextInputEditText

    private lateinit var tilAdmissionDate: TextInputLayout
    private lateinit var etAdmissionDate: TextInputEditText

    private lateinit var tilSex: TextInputLayout
    private lateinit var autoSex: AutoCompleteTextView

    private lateinit var tilAddress: TextInputLayout
    private lateinit var etAddress: TextInputEditText

    private lateinit var tilStatus: TextInputLayout
    private lateinit var autoStatus: AutoCompleteTextView

    private lateinit var tilDob: TextInputLayout
    private lateinit var etDob: TextInputEditText

    private lateinit var tilAge: TextInputLayout
    private lateinit var etAge: TextInputEditText

    private lateinit var tilAttending: TextInputLayout
    private lateinit var etAttending: TextInputEditText

    private lateinit var tilAdmittingDx: TextInputLayout
    private lateinit var etAdmittingDx: TextInputEditText

    private lateinit var tilNotes: TextInputLayout
    private lateinit var etNotes: TextInputEditText

    private lateinit var btnCancel: MaterialButton
    private lateinit var btnSave: MaterialButton
    private lateinit var progress: ProgressBar

    private lateinit var wardOptions: List<String>
    private lateinit var sexOptions: List<String>
    private lateinit var statusOptions: List<String>

    private lateinit var patient: ChartingPatient
    private var facultyId: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val args = requireArguments()
        val b = args.getBundle(ARG_PATIENT)

        if (b == null) {
            Toast.makeText(requireContext(), "Missing patient data.", Toast.LENGTH_SHORT).show()
            parentFragmentManager.popBackStack()
            return
        }

        val statusEnum = when (b.getString("status") ?: "ACTIVE") {
            "DISCHARGED" -> ChartingPatient.Status.DISCHARGED
            else -> ChartingPatient.Status.ACTIVE
        }

        patient = ChartingPatient(
            id = b.getInt("id"),
            name = b.getString("name").orEmpty(),
            mrnLabel = b.getString("mrnLabel").orEmpty(),
            ageSex = b.getString("ageSex").orEmpty(),
            ward = b.getString("ward").orEmpty(),
            bedNo = b.getString("bedNo").orEmpty(),
            admissionDate = b.getString("admissionDate").orEmpty(),
            contactNo = b.getString("contactNo").orEmpty(),
            address = b.getString("address").orEmpty(),
            attending = b.getString("attending").orEmpty(),
            admittingDiagnosis = b.getString("admittingDiagnosis").orEmpty(),
            status = statusEnum,
            updatedLabel = b.getString("updatedLabel").orEmpty()
        )

        facultyId = args.getInt(ARG_FACULTY_ID, 0)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? = inflater.inflate(R.layout.dialog_edit_patient, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // --- bind views ---
        tvTitle = view.findViewById(R.id.tvTitle)
        subtitle = view.findViewById(R.id.subtitle)

        tilHospitalNo = view.findViewById(R.id.tilHospitalNo)
        etHospitalNo = view.findViewById(R.id.etHospitalNo)

        tilFirstName = view.findViewById(R.id.tilFirstName)
        etFirstName = view.findViewById(R.id.etFirstName)

        tilWard = view.findViewById(R.id.tilWard)
        autoWard = view.findViewById(R.id.autoWard)

        tilLastName = view.findViewById(R.id.tilLastName)
        etLastName = view.findViewById(R.id.etLastName)

        tilSuffix = view.findViewById(R.id.tilSuffix)
        etSuffix = view.findViewById(R.id.etSuffix)

        tilBedNo = view.findViewById(R.id.tilBedNo)
        etBedNo = view.findViewById(R.id.etBedNo)

        tilMiddleName = view.findViewById(R.id.tilMiddleName)
        etMiddleName = view.findViewById(R.id.etMiddleName)

        tilContact = view.findViewById(R.id.tilContact)
        etContact = view.findViewById(R.id.etContact)

        tilAdmissionDate = view.findViewById(R.id.tilAdmissionDate)
        etAdmissionDate = view.findViewById(R.id.etAdmissionDate)

        tilSex = view.findViewById(R.id.tilSex)
        autoSex = view.findViewById(R.id.autoSex)

        tilAddress = view.findViewById(R.id.tilAddress)
        etAddress = view.findViewById(R.id.etAddress)

        tilStatus = view.findViewById(R.id.tilStatus)
        autoStatus = view.findViewById(R.id.autoStatus)

        tilDob = view.findViewById(R.id.tilDob)
        etDob = view.findViewById(R.id.etDob)

        tilAge = view.findViewById(R.id.tilAge)
        etAge = view.findViewById(R.id.etAge)

        tilAttending = view.findViewById(R.id.tilAttending)
        etAttending = view.findViewById(R.id.etAttending)

        tilAdmittingDx = view.findViewById(R.id.tilAdmittingDx)
        etAdmittingDx = view.findViewById(R.id.etAdmittingDx)

        tilNotes = view.findViewById(R.id.tilNotes)
        etNotes = view.findViewById(R.id.etNotes)

        btnCancel = view.findViewById(R.id.btnCancelPatient)
        btnSave = view.findViewById(R.id.btnSavePatient)
        progress = view.findViewById(R.id.progressNewPatient)

        tvTitle.text = "Edit Patient"
        subtitle.text = "Update the patient's basic information."

        setupDropdowns()
        prefillFromPatient()

        // --- Date pickers ---
        // DOB: date only
        etDob.setOnClickListener { showDatePicker(etDob, includeTime = false) }
        etDob.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) showDatePicker(etDob, includeTime = false)
        }

        // Admission Date: date + time
        etAdmissionDate.setOnClickListener { showDatePicker(etAdmissionDate, includeTime = true) }
        etAdmissionDate.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) showDatePicker(etAdmissionDate, includeTime = true)
        }

        btnCancel.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        btnSave.setOnClickListener {
            attemptSave()
        }
    }

    // ---------------------------------------------------------
    // Dropdowns
    // ---------------------------------------------------------
    private fun setupDropdowns() {
        wardOptions = listOf(
            "Medical Ward (MS)",
            "Surgical Ward (SR)",
            "Medical–Surgical Ward",
            "Intensive Care Unit (ICU)",
            "Coronary Care Unit (CCU)",
            "Neonatal ICU (NICU)",
            "Pediatric ICU (PICU)",
            "Obstetrics Ward (OB)",
            "Delivery Room (DR)",
            "Pediatric Ward (PEDIA)",
            "Newborn/Nursery Unit",
            "Emergency Room (ER)",
            "Operating Room (OR)",
            "PACU / Recovery",
            "Oncology Unit",
            "Orthopedic Ward",
            "Neurology Unit",
            "Psychiatric Ward",
            "Geriatric Ward",
            "Rehabilitation Unit",
            "Dialysis Unit",
            "Burn Unit",
            "Community Health Nursing (CHN)",
            "Delivery/Neonatal (DN)",
            "Family/Community NCP (FNCP)",
            "Triage Area",
            "Isolation Ward",
            "Infection Control Unit"
        )

        sexOptions = listOf("Male", "Female")
        statusOptions = listOf("Active", "Discharged")

        autoWard.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, wardOptions)
        )

        autoSex.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, sexOptions)
        )

        autoStatus.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, statusOptions)
        )
    }

    // ---------------------------------------------------------
    // Prefill with existing patient data
    // ---------------------------------------------------------
    private fun prefillFromPatient() {
        // Full name to first/last (best-effort split)
        val fullName = patient.name.trim()
        var firstName = ""
        var lastName = ""
        var middleName = ""

        if (fullName.contains(",")) {
            // "Last, First Middle"
            val parts = fullName.split(",")
            lastName = parts[0].trim()
            val right = parts.getOrNull(1)?.trim().orEmpty()
            val rightParts = right.split(" ")
            if (rightParts.isNotEmpty()) {
                firstName = rightParts.first()
                if (rightParts.size > 1) {
                    middleName = rightParts.drop(1).joinToString(" ")
                }
            }
        } else {
            // "First Middle Last"
            val parts = fullName.split(" ")
            if (parts.size >= 2) {
                firstName = parts.first()
                lastName = parts.last()
                if (parts.size > 2) {
                    middleName = parts.subList(1, parts.size - 1).joinToString(" ")
                }
            } else {
                firstName = fullName
            }
        }

        etFirstName.setText(firstName)
        etLastName.setText(lastName)
        etMiddleName.setText(middleName)

        val mrn = if (patient.mrnLabel == "No Hospital No") "" else patient.mrnLabel
        etHospitalNo.setText(mrn)

        autoWard.setText(patient.ward.takeIf {
            it.isNotBlank() && !it.equals("null", true)
        } ?: "", false)

        etBedNo.setText(
            patient.bedNo.takeIf { it.isNotBlank() && !it.equals("null", true) } ?: ""
        )

        etContact.setText(
            patient.contactNo.takeIf {
                it != "—" && !it.equals("null", true)
            } ?: ""
        )

        etAddress.setText(
            patient.address.takeIf {
                it != "—" && !it.equals("null", true)
            } ?: ""
        )

        // admissionDate from API; only set if it isn't placeholder/null
        etAdmissionDate.setText(
            patient.admissionDate.takeIf {
                it.isNotBlank() && it != "—" && !it.equals("null", true)
            } ?: ""
        )

        // We don't have sex/dob/age/notes in ChartingPatient yet → leave blank
        etDob.setText("")
        etAge.setText("")
        etNotes.setText("")

        // attending / admitting diagnosis
        etAttending.setText(
            patient.attending.takeIf {
                it != "Unknown" && !it.equals("null", true)
            } ?: ""
        )
        etAdmittingDx.setText(
            patient.admittingDiagnosis.takeIf {
                it != "Not specified" && !it.equals("null", true)
            } ?: ""
        )

        // status dropdown
        val statusLabel = if (patient.status == ChartingPatient.Status.DISCHARGED) {
            "Discharged"
        } else {
            "Active"
        }
        autoStatus.setText(statusLabel, false)
    }

    // ---------------------------------------------------------
    // Date picker helper (DOB = date only, Admission = date+time)
    // ---------------------------------------------------------
    private fun showDatePicker(target: TextInputEditText, includeTime: Boolean) {
        val now = Calendar.getInstance()
        val cal = Calendar.getInstance()

        // Try to prefill from existing text (YYYY-MM-DD or YYYY-MM-DD HH:MM AM/PM)
        val existing = target.text?.toString()?.trim()
        if (!existing.isNullOrEmpty()) {
            try {
                val datePart = existing.split(" ").first()
                val parts = datePart.split("-")
                if (parts.size == 3) {
                    val y = parts[0].toInt()
                    val m = parts[1].toInt() - 1
                    val d = parts[2].toInt()
                    cal.set(y, m, d)
                }
            } catch (_: Exception) {
                // ignore parse errors, fall back to 'now'
            }
        }

        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH)
        val day = cal.get(Calendar.DAY_OF_MONTH)

        val dpd = DatePickerDialog(
            requireContext(),
            { _, y, m, d ->
                // Build a calendar for the chosen date (midnight)
                val chosenDateCal = Calendar.getInstance().apply {
                    set(y, m, d, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }

                // Safety: block any future date (should already be enforced by maxDate)
                if (chosenDateCal.after(now)) {
                    Toast.makeText(
                        requireContext(),
                        "Date cannot be in the future.",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@DatePickerDialog
                }

                val dateStr = String.format("%04d-%02d-%02d", y, m + 1, d)

                if (!includeTime) {
                    // DOB: date only
                    target.setText(dateStr)
                } else {
                    // Admission date: chain TimePicker for 12-hour format + AM/PM
                    val timeCal = Calendar.getInstance()
                    val hourNow = timeCal.get(Calendar.HOUR_OF_DAY)
                    val minuteNow = timeCal.get(Calendar.MINUTE)

                    TimePickerDialog(
                        requireContext(),
                        { _, h24, min ->
                            // Build final datetime and block future time
                            val finalCal = Calendar.getInstance().apply {
                                set(y, m, d, h24, min, 0)
                                set(Calendar.MILLISECOND, 0)
                            }

                            if (finalCal.after(now)) {
                                Toast.makeText(
                                    requireContext(),
                                    "Date and time cannot be in the future.",
                                    Toast.LENGTH_SHORT
                                ).show()
                                return@TimePickerDialog
                            }

                            // Convert to 12-hour format with AM/PM
                            val hour12 = when {
                                h24 == 0 || h24 == 12 -> 12
                                h24 > 12 -> h24 - 12
                                else -> h24
                            }
                            val amPm = if (h24 < 12) "AM" else "PM"
                            val timeStr = String.format("%02d:%02d %s", hour12, min, amPm)

                            // Final string: YYYY-MM-DD hh:mm AM/PM
                            target.setText("$dateStr $timeStr")
                        },
                        hourNow,
                        minuteNow,
                        false // <-- 12-hour format
                    ).show()
                }
            },
            year,
            month,
            day
        )

        // Constrain to "before or equal to now"
        dpd.datePicker.maxDate = now.timeInMillis
        dpd.show()
    }


    // ---------------------------------------------------------
    // Validation + Save
    // ---------------------------------------------------------
    private fun attemptSave() {
        clearErrors()

        val hospitalNo = etHospitalNo.text?.toString()?.trim().orEmpty()
        val firstName = etFirstName.text?.toString()?.trim().orEmpty()
        val lastName = etLastName.text?.toString()?.trim().orEmpty()
        val middleName = etMiddleName.text?.toString()?.trim().orEmpty()
        val suffix = etSuffix.text?.toString()?.trim().orEmpty()
        val ward = autoWard.text?.toString()?.trim().orEmpty()
        val bedNo = etBedNo.text?.toString()?.trim().orEmpty()
        val contact = etContact.text?.toString()?.trim().orEmpty()
        val admissionDate = etAdmissionDate.text?.toString()?.trim().orEmpty()
        val sex = autoSex.text?.toString()?.trim().orEmpty()
        val address = etAddress.text?.toString()?.trim().orEmpty()
        val status = autoStatus.text?.toString()?.trim().orEmpty()
        val dob = etDob.text?.toString()?.trim().orEmpty()
        val age = etAge.text?.toString()?.trim().orEmpty()
        val attending = etAttending.text?.toString()?.trim().orEmpty()
        val admittingDx = etAdmittingDx.text?.toString()?.trim().orEmpty()
        val notes = etNotes.text?.toString()?.trim().orEmpty()

        var hasError = false

        if (firstName.isEmpty()) {
            tilFirstName.error = "First name is required"
            hasError = true
        }
        if (lastName.isEmpty()) {
            tilLastName.error = "Last name is required"
            hasError = true
        }
        if (ward.isEmpty()) {
            tilWard.error = "Unit / Ward is required"
            hasError = true
        }

        if (hasError) return

        if (facultyId == 0) {
            Toast.makeText(requireContext(), "Faculty not logged in.", Toast.LENGTH_SHORT).show()
            return
        }

        setLoading(true)

        Thread {
            try {
                val conn = (URL(updateUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 10000
                    readTimeout = 10000
                    setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                }

                fun enc(key: String, value: String): String =
                    key + "=" + URLEncoder.encode(value, "UTF-8")

                val data = buildString {
                    append(enc("patient_id", patient.id.toString()))
                    append("&")
                    append(enc("faculty_id", facultyId.toString()))
                    append("&")
                    append(enc("hospital_no", hospitalNo))
                    append("&")
                    append(enc("first_name", firstName))
                    append("&")
                    append(enc("last_name", lastName))
                    append("&")
                    append(enc("middle_name", middleName))
                    append("&")
                    append(enc("suffix", suffix))
                    append("&")
                    append(enc("ward", ward))
                    append("&")
                    append(enc("bed_no", bedNo))
                    append("&")
                    append(enc("contact_no", contact))
                    append("&")
                    append(enc("admission_date", admissionDate))
                    append("&")
                    append(enc("sex", sex))
                    append("&")
                    append(enc("address", address))
                    append("&")
                    append(enc("status", status.lowercase()))  // "active" / "discharged"
                    append("&")
                    append(enc("dob", dob))
                    append("&")
                    append(enc("age", age))
                    append("&")
                    append(enc("attending_physician", attending))
                    append("&")
                    append(enc("admitting_diagnosis", admittingDx))
                    append("&")
                    append(enc("notes", notes))
                }

                BufferedWriter(OutputStreamWriter(conn.outputStream, "UTF-8")).use {
                    it.write(data)
                }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream.bufferedReader().use { it.readText() }
                conn.disconnect()

                val root = JSONObject(body)
                val success = root.optBoolean("success", false)
                val message = root.optString(
                    "message",
                    if (success) "Patient updated successfully." else "Update failed."
                )

                activity?.runOnUiThread {
                    if (!isAdded) return@runOnUiThread
                    setLoading(false)

                    if (success) {
                        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
                        // Close this editor and go back
                        parentFragmentManager.popBackStack()
                    } else {
                        Toast.makeText(
                            requireContext(),
                            message.ifBlank { "Unable to update patient." },
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                activity?.runOnUiThread {
                    if (!isAdded) return@runOnUiThread
                    setLoading(false)
                    Toast.makeText(
                        requireContext(),
                        "Update error: ${e.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }.start()
    }

    private fun clearErrors() {
        tilFirstName.error = null
        tilLastName.error = null
        tilWard.error = null
    }

    private fun setLoading(isLoading: Boolean) {
        progress.visibility = if (isLoading) View.VISIBLE else View.GONE
        btnSave.isEnabled = !isLoading
        btnCancel.isEnabled = !isLoading
    }
}
