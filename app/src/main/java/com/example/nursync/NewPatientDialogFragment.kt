package com.example.nursync

import android.app.DatePickerDialog
import android.app.Dialog
import android.app.TimePickerDialog
import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.*
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope
import cn.pedant.SweetAlert.SweetAlertDialog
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
import java.util.*
import java.util.concurrent.TimeUnit

/* ----------------------------------------------------------------------
 *  API + MODULE
 * ------------------------------------------------------------------- */

data class PatientApiResponse(
    val status: String,
    val message: String,
    val data: Map<String, Int>?
)

interface PatientsApi {
    @FormUrlEncoded
    @POST("v1/chartings/new_patients.php")
    suspend fun createPatient(
        @Field("action") action: String = "create",
        @Field("faculty_id") facultyId: Int,
        @Field("hospital_no") hospitalNo: String?,
        @Field("first_name") firstName: String,
        @Field("last_name") lastName: String,
        @Field("middle_name") middleName: String?,
        @Field("suffix") suffix: String?,
        @Field("sex") sex: String?,                // M/F/I/U
        @Field("dob") dob: String?,                // yyyy-MM-dd
        @Field("age") age: Int?,
        @Field("contact_no") contactNo: String?,
        @Field("address") address: String?,
        @Field("attending_physician") attending: String?,
        @Field("admitting_diagnosis") admittingDx: String?,
        @Field("ward") ward: String?,
        @Field("bed_no") bedNo: String?,
        @Field("admission_date") admissionDate: String?,  // yyyy-MM-dd HH:mm:ss
        @Field("status") status: String?,          // active | discharged | archived
        @Field("notes") notes: String?
    ): PatientApiResponse
}

object PatientsModule {
    private const val BASE = "https://nursync.online/api/"

    private val log = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
    }

    private val authInterceptor = Interceptor { chain ->
        val req = chain.request().newBuilder()
            .addHeader("Accept", "application/json")
            .build()
        chain.proceed(req)
    }

    private val client = OkHttpClient.Builder()
        .addInterceptor(log)
        .addInterceptor(authInterceptor)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    val api: PatientsApi = Retrofit.Builder()
        .baseUrl(BASE)
        .client(client)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(PatientsApi::class.java)
}

/* ----------------------------------------------------------------------
 *  DIALOG FRAGMENT
 * ------------------------------------------------------------------- */

class NewPatientDialogFragment : DialogFragment() {
    interface Listener {
        fun onPatientSaved()
    }

    private var listener: Listener? = null

    fun setListener(l: Listener) {
        listener = l
    }

    companion object {
        fun newInstance(): NewPatientDialogFragment = NewPatientDialogFragment()
    }

