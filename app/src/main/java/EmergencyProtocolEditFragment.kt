package com.example.nursync

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.children
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.android.volley.DefaultRetryPolicy
import com.android.volley.Request
import com.android.volley.VolleyError
import com.android.volley.toolbox.JsonObjectRequest
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.gson.Gson
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/* ---------------------------------------------------------- */
/*  Data models for protocol response                         */
/* ---------------------------------------------------------- */

data class ProtocolResponse(
    val status: String,
    val message: String,
    val protocol: ProtocolData? = null,
    val data: ProtocolData? = null  // For compatibility
)

data class ProtocolData(
    val id: Int,
    val title: String,
    val category: String?,
    val ward: String?,
    val severity: String?,
    val status: String?,
    val summary: String?,
    val description: String?,
    val tags_csv: String?,
    val tags_array: JSONArray?,
    val video_url: String?,
    val pdf_path: String?,
    val steps: List<ProtocolStep>?,
    val view_count: Int?,
    val faculty_id: String?
)

data class ProtocolStep(
    val id: Int?,
    val step_no: Int,
    val title: String,
    val description: String,
    val expected_action: String
)

data class EmergencyStep(
    val id: Int?,
    val stepNo: Int,
    val title: String,
    val description: String,
    val expectedAction: String
)

/* ---------------------------------------------------------- */
/*  Fragment                                                  */
/* ---------------------------------------------------------- */

class EmergencyProtocolEditFragment : Fragment() {

    // Views
    private lateinit var etTitle: TextInputEditText
    private lateinit var autoCategory: MaterialAutoCompleteTextView
    private lateinit var autoWard: MaterialAutoCompleteTextView
    private lateinit var autoSeverity: MaterialAutoCompleteTextView
    private lateinit var autoStatus: MaterialAutoCompleteTextView

    private lateinit var etShortSummary: TextInputEditText
    private lateinit var etDetailedDescription: TextInputEditText

    private lateinit var chipGroupTags: ChipGroup
    private lateinit var etNewTags: TextInputEditText
    private lateinit var etVideoUrl: TextInputEditText
    private lateinit var etPdfPath: TextInputEditText

    private lateinit var chipHeaderSeverity: TextView
    private lateinit var chipHeaderStatus: TextView
    private lateinit var tvHeaderViews: TextView

    private lateinit var rvSteps: RecyclerView
    private lateinit var btnAddStep: MaterialButton
    private lateinit var btnSaveChanges: MaterialButton

    private lateinit var textInputLayoutTitle: TextInputLayout

    // State
    private var facultyDbId: Int = -1  // Numeric database ID
    private var protocolId: Int = -1
    private var authToken: String = ""

    private val steps = mutableListOf<EmergencyStep>()
    private lateinit var stepsAdapter: StepsAdapter

    // SharedPreferences
    private lateinit var sharedPreferences: android.content.SharedPreferences

    // Gson for parsing
    private val gson = Gson()

