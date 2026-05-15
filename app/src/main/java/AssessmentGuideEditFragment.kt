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
import com.android.volley.RequestQueue
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.StringRequest
import com.android.volley.toolbox.Volley
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import org.json.JSONException
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

class AssessmentGuideEditFragment : Fragment() {

    companion object {
        private const val ARG_GUIDE_ID = "guide_id"
        private const val ARG_TITLE = "guide_title"
        private const val ARG_SUMMARY = "guide_summary"
        private const val ARG_STATUS = "guide_status"
        private const val ARG_UPDATED_AT = "guide_updated_at"

        private const val BASE_URL = "https://nursync.online/api/v1/assessments/CI_assessment_guides.php"

        fun newInstance(
            id: Int,
            title: String,
            summary: String,
            status: String,
            updatedAt: String
        ): AssessmentGuideEditFragment {
            val f = AssessmentGuideEditFragment()
            f.arguments = Bundle().apply {
                putInt(ARG_GUIDE_ID, id)
                putString(ARG_TITLE, title)
                putString(ARG_SUMMARY, summary)
                putString(ARG_STATUS, status)
                putString(ARG_UPDATED_AT, updatedAt)
            }
            return f
        }

        // Alternative: newInstance with just ID
        fun newInstance(id: Int): AssessmentGuideEditFragment {
            val f = AssessmentGuideEditFragment()
            f.arguments = Bundle().apply {
                putInt(ARG_GUIDE_ID, id)
            }
            return f
        }
    }

    // args
    private var guideId: Int = -1
    private var initialTitle: String = ""
    private var initialSummary: String = ""
    private var initialStatus: String = "draft"
    private var initialUpdatedAt: String = ""

    // State - Consistent with other fragments
    private var facultyDbId: Int = -1  // Numeric database ID from login.php

    // views
    private lateinit var tvMetaId: TextView
    private lateinit var tvMetaStatus: TextView
    private lateinit var tvMetaUpdated: TextView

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

    private lateinit var btnArchive: MaterialButton
    private lateinit var btnCancel: MaterialButton
    private lateinit var btnUpdate: MaterialButton

    private lateinit var requestQueue: RequestQueue

