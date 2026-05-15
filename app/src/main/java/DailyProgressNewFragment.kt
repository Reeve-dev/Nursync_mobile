// DailyProgressNewFragment.kt
@file:Suppress("SetTextI18n")

package com.example.nursync.chartings

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import retrofit2.http.GET
import retrofit2.http.Query

import android.view.View
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.core.os.bundleOf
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

// -----------------------------
// Retrofit payloads / API
// -----------------------------


data class DailyProgressItem(
    val id: Int?,
    val patient_id: Int?,
    val faculty_id: Int?,
    val logged_at: String?,
    val summary: String?,
    val plan: String?,
    val status: String?,
    val remarks: String?,
    val created_at: String?,
    val updated_at: String?
)

interface DailyProgressApi {

    // CREATE (New fragment)
    @FormUrlEncoded
    @POST("chartings/patient_summary.php?action=create")
    suspend fun createDailyProgress(
        @Field("patient_id") patientId: Int,
        @Field("faculty_id") facultyId: Int,
        @Field("summary") summary: String,
        @Field("plan") plan: String,
        @Field("status") status: String,
        @Field("remarks") remarks: String,
        @Field("logged_at") loggedAt: String
    ): ApiSingleResponse<DailyProgressItem>

    // LIST (Index fragment)
    @GET("chartings/patient_summary.php")
    suspend fun listDailyProgress(
        @Query("action") action: String = "list",
        @Query("patient_id") patientId: Int,
        @Query("faculty_id") facultyId: Int
    ): DailyProgressListResponse
}


// -----------------------------
// Fragment
// -----------------------------

class DailyProgressNewFragment : Fragment(R.layout.fragment_daily_progress_new) {

    companion object {
        private const val ARG_PATIENT_ID = "arg_patient_id"
        private const val ARG_FACULTY_ID = "arg_faculty_id"
        private const val ARG_NAME = "arg_name"

        // TODO: change this to your real base URL (must end with /api/v1/)
        private const val BASE_URL = "https://nursync.online/api/v1/"

        fun newInstance(
            patientId: Int,
            facultyId: Int,
            patientName: String
        ): DailyProgressNewFragment {
            return DailyProgressNewFragment().apply {
                arguments = bundleOf(
                    ARG_PATIENT_ID to patientId,
                    ARG_FACULTY_ID to facultyId,
                    ARG_NAME to patientName
                )
            }
        }
    }

