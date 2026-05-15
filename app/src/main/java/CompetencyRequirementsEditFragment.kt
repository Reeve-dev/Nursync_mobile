package com.example.nursync

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.android.volley.Request
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import org.json.JSONArray
import org.json.JSONObject
import java.util.*

/* ============================================================
 *   SIMPLE AUTH FUNCTIONS
 * ============================================================ */

private fun getCurrentFacultyId(context: android.content.Context): Int {
    val prefs = context.getSharedPreferences("MyAppPref", android.content.Context.MODE_PRIVATE)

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
            default
        }
    }

    val userId = safeGetInt("userId", -1)
    if (userId > 0) {
        Log.d("COMPETENCY_EDIT", "✓ Using userId: $userId")
        return userId
    }

    val user_id = safeGetInt("user_id", -1)
    if (user_id > 0) {
        Log.d("COMPETENCY_EDIT", "✓ Using user_id: $user_id")
        return user_id
    }

    val keyUserId = safeGetInt("KEY_USER_ID", -1)
    if (keyUserId > 0) {
        Log.d("COMPETENCY_EDIT", "✓ Using KEY_USER_ID: $keyUserId")
        return keyUserId
    }

    val faculty_id = safeGetInt("faculty_id", -1)
    if (faculty_id > 0) {
        Log.d("COMPETENCY_EDIT", "✓ Using faculty_id: $faculty_id")
        return faculty_id
    }

    val facultyId = safeGetInt("facultyId", -1)
    if (facultyId > 0) {
        Log.d("COMPETENCY_EDIT", "✓ Using facultyId: $facultyId")
        return facultyId
    }

    Log.e("COMPETENCY_EDIT", "✗ No valid faculty ID found")
    return -1
}

private fun getAuthToken(context: android.content.Context): String? {
    val prefs = context.getSharedPreferences("MyAppPref", android.content.Context.MODE_PRIVATE)
    return prefs.getString("authToken", null)
}

/* ============================================================
 *   FRAGMENT
 * ============================================================ */

class CompetencyRequirementsEditFragment : Fragment() {

    companion object {
        private const val ARG_COMPETENCY_ID = "competency_id"
        fun newInstance(competencyId: Int): CompetencyRequirementsEditFragment {
            val fragment = CompetencyRequirementsEditFragment()
            fragment.arguments = Bundle().apply {
                putInt(ARG_COMPETENCY_ID, competencyId)
            }
            return fragment
        }
    }

    private var competencyId: Int = 0
    private var currentUserId: Int = -1

    private lateinit var inputTitle: EditText
    private lateinit var inputDescription: EditText
    private lateinit var inputWhyRequired: EditText
    private lateinit var spinnerCategory: AutoCompleteTextView
    private lateinit var spinnerStatus: AutoCompleteTextView
    private lateinit var btnAddExplanation: Button
    private lateinit var rvExplanations: RecyclerView
    private lateinit var btnSave: Button

    private val explanationItems = mutableListOf<CompetencyExplanationItem>()
    private lateinit var explanationAdapter: CompetencyExplanationsAdapter

