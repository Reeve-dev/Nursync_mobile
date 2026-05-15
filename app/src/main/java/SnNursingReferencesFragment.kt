package com.example.nursync

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isGone
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.android.volley.AuthFailureError
import com.android.volley.DefaultRetryPolicy
import com.android.volley.NetworkError
import com.android.volley.NoConnectionError
import com.android.volley.ParseError
import com.android.volley.Request
import com.android.volley.ServerError
import com.android.volley.TimeoutError
import com.android.volley.VolleyError
import com.android.volley.toolbox.StringRequest
import com.google.android.material.button.MaterialButton
import org.json.JSONArray
import org.json.JSONObject

// -----------------------------
// Data class
// -----------------------------
data class NursingReference(
    val id: Int,
    val title: String,
    val category: String,
    val url: String,
    val source: String,
    val description: String,
    val isFeatured: Boolean,
    val isActive: Boolean,
    val tags: List<String>,
    val createdAt: String,
    val updatedAt: String
)

// -----------------------------
// Fragment
// -----------------------------
class SnNursingReferencesFragment : Fragment() {

    private lateinit var rvNursingReferences: RecyclerView
    private lateinit var etSearch: EditText

    // filter chips
    private lateinit var filterCategoryContainer: LinearLayout
    private lateinit var filterSourceContainer: LinearLayout
    private lateinit var tvFilterCategory: TextView
    private lateinit var tvFilterSource: TextView

    private lateinit var adapter: NursingReferenceAdapter

    // keep ALL results loaded from API
    private val allReferences: MutableList<NursingReference> = mutableListOf()
    // currently visible after filters
    private val visibleReferences: MutableList<NursingReference> = mutableListOf()

    // Pagination state
    private var currentPage = 1
    private var totalPages = 1
    private var isLoading = false
    private var currentQuery: String = ""

    // filter state
    private var selectedCategory: String = "All categories"
    private var selectedSource: String = "All sources"

    // options shown in dialogs
    private val CATEGORY_OPTIONS = arrayOf(
        "All categories",
        "Care Plans",
        "Clinical Guidelines",
        "Clinical Resources",
        "Continuing Education",
        "Drug Reference",
        "Drug Regulation",
        "Education",
        "Global Guidelines",
        "Government Guidelines",
        "Journals",
        "Nursing Diagnoses",
        "Pediatrics",
        "Practice Standards",
        "Procedure Guides",
        "Professional Organization",
        "Public Health",
        "Regional Health",
        "Regulatory Body",
        "Research Database",
        "Training Platform"
    )

    private val SOURCE_OPTIONS = arrayOf(
        "All sources",
        "ANA",
        "BMJ",
        "CDC",
        "DOH Philippines",
        "Drugs.com",
        "EBSCO",
        "Elsevier",
        "FDA",
        "Lippincott",
        "Medscape",
        "MIMS",
        "NANDA-I",
        "NICE",
        "NIH",
        "Nurse.com",
        "NurseLabs",
        "Nursing.com",
        "NursingProcess.org",
        "PNA",
        "PRC",
        "RCH Melbourne",
        "RegisteredNursing.org",
        "RxList",
        "Sigma",
        "WHO",
        "Wiley"
    )

    companion object {
        // 🔥 Localhost using your PC IP
        private const val API_URL =
            "https://nursync.online/api/v1/references/references.php"

        private const val TAG = "SN_NURSING_REFS"
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.sn_nursingreferences, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        rvNursingReferences = view.findViewById(R.id.rvNursingReferences)
        etSearch = view.findViewById(R.id.etSearchNursingRef)

        // new filter chips
        filterCategoryContainer = view.findViewById(R.id.filterCategoryContainer)
        filterSourceContainer = view.findViewById(R.id.filterSourceContainer)
        tvFilterCategory = view.findViewById(R.id.tvFilterCategory)
        tvFilterSource = view.findViewById(R.id.tvFilterSource)

        val lm = LinearLayoutManager(requireContext())
        rvNursingReferences.layoutManager = lm

        adapter = NursingReferenceAdapter(visibleReferences) { ref ->
            openReference(ref)
        }
        rvNursingReferences.adapter = adapter

        // Endless scroll
        rvNursingReferences.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dy <= 0) return

