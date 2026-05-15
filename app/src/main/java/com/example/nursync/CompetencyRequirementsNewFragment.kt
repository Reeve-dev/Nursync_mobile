package com.example.nursync

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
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
 *   SIMPLE AUTH FUNCTIONS (ADD ONLY IF NOT ALREADY IN FILE)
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
        Log.d("COMPETENCY_NEW", "✓ Using userId: $userId")
        return userId
    }

    val user_id = safeGetInt("user_id", -1)
    if (user_id > 0) {
        Log.d("COMPETENCY_NEW", "✓ Using user_id: $user_id")
        return user_id
    }

    val keyUserId = safeGetInt("KEY_USER_ID", -1)
    if (keyUserId > 0) {
        Log.d("COMPETENCY_NEW", "✓ Using KEY_USER_ID: $keyUserId")
        return keyUserId
    }

    val faculty_id = safeGetInt("faculty_id", -1)
    if (faculty_id > 0) {
        Log.d("COMPETENCY_NEW", "✓ Using faculty_id: $faculty_id")
        return faculty_id
    }

    val facultyId = safeGetInt("facultyId", -1)
    if (facultyId > 0) {
        Log.d("COMPETENCY_NEW", "✓ Using facultyId: $facultyId")
        return facultyId
    }

    Log.e("COMPETENCY_NEW", "✗ No valid faculty ID found")
    return -1
}

private fun getAuthToken(context: android.content.Context): String? {
    val prefs = context.getSharedPreferences("MyAppPref", android.content.Context.MODE_PRIVATE)
    return prefs.getString("authToken", null)
}

/* ============================================================
 *   DATA MODELS
 * ============================================================ */
data class CompetencyExplanationItem(
    var id: Int? = null,
    var title: String = "",
    var content: String = ""
)

data class CompetencyCategory(
    val id: Int,
    val title: String
)

/* ============================================================
 *   ADAPTER FOR EXPLANATIONS
 * ============================================================ */
class CompetencyExplanationsEditAdapter(
    private val items: MutableList<CompetencyExplanationItem>,
    private val recyclerView: RecyclerView
) : RecyclerView.Adapter<CompetencyExplanationsEditAdapter.VH>() {

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        val etTitle: EditText = view.findViewById(R.id.tvExplanationTitle)
        val etContent: EditText = view.findViewById(R.id.tvExplanationContent)
        val btnRemove: ImageButton = view.findViewById(R.id.btnRemoveExplanation)

        fun bind(position: Int) {
            val item = items[position]
            etTitle.setText(item.title)
            etContent.setText(item.content)

            etTitle.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) { item.title = s.toString() }
            })

            etContent.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) { item.content = s.toString() }
            })

            btnRemove.setOnClickListener {
                val pos = adapterPosition
                if (pos != RecyclerView.NO_POSITION) {
                    items.removeAt(pos)
                    notifyItemRemoved(pos)
                    notifyItemRangeChanged(pos, items.size)
                }
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_competency_explanation, parent, false)
        return VH(view)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(position)
    }

    override fun getItemCount(): Int = items.size

    fun addExplanation(item: CompetencyExplanationItem = CompetencyExplanationItem()) {
        items.add(item)
        notifyItemInserted(items.size - 1)
        recyclerView.scrollToPosition(items.size - 1)

        recyclerView.post {
            val vh = recyclerView.findViewHolderForAdapterPosition(items.size - 1) as? VH
            vh?.etTitle?.requestFocus()
        }
    }
}

/* ============================================================
 *   FRAGMENT
 * ============================================================ */
class CompetencyRequirementsNewFragment : Fragment() {

    private lateinit var inputTitle: EditText
    private lateinit var inputDescription: EditText
    private lateinit var inputWhyRequired: EditText
    private lateinit var inputNewCategory: EditText
    private lateinit var btnAddCategory: Button
    private lateinit var spinnerCategory: AutoCompleteTextView
    private lateinit var spinnerStatus: AutoCompleteTextView
    private lateinit var btnAddExplanation: Button
    private lateinit var rvExplanations: RecyclerView
    private lateinit var btnSave: Button