    // keeps the backend-safe value: "published" / "draft"
    private var currentStatusValue: String = "draft"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            guideId = it.getInt(ARG_GUIDE_ID, -1)
            initialTitle = it.getString(ARG_TITLE, "")
            initialSummary = it.getString(ARG_SUMMARY, "")
            initialStatus = it.getString(ARG_STATUS, "draft")
            initialUpdatedAt = it.getString(ARG_UPDATED_AT, "")
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_edit_assessment_guides, container, false)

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

        Log.d("ASSESS_EDIT", "=== DEBUG INFO ===")
        Log.d("ASSESS_EDIT", "Guide ID: $guideId")
        Log.d("ASSESS_EDIT", "Faculty DB ID: $facultyDbId")
        Log.d("ASSESS_EDIT", "Initial Status: $initialStatus")
        Log.d("ASSESS_EDIT", "==================")

        requestQueue = Volley.newRequestQueue(requireContext().applicationContext)

        // header views
        tvMetaId = view.findViewById(R.id.tvMetaIdEdit)
        tvMetaStatus = view.findViewById(R.id.tvMetaStatusEdit)
        tvMetaUpdated = view.findViewById(R.id.tvMetaUpdatedEdit)

        // card views
        tilTitle = view.findViewById(R.id.tilTitleEdit)
        tilSummary = view.findViewById(R.id.tilSummaryEdit)
        tilRealWorld = view.findViewById(R.id.tilRealWorldEdit)
        tilDocumentation = view.findViewById(R.id.tilDocumentationEdit)
        tilTips = view.findViewById(R.id.tilTipsEdit)
        tilMistakes = view.findViewById(R.id.tilMistakesEdit)
        tilTags = view.findViewById(R.id.tilTagsEdit)
        tilStatus = view.findViewById(R.id.tilStatusEdit)

        inputTitle = view.findViewById(R.id.inputTitleEdit)
        inputSummary = view.findViewById(R.id.inputSummaryEdit)
        inputRealWorld = view.findViewById(R.id.inputRealWorldEdit)
        inputDocumentation = view.findViewById(R.id.inputDocumentationEdit)
        inputTips = view.findViewById(R.id.inputTipsEdit)
        inputMistakes = view.findViewById(R.id.inputMistakesEdit)
        inputTags = view.findViewById(R.id.inputTagsEdit)
        autoStatus = view.findViewById(R.id.autoStatusEdit)

        btnArchive = view.findViewById(R.id.btnArchiveEdit)
        btnCancel = view.findViewById(R.id.btnCancelEdit)
        btnUpdate = view.findViewById(R.id.btnUpdate)

        // header meta initial
        tvMetaId.text = "# ID: $guideId"
        currentStatusValue = initialStatus.ifBlank { "draft" }
        tvMetaStatus.text = "Status: ${statusLabel(currentStatusValue)}"
        tvMetaUpdated.text = buildUpdatedChipText(initialUpdatedAt)

        // basic prefill for title/summary while waiting for full details
        inputTitle.setText(initialTitle)
        inputSummary.setText(initialSummary)

        setupStatusDropdown()
        setupButtons()

        // load full guide content
        if (guideId != -1) {
            fetchDetails()
        } else {
            Toast.makeText(requireContext(), "Invalid guide id.", Toast.LENGTH_SHORT).show()
        }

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
                Log.e("ASSESS_EDIT", "Error getting $key: ${e.message}")
                default
            }
        }

        Log.d("ASSESS_EDIT", "=== Getting faculty ID ===")

        // First priority: userId (database ID - e.g., 63)
        val userId = safeGetInt("userId", -1)
        if (userId > 0) {
            Log.d("ASSESS_EDIT", "✓ Using userId: $userId")
            return userId
        }

        val user_id = safeGetInt("user_id", -1)
        if (user_id > 0) {
            Log.d("ASSESS_EDIT", "✓ Using user_id: $user_id")
            return user_id
        }

        val keyUserId = safeGetInt("KEY_USER_ID", -1)
        if (keyUserId > 0) {
            Log.d("ASSESS_EDIT", "✓ Using KEY_USER_ID: $keyUserId")
            return keyUserId
        }

        // Second priority: faculty_id
        val faculty_id = safeGetInt("faculty_id", -1)
        if (faculty_id > 0) {
            Log.d("ASSESS_EDIT", "✓ Using faculty_id: $faculty_id")
            return faculty_id
        }

        // Last resort: facultyId (employee number - e.g., "252008")
        val facultyId = safeGetInt("facultyId", -1)
        if (facultyId > 0) {
            Log.d("ASSESS_EDIT", "✓ Using facultyId (employee number): $facultyId")
            return facultyId
        }

        Log.e("ASSESS_EDIT", "✗ No valid faculty ID found")
        return -1
    }

    /* ------------------  UI helpers  ------------------ */

    private fun setupStatusDropdown() {
        // what the user sees
        val display = listOf("Published", "Draft")
        // what the backend expects
        val values = listOf("published", "draft")

        val adapter = android.widget.ArrayAdapter(
            requireContext(),
            android.R.layout.simple_list_item_1,
            display
        )
        autoStatus.setAdapter(adapter)

        // initial
        val idx = values.indexOf(currentStatusValue)
        if (idx >= 0) {
            autoStatus.setText(display[idx], false)
        } else {
            currentStatusValue = "draft"
            autoStatus.setText("Draft", false)
        }

        autoStatus.setOnItemClickListener { _, _, position, _ ->
            currentStatusValue = values[position]
            tvMetaStatus.text = "Status: ${display[position]}"
        }
    }

    private fun setupButtons() {
        btnCancel.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        btnUpdate.setOnClickListener {
            submitUpdate()
        }

        btnArchive.setOnClickListener {
            confirmArchive()
        }
    }

    /* ------------------  Networking: view  ------------------ */

    private fun fetchDetails() {
        if (facultyDbId == -1) {
            Toast.makeText(
                requireContext(),
                "Faculty ID not found. Please log in again.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val url = "$BASE_URL?action=view&id=$guideId&faculty_id=$facultyDbId"
        Log.d("ASSESS_EDIT", "Fetching from URL: $url")

        val req = JsonObjectRequest(
            Request.Method.GET,
            url,
            null,
            { response ->
                try {
                    Log.d("ASSESS_EDIT", "Response: ${response.toString().take(500)}...")

                    // Check both "ok" and "status" fields
                    val ok = when {
                        response.has("ok") -> response.optBoolean("ok", false)
                        response.optString("status").equals("success", true) -> true
                        else -> false
                    }

                    if (!ok) {
                        val err = response.optString("error", response.optString("message", "Failed to load guide."))
                        Toast.makeText(requireContext(), err, Toast.LENGTH_SHORT).show()
                        return@JsonObjectRequest
                    }

                    // Get guide object from response
                    val guideObj = when {
                        response.has("guide") -> response.getJSONObject("guide")
                        response.has("data") && response.getJSONObject("data").has("guide") ->
                            response.getJSONObject("data").getJSONObject("guide")
                        else -> {
                            Toast.makeText(requireContext(), "No guide data found", Toast.LENGTH_SHORT).show()
                            return@JsonObjectRequest
                        }
                    }

                    val title = guideObj.optString("title", initialTitle)
                    val summary = guideObj.optString("summary", initialSummary)
                    val contentRubric = guideObj.optString("content_rubric", "")
                    val contentDoc = guideObj.optString("content_documentation", "")
                    val contentTips = guideObj.optString("content_tips", "")
                    val contentMistakes = guideObj.optString("content_mistakes", "")

                    // Try tags_flat first, fallback to joining tags[]
                    val tagsFlat = if (guideObj.has("tags_flat")) {
                        guideObj.optString("tags_flat", "")
                    } else if (guideObj.has("tags") && guideObj.optJSONArray("tags") != null) {
                        val arr = guideObj.getJSONArray("tags")
                        val list = mutableListOf<String>()
                        for (i in 0 until arr.length()) {
                            list.add(arr.optString(i))
                        }
                        list.joinToString(", ")
                    } else {
                        ""
                    }

                    val status = guideObj.optString("status", currentStatusValue)
                    val updatedAt = guideObj.optString("updated_at", initialUpdatedAt)

                    // Update UI
                    inputTitle.setText(title)
                    inputSummary.setText(summary)
                    inputRealWorld.setText(contentRubric)
                    inputDocumentation.setText(contentDoc)
                    inputTips.setText(contentTips)
                    inputMistakes.setText(contentMistakes)
                    inputTags.setText(tagsFlat)

                    currentStatusValue = status.ifBlank { "draft" }
                    val statusLbl = statusLabel(currentStatusValue)
                    autoStatus.setText(statusLbl, false)
                    tvMetaStatus.text = "Status: $statusLbl"
                    tvMetaUpdated.text = buildUpdatedChipText(updatedAt)

                } catch (e: JSONException) {
                    e.printStackTrace()
                    Toast.makeText(requireContext(), "Parse error: ${e.message}", Toast.LENGTH_SHORT).show()
                    Log.e("ASSESS_EDIT", "JSON parsing error: ${e.message}")
                }
            },
            { error ->
                error.printStackTrace()

                val errorMsg = error.localizedMessage ?: "Network error occurred"
                Toast.makeText(requireContext(), errorMsg, Toast.LENGTH_SHORT).show()
                Log.e("ASSESS_EDIT", "Volley error: ${error.message}")

                // Try to get error response body
                if (error.networkResponse != null && error.networkResponse.data != null) {
                    val errorBody = String(error.networkResponse.data, Charsets.UTF_8)
                    Log.e("ASSESS_EDIT", "Error body: $errorBody")
                }
            }
        )

        requestQueue.add(req)
    }

    /* ------------------  Networking: update  ------------------ */

    private fun submitUpdate() {
        // Reset errors
        tilTitle.error = null

        val title = inputTitle.text?.toString()?.trim().orEmpty()
        val summary = inputSummary.text?.toString()?.trim().orEmpty()
        val realWorld = inputRealWorld.text?.toString()?.trim().orEmpty()
        val documentation = inputDocumentation.text?.toString()?.trim().orEmpty()
        val tips = inputTips.text?.toString()?.trim().orEmpty()
        val mistakes = inputMistakes.text?.toString()?.trim().orEmpty()
        val tags = inputTags.text?.toString()?.trim().orEmpty()
        val status = currentStatusValue.ifBlank { "draft" }

        // Validate required fields
        if (title.isBlank()) {
            tilTitle.error = "Title is required"
            return
        }

        if (facultyDbId == -1) {
            Toast.makeText(
                requireContext(),
                "Faculty ID not found. Please log in again.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val url = "$BASE_URL?action=update"
        Log.d("ASSESS_EDIT", "Updating to URL: $url")
        Log.d("ASSESS_EDIT", "Guide ID: $guideId, Faculty ID: $facultyDbId")
        Log.d("ASSESS_EDIT", "Title: $title, Status: $status")

        // Show loading state
        setButtonsEnabled(false)
        btnUpdate.text = "Updating..."

        val req = object : StringRequest(
            Request.Method.POST,
            url,
            { response ->
                setButtonsEnabled(true)
                btnUpdate.text = "Update"

                try {
                    val json = org.json.JSONObject(response)

                    // Check both "ok" and "status" fields
                    val ok = when {
                        json.has("ok") -> json.optBoolean("ok", false)
                        json.optString("status").equals("success", true) -> true
                        else -> false
                    }

                    if (ok) {
                        val successMsg = json.optString("message", "Guide updated successfully.")
                        Toast.makeText(requireContext(), successMsg, Toast.LENGTH_SHORT).show()

                        // Update the timestamp if provided
                        val updatedAt = json.optString("updated_at", "")
                        if (updatedAt.isNotBlank()) {
                            tvMetaUpdated.text = buildUpdatedChipText(updatedAt)
                        }

                        parentFragmentManager.popBackStack()
                    } else {
                        val err = json.optString("error", json.optString("message", "Update failed."))
                        Toast.makeText(requireContext(), err, Toast.LENGTH_LONG).show()
                        Log.e("ASSESS_EDIT", "Update failed: $err")
                    }
                } catch (e: JSONException) {
                    e.printStackTrace()
                    Toast.makeText(requireContext(), "Invalid server response.", Toast.LENGTH_LONG).show()
                    Log.e("ASSESS_EDIT", "JSON parsing error: ${e.message}")
                }
            },
            { error ->
                setButtonsEnabled(true)
                btnUpdate.text = "Update"

                error.printStackTrace()

                val errorMsg = error.localizedMessage ?: "Network error occurred"
                Toast.makeText(requireContext(), "Update failed: $errorMsg", Toast.LENGTH_LONG).show()
                Log.e("ASSESS_EDIT", "Volley error: ${error.message}")

                // Try to get error response body
                if (error.networkResponse != null && error.networkResponse.data != null) {
                    val errorBody = String(error.networkResponse.data, Charsets.UTF_8)
                    Log.e("ASSESS_EDIT", "Error body: $errorBody")
                }
            }
        ) {
            override fun getParams(): MutableMap<String, String> {
                val map = HashMap<String, String>()
                map["id"] = guideId.toString()
                map["faculty_id"] = facultyDbId.toString()  // Use numeric database ID
                map["title"] = title
                map["summary"] = summary
                map["content_rubric"] = realWorld
                map["content_documentation"] = documentation
                map["content_tips"] = tips
                map["content_mistakes"] = mistakes
                map["tags"] = tags
                map["status"] = status

                Log.d("ASSESS_EDIT", "Request params: $map")
                return map
            }

            override fun getHeaders(): MutableMap<String, String> {
                val headers = HashMap<String, String>()
                headers["Content-Type"] = "application/x-www-form-urlencoded"
                return headers
            }
        }

        requestQueue.add(req)
    }

    /* ------------------  Networking: archive  ------------------ */

    private fun confirmArchive() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Archive guide")
            .setMessage("Are you sure you want to archive this assessment guide? Students will no longer see it.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Archive") { _, _ ->
                archiveGuide()
            }
            .show()
    }

    private fun archiveGuide() {
        if (facultyDbId == -1) {
            Toast.makeText(
                requireContext(),
                "Faculty ID not found. Please log in again.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val url = "$BASE_URL?action=archive"
        Log.d("ASSESS_EDIT", "Archiving to URL: $url")
        Log.d("ASSESS_EDIT", "Guide ID: $guideId, Faculty ID: $facultyDbId")

        // Show loading state
        setButtonsEnabled(false)

        val req = object : StringRequest(
            Request.Method.POST,
            url,
            { response ->
                setButtonsEnabled(true)

                try {
                    val json = org.json.JSONObject(response)

                    // Check both "ok" and "status" fields
                    val ok = when {
                        json.has("ok") -> json.optBoolean("ok", false)
                        json.optString("status").equals("success", true) -> true
                        else -> false
                    }

                    if (ok) {
                        val successMsg = json.optString("message", "Guide archived successfully.")
                        Toast.makeText(requireContext(), successMsg, Toast.LENGTH_SHORT).show()
                        parentFragmentManager.popBackStack()
                    } else {
                        val err = json.optString("error", json.optString("message", "Archive failed."))
                        Toast.makeText(requireContext(), err, Toast.LENGTH_LONG).show()
                        Log.e("ASSESS_EDIT", "Archive failed: $err")
                    }
                } catch (e: JSONException) {
                    e.printStackTrace()
                    Toast.makeText(requireContext(), "Invalid server response.", Toast.LENGTH_LONG).show()
                }
            },
            { error ->
                setButtonsEnabled(true)

                error.printStackTrace()
                val errorMsg = error.localizedMessage ?: "Network error occurred"
                Toast.makeText(requireContext(), "Archive failed: $errorMsg", Toast.LENGTH_LONG).show()
                Log.e("ASSESS_EDIT", "Volley error: ${error.message}")
            }
        ) {
            override fun getParams(): MutableMap<String, String> {
                val map = HashMap<String, String>()
                map["id"] = guideId.toString()
                map["faculty_id"] = facultyDbId.toString()  // Use numeric database ID

                Log.d("ASSESS_EDIT", "Archive params: $map")
                return map
            }

            override fun getHeaders(): MutableMap<String, String> {
                val headers = HashMap<String, String>()
                headers["Content-Type"] = "application/x-www-form-urlencoded"
                return headers
            }
        }

        requestQueue.add(req)
    }

    /* ------------------  Helper functions  ------------------ */

    private fun setButtonsEnabled(enabled: Boolean) {
        btnUpdate.isEnabled = enabled
        btnArchive.isEnabled = enabled
        btnCancel.isEnabled = enabled

        // Also disable inputs during network operations
        inputTitle.isEnabled = enabled
        inputSummary.isEnabled = enabled
        inputRealWorld.isEnabled = enabled
        inputDocumentation.isEnabled = enabled
        inputTips.isEnabled = enabled
        inputMistakes.isEnabled = enabled
        inputTags.isEnabled = enabled
        autoStatus.isEnabled = enabled
    }

    private fun statusLabel(value: String): String =
        when (value.lowercase(Locale.getDefault())) {
            "published" -> "Published"
            "draft" -> "Draft"
            else -> value.replaceFirstChar { it.uppercase() }
        }

    private fun buildUpdatedChipText(updatedAt: String): String {
        val rel = toRelativeTime(updatedAt)
        return if (rel != null) "Updated $rel" else "Updated at $updatedAt"
    }

    private fun toRelativeTime(serverDate: String): String? {
        if (serverDate.isBlank()) return null
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        sdf.timeZone = TimeZone.getTimeZone("UTC")

        return try {
            val date = sdf.parse(serverDate) ?: return null
            val now = Date()
            val diffMillis = now.time - date.time
            if (diffMillis <= 0) return "just now"

            val seconds = diffMillis / 1000
            val minutes = seconds / 60
            val hours = minutes / 60
            val days = hours / 24

            when {
                minutes < 1 -> "just now"
                minutes < 60 -> "$minutes minute${plural(minutes)} ago"
                hours < 24 -> "$hours hour${plural(hours)} ago"
                days < 7 -> "$days day${plural(days)} ago"
                days < 30 -> {
                    val weeks = days / 7
                    "$weeks week${plural(weeks)} ago"
                }
                else -> {
                    val months = days / 30
                    "$months month${plural(months)} ago"
                }
            }
        } catch (_: ParseException) {
            null
        }
    }

    private fun plural(value: Long): String = if (abs(value) == 1L) "" else "s"
}