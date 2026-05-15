// PatientEducationNewFragment.kt
@file:Suppress("SetTextI18n")

package com.example.nursync.chartings

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.CheckBox
import android.widget.ImageButton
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
import java.util.concurrent.TimeUnit

// You can keep a BASE_URL here; it's file-private so it won't clash with other files.
private const val BASE_URL = "https://nursync.online/"

/**
 * NEW PATIENT EDUCATION MODAL
 *
 * This fragment ONLY USES the shared:
 *  - PatientEducationApi
 *  - PatientEducationRecord
 *  - ApiSingleResponse
 * from PatientEducationApi.kt
 *
 * It does NOT redeclare any data classes or interfaces.
 */
class PatientEducationNewFragment : Fragment(R.layout.fragment_patient_education_new) {

    companion object {
        private const val ARG_PATIENT_ID = "arg_patient_id"
        private const val ARG_FACULTY_ID = "arg_faculty_id"

        fun newInstance(patientId: Int, facultyId: Int): PatientEducationNewFragment {
            val f = PatientEducationNewFragment()
            f.arguments = bundleOf(
                ARG_PATIENT_ID to patientId,
                ARG_FACULTY_ID to facultyId
            )
            return f
        }
    }

    private var patientId: Int = 0
    private var facultyId: Int = 0

    private lateinit var layoutTopic: TextInputLayout
    private lateinit var inputTopic: TextInputEditText
    private lateinit var inputMethodUsed: TextInputEditText
    private lateinit var inputMaterialsUsed: TextInputEditText
    private lateinit var inputSessionNotes: TextInputEditText
    private lateinit var inputPatientUnderstanding: TextInputEditText
    private lateinit var checkboxFollowUpRequired: CheckBox
    private lateinit var layoutFollowUpNotes: TextInputLayout
    private lateinit var inputFollowUpNotes: TextInputEditText
    private lateinit var btnSave: MaterialButton
    private lateinit var btnCancel: MaterialButton


    // Use the shared PatientEducationApi interface from PatientEducationApi.kt
    private val api: PatientEducationApi by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }

        val headerInterceptor = Interceptor { chain ->
            val original = chain.request()
            val request = original.newBuilder()
                .header("Accept", "application/json")
                .method(original.method, original.body)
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

        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(PatientEducationApi::class.java)
    }

    override fun onAttach(context: Context) {
        super.onAttach(context)
        patientId = arguments?.getInt(ARG_PATIENT_ID, 0) ?: 0
        facultyId = arguments?.getInt(ARG_FACULTY_ID, 0) ?: 0
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Bind views
        layoutTopic = view.findViewById(R.id.layoutTopic)
        inputTopic = view.findViewById(R.id.inputTopic)
        inputMethodUsed = view.findViewById(R.id.inputMethodUsed)
        inputMaterialsUsed = view.findViewById(R.id.inputMaterialsUsed)
        inputSessionNotes = view.findViewById(R.id.inputSessionNotes)
        inputPatientUnderstanding = view.findViewById(R.id.inputPatientUnderstanding)
        checkboxFollowUpRequired = view.findViewById(R.id.checkboxFollowUpRequired)
        layoutFollowUpNotes = view.findViewById(R.id.layoutFollowUpNotes)
        inputFollowUpNotes = view.findViewById(R.id.inputFollowUpNotes)
        btnSave = view.findViewById(R.id.btnSaveEducation)
        btnCancel = view.findViewById(R.id.btnCancel)


        // Initial state of follow-up notes (disabled until checkbox checked)
        setFollowUpEnabled(false)

        checkboxFollowUpRequired.setOnCheckedChangeListener { _, isChecked ->
            setFollowUpEnabled(isChecked)
            if (!isChecked) {
                inputFollowUpNotes.setText("")
            }
        }

        btnCancel.setOnClickListener { closeModal() }


        btnSave.setOnClickListener {
            submitForm()
        }
    }

    private fun setFollowUpEnabled(enabled: Boolean) {
        layoutFollowUpNotes.isEnabled = enabled
        inputFollowUpNotes.isEnabled = enabled
        layoutFollowUpNotes.alpha = if (enabled) 1f else 0.6f
    }

    private fun submitForm() {
        // Basic validation
        val topic = inputTopic.text?.toString()?.trim().orEmpty()
        val methodUsed = inputMethodUsed.text?.toString()?.trim().orEmpty()
        val materialsUsed = inputMaterialsUsed.text?.toString()?.trim().orEmpty()
        val sessionNotes = inputSessionNotes.text?.toString()?.trim().orEmpty()
        val patientUnderstanding = inputPatientUnderstanding.text?.toString()?.trim().orEmpty()
        val followUpRequired = if (checkboxFollowUpRequired.isChecked) 1 else 0
        val followUpNotes = inputFollowUpNotes.text?.toString()?.trim().orEmpty()

        layoutTopic.error = null

        if (topic.isBlank()) {
            layoutTopic.error = "Topic is required."
            return
        }

        if (patientId <= 0 || facultyId <= 0) {
            Toast.makeText(
                requireContext(),
                "Missing patient or faculty information.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        setSaving(true)

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val response = api.createEducation(
                    patientId = patientId,
                    facultyId = facultyId,
                    topic = topic,
                    methodUsed = methodUsed.ifBlank { null },
                    materialsUsed = materialsUsed.ifBlank { null },
                    sessionNotes = sessionNotes.ifBlank { null },
                    patientUnderstanding = patientUnderstanding.ifBlank { null },
                    followUpRequired = followUpRequired,
                    followUpNotes = if (followUpNotes.isBlank()) null else followUpNotes
                )

                withContext(Dispatchers.Main) {
                    setSaving(false)
                    if (response.status.equals("success", ignoreCase = true)) {
                        Toast.makeText(
                            requireContext(),
                            response.message ?: "Patient education saved.",
                            Toast.LENGTH_SHORT
                        ).show()
                        closeModal()
                    } else {
                        Toast.makeText(
                            requireContext(),
                            response.message ?: "Unable to save education.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    setSaving(false)
                    Toast.makeText(
                        requireContext(),
                        "Error: ${e.localizedMessage ?: "Network error"}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun setSaving(isSaving: Boolean) {
        btnSave.isEnabled = !isSaving
        btnCancel.isEnabled = !isSaving
        checkboxFollowUpRequired.isEnabled = !isSaving
        if (isSaving) {
            btnSave.text = "Saving…"
        } else {
            btnSave.text = "Save Education"
        }
    }

    private fun closeModal() {
        parentFragmentManager.popBackStack()
    }
}
