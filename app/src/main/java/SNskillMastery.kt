package com.example.nursync.student.skills

import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AutoCompleteTextView
import android.widget.EditText
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.toolbox.StringRequest
import com.android.volley.toolbox.Volley
import com.example.nursync.R
import com.google.android.flexbox.FlexboxLayout
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import org.json.JSONException
import org.json.JSONObject
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

/* ============================================================
 *  DATA MODEL
 * ============================================================ */

data class SnSkillChecklist(
    val id: Int,
    val title: String,
    val summary: String,
    val category: String,
    val ward: String,          // maps to skill_area in DB
    val status: String,
    val stepsCount: Int?,
    val equipmentCount: Int?,
    val updatedAtRaw: String?
)

/* ============================================================
 *  ADAPTER
 * ============================================================ */

class SnSkillChecklistAdapter(
    private val items: MutableList<SnSkillChecklist>,
    private val onOpenChecklist: (SnSkillChecklist) -> Unit
) : RecyclerView.Adapter<SnSkillChecklistAdapter.SkillViewHolder>() {

    inner class SkillViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val card: MaterialCardView = view.findViewById(R.id.cardSkillChecklist)
        val txtTitle = view.findViewById<android.widget.TextView>(R.id.txtSkillTitle)
        val txtSummary = view.findViewById<android.widget.TextView>(R.id.txtSkillShortSummary)
        val txtStatusLine = view.findViewById<android.widget.TextView>(R.id.txtSkillStatus)
        val txtSteps = view.findViewById<android.widget.TextView>(R.id.txtSkillSteps)
        val txtEquipment = view.findViewById<android.widget.TextView>(R.id.txtSkillEquipment)
        val txtUpdatedAt = view.findViewById<android.widget.TextView>(R.id.txtSkillUpdatedAt)
        val chipLayout: FlexboxLayout = view.findViewById(R.id.layoutSkillChips)
        val btnOpen = view.findViewById<MaterialButton>(R.id.btnOpenChecklist)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SkillViewHolder {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_sn_skill_checklist, parent, false)
        return SkillViewHolder(v)
    }

    override fun onBindViewHolder(holder: SkillViewHolder, position: Int) {
        val item = items[position]

        holder.txtTitle.text = item.title
        holder.txtSummary.text = if (item.summary.isBlank()) "—" else item.summary

        holder.txtStatusLine.text = when (item.status.lowercase(Locale.getDefault())) {
            "published" -> "Published · View-only"
            "draft" -> "Draft · Not visible"
            else -> item.status
        }

        val steps = item.stepsCount ?: 0
        val equip = item.equipmentCount ?: 0
        holder.txtSteps.text = "$steps steps"
        holder.txtEquipment.text = "$equip equipment"

        holder.txtUpdatedAt.text = formatRelativeUpdatedAt(item.updatedAtRaw)

        // --- chips (status / category / ward) ---
        holder.chipLayout.removeAllViews()

        fun addIconChip(label: String, iconRes: Int?) {
            if (label.isBlank()) return

            val ctx = holder.itemView.context
            val chip = Chip(ctx).apply {
                text = label
                textSize = 11f
                isClickable = false
                isCheckable = false
                setTextColor(Color.parseColor("#0F172A"))
                // soft pill background (same as your list chips)
                background = ContextCompat.getDrawable(ctx, R.drawable.bg_chip_neutral)

                iconRes?.let {
                    chipIcon = ContextCompat.getDrawable(ctx, it)
                    isChipIconVisible = true
                }

                // a bit of internal padding
                chipStartPadding = 20f
                chipEndPadding = 20f
            }

            val lp = FlexboxLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 0, 12, 12)
            holder.chipLayout.addView(chip, lp)
        }

        // these icon drawables are placeholders — create them in res/drawable
        addIconChip(item.category, R.drawable.ic_layers) // e.g. tag icon
        addIconChip(item.ward, R.drawable.ic_factory)         // e.g. map-pin / ward icon

        holder.btnOpen.setOnClickListener { onOpenChecklist(item) }
        holder.card.setOnClickListener { onOpenChecklist(item) }
    }

    override fun getItemCount(): Int = items.size

    fun replaceAll(newItems: List<SnSkillChecklist>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    companion object {
        private fun formatRelativeUpdatedAt(raw: String?): String {
            if (raw.isNullOrBlank()) return "Updated —"
            return try {
                val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                sdf.timeZone = TimeZone.getTimeZone("UTC")
                val date = sdf.parse(raw) ?: return "Updated —"
                val now = Date()
                val diffMillis = now.time - date.time
                val diffDays = abs(diffMillis / (1000 * 60 * 60 * 24))

                when {
                    diffDays <= 0 -> "Updated today"
                    diffDays == 1L -> "Updated 1 day ago"
                    diffDays < 7L -> "Updated $diffDays days ago"
                    else -> {
                        val out = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
                        "Updated " + out.format(date)
                    }
                }
            } catch (e: ParseException) {
                "Updated —"
            }
        }
    }
}

