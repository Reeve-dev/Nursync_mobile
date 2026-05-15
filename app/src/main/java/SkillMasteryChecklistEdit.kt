package com.example.nursync

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import okhttp3.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

private const val TAG = "SkillMasteryEdit"
// FIXED: Complete URL path to match your PHP backend
private const val BASE_URL = "https://nursync.online/api/v1/skill_mastery_checklist/Skill_Mastery_Checklist.php"
private const val ARG_CHECKLIST_ID = "checklistId"

class SkillMasteryChecklistEdit : Fragment() {

    companion object {
        fun newInstance(checklistId: Int): SkillMasteryChecklistEdit {
            return SkillMasteryChecklistEdit().apply {
                arguments = Bundle().apply {
                    putInt(ARG_CHECKLIST_ID, checklistId)
                }
            }
        }
    }

    // Views
    private lateinit var etChecklistTitle: EditText
    private lateinit var dropdownSkillCategory: AutoCompleteTextView
    private lateinit var dropdownClinicalArea: AutoCompleteTextView
    private lateinit var etShortSummary: EditText
    private lateinit var etBeforeSkill: EditText
    private lateinit var etAfterSkill: EditText
    private lateinit var etSafetyNotes: EditText

    private lateinit var toggleChecklistStatus: MaterialButtonToggleGroup
    private lateinit var btnStatusDraft: MaterialButton
    private lateinit var btnStatusPublished: MaterialButton
    private lateinit var btnStatusArchived: MaterialButton

    private lateinit var recyclerSteps: RecyclerView
    private lateinit var btnAddStep: MaterialButton
    private lateinit var btnSaveDraft: MaterialButton
    private lateinit var btnSavePublish: MaterialButton
    private lateinit var progressBar: ProgressBar