    private val categoryTitles = mutableListOf<String>()
    private lateinit var categoryAdapter: ArrayAdapter<String>
    private val explanationItems = mutableListOf<CompetencyExplanationItem>()
    private lateinit var explanationAdapter: CompetencyExplanationsEditAdapter
    private val categories = mutableListOf<CompetencyCategory>()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_competency_requirements_new, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initializeViews(view)
        setupRecyclerView()
        setupStatusSpinner()
        setupClickListeners()
        fetchCategories()
    }

    private fun initializeViews(view: View) {
        inputTitle = view.findViewById(R.id.input_competency_title)
        inputDescription = view.findViewById(R.id.input_description)
        inputWhyRequired = view.findViewById(R.id.input_why_required)
        inputNewCategory = view.findViewById(R.id.input_new_category)
        spinnerCategory = view.findViewById(R.id.spinner_category)
        spinnerStatus = view.findViewById(R.id.spinner_status)
        btnAddCategory = view.findViewById(R.id.btn_add_category)
        btnAddExplanation = view.findViewById(R.id.btn_add_explanation)
        rvExplanations = view.findViewById(R.id.rvExplanations)
        btnSave = view.findViewById(R.id.btn_save_competency)
    }

    private fun setupRecyclerView() {
        explanationAdapter = CompetencyExplanationsEditAdapter(explanationItems, rvExplanations)
        rvExplanations.layoutManager = LinearLayoutManager(requireContext())
        rvExplanations.adapter = explanationAdapter
    }

    private fun setupStatusSpinner() {
        spinnerStatus.setAdapter(
            ArrayAdapter(
                requireContext(),
                android.R.layout.simple_dropdown_item_1line,
                listOf("published", "draft")
            )
        )
    }

    private fun setupClickListeners() {
        btnAddExplanation.setOnClickListener {
            explanationAdapter.addExplanation()
        }
        btnAddCategory.setOnClickListener { addNewCategory() }
        btnSave.setOnClickListener { saveCompetency() }
    }

    private fun fetchCategories() {
        val facultyId = getCurrentFacultyId(requireContext())
        val authToken = getAuthToken(requireContext())

        // 🔥 ADDED: Add faculty_id parameter
        val baseUrl = "https://nursync.online/api/v1/comp_requirements/CompetenciesRequirements.php"
        val url = if (facultyId > 0) {
            "$baseUrl?action=list&type=category&faculty_id=$facultyId"
        } else {
            "$baseUrl?action=list&type=category"
        }

        Log.d("COMPETENCY_NEW", "Fetching categories from: $url")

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
            categories.clear()
            categoryTitles.clear()

            if (data != null) {
                for (i in 0 until data.length()) {
                    val obj = data.getJSONObject(i)
                    val cat = CompetencyCategory(obj.getInt("id"), obj.getString("title"))
                    categories.add(cat)
                    categoryTitles.add(cat.title)
                }
            }

            categoryAdapter = ArrayAdapter(requireContext(),
                android.R.layout.simple_dropdown_item_1line, categoryTitles)
            spinnerCategory.setAdapter(categoryAdapter)

        } catch (e: Exception) {
            Log.e("COMPETENCY_NEW", "Category parse error: ${e.message}")
            showToast("Failed to load categories")
        }
    }

    private fun handleCategoriesError(error: com.android.volley.VolleyError) {
        Log.e("COMPETENCY_NEW", "Category fetch error: ${error.message}")

        if (error.networkResponse?.statusCode == 401) {
            handleSessionExpired()
        } else {
            showToast("Failed to load categories")
        }
    }

    private fun addNewCategory() {
        val newCatTitle = inputNewCategory.text.toString().trim()
        if (newCatTitle.isEmpty()) {
            showToast("Please enter category name")
            return
        }

        val facultyId = getCurrentFacultyId(requireContext())
        val authToken = getAuthToken(requireContext())

        val postData = JSONObject().apply {
            put("type", "category")
            put("title", newCatTitle)
            put("status", "draft")

            // 🔥 ADDED: Include creator ID
            if (facultyId > 0) {
                put("created_by_faculty_id", facultyId)
            }
        }

        val url = "https://nursync.online/api/v1/comp_requirements/CompetenciesRequirements.php?action=create"

        Log.d("COMPETENCY_NEW", "Adding new category: $postData")

        val req = object : JsonObjectRequest(Request.Method.POST, url, postData,
            { response -> handleAddCategoryResponse(response, newCatTitle) },
            { error -> handleAddCategoryError(error) }
        ) {
            override fun getHeaders(): MutableMap<String, String> {
                return createHeaders(authToken)
            }
        }

        Volley.newRequestQueue(requireContext()).add(req)
    }

    private fun handleAddCategoryResponse(response: JSONObject, newCatTitle: String) {
        try {
            if (response.optBoolean("ok", false)) {
                val newId = response.getJSONObject("data").getInt("id")
                categories.add(CompetencyCategory(newId, newCatTitle))
                categoryTitles.add(newCatTitle)
                categoryAdapter.notifyDataSetChanged()
                spinnerCategory.setText(newCatTitle, false)
                inputNewCategory.setText("")
                showToast("Category added")
            } else {
                val errorMsg = response.optString("message", "Failed to add category")
                showToast("Failed: $errorMsg")
            }
        } catch (e: Exception) {
            Log.e("COMPETENCY_NEW", "Add category parse error: ${e.message}")
            showToast("Parse error adding category")
        }
    }

    private fun handleAddCategoryError(error: com.android.volley.VolleyError) {
        Log.e("COMPETENCY_NEW", "Add category network error: ${error.message}")

        if (error.networkResponse?.statusCode == 401) {
            handleSessionExpired()
        } else {
            showToast("Failed to add category")
        }
    }

    private fun saveCompetency() {
        // Validate inputs
        val title = inputTitle.text.toString().trim()
        val description = inputDescription.text.toString().trim()
        val reason = inputWhyRequired.text.toString().trim()
        val status = spinnerStatus.text.toString().trim()
        val selectedCategoryTitle = spinnerCategory.text.toString().trim()

        if (title.isEmpty() || description.isEmpty() || reason.isEmpty() || status.isEmpty()) {
            showToast("Please fill all required fields")
            return
        }

        val category = categories.firstOrNull { it.title == selectedCategoryTitle }
        if (category == null) {
            showToast("Please select a valid category")
            return
        }

        // Prepare explanations array
        val explanationsArray = JSONArray()
        for (ex in explanationItems) {
            // Skip empty explanations
            if (ex.title.isBlank() && ex.content.isBlank()) continue

            val exJson = JSONObject().apply {
                put("title", ex.title)
                put("content", ex.content)
            }
            explanationsArray.put(exJson)
        }

        val facultyId = getCurrentFacultyId(requireContext())
        val authToken = getAuthToken(requireContext())

        val postData = JSONObject().apply {
            put("type", "item")
            put("category_id", category.id)
            put("title", title)
            put("description", description)
            put("reason", reason)
            put("status", status)
            put("explanations", explanationsArray)

            // 🔥 CRITICAL: Include creator ID
            if (facultyId > 0) {
                put("created_by_faculty_id", facultyId)
            }
        }

        val url = "https://nursync.online/api/v1/comp_requirements/CompetenciesRequirements.php?action=create"

        Log.d("COMPETENCY_NEW", "Saving new competency: $postData")

        val req = object : JsonObjectRequest(Request.Method.POST, url, postData,
            { response -> handleSaveCompetencyResponse(response) },
            { error -> handleSaveCompetencyError(error) }
        ) {
            override fun getHeaders(): MutableMap<String, String> {
                return createHeaders(authToken)
            }
        }

        Volley.newRequestQueue(requireContext()).add(req)
    }

    private fun handleSaveCompetencyResponse(response: JSONObject) {
        try {
            if (response.optBoolean("ok", false)) {
                showToast("Competency saved successfully")
                parentFragmentManager.popBackStack()
            } else {
                val errorMsg = response.optString("message", "Failed to save competency")
                showToast("Failed: $errorMsg")
            }
        } catch (e: Exception) {
            Log.e("COMPETENCY_NEW", "Save competency parse error: ${e.message}")
            showToast("Parse error saving competency")
        }
    }

    private fun handleSaveCompetencyError(error: com.android.volley.VolleyError) {
        Log.e("COMPETENCY_NEW", "Save competency network error: ${error.message}")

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