/* ============================================================
 *  FRAGMENT
 * ============================================================ */

class SnSkillMasteryListFragment : Fragment() {

    private lateinit var rvSkills: RecyclerView
    private lateinit var etSearch: EditText
    private lateinit var dropdownCategory: AutoCompleteTextView
    private lateinit var dropdownWard: AutoCompleteTextView

    private lateinit var requestQueue: RequestQueue

    private lateinit var adapter: SnSkillChecklistAdapter
    private val allItems = mutableListOf<SnSkillChecklist>()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.sn_skill_mastery_list, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        requestQueue = Volley.newRequestQueue(requireContext())

        rvSkills = view.findViewById(R.id.rvSkillChecklists)
        etSearch = view.findViewById(R.id.etSkillSearch)
        dropdownCategory = view.findViewById(R.id.dropdownSkillCategory)
        dropdownWard = view.findViewById(R.id.dropdownSkillWard)

        // RecyclerView
        rvSkills.layoutManager = GridLayoutManager(requireContext(), 1)
        adapter = SnSkillChecklistAdapter(mutableListOf()) { skill ->

            val fragment = SnSkillChecklistDetailFragment.newInstance(skill.id)
            val activity = requireActivity()

            // Prefer student container if it exists; otherwise fall back to main fragment_container
            val containerId = when {
                activity.findViewById<View?>(R.id.fragment_container_sn) != null ->
                    R.id.fragment_container_sn
                activity.findViewById<View?>(R.id.fragment_container) != null ->
                    R.id.fragment_container
                else -> throw IllegalStateException("No fragment container found for SnSkillChecklistDetailFragment")
            }

            activity.supportFragmentManager.beginTransaction()
                .replace(containerId, fragment)
                .addToBackStack(null)
                .commit()
        }


        rvSkills.adapter = adapter

        setupSearchListener()
        setupDropdownListeners()

