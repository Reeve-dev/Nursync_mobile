package com.example.nursync.student.competency

import android.content.Context
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import com.example.nursync.R
import com.google.android.material.card.MaterialCardView
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit
import org.json.JSONObject
/* ============================================================
 *   DATA MODELS
 * ============================================================ */

data class SnCompetencyExplanation(
    val id: Int,
    val title: String,
    val content: String
)

data class SnCompetencyRequirement(
    val id: Int,
    val categoryId: Int,
    val title: String,
    val description: String,
    val reason: String,
    val status: String,
    val createdAt: String,
    val updatedAt: String,
    val categoryLabel: String,
    val domainLabel: String,
    val explanations: List<SnCompetencyExplanation>
)

/* ============================================================
 *   JSON PARSER
 * ============================================================ */

fun parseCompetencyRequirements(json: JSONObject): List<SnCompetencyRequirement> {
    val list = mutableListOf<SnCompetencyRequirement>()
    if (!json.optBoolean("ok", false)) return list

    val itemsArr = json.optJSONArray("items") ?: JSONArray()

    for (i in 0 until itemsArr.length()) {
        val obj = itemsArr.optJSONObject(i) ?: continue

        val explanationList = mutableListOf<SnCompetencyExplanation>()
        val exArr = obj.optJSONArray("explanations") ?: JSONArray()

        for (j in 0 until exArr.length()) {
            val ex = exArr.optJSONObject(j) ?: continue
            explanationList.add(
                SnCompetencyExplanation(
                    id = ex.optInt("id"),
                    title = ex.optString("title", ""),
                    content = ex.optString("content", "")
                )
            )
        }

        list.add(
            SnCompetencyRequirement(
                id = obj.optInt("id"),
                categoryId = obj.optInt("category_id"),
                title = obj.optString("title", ""),
                description = obj.optString("description", ""),
                reason = obj.optString("reason", ""),
                status = obj.optString("status", ""),
                createdAt = obj.optString("created_at", ""),
                updatedAt = obj.optString("updated_at", ""),
                categoryLabel = obj.optString("category_label", "TEST"),
                domainLabel = obj.optString("domain_label", "Clinical competency"),
                explanations = explanationList
            )
        )
    }

    return list
}

/* ============================================================
 *   CLICK ENUM & LISTENER
 * ============================================================ */

enum class ExplanationChipType {
    WHY, WHAT, REAL_WORLD
}

interface OnCompetencyClickListener {
    fun onCompetencyClicked(item: SnCompetencyRequirement)
    fun onExplanationChipClicked(item: SnCompetencyRequirement, type: ExplanationChipType)
}

/* ============================================================
 *   ADAPTER + VIEWHOLDER
 * ============================================================ */