                val totalItemCount = lm.itemCount
                val lastVisible = lm.findLastVisibleItemPosition()
                val shouldLoadMore =
                    !isLoading && currentPage < totalPages && lastVisible >= totalItemCount - 4

                if (shouldLoadMore) {
                    loadPage(currentPage + 1)
                }
            }
        })

        // Search (press search / enter)
        etSearch.setOnEditorActionListener { _: TextView, actionId: Int, event: KeyEvent? ->
            val isEnter = event?.keyCode == KeyEvent.KEYCODE_ENTER &&
                    event.action == KeyEvent.ACTION_DOWN
            if (actionId == EditorInfo.IME_ACTION_SEARCH || isEnter) {
                currentQuery = etSearch.text.toString().trim()
                reloadFromFirstPage()
                true
            } else false
        }

        // Category chip tap
        filterCategoryContainer.setOnClickListener {
            showCategoryFilterDialog()
        }

        // Source chip tap
        filterSourceContainer.setOnClickListener {
            showSourceFilterDialog()
        }

        reloadFromFirstPage()
    }

    /* ----------------- Filters dialogs ----------------- */

    private fun showCategoryFilterDialog() {
        val currentIndex = CATEGORY_OPTIONS.indexOfFirst { it == selectedCategory }.let {
            if (it >= 0) it else 0
        }

        AlertDialog.Builder(requireContext())
            .setTitle("Filter by category")
            .setSingleChoiceItems(CATEGORY_OPTIONS, currentIndex) { dialog, which ->
                selectedCategory = CATEGORY_OPTIONS[which]
                tvFilterCategory.text = selectedCategory
                dialog.dismiss()

                // Re-query from first page so backend can use category param too
                reloadFromFirstPage()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showSourceFilterDialog() {
        val currentIndex = SOURCE_OPTIONS.indexOfFirst { it == selectedSource }.let {
            if (it >= 0) it else 0
        }

        AlertDialog.Builder(requireContext())
            .setTitle("Filter by source")
            .setSingleChoiceItems(SOURCE_OPTIONS, currentIndex) { dialog, which ->
                selectedSource = SOURCE_OPTIONS[which]
                tvFilterSource.text = selectedSource
                dialog.dismiss()

                // Re-query from first page so backend can use source param too
                reloadFromFirstPage()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /* ----------------- Loading + pagination ----------------- */

    private fun reloadFromFirstPage() {
        currentPage = 1
        totalPages = 1
        isLoading = false

        allReferences.clear()
        visibleReferences.clear()
        adapter.notifyDataSetChanged()

        loadPage(1)
    }

    private fun loadPage(page: Int) {
        if (isLoading) return
        isLoading = true

        val url = buildString {
            append(API_URL)
            append("?page=").append(page)

            if (currentQuery.isNotEmpty()) {
                append("&q=").append(Uri.encode(currentQuery))
            }

            // pass filters to backend as well (if supported)
            if (selectedCategory != "All categories") {
                append("&category=").append(Uri.encode(selectedCategory))
            }
            if (selectedSource != "All sources") {
                append("&source=").append(Uri.encode(selectedSource))
            }
        }

        val req = object : StringRequest(
            Request.Method.GET,
            url,
            { raw -> handleSuccessResponse(raw, page) },
            { err -> handleError(err) }
        ) {
            override fun getHeaders(): MutableMap<String, String> =
                mutableMapOf("Accept" to "application/json")
        }

        req.retryPolicy = DefaultRetryPolicy(10000, 1, 1f)
        req.setShouldCache(false)

        RequestQueueSingleton.getInstance(requireContext()).addToRequestQueue(req)
    }

    private fun handleSuccessResponse(raw: String, page: Int) {
        isLoading = false

        val obj = safeJson(raw)
        if (!isSuccess(obj)) {
            Toast.makeText(
                requireContext(),
                obj.optString("message", "Failed to load."),
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val dataArr = obj.optJSONArray("data") ?: JSONArray()
        val meta = obj.optJSONObject("meta") ?: JSONObject()

        currentPage = meta.optInt("page", page)
        totalPages = meta.optInt("total_pages", 1)

        for (i in 0 until dataArr.length()) {
            val item = dataArr.optJSONObject(i) ?: continue

            val tagsArr = item.optJSONArray("tags")
            val tags = mutableListOf<String>()
            if (tagsArr != null) {
                for (x in 0 until tagsArr.length()) {
                    tags.add(tagsArr.optString(x))
                }
            }

            allReferences.add(
                NursingReference(
                    id = item.optInt("id", 0),
                    title = item.optString("title"),
                    category = item.optString("category"),
                    url = item.optString("url"),
                    source = item.optString("source"),
                    description = item.optString("description"),
                    isFeatured = item.optBoolean("is_featured"),
                    isActive = item.optBoolean("is_active"),
                    tags = tags,
                    createdAt = item.optString("created_at"),
                    updatedAt = item.optString("updated_at")
                )
            )
        }

        applyLocalFilters()
    }

    private fun handleError(err: VolleyError) {
        isLoading = false

        val msg = when {
            err is TimeoutError || err is NoConnectionError ->
                "Cannot reach server. Ensure same WiFi + correct IP."
            err is ServerError ->
                "Server error."
            err is NetworkError ->
                "Network error."
            err is ParseError ->
                "Error parsing server response."
            err is AuthFailureError ->
                "Auth error."
            else ->
                "Unknown error."
        }

        Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
    }

    private fun safeJson(raw: String) =
        try { JSONObject(raw) } catch (_: Exception) { JSONObject() }

    private fun isSuccess(obj: JSONObject): Boolean {
        val s = obj.optString("status")
        return s.equals("success", true)
    }

    /* ----------------- Local filters (search + category + source) ----------------- */

    private fun applyLocalFilters() {
        val queryLower = currentQuery.lowercase()

        visibleReferences.clear()

        for (ref in allReferences) {
            // category check
            if (selectedCategory != "All categories" &&
                !ref.category.equals(selectedCategory, ignoreCase = true)
            ) continue

            // source check
            if (selectedSource != "All sources" &&
                !ref.source.equals(selectedSource, ignoreCase = true)
            ) continue

            // search check
            if (queryLower.isNotEmpty()) {
                val haystack = buildString {
                    append(ref.title).append(" ")
                    append(ref.description).append(" ")
                    append(ref.category).append(" ")
                    append(ref.source).append(" ")
                    append(ref.tags.joinToString(" "))
                }.lowercase()

                if (!haystack.contains(queryLower)) continue
            }

            visibleReferences.add(ref)
        }

        adapter.notifyDataSetChanged()
    }

    private fun openReference(ref: NursingReference) {
        if (ref.url.isBlank()) return

        try {
            val i = Intent(Intent.ACTION_VIEW, Uri.parse(ref.url))
            startActivity(i)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(requireContext(), "No browser found.", Toast.LENGTH_SHORT).show()
        }
    }

    // -----------------------------
    // Adapter inside same file
    // -----------------------------
    private inner class NursingReferenceAdapter(
        private val data: List<NursingReference>,
        private val onOpen: (NursingReference) -> Unit
    ) : RecyclerView.Adapter<NursingReferenceAdapter.VH>() {

        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val title: TextView = v.findViewById(R.id.tvRefTitle)
            val category: TextView = v.findViewById(R.id.tvRefCategoryChip)
            val source: TextView = v.findViewById(R.id.tvRefSourceChip)
            val featured: TextView = v.findViewById(R.id.tvRefFeaturedChip)
            val desc: TextView = v.findViewById(R.id.tvRefDescription)
            val url: TextView = v.findViewById(R.id.tvRefUrl)
            val btnOpen: MaterialButton = v.findViewById(R.id.btnOpenRef)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_sn_nursing_reference, parent, false)
            return VH(v)
        }

        override fun onBindViewHolder(h: VH, pos: Int) {
            val item = data[pos]

            h.title.text = item.title
            h.category.text = item.category
            h.source.text = item.source

            h.featured.isGone = !item.isFeatured
            h.desc.text = item.description
            h.url.text = item.url

            h.btnOpen.setOnClickListener { onOpen(item) }
        }

        override fun getItemCount() = data.size
    }
}