    private val categoryTitles = mutableListOf<String>()
    private val categoriesMap = mutableMapOf<String, Int>()
    private lateinit var categoryAdapter: ArrayAdapter<String>
    private var currentCategoryLabel: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        competencyId = arguments?.getInt(ARG_COMPETENCY_ID) ?: 0
        currentUserId = getCurrentFacultyId(requireContext())
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_competency_requirements_edit, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initializeViews(view)
        setupRecyclerView()
        setupCategorySpinner()
        setupStatusSpinner()
        setupClickListeners()
        fetchCategories()
        loadCompetencyData()
    }

    private fun initializeViews(view: View) {
        inputTitle = view.findViewById(R.id.input_competency_title)
        inputDescription = view.findViewById(R.id.input_description)
        inputWhyRequired = view.findViewById(R.id.input_why_required)
        spinnerCategory = view.findViewById(R.id.spinner_category)
        spinnerStatus = view.findViewById(R.id.spinner_status)
        btnAddExplanation = view.findViewById(R.id.btn_add_explanation)
        rvExplanations = view.findViewById(R.id.rvExplanations)
        btnSave = view.findViewById(R.id.btn_save_changes)
    }

    private fun setupRecyclerView() {
        explanationAdapter = CompetencyExplanationsAdapter(explanationItems)
        rvExplanations.layoutManager = LinearLayoutManager(requireContext())
        rvExplanations.adapter = explanationAdapter
    }

    private fun setupCategorySpinner() {
        categoryAdapter = ArrayAdapter(requireContext(),
            android.R.layout.simple_dropdown_item_1line, categoryTitles)
        spinnerCategory.setAdapter(categoryAdapter)
    }

    private fun setupStatusSpinner() {
        spinnerStatus.setAdapter(ArrayAdapter(requireContext(),
            android.R.layout.simple_dropdown_item_1line, listOf("Published", "Draft")))
    }

    private fun setupClickListeners() {
        btnAddExplanation.setOnClickListener { addExplanation() }
        btnSave.setOnClickListener { updateCompetency() }
    }

    private fun addExplanation(item: CompetencyExplanationItem = CompetencyExplanationItem()) {
        explanationItems.add(item)
        explanationAdapter.notifyItemInserted(explanationItems.size - 1)
        rvExplanations.scrollToPosition(explanationItems.size - 1)

        rvExplanations.post {
            val vh = rvExplanations.findViewHolderForAdapterPosition(explanationItems.size - 1)
                    as? CompetencyExplanationsAdapter.VH
            vh?.etTitle?.requestFocus()
        }
    }

    private fun fetchCategories() {
        val facultyId = getCurrentFacultyId(requireContext())
        val baseUrl = "https://nursync.online/api/v1/comp_requirements/CompetenciesRequirements.php"

        val url = if (facultyId > 0) {
            "$baseUrl?action=list&type=category&faculty_id=$facultyId"
        } else {
            "$baseUrl?action=list&type=category"
        }

        Log.d("COMPETENCY_EDIT", "Fetching categories from: $url")

        val authToken = getAuthToken(requireContext())

        val req = object : JsonObjectRequest(Request.Method.GET, url, null,
            { response -> handleCategoriesResponse(response) },
            { error -> handleCategoriesError(error) }
        ) {
            override fun getHeaders(): MutableMap<String, String> {
                return createHeaders(authToken)
            }
        }

        Volley.newRequestQueue(requireContext()).add(req)
    }

    private fun handleCategoriesResponse(response: JSONObject) {
        try {
            val data = response.optJSONArray("categories")
            categoryTitles.clear()
            categoriesMap.clear()

            if (data != null) {
                for (i in 0 until data.length()) {
                    val obj = data.getJSONObject(i)
                    val id = obj.getInt("id")
                    val title = obj.getString("title")
                    categoryTitles.add(title)
                    categoriesMap[title] = id
                }
            }

            categoryAdapter.notifyDataSetChanged()

            // Set spinner to current category if available
            currentCategoryLabel?.let { cat ->
                if (categoryTitles.contains(cat)) {
                    spinnerCategory.setText(cat, false)
                }
            }
        } catch (e: Exception) {
            Log.e("COMPETENCY_EDIT", "Category parse error: ${e.message}")
            showToast("Failed to parse categories")
        }
    }

    private fun handleCategoriesError(error: com.android.volley.VolleyError) {
        Log.e("COMPETENCY_EDIT", "Category fetch error: ${error.message}")

        if (error.networkResponse?.statusCode == 401) {
            handleSessionExpired()
        } else {
            showToast("Failed to load categories")
        }
    }

    private fun loadCompetencyData() {
        if (competencyId == 0) {
            showToast("Invalid competency ID")
            return
        }

        val facultyId = getCurrentFacultyId(requireContext())
        val baseUrl = "https://nursync.online/api/v1/comp_requirements/CompetenciesRequirements.php"

        val url = if (facultyId > 0) {
            "$baseUrl?action=list&type=item&faculty_id=$facultyId"
        } else {
            "$baseUrl?action=list&type=item"
        }

        Log.d("COMPETENCY_EDIT", "Loading competency data from: $url")

        val authToken = getAuthToken(requireContext())

        val req = object : JsonObjectRequest(Request.Method.GET, url, null,
            { response -> handleCompetencyResponse(response) },
            { error -> handleCompetencyError(error) }
        ) {
            override fun getHeaders(): MutableMap<String, String> {
                return createHeaders(authToken)
            }
        }

        Volley.newRequestQueue(requireContext()).add(req)
    }

    private fun handleCompetencyResponse(response: JSONObject) {
        try {
            // Get items array
            val itemsArray = when {
                response.optBoolean("ok", false) -> response.optJSONArray("items")
                response.optBoolean("success", false) -> response.optJSONObject("data")?.optJSONArray("items")
                else -> null
            }

            if (itemsArray == null) {
                showToast("Failed to load competency")
                return
            }

            // Find the item by ID
            val itemObj = (0 until itemsArray.length())
                .map { itemsArray.getJSONObject(it) }
                .firstOrNull { it.optInt("id") == competencyId }

            if (itemObj == null) {
                showToast("Competency not found")
                return
            }

            // Check ownership before allowing edit
            val createdByFacultyId = itemObj.optInt("created_by_faculty_id", -1)
            if (createdByFacultyId != -1 && createdByFacultyId != currentUserId) {
                showToast("You don't have permission to edit this competency")
                parentFragmentManager.popBackStack()
                return
            }

            // Populate UI fields
            populateUI(itemObj)

        } catch (e: Exception) {
            Log.e("COMPETENCY_EDIT", "Load competency error: ${e.message}")
            showToast("Parse error loading competency")
        }
    }

    private fun populateUI(itemObj: JSONObject) {
        inputTitle.setText(itemObj.optString("title"))
        inputDescription.setText(itemObj.optString("description"))
        inputWhyRequired.setText(itemObj.optString("reason"))

        // Status
        val status = itemObj.optString("status")
        val statusAdapter = spinnerStatus.adapter as? ArrayAdapter<String>
        val statusPos = statusAdapter?.getPosition(status) ?: -1
        if (statusPos >= 0) spinnerStatus.setSelection(statusPos)

        // Category
        currentCategoryLabel = itemObj.optString("category_label")
        currentCategoryLabel?.let { cat ->
            if (categoryTitles.contains(cat)) {
                spinnerCategory.setText(cat, false)
            }
        }

        // Explanations
        val explanations = itemObj.optJSONArray("explanations") ?: JSONArray()
        explanationItems.clear()
        for (i in 0 until explanations.length()) {
            val obj = explanations.getJSONObject(i)
            explanationItems.add(
                CompetencyExplanationItem(
                    id = obj.optInt("id"),
                    title = obj.optString("title"),
                    content = obj.optString("content")
                )
            )
        }
        explanationAdapter.notifyDataSetChanged()
    }

    private fun handleCompetencyError(error: com.android.volley.VolleyError) {
        Log.e("COMPETENCY_EDIT", "Load competency network error: ${error.message}")

        if (error.networkResponse?.statusCode == 401) {
            handleSessionExpired()
        } else {
            showToast("Network error")
        }
    }

    private fun updateCompetency() {
        // Validate inputs
        val title = inputTitle.text.toString().trim()
        val description = inputDescription.text.toString().trim()
        val why = inputWhyRequired.text.toString().trim()
        val status = spinnerStatus.text.toString().trim()
        val categoryName = spinnerCategory.text.toString().trim()
        val categoryId = categoriesMap[categoryName]

        if (title.isEmpty() || description.isEmpty() || why.isEmpty() || categoryId == null) {
            showToast("Please fill all required fields")
            return
        }

        // Prepare explanations
        val exArray = JSONArray()
        for (ex in explanationItems) {
            if (ex.title.isBlank() && ex.content.isBlank()) continue

            val exObj = JSONObject().apply {
                put("id", ex.id)
                put("title", ex.title)
                put("content", ex.content)
            }
            exArray.put(exObj)
        }

        // Prepare POST data
        val postData = JSONObject().apply {
            put("type", "item")
            put("id", competencyId)
            put("title", title)
            put("description", description)
            put("reason", why)
            put("status", status)
            put("category_id", categoryId)
            put("explanations", exArray)

            // Add creator ID for validation
            val facultyId = getCurrentFacultyId(requireContext())
            if (facultyId > 0) {
                put("created_by_faculty_id", facultyId)
            }
        }

        val url = "https://nursync.online/api/v1/comp_requirements/CompetenciesRequirements.php?action=update"
        val authToken = getAuthToken(requireContext())

        Log.d("COMPETENCY_EDIT", "Updating competency: $postData")

        val req = object : JsonObjectRequest(Request.Method.POST, url, postData,
            { response -> handleUpdateResponse(response) },
            { error -> handleUpdateError(error) }
        ) {
            override fun getHeaders(): MutableMap<String, String> {
                return createHeaders(authToken)
            }
        }

        Volley.newRequestQueue(requireContext()).add(req)
    }

    private fun handleUpdateResponse(response: JSONObject) {
        try {
            val ok = response.optBoolean("ok", false)
            if (ok) {
                showToast("Competency updated successfully")
                parentFragmentManager.popBackStack()
            } else {
                val errorMsg = response.optString("message", "Update failed")
                showToast("Failed: $errorMsg")
            }
        } catch (e: Exception) {
            Log.e("COMPETENCY_EDIT", "Update parse error: ${e.message}")
            showToast("Parse error on update")
        }
    }

    private fun handleUpdateError(error: com.android.volley.VolleyError) {
        Log.e("COMPETENCY_EDIT", "Update network error: ${error.message}")

        if (error.networkResponse?.statusCode == 401) {
            handleSessionExpired()
        } else {
            showToast("Network error")
        }
    }

    /* ============================================================
     *   HELPER FUNCTIONS
     * ============================================================ */

    private fun createHeaders(authToken: String?): MutableMap<String, String> {
        val headers = HashMap<String, String>()
        headers["Content-Type"] = "application/json"
        headers["Accept"] = "application/json"
        authToken?.let {
            headers["Authorization"] = "Bearer $it"
        }
        return headers
    }

    private fun handleSessionExpired() {
        showToast("Session expired. Please log in again.")
        requireActivity().finish()
    }

    private fun showToast(message: String) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }
}