package com.example.nursync

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.android.volley.Request
import com.android.volley.toolbox.StringRequest
import com.google.android.flexbox.FlexboxLayout
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import org.json.JSONObject

class EmergencyProtocolNewFragment : Fragment() {

    // Views
    private lateinit var etTitle: TextInputEditText
    private lateinit var etSummary: TextInputEditText
    private lateinit var autoCategory: MaterialAutoCompleteTextView
    private lateinit var autoWard: MaterialAutoCompleteTextView
    private lateinit var autoSeverity: MaterialAutoCompleteTextView
    private lateinit var autoStatus: MaterialAutoCompleteTextView
    private lateinit var layoutExistingTags: FlexboxLayout
    private lateinit var etNewTags: TextInputEditText
    private lateinit var etDescription: TextInputEditText
    private lateinit var etVideoUrl: TextInputEditText
    private lateinit var btnChoosePdf: MaterialButton
    private lateinit var tvPdfName: TextView
    private lateinit var btnCancel: MaterialButton
    private lateinit var btnSave: MaterialButton

    // State
    private var facultyId: Int = -1
    private var isSaving = false

    companion object {
        private const val API_URL = "https://nursync.online/api/v1/emergency/emergency_protocol_ci.php"
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_new_emergency_protocol, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // ============ UPDATED: Get faculty ID using safe method ============
        facultyId = getCurrentFacultyId(requireContext())

        if (facultyId <= 0) {
            Toast.makeText(
                requireContext(),
                "Please login first",
                Toast.LENGTH_LONG
            ).show()
            parentFragmentManager.popBackStack()
            return
        }

        Log.d("EmergencyProtocolNew", "Creating protocol with faculty ID: $facultyId")
        // ============ END UPDATE ============

        // --- bind views ---
        etTitle = view.findViewById(R.id.etTitle)
        etSummary = view.findViewById(R.id.etSummary)
        autoCategory = view.findViewById(R.id.autoCategory)
        autoWard = view.findViewById(R.id.autoWard)
        autoSeverity = view.findViewById(R.id.autoSeverity)
        autoStatus = view.findViewById(R.id.autoStatus)
        layoutExistingTags = view.findViewById(R.id.layoutExistingTags)
        etNewTags = view.findViewById(R.id.etNewTags)
        etDescription = view.findViewById(R.id.etDescription)
        etVideoUrl = view.findViewById(R.id.etVideoUrl)
        btnChoosePdf = view.findViewById(R.id.btnChoosePdf)
        tvPdfName = view.findViewById(R.id.tvPdfName)
        btnCancel = view.findViewById(R.id.btnCancel)
        btnSave = view.findViewById(R.id.btnSaveProtocol)

        setupDropdowns()

        // TODO later: load existing tags into layoutExistingTags (chips) from API
        // For now, we'll just use etNewTags.

        btnChoosePdf.setOnClickListener {
            // File upload will be added later
            Toast.makeText(requireContext(), "PDF attach coming soon.", Toast.LENGTH_SHORT).show()
        }

        btnCancel.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        btnSave.setOnClickListener {
            attemptSave()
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
                Log.e("EmergencyProtocolNew", "Error getting $key: ${e.message}")
                default
            }
        }

        // First priority: userId (database ID - e.g., 63)
        Log.d("EmergencyProtocolNew", "=== Getting faculty ID ===")

        val userId = safeGetInt("userId", -1)
        if (userId > 0) {
            Log.d("EmergencyProtocolNew", "✓ Using userId: $userId")
            return userId
        }

        val user_id = safeGetInt("user_id", -1)
        if (user_id > 0) {
            Log.d("EmergencyProtocolNew", "✓ Using user_id: $user_id")
            return user_id
        }

        val keyUserId = safeGetInt("KEY_USER_ID", -1)
        if (keyUserId > 0) {
            Log.d("EmergencyProtocolNew", "✓ Using KEY_USER_ID: $keyUserId")
            return keyUserId
        }

        // Second priority: faculty_id
        val faculty_id = safeGetInt("faculty_id", -1)
        if (faculty_id > 0) {
            Log.d("EmergencyProtocolNew", "✓ Using faculty_id: $faculty_id")
            return faculty_id
        }

        // Last resort: facultyId (employee number - e.g., "252008")
        val facultyId = safeGetInt("facultyId", -1)
        if (facultyId > 0) {
            Log.d("EmergencyProtocolNew", "✓ Using facultyId (employee number): $facultyId")
            return facultyId
        }