class SNcompetencyOrientationListAdapter(
    private val context: Context,
    private var items: List<SnCompetencyRequirement>,
    private val listener: OnCompetencyClickListener? = null
) : RecyclerView.Adapter<SNcompetencyOrientationListAdapter.VH>() {

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {

        private val card: MaterialCardView = view.findViewById(R.id.cardCompetency)
        private val tvTitle: TextView = view.findViewById(R.id.tvTitle)
        private val tvReason: TextView = view.findViewById(R.id.tvReason)
        private val tvCategoryChip: TextView = view.findViewById(R.id.tvCategoryChip)
        private val tvAudienceChip: TextView = view.findViewById(R.id.tvAudienceChip)
        private val tvDomain: TextView = view.findViewById(R.id.tvDomain)
        private val tvUpdatedAt: TextView = view.findViewById(R.id.tvUpdatedAt)
        private val chipWhy: TextView = view.findViewById(R.id.chipWhy)
        private val chipWhat: TextView = view.findViewById(R.id.chipWhat)
        private val chipRealWorld: TextView = view.findViewById(R.id.chipRealWorld)
        private val tvFooterHint: TextView = view.findViewById(R.id.tvFooterHint)
        fun formatRelativeTime(dateString: String): String {
            if (dateString.isBlank()) return "Updated recently"

            return try {
                val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                sdf.timeZone = TimeZone.getTimeZone("Asia/Manila")
                val past = sdf.parse(dateString) ?: return "Updated recently"
                val now = Date()

                val diffMillis = now.time - past.time

                val minutes = TimeUnit.MILLISECONDS.toMinutes(diffMillis)
                val hours = TimeUnit.MILLISECONDS.toHours(diffMillis)
                val days = TimeUnit.MILLISECONDS.toDays(diffMillis)
                val months = days / 30
                val years = days / 365

                when {
                    minutes < 1 -> "Updated just now"
                    minutes < 60 -> "Updated $minutes minute(s) ago"
                    hours < 24 -> "Updated $hours hour(s) ago"
                    days < 30 -> "Updated $days day(s) ago"
                    months < 12 -> "Updated $months month(s) ago"
                    else -> "Updated $years year(s) ago"
                }

            } catch (e: Exception) {
                "Updated recently"
            }
        }
        fun bind(item: SnCompetencyRequirement) {

            tvTitle.text = item.title.ifBlank { "Competency" }
            tvReason.text = item.reason.ifBlank { item.description }

            tvCategoryChip.text = item.categoryLabel
            tvAudienceChip.text = "For student nurses"
            tvUpdatedAt.text = formatRelativeTime(item.updatedAt)
            tvDomain.text = item.domainLabel

            tvFooterHint.text =
                "Tap to see the breakdown, real-world explanation, and how this links to your duty experiences."

            card.setOnClickListener {
                listener?.onCompetencyClicked(item)
            }

            chipWhy.setOnClickListener {
                listener?.onExplanationChipClicked(item, ExplanationChipType.WHY)
            }
            chipWhat.setOnClickListener {
                listener?.onExplanationChipClicked(item, ExplanationChipType.WHAT)
            }
            chipRealWorld.setOnClickListener {
                listener?.onExplanationChipClicked(item, ExplanationChipType.REAL_WORLD)
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_sn_competency_requirements, parent, false)
        return VH(view)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    fun update(newItems: List<SnCompetencyRequirement>) {
        items = newItems
        notifyDataSetChanged()
    }
}

/* ============================================================
 *   FRAGMENT (UI + NETWORK + SEARCH)
 * ============================================================ */

class SNcompetencyOrientationListFragment :
    Fragment(),
    OnCompetencyClickListener {

    // TODO: change this to your actual Hostinger URL
    private val COMPETENCY_URL =
        "https://nursync.online/api/v1/comp_requirements/competency_requirement.php"

    private lateinit var requestQueue: RequestQueue
    private lateinit var recyclerView: RecyclerView
    private lateinit var etSearch: EditText
    private lateinit var tvFilterCategory: TextView

    private lateinit var adapter: SNcompetencyOrientationListAdapter

    // master list from backend
    private val allItems = mutableListOf<SnCompetencyRequirement>()
    private var currentCategoryFilter: String? = null // "All categories" / category label

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestQueue = Volley.newRequestQueue(requireContext())
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.sncompetency_requirements, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        recyclerView = view.findViewById(R.id.rvCompetencyRequirements)
        etSearch = view.findViewById(R.id.etSearch)
        tvFilterCategory = view.findViewById(R.id.tvFilterCategory)

        adapter = SNcompetencyOrientationListAdapter(requireContext(), emptyList(), this)
        recyclerView.layoutManager = LinearLayoutManager(requireContext())
        recyclerView.adapter = adapter

        setupSearch()
        setupCategoryFilterStub()

        fetchCompetencies()
    }

    /* ---------------- NETWORK ---------------- */
    private fun fetchCompetencies() {
        val url = COMPETENCY_URL // you can append ?status=published if needed

        val req = JsonObjectRequest(
            Request.Method.GET,
            url,
            null,
            { response ->
                try {
                    allItems.clear()
                    allItems.addAll(parseCompetencyRequirements(response))
                    applyFilters()
                } catch (e: Exception) {
                    e.printStackTrace()
                    Toast.makeText(requireContext(), "Parse error", Toast.LENGTH_SHORT).show()
                }
            },
            { error ->
                error.printStackTrace()
                Toast.makeText(requireContext(), "Failed to load competencies", Toast.LENGTH_SHORT)
                    .show()
            }
        )

        requestQueue.add(req)
    }

    /* ---------------- SEARCH + FILTER ---------------- */

    private fun setupSearch() {
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                applyFilters()
            }
        })
    }

    // For now, just a stub – you can replace with a real bottom sheet or dialog later
    private fun setupCategoryFilterStub() {
        tvFilterCategory.setOnClickListener {
            Toast.makeText(requireContext(), "Category filter coming soon", Toast.LENGTH_SHORT)
                .show()
            // Example: set currentCategoryFilter = null for "All categories"
            currentCategoryFilter = null
            applyFilters()
        }
    }

    private fun applyFilters() {
        val query = etSearch.text?.toString()?.trim()?.lowercase() ?: ""
        val categoryFilter = currentCategoryFilter

        val filtered = allItems.filter { item ->
            val matchesQuery = if (query.isEmpty()) {
                true
            } else {
                val haystack = (item.title + " " +
                        item.description + " " +
                        item.reason + " " +
                        item.categoryLabel).lowercase()
                haystack.contains(query)
            }

            val matchesCategory = if (categoryFilter.isNullOrEmpty()
                || categoryFilter == "All categories"
            ) {
                true
            } else {
                item.categoryLabel.equals(categoryFilter, ignoreCase = true)
            }

            matchesQuery && matchesCategory
        }

        adapter.update(filtered)
    }

    /* ---------------- CLICK HANDLERS ---------------- */

    override fun onCompetencyClicked(item: SnCompetencyRequirement) {
        // Create detail fragment with the selected competency ID
        val detailFragment = SNcompetencyRequirementDetailFragment.newInstance(item.id)

        // Replace the current list fragment with the detail fragment
        parentFragmentManager.beginTransaction()
            .replace(R.id.fragment_container_sn, detailFragment) // 🔁 use your container id here
            .addToBackStack(null) // so back button returns to list
            .commit()
    }


    override fun onExplanationChipClicked(
        item: SnCompetencyRequirement,
        type: ExplanationChipType
    ) {
        // TODO: open to specific section (Why / What / Real-world)
        val label = when (type) {
            ExplanationChipType.WHY -> "Why this matters"
            ExplanationChipType.WHAT -> "What this skill covers"
            ExplanationChipType.REAL_WORLD -> "Real-world nursing"
        }
        Toast.makeText(
            requireContext(),
            "$label for ${item.title}",
            Toast.LENGTH_SHORT
        ).show()
    }
}
