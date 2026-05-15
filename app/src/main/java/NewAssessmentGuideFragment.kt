package com.example.nursync.assessment

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.toolbox.StringRequest
import com.android.volley.toolbox.Volley
import com.example.nursync.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import org.json.JSONException
import org.json.JSONObject

class NewAssessmentGuideFragment : Fragment() {

    private val ASSESS_GUIDES_URL = "https://nursync.online/api/v1/assessments/CI_assessment_guides.php"

    private lateinit var requestQueue: RequestQueue

    private lateinit var tilTitle: TextInputLayout
    private lateinit var tilSummary: TextInputLayout
    private lateinit var tilRealWorld: TextInputLayout
    private lateinit var tilDocumentation: TextInputLayout
    private lateinit var tilTips: TextInputLayout
    private lateinit var tilMistakes: TextInputLayout
    private lateinit var tilTags: TextInputLayout
    private lateinit var tilStatus: TextInputLayout

    private lateinit var inputTitle: TextInputEditText
    private lateinit var inputSummary: TextInputEditText
    private lateinit var inputRealWorld: TextInputEditText
    private lateinit var inputDocumentation: TextInputEditText
    private lateinit var inputTips: TextInputEditText
    private lateinit var inputMistakes: TextInputEditText
    private lateinit var inputTags: TextInputEditText
    private lateinit var autoStatus: MaterialAutoCompleteTextView

    private lateinit var btnCancel: MaterialButton
    private lateinit var btnSave: MaterialButton