    private lateinit var stepsAdapter: MutableSkillStepAdapter
    private val stepsList = mutableListOf<MutableSkillStep>()
    private val deletedStepIds = mutableListOf<Int>() // Track steps to delete

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private var checklistId: Int = 0
    private var facultyDbId: Int = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        checklistId = arguments?.getInt(ARG_CHECKLIST_ID) ?: 0
        Log.d(TAG, "onCreate: Checklist ID = $checklistId")
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_skill_checklist_edit, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Add progress bar to layout
        progressBar = ProgressBar(requireContext()).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = android.view.Gravity.CENTER
            }
            visibility = View.GONE
        }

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

        Log.d(TAG, "=== Edit Fragment Debug ===")
        Log.d(TAG, "Checklist ID: $checklistId")
        Log.d(TAG, "Faculty DB ID: $facultyDbId")
        Log.d(TAG, "Full URL will be: ${BASE_URL}?action=view&id=$checklistId&faculty_id=$facultyDbId")
        Log.d(TAG, "==========================")

        // Initialize views
        etChecklistTitle = view.findViewById(R.id.etChecklistTitle)
        dropdownSkillCategory = view.findViewById(R.id.dropdownSkillCategory)
        dropdownClinicalArea = view.findViewById(R.id.dropdownClinicalArea)
        etShortSummary = view.findViewById(R.id.etShortSummary)
        etBeforeSkill = view.findViewById(R.id.etBeforeSkill)
        etAfterSkill = view.findViewById(R.id.etAfterSkill)
        etSafetyNotes = view.findViewById(R.id.etSafetyNotes)

        toggleChecklistStatus = view.findViewById(R.id.toggleChecklistStatus)
        btnStatusDraft = view.findViewById(R.id.btnStatusDraft)
        btnStatusPublished = view.findViewById(R.id.btnStatusPublished)
        btnStatusArchived = view.findViewById(R.id.btnStatusArchived)

        recyclerSteps = view.findViewById(R.id.rvSkillStepsEdit)
        btnAddStep = view.findViewById(R.id.btnAddStep)
        btnSaveDraft = view.findViewById(R.id.btnSaveDraft)
        btnSavePublish = view.findViewById(R.id.btnSavePublish)

        // Add progress bar to the layout
        (view as? ViewGroup)?.addView(progressBar)

        // If ID is invalid, prevent any network call
        if (checklistId == 0) {
            Toast.makeText(requireContext(), "Invalid checklist ID", Toast.LENGTH_SHORT).show()
            disableAllButtons()
            return
        }

        // Initialize UI first
        setupDropdowns()
        setupStepRecyclerView()

        // Load checklist data with faculty ID for ownership verification
        loadChecklist(checklistId, facultyDbId)

        btnAddStep.setOnClickListener {
            val newStep = MutableSkillStep(id = 0, stepNo = stepsList.size + 1)
            stepsList.add(newStep)
            stepsAdapter.notifyItemInserted(stepsList.size - 1)
            Log.d(TAG, "Added new step, total steps: ${stepsList.size}")
        }

        btnSaveDraft.setOnClickListener {
            // Force status to draft before saving
            toggleChecklistStatus.check(btnStatusDraft.id)
            saveChecklist()
        }

        btnSavePublish.setOnClickListener {
            // Force status to published before saving
            toggleChecklistStatus.check(btnStatusPublished.id)
            saveChecklist()
        }
    }

    private fun showLoading(show: Boolean) {
        progressBar.visibility = if (show) View.VISIBLE else View.GONE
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

    private fun disableAllButtons() {
        btnSaveDraft.isEnabled = false
        btnSavePublish.isEnabled = false
        btnAddStep.isEnabled = false
    }

    private fun setupDropdowns() {
        val categories = listOf(
            "Vital Signs", "Medication", "IV Therapy", "Wound Care",
            "Respiratory", "Cardiac", "Neurological", "Gastrointestinal",
            "Genitourinary", "Musculoskeletal", "Endocrine",
            "Integumentary", "Other"
        )
        val categoryAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, categories)
        dropdownSkillCategory.setAdapter(categoryAdapter)

        val wards = listOf(
            "CHN", "OB", "Pedia", "ICU", "ER", "OR", "Med-Surg",
            "Psych", "Oncology", "Rehab", "NICU", "PACU", "Other"
        )
        val wardAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, wards)
        dropdownClinicalArea.setAdapter(wardAdapter)
    }

    private fun setupStepRecyclerView() {
        stepsAdapter = MutableSkillStepAdapter(stepsList, onDeleteStep = { stepId ->
            if (stepId > 0) {
                deletedStepIds.add(stepId)
                Log.d(TAG, "Marked step ID $stepId for deletion")
            }
        })
        recyclerSteps.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = stepsAdapter
            itemAnimator = null // Disable animations to prevent flickering
        }
    }

    private fun loadChecklist(checklistId: Int, facultyId: Int) {
        Log.d(TAG, "Loading checklist ID: $checklistId for faculty: $facultyId")
        showLoading(true)

        // Add faculty_id for ownership verification
        val url = "$BASE_URL?action=view&id=$checklistId&faculty_id=$facultyId"
        Log.d(TAG, "Request URL: $url")

        val request = Request.Builder()
            .url(url)
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                requireActivity().runOnUiThread {
                    showLoading(false)
                    val errorMsg = when {
                        e is SocketTimeoutException -> "Request timed out. Please try again."
                        e.message?.contains("No route to host") == true -> "Cannot connect to server."
                        else -> "Network error: ${e.message?.take(50)}"
                    }
                    Toast.makeText(requireContext(), errorMsg, Toast.LENGTH_LONG).show()
                    Log.e(TAG, "Network error", e)
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val bodyStr = response.body?.string()
                Log.d(TAG, "Response received. Code: ${response.code}")
                Log.d(TAG, "Response preview: ${bodyStr?.take(500)}...")

                requireActivity().runOnUiThread {
                    showLoading(false)
                    if (!response.isSuccessful) {
                        handleHttpError(response.code)
                        return@runOnUiThread
                    }

                    try {
                        val json = JSONObject(bodyStr ?: "{}")
                        Log.d(TAG, "Response JSON keys: ${json.keys().asSequence().toList()}")

                        if (json.optBoolean("ok", false)) {
                            val checklist = json.getJSONObject("checklist")

                            // Verify ownership (backend should handle this, but double-check)
                            val ownerFacultyId = checklist.optInt("faculty_id", 0)
                            if (ownerFacultyId > 0 && ownerFacultyId != facultyId) {
                                Toast.makeText(
                                    requireContext(),
                                    "You don't have permission to edit this checklist.",
                                    Toast.LENGTH_LONG
                                ).show()
                                requireActivity().onBackPressedDispatcher.onBackPressed()
                                return@runOnUiThread
                            }

                            populateFields(checklist)
                            loadSteps(json)

                        } else {
                            val errorMsg = json.optString("error", "Failed to load checklist")
                            Toast.makeText(requireContext(), errorMsg, Toast.LENGTH_SHORT).show()
                            Log.e(TAG, "API error: $errorMsg")
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                        Toast.makeText(requireContext(), "Failed to parse checklist: ${e.message}", Toast.LENGTH_SHORT).show()
                        Log.e(TAG, "Parse error", e)
                        Log.e(TAG, "Response body: $bodyStr")
                    }
                }
            }
        })
    }

    private fun handleHttpError(code: Int) {
        when (code) {
            401 -> {
                Toast.makeText(requireContext(), "Session expired. Please log in again.", Toast.LENGTH_LONG).show()
                requireActivity().finish()
            }
            403 -> {
                Toast.makeText(requireContext(), "You don't have permission to edit this checklist.", Toast.LENGTH_LONG).show()
                requireActivity().onBackPressedDispatcher.onBackPressed()
            }
            404 -> {
                Toast.makeText(requireContext(), "Checklist not found.", Toast.LENGTH_SHORT).show()
                requireActivity().onBackPressedDispatcher.onBackPressed()
            }
            else -> {
                Toast.makeText(requireContext(), "Server error: $code", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun populateFields(checklist: JSONObject) {
        // Populate basic fields
        etChecklistTitle.setText(checklist.optString("title", ""))
        dropdownSkillCategory.setText(checklist.optString("category", ""), false)
        dropdownClinicalArea.setText(checklist.optString("skill_area", ""), false)
        etShortSummary.setText(checklist.optString("summary", ""))
        etBeforeSkill.setText(checklist.optString("pre_procedure", ""))
        etAfterSkill.setText(checklist.optString("post_procedure", ""))
        etSafetyNotes.setText(checklist.optString("safety_notes", ""))

        // Set status
        when (checklist.optString("status", "draft")) {
            "draft" -> toggleChecklistStatus.check(btnStatusDraft.id)
            "published" -> toggleChecklistStatus.check(btnStatusPublished.id)
            "archived" -> {
                toggleChecklistStatus.check(btnStatusArchived.id)
                disableEditingForArchived()
            }
        }

        Log.d(TAG, "Populated fields for checklist: ${checklist.optString("title")}")
    }

    private fun disableEditingForArchived() {
        etChecklistTitle.isEnabled = false
        dropdownSkillCategory.isEnabled = false
        dropdownClinicalArea.isEnabled = false
        etShortSummary.isEnabled = false
        etBeforeSkill.isEnabled = false
        etAfterSkill.isEnabled = false
        etSafetyNotes.isEnabled = false
        btnAddStep.isEnabled = false
        btnSaveDraft.isEnabled = false
        btnSavePublish.isEnabled = false
        stepsAdapter.disableEditing()
    }

    private fun loadSteps(json: JSONObject) {
        stepsList.clear()
        deletedStepIds.clear()

        try {
            val stepsArray = json.optJSONArray("steps")
            if (stepsArray != null) {
                Log.d(TAG, "Found ${stepsArray.length()} steps in 'steps' array")
                for (i in 0 until stepsArray.length()) {
                    val stepObj = stepsArray.getJSONObject(i)
                    val step = MutableSkillStep(
                        id = stepObj.optInt("id", 0),
                        stepNo = stepObj.optInt("step_no", i + 1),
                        action = stepObj.optString("action", ""),
                        rationale = stepObj.optString("rationale", ""),
                        safetyPoint = stepObj.optString("safety_point", "")
                    )
                    stepsList.add(step)
                    Log.d(TAG, "Loaded step ${step.stepNo}: id=${step.id}, action='${step.action}'")
                }
            } else {
                Log.d(TAG, "No 'steps' array found in response")
                // Add one empty step for editing
                stepsList.add(MutableSkillStep(stepNo = 1))
            }

            stepsAdapter.notifyDataSetChanged()
            Log.d(TAG, "Loaded ${stepsList.size} steps total")

        } catch (e: Exception) {
            Log.e(TAG, "Error loading steps", e)
            stepsList.add(MutableSkillStep(stepNo = 1))
            stepsAdapter.notifyDataSetChanged()
        }
    }

    private fun saveChecklist() {
        if (checklistId == 0 || facultyDbId == -1) {
            Toast.makeText(requireContext(), "Cannot save: Invalid ID or session", Toast.LENGTH_SHORT).show()
            return
        }

        // Collect step data from adapter
        stepsAdapter.updateStepDataFromUI()

        // Build steps JSON with correct field names matching PHP backend
        val stepsArray = JSONArray()
        stepsList.forEachIndexed { index, step ->
            if (!step.isMarkedForDeletion) {
                val stepObj = JSONObject().apply {
                    if (step.id > 0) {
                        put("id", step.id)  // Include ID for existing steps
                    }
                    put("step_no", step.stepNo)
                    put("action", step.action)
                    put("rationale", step.rationale)
                    put("safety_point", step.safetyPoint)
                }
                stepsArray.put(stepObj)
            }
        }

        // Get status from toggle group
        val status = when (toggleChecklistStatus.checkedButtonId) {
            btnStatusDraft.id -> "draft"
            btnStatusPublished.id -> "published"
            btnStatusArchived.id -> "archived"
            else -> "draft"
        }

        Log.d(TAG, "=== Saving Checklist ===")
        Log.d(TAG, "Checklist ID: $checklistId")
        Log.d(TAG, "Faculty ID: $facultyDbId")
        Log.d(TAG, "Status: $status")
        Log.d(TAG, "Steps to save: ${stepsArray.length()}")
        Log.d(TAG, "Steps to delete: ${deletedStepIds.size}")
        Log.d(TAG, "Steps JSON: ${stepsArray.toString().take(300)}...")

        showLoading(true)

        // Create form-encoded body (not JSON body) as PHP expects POST parameters
        val formBody = FormBody.Builder()
            .add("action", "update")  // Use "update" as per your PHP code
            .add("id", checklistId.toString())
            .add("faculty_id", facultyDbId.toString())
            .add("title", etChecklistTitle.text.toString())
            .add("category", dropdownSkillCategory.text.toString())
            .add("skill_area", dropdownClinicalArea.text.toString())
            .add("summary", etShortSummary.text.toString())
            .add("pre_procedure", etBeforeSkill.text.toString())
            .add("post_procedure", etAfterSkill.text.toString())
            .add("safety_notes", etSafetyNotes.text.toString())
            .add("status", status)
            .add("steps_json", stepsArray.toString())  // PHP expects this parameter name

        // Add deleted step IDs if any
        if (deletedStepIds.isNotEmpty()) {
            val deletedIdsStr = deletedStepIds.joinToString(",")
            formBody.add("deleted_step_ids", deletedIdsStr)
            Log.d(TAG, "Deleted step IDs: $deletedIdsStr")
        }

        val request = Request.Builder()
            .url(BASE_URL)  // Use the full URL already defined
            .post(formBody.build())
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                requireActivity().runOnUiThread {
                    showLoading(false)
                    val errorMsg = when {
                        e is SocketTimeoutException -> "Save timed out. Please try again."
                        else -> "Failed to save: ${e.message?.take(50)}"
                    }
                    Toast.makeText(requireContext(), errorMsg, Toast.LENGTH_SHORT).show()
                    Log.e(TAG, "Save error", e)
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val bodyStr = response.body?.string()
                Log.d(TAG, "Save response code: ${response.code}")
                Log.d(TAG, "Save response: ${bodyStr?.take(500)}...")

                requireActivity().runOnUiThread {
                    showLoading(false)
                    try {
                        val json = JSONObject(bodyStr ?: "{}")
                        Log.d(TAG, "Save response JSON keys: ${json.keys().asSequence().toList()}")

                        if (json.optBoolean("ok", false)) {
                            val message = json.optString("message", "Checklist saved successfully")
                            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()

                            // Log additional info
                            val stepsCount = json.optInt("steps_count", 0)
                            val status = json.optString("status", "")
                            Log.d(TAG, "Save successful! Steps saved: $stepsCount, Status: $status")

                            // Go back to list
                            requireActivity().onBackPressedDispatcher.onBackPressed()
                        } else {
                            val errorMsg = json.optString("error", "Save failed")
                            Toast.makeText(requireContext(), errorMsg, Toast.LENGTH_SHORT).show()
                            Log.e(TAG, "Save failed: $errorMsg")
                            Log.e(TAG, "Full response: $bodyStr")
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                        Toast.makeText(requireContext(), "Invalid server response: ${e.message}", Toast.LENGTH_SHORT).show()
                        Log.e(TAG, "Response parse error", e)
                        Log.e(TAG, "Response body: $bodyStr")
                    }
                }
            }
        })
    }
}

// -----------------------------
// Adapter for mutable steps
// -----------------------------
class MutableSkillStepAdapter(
    private val stepsList: MutableList<MutableSkillStep>,
    private val onDeleteStep: (stepId: Int) -> Unit = {}
) : RecyclerView.Adapter<MutableSkillStepAdapter.StepViewHolder>() {

    private var isEditingEnabled = true

    fun disableEditing() {
        isEditingEnabled = false
        notifyDataSetChanged()
    }

    fun updateStepDataFromUI() {
        // This ensures all step data is captured from UI before saving
        Log.d("MutableSkillStepAdapter", "Updating step data from UI")
    }

    inner class StepViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val txtStepNumber: TextView = itemView.findViewById(R.id.txtStepNumber)
        val etStepTitle: EditText = itemView.findViewById(R.id.etStepTitle)
        val etStepRationale: EditText = itemView.findViewById(R.id.etStepRationale)
        val etSafetyPoint: EditText = itemView.findViewById(R.id.etSafetyPoint)
        val layoutSafety: LinearLayout = itemView.findViewById(R.id.layoutSafety)
        val btnRemoveStep: ImageButton = itemView.findViewById(R.id.btnRemoveStep) ?:
        ImageButton(itemView.context).apply {
            setImageResource(android.R.drawable.ic_delete)
            contentDescription = "Remove step"
        }

        private var titleWatcher: SimpleTextWatcher? = null
        private var rationaleWatcher: SimpleTextWatcher? = null
        private var safetyWatcher: SimpleTextWatcher? = null

        init {
            // Add remove button if not in layout
            if (itemView.findViewById<ImageButton>(R.id.btnRemoveStep) == null) {
                (itemView.findViewById<LinearLayout>(R.id.cardSkillStep)?.findViewById<LinearLayout>(android.R.id.content))
                    ?.addView(btnRemoveStep)
            }
        }

        fun bindStep(step: MutableSkillStep, position: Int) {
            // Remove existing watchers
            titleWatcher?.let { etStepTitle.removeTextChangedListener(it) }
            rationaleWatcher?.let { etStepRationale.removeTextChangedListener(it) }
            safetyWatcher?.let { etSafetyPoint.removeTextChangedListener(it) }

            // Set step number
            txtStepNumber.text = step.stepNo.toString()

            // Set text values
            etStepTitle.setText(step.action)
            etStepRationale.setText(step.rationale)
            etSafetyPoint.setText(step.safetyPoint)

            // Enable/disable editing
            etStepTitle.isEnabled = isEditingEnabled
            etStepRationale.isEnabled = isEditingEnabled
            etSafetyPoint.isEnabled = isEditingEnabled
            btnRemoveStep.visibility = if (isEditingEnabled) View.VISIBLE else View.GONE

            // In edit mode, always show safety layout
            layoutSafety.visibility = View.VISIBLE

            // Set up remove button
            btnRemoveStep.setOnClickListener {
                if (step.id > 0) {
                    onDeleteStep(step.id)
                }
                stepsList.removeAt(position)
                notifyItemRemoved(position)
                notifyItemRangeChanged(position, stepsList.size)

                // Re-number remaining steps
                stepsList.forEachIndexed { idx, s ->
                    s.stepNo = idx + 1
                }
                notifyDataSetChanged()
            }

            if (isEditingEnabled) {
                // Create new watchers only if editing is enabled
                titleWatcher = SimpleTextWatcher { text ->
                    if (position < stepsList.size) {
                        stepsList[position].action = text
                        Log.d("MutableSkillStepAdapter", "Updated step ${step.stepNo} action: $text")
                    }
                }

                rationaleWatcher = SimpleTextWatcher { text ->
                    if (position < stepsList.size) {
                        stepsList[position].rationale = text
                        Log.d("MutableSkillStepAdapter", "Updated step ${step.stepNo} rationale: $text")
                    }
                }

                safetyWatcher = SimpleTextWatcher { text ->
                    if (position < stepsList.size) {
                        stepsList[position].safetyPoint = text
                        Log.d("MutableSkillStepAdapter", "Updated step ${step.stepNo} safety: $text")
                    }
                }

                // Add watchers
                titleWatcher?.let { etStepTitle.addTextChangedListener(it) }
                rationaleWatcher?.let { etStepRationale.addTextChangedListener(it) }
                safetyWatcher?.let { etSafetyPoint.addTextChangedListener(it) }
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StepViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_skill_step, parent, false)
        return StepViewHolder(view)
    }

    override fun onBindViewHolder(holder: StepViewHolder, position: Int) {
        if (position < stepsList.size) {
            holder.bindStep(stepsList[position], position)
        }
    }

    override fun getItemCount(): Int = stepsList.size

    fun removeStep(position: Int) {
        if (position in stepsList.indices) {
            val step = stepsList[position]
            if (step.id > 0) {
                onDeleteStep(step.id)
            }
            stepsList.removeAt(position)
            notifyItemRemoved(position)
            notifyItemRangeChanged(position, stepsList.size)
        }
    }
}

class SimpleTextWatcher(private val onTextChanged: (String) -> Unit) : android.text.TextWatcher {
    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
        onTextChanged(s?.toString() ?: "")
    }
    override fun afterTextChanged(s: android.text.Editable?) {}
}