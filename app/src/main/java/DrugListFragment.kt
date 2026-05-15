package com.example.nursync.drugs

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.android.volley.DefaultRetryPolicy
import com.android.volley.Request
import com.android.volley.toolbox.StringRequest
import com.example.nursync.R
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

class DrugListFragment : Fragment() {

    // ----- CONFIG -----
    private val BASE_URL = "https://nursync.online/api/"
    private val LIST_URL = "$BASE_URL/v1/drugs/index.php?action=list"

    private val REQ_TAG = "DrugListFetch"
    private val PER_PAGE = 200

    // Pagination state
    private var currentPage = 1
    private var isLoading = false
    private var isLastPage = false

    // ----- Views -----
    private lateinit var swipe: SwipeRefreshLayout
    private lateinit var recycler: RecyclerView
    private lateinit var progress: ProgressBar
    private lateinit var tvEmpty: TextView
    private lateinit var etClassification: EditText
    private lateinit var tvDosageFilter: TextView
    private lateinit var tvCategoriesFilter: TextView
    private lateinit var tvPackageTypeFilter: TextView
    private lateinit var tvDrugClassFilter: TextView
    private lateinit var btnClear: MaterialButton

    // Filter state
    private var selectedDosageForm: String = ""
    private var selectedCategory: String = ""
    private var selectedPackageType: String = ""
    private var selectedDrugClass: String = ""

    // ----- Data -----
    private val allItems = mutableListOf<DrugItem>()
    private lateinit var adapter: DrugAdapter

    // debounce job
    private var searchJob: Job? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_drug_list, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Bind views
        swipe = view.findViewById(R.id.swipe)
        recycler = view.findViewById(R.id.recyclerDrugs)
        progress = view.findViewById(R.id.progress)
        tvEmpty = view.findViewById(R.id.tvEmpty)
        etClassification = view.findViewById(R.id.etClassification)
        tvDosageFilter = view.findViewById(R.id.tvDosageFilter)

        tvCategoriesFilter = view.findViewById(R.id.tvCategoriesFilter)
        tvPackageTypeFilter = view.findViewById(R.id.tvPackageTypeFilter)
        tvDrugClassFilter = view.findViewById(R.id.tvdrugclassFilter)
        btnClear = view.findViewById(R.id.btnClear)

        // Recycler setup
        adapter = DrugAdapter { item -> openDrugDetails(item.id) }
        val layoutManager = LinearLayoutManager(requireContext())
        recycler.layoutManager = layoutManager
        recycler.setHasFixedSize(true)
        recycler.itemAnimator = null
        recycler.setItemViewCacheSize(12)
        recycler.adapter = adapter

        // Infinite scroll
        recycler.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                super.onScrolled(rv, dx, dy)
                if (dy <= 0) return

                val visibleCount = layoutManager.childCount
                val totalCount = layoutManager.itemCount
                val firstVisible = layoutManager.findFirstVisibleItemPosition()

                val shouldLoadMore =
                    !isLoading && !isLastPage && (visibleCount + firstVisible >= totalCount - 5)