    private val httpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }
        OkHttpClient.Builder()
            .addInterceptor(logging as Interceptor)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private val retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(httpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    private val api by lazy { retrofit.create(DailyProgressApi::class.java) }

    private var patientId: Int = 0
    private var facultyId: Int = 0
    private var patientName: String = ""

    private val calendar: Calendar = Calendar.getInstance()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        patientId = arguments?.getInt(ARG_PATIENT_ID) ?: 0
        facultyId = arguments?.getInt(ARG_FACULTY_ID) ?: 0
        patientName = arguments?.getString(ARG_NAME).orEmpty()

        // ----- View refs -----
        val txtTitle = view.findViewById<TextView>(R.id.txtTitle)
        val layoutLoggedAt = view.findViewById<TextInputLayout>(R.id.layoutLoggedAt)
        val inputLoggedAt = view.findViewById<TextInputEditText>(R.id.inputLoggedAt)
        val layoutAuthor = view.findViewById<TextInputLayout>(R.id.layoutAuthor)
        val inputAuthor = view.findViewById<TextInputEditText>(R.id.inputAuthor)
        val layoutProgressNotes = view.findViewById<TextInputLayout>(R.id.layoutProgressNotes)
        val inputProgressNotes = view.findViewById<TextInputEditText>(R.id.inputProgressNotes)

        val chipStable = view.findViewById<MaterialButton>(R.id.chipStable)
        val chipImproving = view.findViewById<MaterialButton>(R.id.chipImproving)
        val chipWorsening = view.findViewById<MaterialButton>(R.id.chipWorsening)

        val chipVitals = view.findViewById<MaterialButton>(R.id.chipVitals)
        val chipIO = view.findViewById<MaterialButton>(R.id.chipIO)
        val chipMeds = view.findViewById<MaterialButton>(R.id.chipMeds)
        val chipMobility = view.findViewById<MaterialButton>(R.id.chipMobility)
        val chipPlan = view.findViewById<MaterialButton>(R.id.chipPlan)

        val btnCancel = view.findViewById<MaterialButton>(R.id.btnCancel)
        val btnSave = view.findViewById<MaterialButton>(R.id.btnSave)

        // Title with patient name
        if (patientName.isNotBlank()) {
            txtTitle.text = "New Daily Progress – $patientName"
        }

        // Default logged at = now
        updateLoggedAtField(inputLoggedAt)

        // ----- Logged at picker -----
        val loggedAtClickListener = View.OnClickListener {
            showDateTimePicker(inputLoggedAt)
        }
        layoutLoggedAt.setEndIconOnClickListener { showDateTimePicker(inputLoggedAt) }
        inputLoggedAt.setOnClickListener(loggedAtClickListener)

        // ----- Helper append function -----
        fun appendTemplate(text: String) {
            val current = inputProgressNotes.text?.toString().orEmpty()
            val builder = StringBuilder()
            if (current.isNotBlank()) {
                builder.append(current.trimEnd())
                if (!current.endsWith("\n")) builder.append("\n")
                builder.append("\n")
            }
            builder.append(text.trim())
            inputProgressNotes.setText(builder.toString())
            inputProgressNotes.setSelection(inputProgressNotes.text?.length ?: 0)
        }

        // Full-day templates
        chipStable.setOnClickListener {
            appendTemplate(
                "Patient remains clinically stable today. Vital signs within acceptable range for condition, " +
                        "no new complaints, and current treatment plan is well tolerated."
            )
        }
        chipImproving.setOnClickListener {
            appendTemplate(
                "Overall status is improving. Vital signs trending toward baseline, " +
                        "symptoms gradually resolving, and patient reports better comfort and function."
            )
        }
        chipWorsening.setOnClickListener {
            appendTemplate(
                "There are concerns for clinical worsening today. Changes noted in vital signs and/or symptoms, " +
                        "with closer monitoring and possible adjustment of treatment required."
            )
        }

        // Snippets
        chipVitals.setOnClickListener {
            appendTemplate(
                "Vitals & pain: VS monitored and documented; pain level assessed and managed as per protocol."
            )
        }
        chipIO.setOnClickListener {
            appendTemplate(
                "I&O / fluid: Intake and output balanced/monitored, fluid status evaluated, and interventions adjusted as needed."
            )
        }
        chipMeds.setOnClickListener {
            appendTemplate(
                "Meds & response: Scheduled and PRN medications administered as ordered, " +
                        "with response and adverse effects assessed."
            )
        }
        chipMobility.setOnClickListener {
            appendTemplate(
                "Mobility / function: Level of assistance, ambulation, and functional status evaluated; safety measures maintained."
            )
        }
        chipPlan.setOnClickListener {
            appendTemplate(
                "Plan for next 24h: Continue current management, monitor VS, I&O, pain, and response to therapy; " +
                        "reinforce health teaching and coordinate with multidisciplinary team as needed."
            )
        }

        // Close / cancel
        val closeAction = {
            parentFragmentManager.popBackStack()
        }

        btnCancel.setOnClickListener { closeAction() }

        // Save
        btnSave.setOnClickListener {
            val loggedAtDisplay = inputLoggedAt.text?.toString().orEmpty()
            val author = inputAuthor.text?.toString().orEmpty()
            val notes = inputProgressNotes.text?.toString().orEmpty()

            if (loggedAtDisplay.isBlank()) {
                layoutLoggedAt.error = "Required"
                return@setOnClickListener
            } else {
                layoutLoggedAt.error = null
            }

            if (notes.isBlank()) {
                layoutProgressNotes.error = "Progress notes cannot be empty"
                return@setOnClickListener
            } else {
                layoutProgressNotes.error = null
            }

            if (patientId <= 0 || facultyId <= 0) {
                Toast.makeText(
                    requireContext(),
                    "Missing patient or faculty information.",
                    Toast.LENGTH_LONG
                ).show()
                return@setOnClickListener
            }

            // For now, plan = same as notes (backend requires it)
            val summary = notes.trim()
            val plan = notes.trim()
            val status = "Active"
            val remarks = author.trim() // we can send author in remarks for now

            val loggedAtForApi = formatForApi(calendar)

            setLoading(btnSave, btnCancel, true)

            lifecycleScope.launch {
                try {
                    val response = withContext(Dispatchers.IO) {
                        api.createDailyProgress(
                            patientId = patientId,
                            facultyId = facultyId,
                            summary = summary,
                            plan = plan,
                            status = status,
                            remarks = remarks,
                            loggedAt = loggedAtForApi
                        )
                    }

                    if (response.status == "ok") {
                        Toast.makeText(
                            requireContext(),
                            response.message ?: "Daily progress saved.",
                            Toast.LENGTH_SHORT
                        ).show()
                        closeAction()
                    } else {
                        Toast.makeText(
                            requireContext(),
                            response.message ?: "Unable to save daily progress.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    Toast.makeText(
                        requireContext(),
                        "Error: ${e.localizedMessage ?: "network error"}",
                        Toast.LENGTH_LONG
                    ).show()
                } finally {
                    setLoading(btnSave, btnCancel, false)
                }
            }
        }
    }

    // -----------------------------
    // Helpers
    // -----------------------------

    private fun showDateTimePicker(target: TextInputEditText) {
        val ctx = requireContext()
        val now = calendar

        val datePicker = DatePickerDialog(
            ctx,
            { _, year, month, dayOfMonth ->
                now.set(Calendar.YEAR, year)
                now.set(Calendar.MONTH, month)
                now.set(Calendar.DAY_OF_MONTH, dayOfMonth)

                val timePicker = TimePickerDialog(
                    ctx,
                    { _, hourOfDay, minute ->
                        now.set(Calendar.HOUR_OF_DAY, hourOfDay)
                        now.set(Calendar.MINUTE, minute)
                        now.set(Calendar.SECOND, 0)

                        updateLoggedAtField(target)
                    },
                    now.get(Calendar.HOUR_OF_DAY),
                    now.get(Calendar.MINUTE),
                    false
                )
                timePicker.show()
            },
            now.get(Calendar.YEAR),
            now.get(Calendar.MONTH),
            now.get(Calendar.DAY_OF_MONTH)
        )

        datePicker.show()
    }

    private fun updateLoggedAtField(target: TextInputEditText) {
        val displayFormat = SimpleDateFormat("MM/dd/yyyy hh:mm a", Locale.getDefault())
        target.setText(displayFormat.format(calendar.time))
    }

    private fun formatForApi(cal: Calendar): String {
        val apiFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        return apiFormat.format(cal.time)
    }

    private fun setLoading(btnSave: MaterialButton, btnCancel: MaterialButton, loading: Boolean) {
        btnSave.isEnabled = !loading
        btnCancel.isEnabled = !loading
        btnSave.text = if (loading) "Saving..." else "Save"
    }
}
