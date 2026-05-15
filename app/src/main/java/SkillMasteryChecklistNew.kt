package com.example.nursync.skillmastery

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.fragment.app.Fragment
import com.android.volley.DefaultRetryPolicy
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.toolbox.StringRequest
import com.android.volley.toolbox.Volley
import com.example.nursync.AuthHelper
import com.example.nursync.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * SkillMasteryChecklistNew.kt
 *
 * Creates or updates a Skill Mastery Checklist using:
 *   /api/v1/skill_mastery_checklist/Skill_Mastery_Checklist.php
 *
 * Supported actions (backend expected):
 *   - action=create  (new record)
 *   - action=edit    (update existing, requires id)
 *   - action=view    (load existing for editing)
 *
 * UI is backed by: res/layout/skill_checklist_new.xml (your provided design)
 */
class SkillMasteryChecklistNew : Fragment() {

    companion object {
        private const val TAG = "SkillMasteryNew"
        private const val ARG_CHECKLIST_ID = "arg_checklist_id"

        fun newInstance(checklistId: Int? = null): SkillMasteryChecklistNew {
            return SkillMasteryChecklistNew().apply {
                arguments = Bundle().apply {
                    if (checklistId != null) putInt(ARG_CHECKLIST_ID, checklistId)
                }
            }
        }
    }

    // ---------- Views ----------
    private lateinit var btnSaveDraft: MaterialButton
    private lateinit var btnSavePublish: MaterialButton
    private lateinit var progressBar: ProgressBar
    private lateinit var tilTitle: TextInputLayout
    private lateinit var etTitle: TextInputEditText

    private lateinit var tilCategory: TextInputLayout
    private lateinit var ddCategory: AutoCompleteTextView

    private lateinit var tilStatus: TextInputLayout
    private lateinit var ddStatus: AutoCompleteTextView

    private lateinit var tilArea: TextInputLayout
    private lateinit var ddArea: AutoCompleteTextView

    private lateinit var tilSummary: TextInputLayout
    private lateinit var etSummary: TextInputEditText

    private lateinit var tilBefore: TextInputLayout
    private lateinit var etBefore: TextInputEditText

    private lateinit var tilAfter: TextInputLayout
    private lateinit var etAfter: TextInputEditText

    private lateinit var tilSafety: TextInputLayout
    private lateinit var etSafety: TextInputEditText

    // Steps related views - FIXED: Initialize them properly
    private lateinit var btnAddStep: MaterialButton
    private lateinit var stepsContainer: LinearLayout
    private lateinit var stepsLabel: TextView

    // ---------- State ----------
    private var checklistId: Int? = null
    private lateinit var requestQueue: RequestQueue
    private var facultyDbId: Int = -1
    private var isLoading: Boolean = false

    // Store steps data and their views
    private val stepsList = mutableListOf<StepData>()
    private val stepViews = mutableMapOf<Int, View>() // Map step number to View

    data class StepData(
        val id: Int = 0, // 0 = new step, >0 = existing step
        var stepNo: Int = 0,
        var action: String = "",
        var rationale: String = "",
        var safetyPoint: String = ""
    )

    // endpoint base (matching your earlier usage)
    private val BASE_URL =
        "https://nursync.online/api/v1/skill_mastery_checklist/Skill_Mastery_Checklist.php"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        checklistId = arguments?.getInt(ARG_CHECKLIST_ID)?.takeIf { it > 0 }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.skill_checklist_new, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Check authentication first
        if (!AuthHelper.isLoggedIn(requireContext())) {
            Toast.makeText(
                requireContext(),
                "Session expired. Please log in again.",
                Toast.LENGTH_LONG
            ).show()
            requireActivity().finish()
            return
        }

        // Get faculty ID using standardized helper
        facultyDbId = AuthHelper.getCurrentFacultyId(requireContext())
        if (facultyDbId == -1) {
            Toast.makeText(
                requireContext(),
                "Unable to verify user identity. Please log in again.",
                Toast.LENGTH_LONG
            ).show()
            requireActivity().finish()
            return
        }