        fetchSkillChecklists()
    }

    /* ------------------ Networking ------------------ */

    private fun fetchSkillChecklists() {
        val url =
            "https://nursync.online/api/v1/skill_mastery_checklist/skill_checklist.php?status=published"

        val request = StringRequest(
            Request.Method.GET,
            url,
            { response ->
                try {
                    val snippet = response.take(150)
                    Log.d("SN_SKILL_API", "Raw response snippet: $snippet")

                    val jsonStart = response.indexOf('{')
                    if (jsonStart == -1) {
                        Toast.makeText(
                            requireContext(),
                            "Response is not JSON (starts with: ${snippet.take(20)})",
                            Toast.LENGTH_SHORT
                        ).show()
                        return@StringRequest
                    }

                    val jsonString = response.substring(jsonStart).trim()
                    val json = JSONObject(jsonString)

                    val success = json.optBoolean("success", false)
                    if (!success) {
                        Toast.makeText(
                            requireContext(),
                            json.optString("message", "Failed to load skills."),
                            Toast.LENGTH_SHORT
                        ).show()
                        return@StringRequest
                    }

                    val dataArray = json.getJSONArray("data")
                    allItems.clear()

                    for (i in 0 until dataArray.length()) {
                        val obj = dataArray.getJSONObject(i)

                        val id = obj.optInt("id")
                        val title = obj.optString("title", "")
                        val summary = obj.optString("summary", "")
                        val category = obj.optString("category", "")
                        val ward = obj.optString("skill_area", "")
                        val status = obj.optString("status", "")
                        val updatedAt = obj.optString("updated_at", null)

                        val stepsCount =
                            if (obj.has("steps_count")) obj.optInt("steps_count") else null
                        val equipmentCount =
                            if (obj.has("equipment_count")) obj.optInt("equipment_count") else null

                        allItems.add(
                            SnSkillChecklist(
                                id = id,
                                title = title,
                                summary = summary,
                                category = category,
                                ward = ward,
                                status = status,
                                stepsCount = stepsCount,
                                equipmentCount = equipmentCount,
                                updatedAtRaw = updatedAt
                            )
                        )
                    }

                    Toast.makeText(
                        requireContext(),
                        "Loaded ${allItems.size} skills",
                        Toast.LENGTH_SHORT
                    ).show()

                    buildFilterOptions()
                    applyFilters()

                } catch (e: JSONException) {
                    Toast.makeText(
                        requireContext(),
                        "Parse error: ${e.message}",
                        Toast.LENGTH_SHORT
                    ).show()
                    Log.e("SN_SKILL_API", "JSON parse error", e)
                }
            },
            { error ->
                Toast.makeText(
                    requireContext(),
                    "Network error: ${error.message}",
                    Toast.LENGTH_SHORT
                ).show()
                Log.e("SN_SKILL_API", "Volley error", error)
            }
        )

        requestQueue.add(request)
    }

    /* ------------------ Filters + Search ------------------ */

    private fun setupSearchListener() {
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun afterTextChanged(s: Editable?) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                applyFilters()
            }
        })
    }

    private fun setupDropdownListeners() {
        dropdownCategory.setOnItemClickListener { _, _, _, _ ->
            applyFilters()
        }
        dropdownWard.setOnItemClickListener { _, _, _, _ ->
            applyFilters()
        }
    }

    private fun buildFilterOptions() {
        val ctx = requireContext()

        val categories = mutableSetOf<String>()
        val wards = mutableSetOf<String>()

        for (item in allItems) {
            if (item.category.isNotBlank()) categories.add(item.category)
            if (item.ward.isNotBlank()) wards.add(item.ward)
        }

        val categoryList = mutableListOf("All categories")
        categoryList.addAll(categories.sorted())

        val wardList = mutableListOf("All wards")
        wardList.addAll(wards.sorted())

        dropdownCategory.setAdapter(
            android.widget.ArrayAdapter(
                ctx,
                android.R.layout.simple_list_item_1,
                categoryList
            )
        )
        dropdownWard.setAdapter(
            android.widget.ArrayAdapter(
                ctx,
                android.R.layout.simple_list_item_1,
                wardList
            )
        )

        dropdownCategory.setText("All categories", false)
        dropdownWard.setText("All wards", false)
    }

    private fun applyFilters() {
        val query = etSearch.text?.toString()?.trim() ?: ""
        val selectedCategory = dropdownCategory.text?.toString() ?: "All categories"
        val selectedWard = dropdownWard.text?.toString() ?: "All wards"

        val qLower = query.lowercase(Locale.getDefault())

        val filtered = allItems.filter { item ->
            var match = true

            if (query.isNotEmpty()) {
                val haystack = "${item.title} ${item.summary} ${item.category} ${item.ward}"
                    .lowercase(Locale.getDefault())
                match = haystack.contains(qLower)
            }

            if (selectedCategory != "All categories") {
                match = match && item.category == selectedCategory
            }

            if (selectedWard != "All wards") {
                match = match && item.ward == selectedWard
            }

            match
        }

        adapter.replaceAll(filtered)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        if (::requestQueue.isInitialized) {
            requestQueue.cancelAll { true }
        }
    }
}