    private val sdfUi = SimpleDateFormat("MM/dd/yyyy  hh:mm a", Locale.getDefault())
    private val sdfDateUi = SimpleDateFormat("MM/dd/yyyy", Locale.getDefault())
    private val sdfDobApi = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val sdfAdmApi = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    private var progress: ProgressBar? = null  // Changed from CircularProgressIndicator

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState)
        dialog.setOnShowListener {
            dialog.window?.setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT
            )
        }
        return dialog
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.dialog_new_patient, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        /* ----- Bind Inputs ----- */
        val etHospitalNo = view.findViewById<TextInputEditText>(R.id.etHospitalNo)
        val etFirstName = view.findViewById<TextInputEditText>(R.id.etFirstName)
        val etLastName = view.findViewById<TextInputEditText>(R.id.etLastName)
        val etMiddleName = view.findViewById<TextInputEditText>(R.id.etMiddleName)
        val etSuffix = view.findViewById<TextInputEditText>(R.id.etSuffix)
        val etContact = view.findViewById<TextInputEditText>(R.id.etContact)
        val etAddress = view.findViewById<TextInputEditText>(R.id.etAddress)
        val etBedNo = view.findViewById<TextInputEditText>(R.id.etBedNo)
        val etDob = view.findViewById<TextInputEditText>(R.id.etDob)
        val etAge = view.findViewById<TextInputEditText>(R.id.etAge)
        val etAdmissionDate = view.findViewById<TextInputEditText>(R.id.etAdmissionDate)
        val etAttending = view.findViewById<TextInputEditText>(R.id.etAttending)
        val etAdmittingDx = view.findViewById<TextInputEditText>(R.id.etAdmittingDx)
        val etNotes = view.findViewById<TextInputEditText>(R.id.etNotes)

        val autoWard = view.findViewById<MaterialAutoCompleteTextView>(R.id.autoWard)
        val autoSex = view.findViewById<MaterialAutoCompleteTextView>(R.id.autoSex)
        val autoStatus = view.findViewById<MaterialAutoCompleteTextView>(R.id.autoStatus)

        val tilFirstName = view.findViewById<TextInputLayout>(R.id.tilFirstName)
        val tilLastName = view.findViewById<TextInputLayout>(R.id.tilLastName)

        val btnSave = view.findViewById<Button>(R.id.btnSavePatient)
        val btnCancel = view.findViewById<Button>(R.id.btnCancelPatient)

        progress = view.findViewById(R.id.progressIndicator)  // Now matches XML

        /* ----- Dropdowns ----- */
        // Fixed: Use ArrayAdapter instead of setSimpleItems (for regular AutoCompleteTextView)
        val wardAdapter = ArrayAdapter.createFromResource(
            requireContext(),
            R.array.ward_options,  // You need to create this in strings.xml
            android.R.layout.simple_dropdown_item_1line
        )
        autoWard.setAdapter(wardAdapter)

        val sexAdapter = ArrayAdapter.createFromResource(
            requireContext(),
            R.array.sex_options,  // You need to create this in strings.xml
            android.R.layout.simple_dropdown_item_1line
        )
        autoSex.setAdapter(sexAdapter)

        val statusAdapter = ArrayAdapter.createFromResource(
            requireContext(),
            R.array.status_options,  // You need to create this in strings.xml
            android.R.layout.simple_dropdown_item_1line
        )
        autoStatus.setAdapter(statusAdapter)
        autoStatus.setText("Active", false)

        /* ----- Date pickers ----- */
        etDob.setOnClickListener { pickDate(etDob, dateOnly = true) }
        etAdmissionDate.setOnClickListener { pickDate(etAdmissionDate, dateOnly = false) }

        /* ----- Buttons ----- */
        btnCancel.setOnClickListener { dismiss() }

        btnSave.setOnClickListener {
            tilFirstName.error = null
            tilLastName.error = null

            val first = etFirstName.text?.toString()?.trim().orEmpty()
            val last = etLastName.text?.toString()?.trim().orEmpty()

            var hasError = false
            if (first.isEmpty()) {
                tilFirstName.error = "Required"
                hasError = true
            }
            if (last.isEmpty()) {
                tilLastName.error = "Required"
                hasError = true
            }
            if (hasError) return@setOnClickListener

            // ============ Get faculty ID using safe method ============
            val facultyId = getCurrentFacultyId(requireContext())

            if (facultyId <= 0) {
                Toast.makeText(requireContext(), "Please login first", Toast.LENGTH_LONG).show()
                dismiss()
                return@setOnClickListener
            }

            Log.d("NewPatientDialog", "Creating patient with faculty_id: $facultyId")
            // ============ END ============

            val dobDate = etDob.tag as? Date
            val admDate = etAdmissionDate.tag as? Date
            val dobApi = dobDate?.let { sdfDobApi.format(it) }
            val admApi = admDate?.let { sdfAdmApi.format(it) }

            val ageInt = etAge.text?.toString()?.trim()?.toIntOrNull()

            val sexEnum = when (autoSex.text.toString()) {
                "Male" -> "M"
                "Female" -> "F"
                else -> null
            }

            val statusEnum = when (autoStatus.text.toString()) {
                "Discharged" -> "discharged"
                "Archived" -> "archived"
                else -> "active"
            }

            setLoading(true)

            viewLifecycleOwner.lifecycleScope.launch {
                val res = withContext(Dispatchers.IO) {
                    try {
                        PatientsModule.api.createPatient(
                            facultyId = facultyId,
                            hospitalNo = etHospitalNo.text?.toString()?.trim().ifNullOrBlank(),
                            firstName = first,
                            lastName = last,
                            middleName = etMiddleName.text?.toString()?.trim().ifNullOrBlank(),
                            suffix = etSuffix.text?.toString()?.trim().ifNullOrBlank(),
                            sex = sexEnum,
                            dob = dobApi,
                            age = ageInt,
                            contactNo = etContact.text?.toString()?.trim().ifNullOrBlank(),
                            address = etAddress.text?.toString()?.trim().ifNullOrBlank(),
                            attending = etAttending.text?.toString()?.trim().ifNullOrBlank(),
                            admittingDx = etAdmittingDx.text?.toString()?.trim().ifNullOrBlank(),
                            ward = autoWard.text?.toString()?.trim().ifNullOrBlank(),
                            bedNo = etBedNo.text?.toString()?.trim().ifNullOrBlank(),
                            admissionDate = admApi,
                            status = statusEnum,
                            notes = etNotes.text?.toString()?.trim().ifNullOrBlank()
                        )
                    } catch (e: Exception) {
                        e.printStackTrace()
                        null
                    }
                }

                setLoading(false)

                when {
                    res == null ->
                        Toast.makeText(requireContext(), "Network error", Toast.LENGTH_LONG).show()

                    res.status != "success" ->
                        Toast.makeText(
                            requireContext(),
                            res.message.ifEmpty { "Save failed" },
                            Toast.LENGTH_LONG
                        ).show()

                    else -> {
                        val newId = res.data?.get("id") ?: 0
                        SweetAlertDialog(requireContext(), SweetAlertDialog.SUCCESS_TYPE)
                            .setTitleText("Success!")
                            .setContentText("Success!!")
                            .setConfirmText("OK")
                            .show()
                        listener?.onPatientSaved()
                        dismiss()
                    }
                }
            }
        }
    }

    // ============ SAFE HELPER FUNCTIONS ============

    private fun getCurrentFacultyId(context: Context): Int {
        val prefs = context.getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)

        // Safe method that handles any data type
        fun safeGetInt(key: String, default: Int = -1): Int {
            return try {
                when (val value = prefs.all[key]) {
                    is Int -> value
                    is String -> value.toIntOrNull() ?: default
                    is Long -> value.toInt()
                    is Float -> value.toInt()
                    else -> default
                }
            } catch (e: Exception) {
                Log.e("NewPatientDialog", "Error getting $key: ${e.message}")
                default
            }
        }

        // First priority: userId (database ID - e.g., 63)
        Log.d("NewPatientDialog", "=== Getting faculty ID ===")

        val userId = safeGetInt("userId", -1)
        if (userId > 0) {
            Log.d("NewPatientDialog", "✓ Using userId: $userId")
            return userId
        }

        val user_id = safeGetInt("user_id", -1)
        if (user_id > 0) {
            Log.d("NewPatientDialog", "✓ Using user_id: $user_id")
            return user_id
        }

        val keyUserId = safeGetInt("KEY_USER_ID", -1)
        if (keyUserId > 0) {
            Log.d("NewPatientDialog", "✓ Using KEY_USER_ID: $keyUserId")
            return keyUserId
        }

        // Second priority: faculty_id
        val faculty_id = safeGetInt("faculty_id", -1)
        if (faculty_id > 0) {
            Log.d("NewPatientDialog", "✓ Using faculty_id: $faculty_id")
            return faculty_id
        }

        // Last resort: facultyId (employee number - e.g., "252008")
        val facultyId = safeGetInt("facultyId", -1)
        if (facultyId > 0) {
            Log.d("NewPatientDialog", "✓ Using facultyId (employee number): $facultyId")
            return facultyId
        }

        Log.e("NewPatientDialog", "✗ No valid faculty ID found")
        return -1
    }

    private fun pickDate(target: TextInputEditText, dateOnly: Boolean) {
        val now = Calendar.getInstance()
        val cal = Calendar.getInstance()

        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH)
        val day = cal.get(Calendar.DAY_OF_MONTH)

        val dpd = DatePickerDialog(
            requireContext(),
            { _, y, m, d ->
                // Chosen date at midnight
                val chosenDateCal = Calendar.getInstance().apply {
                    set(y, m, d, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }

                // Safety: block any future date
                if (chosenDateCal.after(now)) {
                    Toast.makeText(
                        requireContext(),
                        "Date cannot be in the future.",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@DatePickerDialog
                }

                if (dateOnly) {
                    // DOB: date only
                    target.setText(sdfDateUi.format(chosenDateCal.time))
                    target.tag = chosenDateCal.time
                } else {
                    // Admission: chain TimePicker
                    val hourNow = now.get(Calendar.HOUR_OF_DAY)
                    val minuteNow = now.get(Calendar.MINUTE)

                    TimePickerDialog(
                        requireContext(),
                        { _, h24, min ->
                            val finalCal = Calendar.getInstance().apply {
                                set(y, m, d, h24, min, 0)
                                set(Calendar.MILLISECOND, 0)
                            }

                            // Block future date+time
                            if (finalCal.after(now)) {
                                Toast.makeText(
                                    requireContext(),
                                    "Date and time cannot be in the future.",
                                    Toast.LENGTH_SHORT
                                ).show()
                                return@TimePickerDialog
                            }

                            // UI text
                            target.setText(sdfUi.format(finalCal.time))
                            target.tag = finalCal.time
                        },
                        hourNow,
                        minuteNow,
                        false  // 12-hour format with AM/PM
                    ).show()
                }
            },
            year,
            month,
            day
        )

        // Allow only today or any past date
        dpd.datePicker.maxDate = now.timeInMillis
        dpd.show()
    }

    private fun setLoading(loading: Boolean) {
        progress?.isVisible = loading
        view?.findViewById<Button>(R.id.btnSavePatient)?.isEnabled = !loading
        view?.findViewById<Button>(R.id.btnCancelPatient)?.isEnabled = !loading
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }
}

/* ----------------------------------------------------------------------
 *  SMALL EXTENSION
 * ------------------------------------------------------------------- */

private fun String?.ifNullOrBlank(): String? =
    if (this == null || this.isBlank()) null else this