        Log.d(TAG, "=== New/Edit Checklist Debug ===")
        Log.d(TAG, "Checklist ID: ${checklistId ?: "NEW"}")
        Log.d(TAG, "Faculty DB ID: $facultyDbId")
        Log.d(TAG, "===============================")

        requestQueue = Volley.newRequestQueue(requireContext())

        bindViews(view)
        initDropdowns()
        initButtons()
        setupStepsUI()

        // If we are editing an existing checklist, load it and prefill.
        checklistId?.let { loadChecklistForEdit(it) }
    }

    // ----------------------------
    // View binding - FIXED SIMPLIFIED VERSION
    // ----------------------------
    private fun bindViews(root: View) {
        // Initialize all views that exist in your layout
        btnSaveDraft = root.findViewById(R.id.btnSaveDraft)
        btnSavePublish = root.findViewById(R.id.btnSavePublish)
        progressBar = root.findViewById(R.id.progressBar)

        tilTitle = root.findViewById(R.id.tilChecklistTitle)
        etTitle = root.findViewById(R.id.etChecklistTitle)

        tilCategory = root.findViewById(R.id.tilSkillCategory)
        ddCategory = root.findViewById(R.id.dropdownSkillCategory)

        tilStatus = root.findViewById(R.id.tilInitialStatus)
        ddStatus = root.findViewById(R.id.dropdownInitialStatus)

        tilArea = root.findViewById(R.id.tilClinicalArea)
        ddArea = root.findViewById(R.id.dropdownClinicalArea)

        tilSummary = root.findViewById(R.id.tilShortSummary)
        etSummary = root.findViewById(R.id.etShortSummary)

        tilBefore = root.findViewById(R.id.tilBeforeSkill)
        etBefore = root.findViewById(R.id.etBeforeSkill)

        tilAfter = root.findViewById(R.id.tilAfterSkill)
        etAfter = root.findViewById(R.id.etAfterSkill)

        tilSafety = root.findViewById(R.id.tilSafetyNotes)
        etSafety = root.findViewById(R.id.etSafetyNotes)

        // FIXED: Find views in the layout - DO NOT create them programmatically
        // Add these to your skill_checklist_new.xml or handle differently
        stepsLabel = TextView(requireContext()).apply {
            text = "Skill Steps (Break down the procedure)"
            setTextAppearance(android.R.style.TextAppearance_Medium)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        stepsContainer = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        btnAddStep = MaterialButton(requireContext()).apply {
            text = "+ Add Step"
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener { addNewStepUI() }
        }

        // FIXED: Find the parent layout and add steps UI manually
        try {
            // Get the main LinearLayout from your XML
            // First find the NestedScrollView
            val nestedScrollView = root.findViewById<androidx.core.widget.NestedScrollView>(android.R.id.content)

            if (nestedScrollView != null) {
                // Get the LinearLayout inside the NestedScrollView
                val mainLayout = nestedScrollView.getChildAt(0) as? LinearLayout

                mainLayout?.let { layout ->
                    // Find the LinearLayout containing the action buttons
                    var buttonContainer: LinearLayout? = null
                    var buttonContainerIndex = -1

                    for (i in 0 until layout.childCount) {
                        val child = layout.getChildAt(i)
                        if (child is LinearLayout) {
                            // Check if this is the button container
                            if (child.findViewById<MaterialButton>(R.id.btnSaveDraft) != null) {
                                buttonContainer = child
                                buttonContainerIndex = i
                                break
                            }
                        }
                    }

                    if (buttonContainerIndex != -1) {
                        // Insert steps UI before the button container
                        layout.addView(stepsLabel, buttonContainerIndex)
                        layout.addView(stepsContainer, buttonContainerIndex + 1)
                        layout.addView(btnAddStep, buttonContainerIndex + 2)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error adding steps UI: ${e.message}")
            // Don't crash - just log the error
        }

        Log.d(TAG, "All views bound successfully")
    }

    // ----------------------------
    // Setup steps UI - SIMPLIFIED
    // ----------------------------
    private fun setupStepsUI() {
        // If editing, steps will be loaded from API
        // For new checklist, add one empty step by default
        if (checklistId == null) {
            addNewStepUI()
        }
    }

    private fun addNewStepUI() {
        val stepNumber = stepsList.size + 1
        val stepData = StepData(stepNo = stepNumber)
        stepsList.add(stepData)

        inflateStepView(stepData)

        Log.d(TAG, "Added step #$stepNumber, total steps: ${stepsList.size}")
        Toast.makeText(requireContext(), "Step $stepNumber added", Toast.LENGTH_SHORT).show()
    }

    private fun inflateStepView(stepData: StepData) {
        val inflater = LayoutInflater.from(requireContext())
        val stepView = inflater.inflate(R.layout.item_skill_step, stepsContainer, false)

        // Bind views
        val txtStepNumber = stepView.findViewById<TextView>(R.id.txtStepNumber)
        val etStepTitle = stepView.findViewById<EditText>(R.id.etStepTitle)
        val etStepRationale = stepView.findViewById<EditText>(R.id.etStepRationale)
        val etSafetyPoint = stepView.findViewById<EditText>(R.id.etSafetyPoint)

        // Set data
        txtStepNumber.text = stepData.stepNo.toString()
        etStepTitle.setText(stepData.action)
        etStepRationale.setText(stepData.rationale)
        etSafetyPoint.setText(stepData.safetyPoint)

        // Add listeners to update step data
        etStepTitle.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable?) {
                stepData.action = s.toString()
                Log.d(TAG, "Updated step ${stepData.stepNo} action: ${stepData.action}")
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        etStepRationale.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable?) {
                stepData.rationale = s.toString()
                Log.d(TAG, "Updated step ${stepData.stepNo} rationale: ${stepData.rationale}")
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        etSafetyPoint.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable?) {
                stepData.safetyPoint = s.toString()
                Log.d(TAG, "Updated step ${stepData.stepNo} safety: ${stepData.safetyPoint}")
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        // Add remove button functionality
        stepView.findViewById<ImageButton>(R.id.btnRemoveStep)?.setOnClickListener {
            removeStepUI(stepData.stepNo)
        }

        // If no remove button in layout, add one
        if (stepView.findViewById<ImageButton>(R.id.btnRemoveStep) == null) {
            val btnRemove = ImageButton(requireContext()).apply {
                setImageResource(android.R.drawable.ic_delete)
                contentDescription = "Remove step"
                setOnClickListener { removeStepUI(stepData.stepNo) }
            }
            stepView.findViewById<LinearLayout>(R.id.cardSkillStep)?.addView(btnRemove)
        }

        // Store reference
        stepViews[stepData.stepNo] = stepView
        stepsContainer.addView(stepView)

        Log.d(TAG, "Inflated UI for step #${stepData.stepNo}")
    }

    private fun removeStepUI(stepNo: Int) {
        stepViews[stepNo]?.let { view ->
            stepsContainer.removeView(view)
            stepViews.remove(stepNo)
        }

        // Remove from list
        stepsList.removeAll { it.stepNo == stepNo }

        // Re-number remaining steps
        for ((index, step) in stepsList.withIndex()) {
            step.stepNo = index + 1
            stepViews[step.stepNo]?.findViewById<TextView>(R.id.txtStepNumber)?.text = step.stepNo.toString()
        }

        Log.d(TAG, "Removed step #$stepNo, remaining steps: ${stepsList.size}")
        Toast.makeText(requireContext(), "Step removed", Toast.LENGTH_SHORT).show()
    }

    // ----------------------------
    // Prepare steps JSON for API
    // ----------------------------
    private fun prepareStepsJson(): String {
        val stepsArray = JSONArray()

        // Update step data from UI before preparing JSON
        updateStepDataFromUI()

        for (step in stepsList) {
            val stepJson = JSONObject().apply {
                if (step.id > 0) {
                    put("id", step.id) // For updating existing steps
                }
                put("step_no", step.stepNo)
                put("action", step.action)
                put("rationale", step.rationale)
                put("safety_point", step.safetyPoint)
            }
            stepsArray.put(stepJson)
        }

        val jsonString = stepsArray.toString()
        Log.d(TAG, "Prepared steps JSON: $jsonString")
        Log.d(TAG, "Total steps to send: ${stepsList.size}")

        return jsonString
    }

    private fun updateStepDataFromUI() {
        for (step in stepsList) {
            stepViews[step.stepNo]?.let { view ->
                val etStepTitle = view.findViewById<EditText>(R.id.etStepTitle)
                val etStepRationale = view.findViewById<EditText>(R.id.etStepRationale)
                val etSafetyPoint = view.findViewById<EditText>(R.id.etSafetyPoint)

                step.action = etStepTitle.text.toString().trim()
                step.rationale = etStepRationale.text.toString().trim()
                step.safetyPoint = etSafetyPoint.text.toString().trim()

                Log.d(TAG, "Step ${step.stepNo} data updated from UI")
            }
        }
    }

    // ----------------------------
    // Load steps from API response
    // ----------------------------
    private fun loadStepsFromJson(stepsJson: JSONArray?) {
        stepsList.clear()
        stepsContainer.removeAllViews()
        stepViews.clear()

        stepsJson?.let { jsonArray ->
            for (i in 0 until jsonArray.length()) {
                try {
                    val stepObj = jsonArray.getJSONObject(i)
                    val step = StepData(
                        id = stepObj.optInt("id", 0),
                        stepNo = stepObj.optInt("step_no", i + 1),
                        action = stepObj.optString("action", ""),
                        rationale = stepObj.optString("rationale", ""),
                        safetyPoint = stepObj.optString("safety_point", "")
                    )
                    stepsList.add(step)
                    Log.d(TAG, "Loaded step #${step.stepNo} with ID: ${step.id}, Action: ${step.action}")
                } catch (e: JSONException) {
                    Log.e(TAG, "Error parsing step $i", e)
                }
            }
        }

        Log.d(TAG, "Loaded ${stepsList.size} steps from API")

        // Create UI for loaded steps
        for (step in stepsList.sortedBy { it.stepNo }) {
            inflateStepView(step)
        }
    }

    // ----------------------------
    // Dropdown data (safe defaults)
    // ----------------------------
    private fun initDropdowns() {
        // These lists can be replaced later with dynamic data from your backend.
        val categories = listOf(
            "Vital Signs",
            "Medication",
            "Assessment",
            "Wound Care",
            "IV Therapy",
            "Documentation",
            "Emergency/Resuscitation",
            "Cardiac Care",
            "Respiratory Care",
            "Neurological Care",
            "Gastrointestinal Care",
            "Genitourinary Care",
            "Musculoskeletal Care",
            "Endocrine Care",
            "Integumentary Care",
            "Other"
        )
        ddCategory.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, categories)
        )

        val statuses = listOf("draft", "published")
        ddStatus.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, statuses)
        )
        ddStatus.setText("draft", false) // default

        val wards = listOf(
            "Medical-Surgical (MS)",
            "ER",
            "ICU",
            "OB",
            "Pediatrics",
            "OR",
            "Oncology",
            "Psychiatry",
            "CHN",
            "Rehab",
            "NICU",
            "PACU",
            "Other"
        )
        ddArea.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, wards)
        )
    }

    // ----------------------------
    // Buttons
    // ----------------------------
    private fun initButtons() {
        btnSaveDraft.setOnClickListener {
            if (!isLoading) {
                submitChecklist(status = "draft")
            }
        }

        btnSavePublish.setOnClickListener {
            if (!isLoading) {
                submitChecklist(status = "published")
            }
        }
    }

    private fun showLoading(show: Boolean) {
        progressBar.visibility = if (show) View.VISIBLE else View.GONE
        isLoading = show
        btnSaveDraft.isEnabled = !show
        btnSavePublish.isEnabled = !show
        btnAddStep.isEnabled = !show

        if (show) {
            btnSaveDraft.text = "Saving..."
            btnSavePublish.text = "Saving..."
        } else {
            btnSaveDraft.text = "Save as Draft"
            btnSavePublish.text = "Save & Publish"
        }
    }

    // ----------------------------
    // Load existing (edit mode) - UPDATED TO LOAD STEPS
    // ----------------------------
    private fun loadChecklistForEdit(id: Int) {
        showLoading(true)

        // Include faculty_id for ownership verification
        val url = "$BASE_URL?action=view&id=$id&faculty_id=$facultyDbId"

        Log.d(TAG, "Loading checklist from: $url")
        Log.d(TAG, "Full URL: $url")

        val req = StringRequest(
            Request.Method.GET,
            url,
            { response ->
                showLoading(false)
                try {
                    Log.d(TAG, "Raw response length: ${response.length}")
                    Log.d(TAG, "Response preview: ${response.take(500)}...")

                    val json = JSONObject(trimToJson(response))

                    Log.d(TAG, "Response JSON keys: ${json.keys().asSequence().toList()}")
                    Log.d(TAG, "Response ok: ${json.optBoolean("ok", false)}")

                    if (!json.optBoolean("ok", false)) {
                        val errorMsg = json.optString("error", "Failed to load checklist.")
                        Toast.makeText(requireContext(), errorMsg, Toast.LENGTH_SHORT).show()
                        Log.e(TAG, "API error: $errorMsg")
                        return@StringRequest
                    }

                    val checklist = json.getJSONObject("checklist")
                    Log.d(TAG, "Checklist loaded, ID: ${checklist.optInt("id")}, Title: ${checklist.optString("title")}")

                    // Verify ownership (backend should handle this, but double-check)
                    val ownerFacultyId = checklist.optInt("faculty_id", 0)
                    if (ownerFacultyId > 0 && ownerFacultyId != facultyDbId) {
                        Toast.makeText(
                            requireContext(),
                            "You don't have permission to edit this checklist.",
                            Toast.LENGTH_LONG
                        ).show()
                        requireActivity().onBackPressedDispatcher.onBackPressed()
                        return@StringRequest
                    }

                    // Prefill fields (use safe fallbacks)
                    etTitle.setText(checklist.optString("title", ""))
                    etSummary.setText(checklist.optString("summary", ""))

                    val cat = checklist.optString("category", "")
                    if (cat.isNotBlank()) ddCategory.setText(cat, false)

                    val area = checklist.optString("skill_area", "")
                    if (area.isNotBlank()) ddArea.setText(area, false)

                    val status = checklist.optString("status", "draft").lowercase()
                    ddStatus.setText(status, false)

                    etBefore.setText(checklist.optString("pre_procedure", ""))
                    etAfter.setText(checklist.optString("post_procedure", ""))
                    etSafety.setText(checklist.optString("safety_notes", ""))

                    // Load steps if available
                    if (json.has("steps")) {
                        val stepsJson = json.optJSONArray("steps")
                        Log.d(TAG, "Found ${stepsJson?.length() ?: 0} steps in response")
                        loadStepsFromJson(stepsJson)
                    } else {
                        Log.d(TAG, "No steps found in response")
                        // Add one empty step by default
                        addNewStepUI()
                    }

                    Log.d(TAG, "Successfully loaded checklist for editing")

                } catch (e: JSONException) {
                    Toast.makeText(requireContext(), "Parse error loading checklist.", Toast.LENGTH_SHORT).show()
                    Log.e(TAG, "JSON parse error", e)
                    Log.e(TAG, "Response that failed: $response")
                } catch (e: Exception) {
                    Toast.makeText(requireContext(), "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                    Log.e(TAG, "Load error", e)
                }
            },
            { err ->
                showLoading(false)
                handleVolleyError(err)
            }
        ).apply {
            retryPolicy = DefaultRetryPolicy(
                30000, // 30 seconds timeout
                DefaultRetryPolicy.DEFAULT_MAX_RETRIES,
                DefaultRetryPolicy.DEFAULT_BACKOFF_MULT
            )
        }

        requestQueue.add(req)
    }

    // ----------------------------
    // Submit create/update - UPDATED TO INCLUDE STEPS
    // ----------------------------
    private fun submitChecklist(status: String) {
        val title = etTitle.text?.toString()?.trim() ?: ""
        if (title.isEmpty()) {
            tilTitle.error = "Title is required"
            etTitle.requestFocus()
            return
        } else {
            tilTitle.error = null
        }

        val category = ddCategory.text?.toString()?.trim() ?: ""
        val area = ddArea.text?.toString()?.trim() ?: ""
        val summary = etSummary.text?.toString()?.trim() ?: ""
        val pre = etBefore.text?.toString()?.trim() ?: ""
        val post = etAfter.text?.toString()?.trim() ?: ""
        val safety = etSafety.text?.toString()?.trim() ?: ""

        // Prepare steps JSON
        val stepsJson = prepareStepsJson()

        // Determine action (create vs edit)
        val isEdit = checklistId != null && checklistId!! > 0
        val action = if (isEdit) "edit" else "create"

        showLoading(true)

        Log.d(TAG, "=== Submitting Checklist ===")
        Log.d(TAG, "Action: $action")
        Log.d(TAG, "Title: $title")
        Log.d(TAG, "Faculty ID: $facultyDbId")
        Log.d(TAG, "Status: $status")
        Log.d(TAG, "Steps count: ${stepsList.size}")
        Log.d(TAG, "Steps JSON length: ${stepsJson.length}")

        val request = object : StringRequest(
            Method.POST,
            BASE_URL,
            { response ->
                Log.d(TAG, "Submit response length: ${response.length}")
                Log.d(TAG, "Submit response preview: ${response.take(500)}...")
                showLoading(false)
                handleSubmitResponse(response, isEdit)
            },
            { err ->
                showLoading(false)
                handleVolleyError(err)
            }
        ) {
            override fun getParams(): MutableMap<String, String> {
                val params = HashMap<String, String>()
                params["action"] = action
                params["title"] = title
                params["category"] = category
                params["skill_area"] = area
                params["summary"] = summary
                params["pre_procedure"] = pre
                params["post_procedure"] = post
                params["safety_notes"] = safety
                params["status"] = status
                params["faculty_id"] = facultyDbId.toString() // Always send faculty ID

                // Add steps JSON (your PHP expects this parameter)
                params["steps_json"] = stepsJson

                if (isEdit) {
                    params["id"] = checklistId!!.toString()
                    // For edit, you might want to send deleted_step_ids if you have that functionality
                    // params["deleted_step_ids"] = getDeletedStepIds()
                }

                Log.d(TAG, "Submitting ${params.size} parameters")
                Log.d(TAG, "Steps JSON preview: ${stepsJson.take(200)}...")

                return params
            }

            override fun getHeaders(): MutableMap<String, String> {
                val headers = HashMap<String, String>()
                headers["Content-Type"] = "application/x-www-form-urlencoded"
                return headers
            }
        }.apply {
            retryPolicy = DefaultRetryPolicy(
                30000, // 30 seconds timeout
                DefaultRetryPolicy.DEFAULT_MAX_RETRIES,
                DefaultRetryPolicy.DEFAULT_BACKOFF_MULT
            )
        }

        requestQueue.add(request)
    }

    private fun handleSubmitResponse(response: String, isEdit: Boolean) {
        try {
            val json = JSONObject(trimToJson(response))
            val ok = json.optBoolean("ok", false)
            val message = json.optString("message", if (ok) "Saved successfully." else "Save failed.")

            Log.d(TAG, "Submit response - ok: $ok, message: $message")
            Log.d(TAG, "Full response keys: ${json.keys().asSequence().toList()}")

            if (ok) {
                Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
                Log.d(TAG, "Checklist ${if (isEdit) "updated" else "created"} successfully")

                // Log additional info if available
                val checklistId = json.optInt("checklist_id", 0)
                val stepsCount = json.optInt("steps_count", 0)
                val status = json.optString("status", "")

                if (checklistId > 0) {
                    Log.d(TAG, "New checklist ID: $checklistId")
                }
                if (stepsCount > 0) {
                    Log.d(TAG, "Steps saved: $stepsCount")
                }
                if (status.isNotBlank()) {
                    Log.d(TAG, "Checklist status: $status")
                }

                // Navigate back or to detail view
                if (isEdit) {
                    // For edit, go back to list
                    requireActivity().onBackPressedDispatcher.onBackPressed()
                } else {
                    // For create, optionally go to detail or back to list
                    // Get new ID if returned
                    val newId = json.optInt("id", 0)
                    if (newId > 0) {
                        // Could navigate to detail view
                        Toast.makeText(requireContext(), "Checklist created with ID: $newId", Toast.LENGTH_SHORT).show()
                    }
                    requireActivity().onBackPressedDispatcher.onBackPressed()
                }
            } else {
                // Show specific error if available
                val errorDetail = json.optString("error", "")
                val errorMsg = if (errorDetail.isNotBlank()) errorDetail else message
                Toast.makeText(requireContext(), errorMsg, Toast.LENGTH_LONG).show()
                Log.e(TAG, "Save failed: $errorMsg")
                Log.e(TAG, "Error detail: $errorDetail")
            }
        } catch (e: JSONException) {
            Toast.makeText(requireContext(), "Unexpected response from server.", Toast.LENGTH_SHORT).show()
            Log.e(TAG, "Parse error in submit response", e)
            Log.e(TAG, "Response that failed: $response")
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "Error: ${e.message}", Toast.LENGTH_SHORT).show()
            Log.e(TAG, "Submit error", e)
        }
    }

    private fun handleVolleyError(error: com.android.volley.VolleyError) {
        Log.e(TAG, "Volley error", error)

        // Log network response details if available
        error.networkResponse?.let { response ->
            Log.e(TAG, "Network response code: ${response.statusCode}")
            Log.e(TAG, "Network response headers: ${response.headers}")
            try {
                val responseBody = String(response.data, Charsets.UTF_8)
                Log.e(TAG, "Network response body: $responseBody")
            } catch (e: Exception) {
                Log.e(TAG, "Could not read response body", e)
            }
        }

        val errorMsg = when {
            error.networkResponse != null -> {
                when (error.networkResponse.statusCode) {
                    401 -> "Session expired. Please log in again."
                    403 -> "You don't have permission to perform this action."
                    404 -> "Resource not found."
                    422 -> "Validation error. Please check your inputs."
                    500 -> "Server error. Please try again later."
                    else -> "Server error (${error.networkResponse.statusCode})"
                }
            }
            error.message?.contains("NoConnectionError") == true ||
                    error.message?.contains("UnknownHostException") == true -> {
                "No internet connection. Please check your network."
            }
            error.message?.contains("TimeoutError") == true ||
                    error.message?.contains("SocketTimeoutException") == true -> {
                "Request timed out. Please try again."
            }
            else -> "Network error: ${error.message?.take(50)}"
        }

        Toast.makeText(requireContext(), errorMsg, Toast.LENGTH_LONG).show()

        // If unauthorized, finish activity
        if (error.networkResponse?.statusCode in listOf(401, 403)) {
            requireActivity().finish()
        }
    }

    // ----------------------------
    // Helpers
    // ----------------------------
    private fun trimToJson(raw: String): String {
        // Some PHP endpoints may prepend BOM or whitespace/html; this extracts the JSON object part.
        val idx = raw.indexOf('{')
        return if (idx >= 0) raw.substring(idx) else raw
    }

    override fun onDestroyView() {
        super.onDestroyView()
        if (::requestQueue.isInitialized) {
            requestQueue.cancelAll { true }
        }
    }
}