    companion object {
        private const val ARG_PROTOCOL_ID = "protocol_id"
        private const val API_URL = "https://nursync.online/api/v1/emergency/emergency_protocol_ci.php"

        // Use same keys as sn_login.kt
        private const val PREF_NAME = "MyAppPref"
        private const val KEY_AUTH_TOKEN = "authToken"

        fun newInstance(id: Int): EmergencyProtocolEditFragment {
            val f = EmergencyProtocolEditFragment()
            val b = Bundle()
            b.putInt(ARG_PROTOCOL_ID, id)
            f.arguments = b
            return f
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        protocolId = arguments?.getInt(ARG_PROTOCOL_ID, -1) ?: -1
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_edit_emergency_protocol, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Initialize SharedPreferences
        sharedPreferences = requireContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

        if (protocolId <= 0) {
            Toast.makeText(requireContext(), "Missing protocol id.", Toast.LENGTH_LONG).show()
            parentFragmentManager.popBackStack()
            return
        }

        // Get faculty ID using the same method as EmergencyProtocolsFragment
        facultyDbId = getCurrentFacultyId(requireContext())
        authToken = sharedPreferences.getString(KEY_AUTH_TOKEN, "") ?: ""

        // Check if user is logged in
        if (facultyDbId == -1) {
            Toast.makeText(
                requireContext(),
                "Error: No user session found. Please log in again.",
                Toast.LENGTH_LONG
            ).show()
            parentFragmentManager.popBackStack()
            return
        }

        Log.d("EP_EDIT", "=== DEBUG INFO ===")
        Log.d("EP_EDIT", "Protocol ID: $protocolId")
        Log.d("EP_EDIT", "Faculty DB ID: $facultyDbId")
        Log.d("EP_EDIT", "Auth Token: ${if (authToken.isNotEmpty()) "Present" else "Missing"}")
        Log.d("EP_EDIT", "==================")

        bindViews(view)
        setupDropdowns()
        setupStepsRecycler()
        setupListeners()

        loadProtocol()
    }

    /* ------------------------------------------------------ */
    /*  SAFE HELPER FUNCTION - SAME AS EmergencyProtocolsFragment */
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
                Log.e("EP_EDIT", "Error getting $key: ${e.message}")
                default
            }
        }

        Log.d("EP_EDIT", "=== Getting faculty ID ===")

        // First priority: userId (database ID - e.g., 63)
        val userId = safeGetInt("userId", -1)
        if (userId > 0) {
            Log.d("EP_EDIT", "✓ Using userId: $userId")
            return userId
        }

        val user_id = safeGetInt("user_id", -1)
        if (user_id > 0) {
            Log.d("EP_EDIT", "✓ Using user_id: $user_id")
            return user_id
        }

        val keyUserId = safeGetInt("KEY_USER_ID", -1)
        if (keyUserId > 0) {
            Log.d("EP_EDIT", "✓ Using KEY_USER_ID: $keyUserId")
            return keyUserId
        }

        // Second priority: faculty_id
        val faculty_id = safeGetInt("faculty_id", -1)
        if (faculty_id > 0) {
            Log.d("EP_EDIT", "✓ Using faculty_id: $faculty_id")
            return faculty_id
        }

        // Last resort: facultyId (employee number - e.g., "252008")
        val facultyId = safeGetInt("facultyId", -1)
        if (facultyId > 0) {
            Log.d("EP_EDIT", "✓ Using facultyId (employee number): $facultyId")
            return facultyId
        }

        Log.e("EP_EDIT", "✗ No valid faculty ID found")
        return -1
    }

    /* ------------------------------------------------------ */
    /*  Bind + setup                                          */
    /* ------------------------------------------------------ */

    private fun bindViews(root: View) {
        etTitle = root.findViewById(R.id.etTitle)
        autoCategory = root.findViewById(R.id.autoCategoryEdit)
        autoWard = root.findViewById(R.id.autoWardEdit)
        autoSeverity = root.findViewById(R.id.autoSeverityEdit)
        autoStatus = root.findViewById(R.id.autoStatusEdit)

        etShortSummary = root.findViewById(R.id.etShortSummary)
        etDetailedDescription = root.findViewById(R.id.etDetailedDescription)

        chipGroupTags = root.findViewById(R.id.chipGroupTags)
        etNewTags = root.findViewById(R.id.etNewTags)
        etVideoUrl = root.findViewById(R.id.etVideoUrl)
        etPdfPath = root.findViewById(R.id.etPdfPath)

        chipHeaderSeverity = root.findViewById(R.id.chipHeaderSeverity)
        chipHeaderStatus = root.findViewById(R.id.chipHeaderStatus)
        tvHeaderViews = root.findViewById(R.id.tvHeaderViews)

        rvSteps = root.findViewById(R.id.rvSteps)
        btnAddStep = root.findViewById(R.id.btnAddStep)
        btnSaveChanges = root.findViewById(R.id.btnSaveChanges)

        textInputLayoutTitle = root.findViewById(R.id.tilTitle)
    }

    private fun setupDropdownBehavior(view: MaterialAutoCompleteTextView) {
        view.keyListener = null
        view.setOnClickListener { view.showDropDown() }
        view.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) view.showDropDown()
        }
    }

    private fun setupDropdowns() {
        // Category / Type
        val categories = arrayOf(
            "RESPIRATORY",
            "CARDIAC",
            "NEUROLOGIC",
            "TRAUMA",
            "OBSTETRIC",
            "Testtype"
        )
        autoCategory.setSimpleItems(categories)
        setupDropdownBehavior(autoCategory)

        // Ward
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
        setupDropdownBehavior(autoWard)

        // Severity
        val severities = arrayOf("Critical", "Moderate", "Mild")
        autoSeverity.setSimpleItems(severities)
        setupDropdownBehavior(autoSeverity)

        // Status
        val statuses = arrayOf("Draft", "Published", "Archived")
        autoStatus.setSimpleItems(statuses)
        setupDropdownBehavior(autoStatus)
    }

    private fun setupStepsRecycler() {
        stepsAdapter = StepsAdapter(steps) { position ->
            showStepEditDialog(position)
        }
        rvSteps.layoutManager = LinearLayoutManager(requireContext())
        rvSteps.adapter = stepsAdapter
    }

    private fun setupListeners() {
        btnAddStep.setOnClickListener {
            showStepDialog()
        }
        btnSaveChanges.setOnClickListener {
            submitUpdate()
        }
    }

    /* ------------------------------------------------------ */
    /*  Load existing protocol                                */
    /* ------------------------------------------------------ */

    private fun buildDetailUrl(): String {
        val builder = Uri.parse(API_URL).buildUpon()
        builder.appendQueryParameter("action", "detail")
        builder.appendQueryParameter("id", protocolId.toString())
        builder.appendQueryParameter("faculty_id", facultyDbId.toString())
        return builder.build().toString()
    }

    private fun loadProtocol() {
        val url = buildDetailUrl()
        Log.d("EP_EDIT_DETAIL_URL", "Loading from URL: $url")

        showLoading(true)

        val req = object : JsonObjectRequest(
            Request.Method.GET,
            url,
            null,
            { res ->
                showLoading(false)
                handleDetailResponse(res)
            },
            { err ->
                showLoading(false)
                handleDetailError(err)

                // Additional debugging
                if (err.networkResponse != null && err.networkResponse.data != null) {
                    val errorBody = String(err.networkResponse.data, Charsets.UTF_8)
                    Log.e("EP_EDIT_DETAIL", "Error body: $errorBody")
                    Log.e("EP_EDIT_DETAIL", "Status: ${err.networkResponse.statusCode}")
                }
            }
        ) {
            override fun getHeaders(): Map<String, String> {
                val headers = HashMap<String, String>()
                headers["Content-Type"] = "application/json"
                headers["Accept"] = "application/json"
                if (authToken.isNotEmpty()) {
                    headers["Authorization"] = "Bearer $authToken"
                }
                return headers
            }
        }.apply {
            retryPolicy = DefaultRetryPolicy(10000, 1, 1f)
            setShouldCache(false)
        }

        RequestQueueSingleton.getInstance(requireContext()).addToRequestQueue(req)
    }

    private fun handleDetailResponse(res: JSONObject) {
        Log.d("EP_EDIT_DETAIL", "Response: $res")

        try {
            val protocolResponse = gson.fromJson(res.toString(), ProtocolResponse::class.java)

            when (protocolResponse.status) {
                "success" -> {
                    val protocol = protocolResponse.protocol ?: protocolResponse.data
                    protocol?.let { displayProtocol(it) }
                }
                "error" -> {
                    Toast.makeText(
                        requireContext(),
                        protocolResponse.message,
                        Toast.LENGTH_LONG
                    ).show()
                }
                else -> {
                    // Legacy format support
                    if (res.has("ok") && res.getBoolean("ok")) {
                        displayProtocolFromJson(res)
                    } else {
                        Toast.makeText(
                            requireContext(),
                            res.optString("error", "Failed to load protocol"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            displayProtocolFromJson(res)
        }
    }

    private fun displayProtocol(protocol: ProtocolData) {
        etTitle.setText(protocol.title)

        protocol.category?.takeIf { it.isNotBlank() }?.let {
            autoCategory.setText(it, false)
        }

        protocol.ward?.takeIf { it.isNotBlank() }?.let {
            autoWard.setText(it, false)
        }

        protocol.severity?.takeIf { it.isNotBlank() }?.let {
            autoSeverity.setText(it, false)
            chipHeaderSeverity.text = it
        }

        protocol.status?.takeIf { it.isNotBlank() }?.let {
            val formattedStatus = it.replaceFirstChar { char -> char.uppercase() }
            autoStatus.setText(formattedStatus, false)
            chipHeaderStatus.text = formattedStatus
        }

        tvHeaderViews.text = "${protocol.view_count ?: 0} views"
        etShortSummary.setText(protocol.summary ?: "")
        etDetailedDescription.setText(protocol.description ?: "")
        etVideoUrl.setText(protocol.video_url ?: "")
        etPdfPath.setText(protocol.pdf_path ?: "")

        // Load tags
        chipGroupTags.removeAllViews()
        protocol.tags_csv?.let { tagsCsv ->
            if (tagsCsv.isNotBlank()) {
                tagsCsv.split(",")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .forEach { addTagChip(it) }
            }
        }

        // Load steps
        steps.clear()
        protocol.steps?.forEach { step ->
            steps.add(EmergencyStep(
                id = step.id,
                stepNo = step.step_no,
                title = step.title,
                description = step.description,
                expectedAction = step.expected_action
            ))
        }
        stepsAdapter.notifyDataSetChanged()
    }

    private fun displayProtocolFromJson(json: JSONObject) {
        val proto: JSONObject = when {
            json.has("protocol") -> json.getJSONObject("protocol")
            json.has("data") && json.getJSONObject("data").has("protocol") ->
                json.getJSONObject("data").getJSONObject("protocol")
            else -> json
        }

        etTitle.setText(proto.optString("title"))

        val category = proto.optString("category")
        if (category.isNotBlank()) autoCategory.setText(category, false)

        val ward = proto.optString("ward")
        if (ward.isNotBlank()) autoWard.setText(ward, false)

        val severity = proto.optString("severity")
        if (severity.isNotBlank()) {
            autoSeverity.setText(severity, false)
            chipHeaderSeverity.text = severity
        }

        val status = proto.optString("status")
        if (status.isNotBlank()) {
            val formattedStatus = status.replaceFirstChar { it.uppercase() }
            autoStatus.setText(formattedStatus, false)
            chipHeaderStatus.text = formattedStatus
        }

        tvHeaderViews.text = "${proto.optInt("view_count", 0)} views"
        etShortSummary.setText(proto.optString("summary"))
        etDetailedDescription.setText(proto.optString("description"))
        etVideoUrl.setText(proto.optString("video_url"))
        etPdfPath.setText(proto.optString("pdf_path"))

        // Tags
        chipGroupTags.removeAllViews()
        val tagsArray: JSONArray? = when {
            proto.optJSONArray("tags") != null -> proto.optJSONArray("tags")
            proto.optJSONArray("tags_array") != null -> proto.optJSONArray("tags_array")
            else -> null
        }

        if (tagsArray != null) {
            for (i in 0 until tagsArray.length()) {
                val tagName = tagsArray.optString(i).trim()
                if (tagName.isNotEmpty()) addTagChip(tagName)
            }
        } else {
            val tagsCsv = proto.optString("tags_csv")
            if (tagsCsv.isNotBlank()) {
                tagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    .forEach { addTagChip(it) }
            }
        }

        // Steps
        steps.clear()
        val stepsArray: JSONArray? =
            proto.optJSONArray("steps") ?: json.optJSONArray("steps")
        if (stepsArray != null) {
            for (i in 0 until stepsArray.length()) {
                val o = stepsArray.optJSONObject(i) ?: continue
                val step = EmergencyStep(
                    id = o.optInt("id", 0).takeIf { it > 0 },
                    stepNo = o.optInt("step_no", i + 1),
                    title = o.optString("title"),
                    description = o.optString("description"),
                    expectedAction = o.optString("expected_action")
                )
                steps.add(step)
            }
        }
        stepsAdapter.notifyDataSetChanged()
    }

    private fun handleDetailError(error: VolleyError) {
        Log.e("EP_EDIT_DETAIL_ERR", "Volley error: ${error.message}", error)

        val errorBody = if (error.networkResponse?.data != null) {
            String(error.networkResponse.data, Charsets.UTF_8)
        } else {
            "No error details"
        }

        Log.e("EP_EDIT_DETAIL_ERR", "Full error: $errorBody")
        Log.e("EP_EDIT_DETAIL_ERR", "Status code: ${error.networkResponse?.statusCode ?: "N/A"}")

        when (error.networkResponse?.statusCode) {
            404 -> {
                // Show specific message for protocol not found
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Protocol Not Found")
                    .setMessage(
                        "Protocol ID $protocolId was not found or you don't have access to it.\n\n" +
                                "Faculty ID used: $facultyDbId\n\n" +
                                "Check database: SELECT * FROM emergency_protocols WHERE id = $protocolId AND faculty_id = $facultyDbId"
                    )
                    .setPositiveButton("OK") { _, _ ->
                        parentFragmentManager.popBackStack()
                    }
                    .show()
            }
            422 -> {
                Toast.makeText(
                    requireContext(),
                    "Validation error: $errorBody",
                    Toast.LENGTH_LONG
                ).show()
            }
            401 -> {
                Toast.makeText(
                    requireContext(),
                    "Session expired. Please login again.",
                    Toast.LENGTH_LONG
                ).show()
            }
            403 -> {
                Toast.makeText(
                    requireContext(),
                    "You don't have permission to edit this protocol.",
                    Toast.LENGTH_LONG
                ).show()
            }
            else -> {
                Toast.makeText(
                    requireContext(),
                    "Error loading protocol: ${error.message ?: "Unknown error"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    /* ------------------------------------------------------ */
    /*  Tag helpers                                           */
    /* ------------------------------------------------------ */

    private fun addTagChip(label: String) {
        val chip = Chip(requireContext()).apply {
            text = label
            isCheckable = false
            isClickable = false
            setOnCloseIconClickListener {
                chipGroupTags.removeView(this)
            }
            isCloseIconVisible = true
        }
        chipGroupTags.addView(chip)
    }

    private fun collectAllTagsCsv(): String {
        val tags = mutableListOf<String>()

        chipGroupTags.children.forEach { view ->
            if (view is Chip) {
                view.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { tags.add(it) }
            }
        }

        val newTags = etNewTags.text?.toString()?.trim().orEmpty()
        if (newTags.isNotEmpty()) {
            newTags.split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .forEach { tags.add(it) }
        }

        return tags.distinct().joinToString(",")
    }

    /* ------------------------------------------------------ */
    /*  Save / update                                         */
    /* ------------------------------------------------------ */

    private fun submitUpdate() {
        // Validate inputs
        if (!validateInputs()) {
            return
        }

        showLoading(true)
        btnSaveChanges.isEnabled = false

        val body = JSONObject().apply {
            put("id", protocolId)
            put("faculty_id", facultyDbId)  // Numeric database ID
            put("title", etTitle.text?.toString()?.trim().orEmpty())
            put("category", autoCategory.text?.toString()?.trim().orEmpty())
            put("ward", autoWard.text?.toString()?.trim().orEmpty())
            put("severity", autoSeverity.text?.toString()?.trim().orEmpty())
            put("status", autoStatus.text?.toString()?.trim()?.lowercase())
            put("summary", etShortSummary.text?.toString()?.trim().orEmpty())
            put("description", etDetailedDescription.text?.toString()?.trim().orEmpty())
            put("tags_csv", collectAllTagsCsv())
            put("video_url", etVideoUrl.text?.toString()?.trim().orEmpty())
            put("pdf_path", etPdfPath.text?.toString()?.trim().orEmpty())

            // Convert steps to JSON array
            val stepsArray = JSONArray()
            steps.forEach { step ->
                stepsArray.put(JSONObject().apply {
                    if (step.id != null) put("id", step.id)
                    put("step_no", step.stepNo)
                    put("title", step.title)
                    put("description", step.description)
                    put("expected_action", step.expectedAction)
                })
            }
            put("steps", stepsArray)
        }

        val url = "$API_URL?action=update&id=$protocolId&faculty_id=$facultyDbId"

        Log.d("EP_UPDATE", "=== UPDATE REQUEST ===")
        Log.d("EP_UPDATE", "URL: $url")
        Log.d("EP_UPDATE", "Body: ${body.toString()}")
        Log.d("EP_UPDATE", "======================")

        val req = object : JsonObjectRequest(
            Request.Method.POST,
            url,
            body,
            { res ->
                showLoading(false)
                btnSaveChanges.isEnabled = true
                Log.d("EP_UPDATE", "Update response: ${res.toString()}")
                handleUpdateResponse(res)
            },
            { err ->
                showLoading(false)
                btnSaveChanges.isEnabled = true
                handleUpdateError(err)

                // Debug info
                if (err.networkResponse != null && err.networkResponse.data != null) {
                    val errorBody = String(err.networkResponse.data, Charsets.UTF_8)
                    Log.e("EP_UPDATE_ERR", "Error body: $errorBody")
                    Log.e("EP_UPDATE_ERR", "Status: ${err.networkResponse.statusCode}")
                }
            }
        ) {
            override fun getHeaders(): Map<String, String> {
                val headers = HashMap<String, String>()
                headers["Content-Type"] = "application/json"
                headers["Accept"] = "application/json"
                if (authToken.isNotEmpty()) {
                    headers["Authorization"] = "Bearer $authToken"
                }
                return headers
            }

            override fun getBodyContentType(): String {
                return "application/json; charset=utf-8"
            }
        }.apply {
            retryPolicy = DefaultRetryPolicy(10000, 1, 1f)
            setShouldCache(false)
        }

        RequestQueueSingleton.getInstance(requireContext()).addToRequestQueue(req)
    }

    private fun validateInputs(): Boolean {
        var isValid = true

        textInputLayoutTitle.error = null

        val title = etTitle.text?.toString()?.trim().orEmpty()
        if (title.isEmpty()) {
            textInputLayoutTitle.error = "Title is required"
            isValid = false
        } else if (title.length < 3) {
            textInputLayoutTitle.error = "Title must be at least 3 characters"
            isValid = false
        }

        if (steps.isEmpty()) {
            Toast.makeText(requireContext(), "Add at least one step", Toast.LENGTH_SHORT).show()
            isValid = false
        }

        return isValid
    }

    private fun handleUpdateResponse(res: JSONObject) {
        Log.d("EP_UPDATE_RES", res.toString())

        try {
            val protocolResponse = gson.fromJson(res.toString(), ProtocolResponse::class.java)

            when (protocolResponse.status) {
                "success" -> {
                    Toast.makeText(requireContext(), protocolResponse.message, Toast.LENGTH_SHORT).show()

                    // Save steps separately if needed
                    saveSteps()

                    // Navigate back
                    parentFragmentManager.popBackStack()
                }
                "error" -> {
                    Toast.makeText(requireContext(), protocolResponse.message, Toast.LENGTH_LONG).show()
                }
                else -> {
                    if (res.has("ok") && res.getBoolean("ok")) {
                        Toast.makeText(requireContext(), "Protocol updated successfully", Toast.LENGTH_SHORT).show()
                        parentFragmentManager.popBackStack()
                    } else {
                        val errorMsg = res.optString("error", "Failed to update protocol")
                        Toast.makeText(requireContext(), errorMsg, Toast.LENGTH_LONG).show()
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(requireContext(), "Error processing response", Toast.LENGTH_LONG).show()
        }
    }

    private fun handleUpdateError(error: VolleyError) {
        Log.e("EP_UPDATE_ERR", "Volley error: ${error.message}", error)

        val errorBody = if (error.networkResponse?.data != null) {
            String(error.networkResponse.data, Charsets.UTF_8)
        } else {
            "No error details"
        }

        when (error.networkResponse?.statusCode) {
            404 -> {
                Toast.makeText(
                    requireContext(),
                    "Protocol not found (ID: $protocolId). It may have been deleted.",
                    Toast.LENGTH_LONG
                ).show()
            }
            422 -> {
                Toast.makeText(
                    requireContext(),
                    "Validation error: $errorBody",
                    Toast.LENGTH_LONG
                ).show()
            }
            401 -> {
                Toast.makeText(
                    requireContext(),
                    "Session expired. Please login again.",
                    Toast.LENGTH_LONG
                ).show()
            }
            403 -> {
                Toast.makeText(
                    requireContext(),
                    "You don't have permission to update this protocol.",
                    Toast.LENGTH_LONG
                ).show()
            }
            else -> {
                Toast.makeText(
                    requireContext(),
                    "Error: ${error.message ?: "Unknown error"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun saveSteps() {
        val stepsJson = JSONArray().apply {
            steps.forEach { step ->
                put(JSONObject().apply {
                    if (step.id != null) put("id", step.id)
                    put("step_no", step.stepNo)
                    put("title", step.title)
                    put("description", step.description)
                    put("expected_action", step.expectedAction)
                })
            }
        }

        val encodedSteps = URLEncoder.encode(stepsJson.toString(), "UTF-8")
        val url = "$API_URL?action=update_steps&id=$protocolId&faculty_id=$facultyDbId&steps_json=$encodedSteps"

        val req = object : JsonObjectRequest(
            Request.Method.POST,
            url,
            null,
            { res -> Log.d("EP_UPDATE_STEPS", "Saved steps: $res") },
            { err ->
                Log.e("EP_UPDATE_STEPS_ERR", "Error: ${err.message}")
            }
        ) {
            override fun getHeaders(): Map<String, String> {
                val headers = HashMap<String, String>()
                headers["Content-Type"] = "application/json"
                headers["Accept"] = "application/json"
                if (authToken.isNotEmpty()) {
                    headers["Authorization"] = "Bearer $authToken"
                }
                return headers
            }
        }.apply {
            retryPolicy = DefaultRetryPolicy(10000, 1, 1f)
            setShouldCache(false)
        }

        RequestQueueSingleton.getInstance(requireContext()).addToRequestQueue(req)
    }

    /* ------------------------------------------------------ */
    /*  Step dialogs                                          */
    /* ------------------------------------------------------ */

    private fun showStepDialog() {
        val ctx = requireContext()

        val dialogView = LayoutInflater.from(ctx)
            .inflate(R.layout.dialog_ep_step_edit, null, false)

        val tvStepNumber = dialogView.findViewById<TextView>(R.id.tvStepNumber)
        val tvStepLabel = dialogView.findViewById<TextView>(R.id.tvStepLabel)
        val etStepTitle = dialogView.findViewById<EditText>(R.id.etStepTitle)
        val etStepDesc = dialogView.findViewById<EditText>(R.id.etStepDescription)
        val etStepExpected = dialogView.findViewById<EditText>(R.id.etStepExpected)
        val btnRemove = dialogView.findViewById<MaterialButton>(R.id.btnRemoveStep)

        btnRemove.visibility = View.GONE

        val nextNo = steps.size + 1
        tvStepNumber.text = nextNo.toString()
        tvStepLabel.text = "Step $nextNo"

        MaterialAlertDialogBuilder(ctx)
            .setTitle("Add step")
            .setView(dialogView)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Add") { _, _ ->
                val sTitle = etStepTitle.text.toString().trim()
                val sDesc = etStepDesc.text.toString().trim()
                val sExp = etStepExpected.text.toString().trim()

                if (sTitle.isEmpty()) {
                    Toast.makeText(ctx, "Step title is required.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                val newStep = EmergencyStep(
                    id = null,
                    stepNo = nextNo,
                    title = sTitle,
                    description = sDesc,
                    expectedAction = sExp
                )
                steps.add(newStep)
                stepsAdapter.notifyItemInserted(steps.size - 1)
            }
            .show()
    }

    private fun showStepEditDialog(position: Int) {
        if (position !in steps.indices) return

        val ctx = requireContext()
        val current = steps[position]

        val dialogView = LayoutInflater.from(ctx)
            .inflate(R.layout.dialog_ep_step_edit, null, false)

        val tvStepNumber = dialogView.findViewById<TextView>(R.id.tvStepNumber)
        val tvStepLabel = dialogView.findViewById<TextView>(R.id.tvStepLabel)
        val etTitle = dialogView.findViewById<EditText>(R.id.etStepTitle)
        val etDesc = dialogView.findViewById<EditText>(R.id.etStepDescription)
        val etExpected = dialogView.findViewById<EditText>(R.id.etStepExpected)
        val btnRemove = dialogView.findViewById<MaterialButton>(R.id.btnRemoveStep)

        tvStepNumber.text = current.stepNo.toString()
        tvStepLabel.text = "Step ${current.stepNo}"
        etTitle.setText(current.title)
        etDesc.setText(current.description)
        etExpected.setText(current.expectedAction)

        val dialog = MaterialAlertDialogBuilder(ctx)
            .setView(dialogView)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                val newTitle = etTitle.text.toString().trim()
                val newDesc = etDesc.text.toString().trim()
                val newExpected = etExpected.text.toString().trim()

                if (newTitle.isEmpty()) {
                    Toast.makeText(ctx, "Step title is required.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                val updated = current.copy(
                    title = newTitle,
                    description = newDesc,
                    expectedAction = newExpected
                )
                steps[position] = updated
                stepsAdapter.notifyItemChanged(position)
            }
            .create()

        btnRemove.setOnClickListener {
            MaterialAlertDialogBuilder(ctx)
                .setTitle("Remove step")
                .setMessage("Are you sure you want to remove this step?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Remove") { _, _ ->
                    steps.removeAt(position)

                    steps.forEachIndexed { index, s ->
                        steps[index] = s.copy(stepNo = index + 1)
                    }

                    stepsAdapter.notifyDataSetChanged()
                    dialog.dismiss()
                }
                .show()
        }

        dialog.show()
    }

    /* ------------------------------------------------------ */
    /*  Helper functions                                      */
    /* ------------------------------------------------------ */

    private fun showLoading(isLoading: Boolean) {
        btnSaveChanges.isEnabled = !isLoading
        btnAddStep.isEnabled = !isLoading
        btnSaveChanges.text = if (isLoading) "Saving..." else "Save Changes"
    }

    /* ------------------------------------------------------ */
    /*  Steps adapter                                         */
    /* ------------------------------------------------------ */

    private class StepsAdapter(
        private val items: MutableList<EmergencyStep>,
        private val onStepClick: (position: Int) -> Unit
    ) : RecyclerView.Adapter<StepsAdapter.StepVH>() {

        inner class StepVH(v: View) : RecyclerView.ViewHolder(v) {
            val tvNumber: TextView = v.findViewById(R.id.tvStepNumber)
            val tvTitle: TextView = v.findViewById(R.id.tvStepTitle)
            val tvDesc: TextView = v.findViewById(R.id.tvStepDescription)
            val tvExpected: TextView = v.findViewById(R.id.tvStepExpected)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StepVH {
            val v = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_ep_step, parent, false)
            return StepVH(v)
        }

        override fun onBindViewHolder(holder: StepVH, position: Int) {
            val s = items[position]

            holder.tvNumber.text = s.stepNo.toString()
            holder.tvTitle.text = s.title.ifBlank { "No title" }
            holder.tvDesc.text = s.description.ifBlank { "No description" }
            holder.tvExpected.text =
                if (s.expectedAction.isNotBlank())
                    "Expected action: ${s.expectedAction}"
                else
                    "Expected action: —"

            holder.itemView.setOnClickListener {
                onStepClick(holder.bindingAdapterPosition)
            }
        }

        override fun getItemCount(): Int = items.size
    }
}