        Log.e("EmergencyProtocolNew", "✗ No valid faculty ID found")
        return -1
    }

    /* -------------------------------------------------------- */
    /*  Dropdown options                                        */
    /* -------------------------------------------------------- */

    private fun setupDropdowns() {
        // Category – same values you use on CI web
        val categories = arrayOf(
            "RESPIRATORY",
            "Cardiac",
            "Trauma",
            "Neurologic",
            "OB / DR"
        )
        autoCategory.setSimpleItems(categories)

        // Wards – full ward list
        val wards = arrayOf(
            "Community Health (CHN)",
            "OB Ward",
            "Delivery Room (DR)",
            "Nursery",
            "Pediatrics (PEDIA)",
            "Medical-Surgical (MS)",
            "ICU",
            "Oncology",
            "Isolation Unit",
            "Endocrine Unit",
            "Neurology Unit",
            "Psychiatric (PSYCH)",
            "Emergency Room (ER)",
            "Operating Room (OR)",
            "Trauma Unit",
            "Disaster Response / Community Field"
        )
        autoWard.setSimpleItems(wards)

        // Severity
        val severities = arrayOf("Critical", "Moderate", "Mild")
        autoSeverity.setSimpleItems(severities)
        autoSeverity.setText("Critical", false) // default like your web

        // Status
        val statuses = arrayOf("Draft", "Published")
        autoStatus.setSimpleItems(statuses)
        autoStatus.setText("Draft", false)
    }

    /* -------------------------------------------------------- */
    /*  Validation + save                                       */
    /* -------------------------------------------------------- */

    private fun attemptSave() {
        if (isSaving) return

        val title = etTitle.text?.toString()?.trim() ?: ""
        val summary = etSummary.text?.toString()?.trim() ?: ""
        val category = autoCategory.text?.toString()?.trim() ?: ""
        val ward = autoWard.text?.toString()?.trim() ?: ""
        val severity = autoSeverity.text?.toString()?.trim() ?: ""
        val statusLabel = autoStatus.text?.toString()?.trim() ?: "Draft"
        val newTags = etNewTags.text?.toString()?.trim() ?: ""
        val description = etDescription.text?.toString()?.trim() ?: ""
        val videoUrl = etVideoUrl.text?.toString()?.trim() ?: ""

        if (title.isEmpty()) {
            etTitle.error = "Title is required"
            etTitle.requestFocus()
            return
        }

        // Map status label → backend code
        val statusCode = when (statusLabel.lowercase()) {
            "published" -> "published"
            else -> "draft"
        }

        // Build and send request
        sendCreateRequest(
            title = title,
            summary = summary,
            category = category,
            ward = ward,
            severity = severity,
            status = statusCode,
            newTags = newTags,
            description = description,
            videoUrl = videoUrl
        )
    }

    private fun setLoading(loading: Boolean) {
        isSaving = loading
        btnSave.isEnabled = !loading
        btnSave.alpha = if (loading) 0.6f else 1f
        btnCancel.isEnabled = !loading
    }

    private fun sendCreateRequest(
        title: String,
        summary: String,
        category: String,
        ward: String,
        severity: String,
        status: String,
        newTags: String,
        description: String,
        videoUrl: String
    ) {
        setLoading(true)

        val req = object : StringRequest(
            Request.Method.POST,
            API_URL,
            { response ->
                setLoading(false)
                handleCreateSuccess(response)
            },
            { error ->
                setLoading(false)
                handleCreateError(error)
            }
        ) {
            override fun getParams(): MutableMap<String, String> {
                val params = HashMap<String, String>()
                // Must match emergency_protocol_ci.php expected names
                params["action"] = "create"
                params["faculty_id"] = facultyId.toString()
                params["title"] = title
                params["summary"] = summary
                params["category"] = category
                params["ward"] = ward
                params["severity"] = severity
                params["status"] = status
                params["tags_new"] = newTags          // adjust to your PHP name if needed
                params["description"] = description
                params["video_url"] = videoUrl
                // PDF upload to be added later

                Log.d("EmergencyProtocolNew", "Sending params: $params")
                return params
            }

            override fun getHeaders(): MutableMap<String, String> {
                val headers = HashMap<String, String>()
                headers["Accept"] = "application/json"
                return headers
            }
        }

        req.setShouldCache(false)
        RequestQueueSingleton.getInstance(requireContext()).addToRequestQueue(req)
    }

    private fun handleCreateSuccess(raw: String) {
        try {
            Log.d("EmergencyProtocolNew", "Response: $raw")
            val json = JSONObject(raw)

            val ok = when {
                json.has("ok") -> json.optBoolean("ok", false)
                json.optString("status").equals("success", true) -> true
                else -> false
            }

            if (!ok) {
                val msg = json.optString("error",
                    json.optString("message", "Failed to save protocol"))
                Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
                return
            }

            val msg = json.optString("message", "Protocol saved successfully.")
            Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()

            // Get the new protocol ID if available
            val newId = json.optJSONObject("data")?.optInt("id") ?: 0
            if (newId > 0) {
                Log.d("EmergencyProtocolNew", "New protocol created with ID: $newId")
            }

            // Go back to list
            parentFragmentManager.popBackStack()

        } catch (e: Exception) {
            Log.e("EmergencyProtocolNew", "JSON parse error: ${e.message}")
            Toast.makeText(
                requireContext(),
                "Saved, but response could not be parsed.",
                Toast.LENGTH_LONG
            ).show()
            parentFragmentManager.popBackStack()
        }
    }

    private fun handleCreateError(error: com.android.volley.VolleyError) {
        val body = if (error.networkResponse?.data != null) {
            String(error.networkResponse!!.data)
        } else null

        val statusCode = error.networkResponse?.statusCode
        val message = buildString {
            append("Error saving protocol")
            if (statusCode != null) {
                append(" (HTTP $statusCode)")
            }
            if (!body.isNullOrEmpty()) {
                append(": ")
                append(body.take(200)) // Limit response length
            } else if (!error.message.isNullOrEmpty()) {
                append(": ${error.message}")
            }
        }

        Log.e("EmergencyProtocolNew", "Volley error: $message")
        Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
    }
}