                if (shouldLoadMore) {
                    fetchPage(currentPage + 1)
                }
            }
        })

        // Pull to refresh
        swipe.setOnRefreshListener {
            resetPagination()
            fetchPage(1)
        }

        // Setup filter listeners
        setupFilterListeners()

        // First load
        resetPagination()
        fetchPage(1)
    }

    private fun setupFilterListeners() {
        val triggerFilter: () -> Unit = { debounceFilter() }

        // Text search
        etClassification.doAfterTextChanged { triggerFilter() }

        // Filter chip click listeners
        tvDosageFilter.setOnClickListener { showDosageFormPicker() }
        tvCategoriesFilter.setOnClickListener { showCategoryPicker() }
        tvPackageTypeFilter.setOnClickListener { showPackageTypePicker() }
        tvDrugClassFilter.setOnClickListener { showDrugClassPicker() }

        // Clear button
        btnClear.setOnClickListener {
            clearAllFilters()
            debounceFilter()
        }
    }

    private fun clearAllFilters() {
        // Clear text
        etClassification.setText("")

        // Reset all filter chips
        selectedDosageForm = ""
        selectedCategory = ""
        selectedPackageType = ""
        selectedDrugClass = ""

        // Update chip labels
        tvDosageFilter.text = "All dosage forms"
        tvCategoriesFilter.text = "All categories"
        tvPackageTypeFilter.text = "All package types"
        tvDrugClassFilter.text = "All drug classes"
    }

    /* ---------------- Filter Pickers ---------------- */

    private fun showDosageFormPicker() {
        showGenericPicker(
            title = "Select dosage form",
            items = allItems.map { it.dosageForm }.filter { it.isNotBlank() }.distinct().sorted(),
            onSelect = { selected ->
                selectedDosageForm = selected
                tvDosageFilter.text = selected.ifEmpty { "All dosage forms" }
                debounceFilter()
            }
        )
    }

    private fun showCategoryPicker() {
        showGenericPicker(
            title = "Select category",
            items = allItems.map { it.pharmacologicCategory }.filter { it.isNotBlank() }.distinct().sorted(),
            onSelect = { selected ->
                selectedCategory = selected
                tvCategoriesFilter.text = selected.ifEmpty { "All categories" }
                debounceFilter()
            }
        )
    }

    private fun showPackageTypePicker() {
        // Note: You might need to add package_type to your DrugItem model and API response
        // For now, I'll show a generic example
        showGenericPicker(
            title = "Select package type",
            items = listOf("Bottle", "Blister", "Vial", "Ampule", "Tube").sorted(),
            onSelect = { selected ->
                selectedPackageType = selected
                tvPackageTypeFilter.text = selected.ifEmpty { "All package types" }
                debounceFilter()
            }
        )
    }

    private fun showDrugClassPicker() {
        showGenericPicker(
            title = "Select drug class",
            items = allItems.map { it.classification }.filter { it.isNotBlank() }.distinct().sorted(),
            onSelect = { selected ->
                selectedDrugClass = selected
                tvDrugClassFilter.text = selected.ifEmpty { "All drug classes" }
                debounceFilter()
            }
        )
    }

    private fun showGenericPicker(
        title: String,
        items: List<String>,
        onSelect: (String) -> Unit
    ) {
        if (items.isEmpty()) {
            toast("No items available.")
            return
        }

        val options = arrayOf("All") + items.toTypedArray()

        AlertDialog.Builder(requireContext())
            .setTitle(title)
            .setItems(options) { _, which ->
                val selected = if (which == 0) "" else items[which - 1]
                onSelect(selected)
            }
            .show()
    }

    /* ---------------- Enhanced Filter Function ---------------- */

    private fun debounceFilter(delayMs: Long = 250L) {
        searchJob?.cancel()
        searchJob = viewLifecycleOwner.lifecycleScope.launch {
            delay(delayMs)

            val q = etClassification.text?.toString()?.trim()?.lowercase(Locale.ROOT) ?: ""
            val dosageForm = selectedDosageForm.trim().lowercase(Locale.ROOT)
            val category = selectedCategory.trim().lowercase(Locale.ROOT)
            val packageType = selectedPackageType.trim().lowercase(Locale.ROOT)
            val drugClass = selectedDrugClass.trim().lowercase(Locale.ROOT)

            val filtered = withContext(Dispatchers.Default) {
                allItems.filter { item ->
                    // Text search across multiple fields
                    val matchSearch = q.isEmpty() || listOf(
                        item.brandName.lowercase(Locale.ROOT),
                        item.genericName.lowercase(Locale.ROOT),
                        item.registrationNumber.lowercase(Locale.ROOT),
                        item.dosageStrength.lowercase(Locale.ROOT),
                        item.classification.lowercase(Locale.ROOT),
                        item.pharmacologicCategory.lowercase(Locale.ROOT),
                        item.manufacturer.lowercase(Locale.ROOT)
                    ).any { it.contains(q) }

                    // Filter by dosage form
                    val matchDosage = dosageForm.isEmpty() ||
                            item.dosageForm.lowercase(Locale.ROOT) == dosageForm

                    // Filter by category
                    val matchCategory = category.isEmpty() ||
                            item.pharmacologicCategory.lowercase(Locale.ROOT) == category

                    // Filter by drug class
                    val matchDrugClass = drugClass.isEmpty() ||
                            item.classification.lowercase(Locale.ROOT) == drugClass

                    // Filter by package type (you'll need to add this field to your model)
                    val matchPackageType = packageType.isEmpty() ||
                            true // Replace with actual package type check when you add the field

                    matchSearch && matchDosage && matchCategory && matchDrugClass && matchPackageType
                }
            }

            adapter.submitList(filtered) {
                tvEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
                // Update filter chip counts (optional)
                updateFilterChipCounts()
            }
        }
    }

    private fun updateFilterChipCounts() {
        // Optional: Update chip text to show count of filtered items
        val filteredCount = adapter.itemCount
        val totalCount = allItems.size

        if (filteredCount < totalCount) {
            // Show count on filter chips when filtered
            tvDosageFilter.text = if (selectedDosageForm.isNotEmpty())
                "$selectedDosageForm ($filteredCount)" else "All dosage forms"
            tvCategoriesFilter.text = if (selectedCategory.isNotEmpty())
                "$selectedCategory ($filteredCount)" else "All categories"
            tvDrugClassFilter.text = if (selectedDrugClass.isNotEmpty())
                "$selectedDrugClass ($filteredCount)" else "All drug classes"
        }
    }

    /* ---------------- Rest of the code remains the same ---------------- */

    private fun openDrugDetails(id: Int) {
        val containerId = (view?.parent as? ViewGroup)?.id ?: android.R.id.content

        parentFragmentManager.beginTransaction()
            .setCustomAnimations(
                android.R.anim.slide_in_left, android.R.anim.fade_out,
                android.R.anim.fade_in, android.R.anim.slide_out_right
            )
            .replace(containerId, DrugDetailsFragment.newInstance(id))
            .addToBackStack("drug_details")
            .commit()
    }

    private fun resetPagination() {
        currentPage = 1
        isLoading = false
        isLastPage = false
        allItems.clear()
        adapter.submitList(emptyList())
        tvEmpty.visibility = View.GONE
        clearAllFilters()
    }

    private fun fetchPage(page: Int) {
        if (isLoading || isLastPage) return

        isLoading = true
        showLoading(true)

        val url = "$LIST_URL&page=$page&per_page=$PER_PAGE"

        val req = StringRequest(
            Request.Method.GET, url,
            { resp ->
                lifecycleScope.launch {
                    try {
                        val json = JSONObject(resp)
                        if (!json.optBoolean("ok", false)) {
                            if (isAdded && view != null) {
                                toast(json.optString("error", "Failed to load"))
                            }
                            return@launch
                        }

                        val arr = json.optJSONArray("data") ?: JSONArray()
                        val fresh = withContext(Dispatchers.Default) { parseItems(arr) }

                        if (!isAdded || view == null) return@launch

                        if (page == 1) {
                            allItems.clear()
                        }

                        allItems.addAll(fresh)

                        if (fresh.isEmpty()) {
                            isLastPage = true
                        } else {
                            currentPage = page
                        }

                        debounceFilter()
                    } catch (e: Exception) {
                        if (isAdded && view != null) {
                            toast("Invalid response: ${e.message}")
                        }
                    } finally {
                        if (isAdded && view != null) {
                            isLoading = false
                            showLoading(false)
                            swipe.isRefreshing = false
                        }
                    }
                }
            },
            { err ->
                if (isAdded && view != null) {
                    isLoading = false
                    showLoading(false)
                    swipe.isRefreshing = false
                    toast("Network error: ${err.message ?: "please try again"}")
                }
            }
        ).apply {
            retryPolicy = DefaultRetryPolicy(15000, 1, 1.0f)
            setShouldCache(false)
            tag = REQ_TAG
        }

        VolleySingleton.getInstance(requireContext()).addToRequestQueue(req)
    }

    override fun onDestroyView() {
        VolleySingleton.getInstance(requireContext())
            .requestQueue
            .cancelAll(REQ_TAG)

        searchJob?.cancel()
        super.onDestroyView()
    }

    private fun parseItems(array: JSONArray): List<DrugItem> {
        val out = ArrayList<DrugItem>(array.length())
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            out.add(
                DrugItem(
                    id = o.optInt("id"),
                    registrationNumber = o.optString("registration_number"),
                    brandName = o.optString("brand_name"),
                    genericName = o.optString("generic_name"),
                    dosageForm = o.optString("dosage_form"),
                    dosageStrength = o.optString("dosage_strength"),
                    pharmacologicCategory = o.optString("pharmacologic_category"),
                    classification = o.optString("classification"),
                    manufacturer = o.optString("manufacturer")
                )
            )
        }
        return out
    }

    private fun showLoading(show: Boolean) {
        if (!isAdded) return
        progress.visibility = if (show && allItems.isEmpty()) View.VISIBLE else View.GONE
        if (show) tvEmpty.visibility = View.GONE
    }

    private fun toast(msg: String) =
        Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()

    data class DrugItem(
        val id: Int,
        val registrationNumber: String,
        val brandName: String,
        val genericName: String,
        val dosageForm: String,
        val dosageStrength: String,
        val pharmacologicCategory: String,
        val classification: String,
        val manufacturer: String
    )

    private val DIFF = object : DiffUtil.ItemCallback<DrugItem>() {
        override fun areItemsTheSame(a: DrugItem, b: DrugItem) = a.id == b.id
        override fun areContentsTheSame(a: DrugItem, b: DrugItem) = a == b
    }

    inner class DrugAdapter(
        private val onClick: (DrugItem) -> Unit
    ) : ListAdapter<DrugItem, DrugAdapter.VH>(DIFF) {

        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            private val tvBrand: TextView = v.findViewById(R.id.tvBrandName)
            private val tvGeneric: TextView = v.findViewById(R.id.tvGenericName)
            private val tvForm: TextView = v.findViewById(R.id.tvDosageForm)
            private val tvCategory: TextView = v.findViewById(R.id.tvCategory)
            private val tvStrength: TextView = v.findViewById(R.id.tvStrength)
            private val tvReg: TextView = v.findViewById(R.id.tvRegNo)
            private val tvClass: TextView = v.findViewById(R.id.tvClassification)
            private val tvMfg: TextView = v.findViewById(R.id.tvManufacturer)
            private val btnView: View = v.findViewById(R.id.btnViewDetails)

            init {
                v.setOnClickListener { getItemOrNull(bindingAdapterPosition)?.let(onClick) }
                btnView.setOnClickListener { getItemOrNull(bindingAdapterPosition)?.let(onClick) }
            }

            fun bind(it: DrugItem) {
                tvBrand.text = it.brandName.ifBlank { "—" }
                tvGeneric.text = it.genericName.ifBlank { "—" }
                tvForm.text = it.dosageForm.ifBlank { "—" }
                tvCategory.text = it.pharmacologicCategory.ifBlank { "—" }
                tvStrength.text = it.dosageStrength.ifBlank { "—" }
                tvReg.text = if (it.registrationNumber.isNotBlank()) it.registrationNumber else "—"
                tvClass.text = if (it.classification.isNotBlank()) it.classification else ""
                tvMfg.text = if (it.manufacturer.isNotBlank()) it.manufacturer else ""
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context)
                .inflate(R.layout.row_drug_card, parent, false)
            return VH(v)
        }

        override fun onBindViewHolder(h: VH, position: Int) = h.bind(getItem(position))

        private fun getItemOrNull(pos: Int): DrugItem? =
            if (pos in 0 until itemCount) getItem(pos) else null
    }
}