    // State - Consistent with other fragments
    private var facultyDbId: Int = -1  // Numeric database ID from login.php

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_new_assessment_guides, container, false)

        // Get faculty ID using the same method as other fragments
        facultyDbId = getCurrentFacultyId(requireContext())

        if (facultyDbId == -1) {
            Toast.makeText(
                requireContext(),
                "Error: No user session found. Please log in again.",
                Toast.LENGTH_LONG
            ).show()
            parentFragmentManager.popBackStack()
            return view
        }

        Log.d("NEW_ASSESS_GUIDE", "=== DEBUG INFO ===")
        Log.d("NEW_ASSESS_GUIDE", "Faculty DB ID: $facultyDbId")
        Log.d("NEW_ASSESS_GUIDE", "==================")

        requestQueue = Volley.newRequestQueue(requireContext().applicationContext)

        bindViews(view)
        setupStatusDropdown()
        setupClicks()

        return view
    }

    /* ------------------------------------------------------ */
    /*  SAFE HELPER FUNCTION - SAME AS OTHER FRAGMENTS       */
    /* ------------------------------------------------------ */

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
                Log.e("NEW_ASSESS_GUIDE", "Error getting $key: ${e.message}")
                default
            }
        }

        Log.d("NEW_ASSESS_GUIDE", "=== Getting faculty ID ===")

        // First priority: userId (database ID - e.g., 63)
        val userId = safeGetInt("userId", -1)
        if (userId > 0) {
            Log.d("NEW_ASSESS_GUIDE", "✓ Using userId: $userId")
            return userId
        }

        val user_id = safeGetInt("user_id", -1)
        if (user_id > 0) {
            Log.d("NEW_ASSESS_GUIDE", "✓ Using user_id: $user_id")
            return user_id
        }

        val keyUserId = safeGetInt("KEY_USER_ID", -1)
        if (keyUserId > 0) {
            Log.d("NEW_ASSESS_GUIDE", "✓ Using KEY_USER_ID: $keyUserId")
            return keyUserId
        }

        // Second priority: faculty_id
        val faculty_id = safeGetInt("faculty_id", -1)
        if (faculty_id > 0) {
            Log.d("NEW_ASSESS_GUIDE", "✓ Using faculty_id: $faculty_id")
            return faculty_id
        }

        // Last resort: facultyId (employee number - e.g., "252008")
        val facultyId = safeGetInt("facultyId", -1)
        if (facultyId > 0) {
            Log.d("NEW_ASSESS_GUIDE", "✓ Using facultyId (employee number): $facultyId")
            return facultyId
        }

        Log.e("NEW_ASSESS_GUIDE", "✗ No valid faculty ID found")
        return -1
    }

    private fun bindViews(view: View) {
        tilTitle = view.findViewById(R.id.tilTitle)
        tilSummary = view.findViewById(R.id.tilSummary)
        tilRealWorld = view.findViewById(R.id.tilRealWorld)
        tilDocumentation = view.findViewById(R.id.tilDocumentation)
        tilTips = view.findViewById(R.id.tilTips)
        tilMistakes = view.findViewById(R.id.tilMistakes)
        tilTags = view.findViewById(R.id.tilTags)
        tilStatus = view.findViewById(R.id.tilStatus)

        inputTitle = view.findViewById(R.id.inputTitle)
        inputSummary = view.findViewById(R.id.inputSummary)
        inputRealWorld = view.findViewById(R.id.inputRealWorld)
        inputDocumentation = view.findViewById(R.id.inputDocumentation)
        inputTips = view.findViewById(R.id.inputTips)
        inputMistakes = view.findViewById(R.id.inputMistakes)
        inputTags = view.findViewById(R.id.inputTags)
        autoStatus = view.findViewById(R.id.autoStatus)

        btnCancel = view.findViewById(R.id.btnCancel)
        btnSave = view.findViewById(R.id.btnSave)

        // Optional back button in header
        view.findViewById<View?>(R.id.btnBack)?.setOnClickListener {
            parentFragmentManager.popBackStack()
        }
    }

    private fun setupStatusDropdown() {
        // Display text the user sees
        val display = listOf("Published", "Draft")

        // Real values sent to PHP
        val values = listOf("published", "draft")

        val adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_list_item_1,
            display
        )
        autoStatus.setAdapter(adapter)

        // When user selects "Published" → autoStatus stores "published"
        autoStatus.setOnItemClickListener { _, _, position, _ ->
            autoStatus.setTag(R.id.autoStatus, values[position])
        }

        // Default selection = Draft
        autoStatus.setText("Draft", false)
        autoStatus.setTag(R.id.autoStatus, "draft")
    }

    private fun setupClicks() {
        btnCancel.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        btnSave.setOnClickListener {
            submitForm()
        }
    }

    private fun submitForm() {
        // Reset errors
        tilTitle.error = null
        tilSummary.error = null

        val title = inputTitle.text?.toString()?.trim().orEmpty()
        val summary = inputSummary.text?.toString()?.trim().orEmpty()
        val realWorld = inputRealWorld.text?.toString()?.trim().orEmpty()
        val documentation = inputDocumentation.text?.toString()?.trim().orEmpty()
        val tips = inputTips.text?.toString()?.trim().orEmpty()
        val mistakes = inputMistakes.text?.toString()?.trim().orEmpty()
        val tags = inputTags.text?.toString()?.trim().orEmpty()
        val status = (autoStatus.getTag(R.id.autoStatus) as? String ?: "draft")

        // Validate required fields
        var hasError = false
        if (title.isEmpty()) {
            tilTitle.error = "Title is required"
            hasError = true
        }
        if (summary.isEmpty()) {
            tilSummary.error = "Summary is required"
            hasError = true
        }

        if (hasError) return

        setSavingState(true)

        val url = "$ASSESS_GUIDES_URL?action=create"

        Log.d("NEW_ASSESS_GUIDE", "Submitting to URL: $url")
        Log.d("NEW_ASSESS_GUIDE", "Faculty ID: $facultyDbId")
        Log.d("NEW_ASSESS_GUIDE", "Title: $title")
        Log.d("NEW_ASSESS_GUIDE", "Status: $status")

        val request = object : StringRequest(
            Request.Method.POST,
            url,
            { response ->
                setSavingState(false)
                Log.d("NEW_ASSESS_GUIDE", "Response: $response")

                try {
                    val json = JSONObject(response)

                    // Check both "ok" and "status" fields
                    val ok = when {
                        json.has("ok") -> json.optBoolean("ok", false)
                        json.optString("status").equals("success", true) -> true
                        else -> false
                    }

                    if (ok) {
                        val successMsg = json.optString("message", "Assessment guide saved successfully.")
                        Toast.makeText(requireContext(), successMsg, Toast.LENGTH_SHORT).show()

                        // Get the new guide ID if returned
                        val guideId = json.optInt("id", -1)
                        if (guideId > 0) {
                            Log.d("NEW_ASSESS_GUIDE", "Created guide with ID: $guideId")
                        }

                        // Go back to list
                        parentFragmentManager.popBackStack()
                    } else {
                        val err = json.optString("error", json.optString("message", "Failed to save guide."))
                        Toast.makeText(requireContext(), err, Toast.LENGTH_LONG).show()
                        Log.e("NEW_ASSESS_GUIDE", "Save failed: $err")
                    }
                } catch (e: JSONException) {
                    e.printStackTrace()
                    Toast.makeText(
                        requireContext(),
                        "Invalid server response: ${e.message}",
                        Toast.LENGTH_LONG
                    ).show()
                    Log.e("NEW_ASSESS_GUIDE", "JSON parsing error: ${e.message}")
                }
            },
            { error ->
                setSavingState(false)
                error.printStackTrace()

                val errorMsg = error.localizedMessage ?: "Network error occurred"
                Toast.makeText(requireContext(), errorMsg, Toast.LENGTH_LONG).show()
                Log.e("NEW_ASSESS_GUIDE", "Volley error: ${error.message}")

                // Try to get error response body if available
                if (error.networkResponse != null && error.networkResponse.data != null) {
                    val errorBody = String(error.networkResponse.data, Charsets.UTF_8)
                    Log.e("NEW_ASSESS_GUIDE", "Error body: $errorBody")
                }
            }
        ) {
            override fun getParams(): MutableMap<String, String> {
                val params = HashMap<String, String>()
                params["faculty_id"] = facultyDbId.toString()  // Use numeric database ID
                params["title"] = title
                params["summary"] = summary
                params["content_rubric"] = realWorld
                params["content_documentation"] = documentation
                params["content_tips"] = tips
                params["content_mistakes"] = mistakes
                params["tags"] = tags  // PHP converts to tags_json
                params["status"] = status

                Log.d("NEW_ASSESS_GUIDE", "Request params: $params")
                return params
            }

            override fun getHeaders(): MutableMap<String, String> {
                val headers = HashMap<String, String>()
                headers["Content-Type"] = "application/x-www-form-urlencoded"
                return headers
            }
        }

        requestQueue.add(request)
    }

    private fun setSavingState(saving: Boolean) {
        btnSave.isEnabled = !saving
        btnCancel.isEnabled = !saving
        btnSave.text = if (saving) "Saving..." else "Save Guide"

        // Disable inputs while saving
        inputTitle.isEnabled = !saving
        inputSummary.isEnabled = !saving
        inputRealWorld.isEnabled = !saving
        inputDocumentation.isEnabled = !saving
        inputTips.isEnabled = !saving
        inputMistakes.isEnabled = !saving
        inputTags.isEnabled = !saving
        autoStatus.isEnabled = !saving
    }

    companion object {
        fun newInstance(): NewAssessmentGuideFragment = NewAssessmentGuideFragment()
    }
}