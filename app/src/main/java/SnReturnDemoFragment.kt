package com.example.nursync

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.android.volley.Request
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import com.google.android.flexbox.FlexboxLayout
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import org.json.JSONArray
import org.json.JSONObject

/**
 * Student – Return Demo list
 * Layout: sn_returndemo.xml
 */
class SnReturnDemoFragment : Fragment() {

    private lateinit var rvReturnDemos: RecyclerView
    private lateinit var etSearchReturnDemo: EditText
    private lateinit var filterAreaContainer: LinearLayout
    private lateinit var tvFilterArea: TextView

    private lateinit var adapter: ReturnDemoSkillAdapter

    // Full list from backend
    private val allSkills = mutableListOf<ReturnDemoSkill>()
    // Filtered list shown in RecyclerView
    private val visibleSkills = mutableListOf<ReturnDemoSkill>()

    // Current filters
    private var selectedAreaKey: String = "ALL"
    private var currentSearchQuery: String = ""

    // Label ↔ key (key is what we filter on)
    private val areaOptions = listOf(
        "All areas"              to "ALL",
        "Community Health (CHN)" to "CHN",
        "ICU"                    to "ICU",
        "OB Ward"                to "OB",
        "Psychiatric (PSYCH)"    to "PSYCH"
    )

    private val BASE_URL =
        "https://nursync.online/api/v1/returndemo/returndemo_skills.php"

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        // uses sn_returndemo.xml
        return inflater.inflate(R.layout.sn_returndemo, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // --- Find views from sn_returndemo.xml ---
        rvReturnDemos = view.findViewById(R.id.rvReturnDemos)
        etSearchReturnDemo = view.findViewById(R.id.etSearchReturnDemo)
        filterAreaContainer = view.findViewById(R.id.filterAreaContainer)
        tvFilterArea = view.findViewById(R.id.tvFilterArea)

        rvReturnDemos.layoutManager = LinearLayoutManager(requireContext())

        // Adapter uses visibleSkills (filtered list)
        adapter = ReturnDemoSkillAdapter(visibleSkills) { skill ->
            // Open detail fragment for this skill
            val frag = SnReturnDemoDetailFragment.newInstance(skill.id, skill.title)

            parentFragmentManager.beginTransaction()
                .replace(R.id.fragment_container_sn, frag)   // same container you use in SnMainActivity
                .addToBackStack(null)
                .commit()
        }
        rvReturnDemos.adapter = adapter

        // Search filter (local, on the loaded list)
        etSearchReturnDemo.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun afterTextChanged(s: Editable?) {}

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                currentSearchQuery = s?.toString()?.trim().orEmpty()
                applyFilters()
            }
        })

        // Area filter chip -> single-choice dialog
        filterAreaContainer.setOnClickListener {
            val labels = areaOptions.map { it.first }.toTypedArray()
            val currentIndex = areaOptions.indexOfFirst { it.second == selectedAreaKey }
                .takeIf { it >= 0 } ?: 0

            AlertDialog.Builder(requireContext())
                .setTitle("Filter by area")
                .setSingleChoiceItems(labels, currentIndex) { dialog, which ->
                    val (label, key) = areaOptions[which]
                    selectedAreaKey = key
                    tvFilterArea.text = label
                    applyFilters()
                    dialog.dismiss()
                }
                .show()
        }

        // Load data from PHP backend
        loadSkills()
    }

    private fun loadSkills() {
        val url = "$BASE_URL?action=list"

        val queue = Volley.newRequestQueue(requireContext())

        val request = JsonObjectRequest(
            Request.Method.GET,
            url,
            null,
            { response ->
                val success = response.optBoolean("success", false)
                if (!success) {
                    Toast.makeText(requireContext(), "Failed to load return demos", Toast.LENGTH_SHORT).show()
                    return@JsonObjectRequest
                }

                val dataArray: JSONArray? = response.optJSONArray("data")
                allSkills.clear()

                if (dataArray != null) {
                    for (i in 0 until dataArray.length()) {
                        val obj: JSONObject = dataArray.optJSONObject(i) ?: continue

                        val id = obj.optInt("id")
                        val slug = obj.optString("slug")
                        val title = obj.optString("title")
                        val description = obj.optString("description")
                        val level = obj.optString("level")
                        val hazardsText = obj.optString("hazards_text")
                        val clinicalWards = obj.optString("clinical_wards")
                        val updatedAt = obj.optString("updated_at")

                        // Map wards string to a compact key used in filters
                        val areaKey = mapAreaKey(clinicalWards)

                        // ---------- TAGS: now always a JSON array ----------
                        val tagsArray = obj.optJSONArray("tags") ?: JSONArray()
                        val tags = mutableListOf<String>()
                        for (t in 0 until tagsArray.length()) {
                            val tagVal = tagsArray.optString(t)
                            if (!tagVal.isNullOrBlank()) tags.add(tagVal.trim())
                        }

                        // Optional: if in future you add "steps_count" in JSON
                        val stepsCount = obj.optInt("steps_count", 0)

                        val skill = ReturnDemoSkill(
                            id = id,
                            slug = slug,
                            title = title,
                            description = description,
                            level = level,
                            hazardsText = hazardsText,
                            clinicalWards = clinicalWards,
                            areaKey = areaKey,
                            tags = tags,
                            updatedAt = updatedAt,
                            stepsCount = stepsCount
                        )

                        allSkills.add(skill)
                    }
                }

                // Initial visible list
                applyFilters()
            },
            { error ->
                error.printStackTrace()
                Toast.makeText(requireContext(), "Error: ${error.message}", Toast.LENGTH_SHORT).show()
            }
        )

        queue.add(request)
    }

    /**
     * Map the clinicalWards string from API to our filter key.
     * You can tweak these contains() rules any way you like.
     */
    private fun mapAreaKey(clinicalWards: String?): String {
        if (clinicalWards.isNullOrBlank()) return "OTHER"
        val s = clinicalWards.lowercase()

        return when {
            "chn" in s || "community" in s -> "CHN"
            "icu" in s -> "ICU"
            "ob" in s && "ward" in s -> "OB"
            "psych" in s || "psychiatric" in s -> "PSYCH"
            else -> "OTHER"
        }
    }

    /**
     * Apply local filters: search + area.
     */
    private fun applyFilters() {
        val query = currentSearchQuery.lowercase()

        visibleSkills.clear()

        for (skill in allSkills) {
            // --- Area filter ---
            val matchesArea = when (selectedAreaKey) {
                "ALL"   -> true
                else    -> skill.areaKey.equals(selectedAreaKey, ignoreCase = true)
            }

            if (!matchesArea) continue

            // --- Text search filter ---
            if (query.isNotBlank()) {
                val haystack = buildString {
                    append(skill.title)
                    append(" ")
                    append(skill.description ?: "")
                    append(" ")
                    append(skill.clinicalWards ?: "")
                    append(" ")
                    append(skill.tags.joinToString(" "))
                }.lowercase()

                if (!haystack.contains(query)) continue
            }

            visibleSkills.add(skill)
        }

        adapter.notifyDataSetChanged()
    }
}

/* ---------- DATA MODEL ---------- */

data class ReturnDemoSkill(
    val id: Int,
    val slug: String,
    val title: String,
    val description: String?,
    val level: String?,
    val hazardsText: String?,
    val clinicalWards: String?,
    val areaKey: String,                // <- used for area filter
    val tags: List<String> = emptyList(),
    val updatedAt: String?,
    val stepsCount: Int = 0
)

/* ---------- ADAPTER & VIEWHOLDER (item_sn_return_demo.xml) ---------- */

class ReturnDemoSkillAdapter(
    private val items: List<ReturnDemoSkill>,
    private val onItemClick: (ReturnDemoSkill) -> Unit
) : RecyclerView.Adapter<ReturnDemoSkillViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ReturnDemoSkillViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_sn_return_demo, parent, false)
        return ReturnDemoSkillViewHolder(view)
    }

    override fun onBindViewHolder(holder: ReturnDemoSkillViewHolder, position: Int) {
        val skill = items[position]
        holder.bind(skill, onItemClick)
    }

    override fun getItemCount(): Int = items.size
}

class ReturnDemoSkillViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {

    private val card: MaterialCardView = itemView as MaterialCardView
    private val tvTitle: TextView = itemView.findViewById(R.id.tvTitle)
    private val tvDescription: TextView = itemView.findViewById(R.id.tvDescription)
    private val tvAreaChip: TextView = itemView.findViewById(R.id.tvAreaChip)
    private val tvSteps: TextView = itemView.findViewById(R.id.tvSteps)
    private val tvUpdatedAt: TextView = itemView.findViewById(R.id.tvUpdatedAt)
    private val layoutTags: FlexboxLayout = itemView.findViewById(R.id.layoutTags)
    private val btnViewProcedure: MaterialButton = itemView.findViewById(R.id.btnViewProcedure)
    private val ivStatus: ImageView = itemView.findViewById(R.id.ivStatus)

    fun bind(skill: ReturnDemoSkill, onItemClick: (ReturnDemoSkill) -> Unit) {
        tvTitle.text = skill.title
        tvDescription.text = skill.description ?: ""

        tvAreaChip.text =
            if (!skill.clinicalWards.isNullOrBlank()) skill.clinicalWards else "General area"

        val label = if (skill.stepsCount == 1) "step" else "steps"
        tvSteps.text = "${skill.stepsCount} $label"

        // "X days ago" label
        tvUpdatedAt.text = formatUpdatedAgo(skill.updatedAt)

        ivStatus.setImageResource(R.drawable.ic_procedureguide)

        renderTags(skill.tags)

        card.setOnClickListener { onItemClick(skill) }
        btnViewProcedure.setOnClickListener { onItemClick(skill) }
    }

    /** Render ALL tags as pill chips that auto-wrap inside FlexboxLayout */
    private fun renderTags(tags: List<String>) {
        layoutTags.removeAllViews()

        if (tags.isEmpty()) {
            layoutTags.visibility = View.GONE
            return
        }

        layoutTags.visibility = View.VISIBLE
        val ctx = itemView.context

        tags.forEachIndexed { index, rawTag ->
            val tag = rawTag.trim()
            if (tag.isEmpty()) return@forEachIndexed

            val colors = getTagColors(index)

            // Outer pill card
            val chipCard = MaterialCardView(ctx).apply {
                radius = dp(999).toFloat()
                setCardBackgroundColor(colors.bgColor)
                strokeColor = colors.strokeColor
                strokeWidth = dp(1)
                useCompatPadding = false
                preventCornerOverlap = true

                layoutParams = FlexboxLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(0, 0, dp(8), dp(6)) // right & bottom spacing
                }
            }

            // Inner text label
            val chipText = TextView(ctx).apply {
                text = tag
                textSize = 12f
                setTextColor(colors.textColor)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }

            chipCard.addView(chipText)
            layoutTags.addView(chipCard)
        }
    }

    /** Convert raw date string → "X days ago" */
    private fun formatUpdatedAgo(updatedAt: String?): String {
        if (updatedAt.isNullOrBlank()) return "Updated recently"

        return try {
            val sdf = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
            val updatedDate = sdf.parse(updatedAt) ?: return "Updated recently"

            val now = java.util.Date()
            val diffMillis = now.time - updatedDate.time
            val days = diffMillis / (1000L * 60L * 60L * 24L)

            when {
                days <= 0L -> "Updated today"
                days == 1L -> "Updated 1 day ago"
                else -> "Updated $days days ago"
            }
        } catch (e: Exception) {
            "Updated recently"
        }
    }

    private fun dp(value: Int): Int {
        val density = itemView.resources.displayMetrics.density
        return (value * density).toInt()
    }

    private data class TagColors(
        val bgColor: Int,
        val strokeColor: Int,
        val textColor: Int
    )

    /**
     * Color palette per index:
     *  0 → blue, 1 → mint, 2 → yellow, 3 → pink, then repeat.
     */
    private fun getTagColors(index: Int): TagColors {
        return when (index % 4) {
            0 -> TagColors(
                bgColor = 0xFFEAF2FF.toInt(),
                strokeColor = 0xFFB9D0FF.toInt(),
                textColor = 0xFF1D4ED8.toInt()
            )
            1 -> TagColors(
                bgColor = 0xFFE6FAF5.toInt(),
                strokeColor = 0xFF9DEBD7.toInt(),
                textColor = 0xFF059669.toInt()
            )
            2 -> TagColors(
                bgColor = 0xFFFFF7E5.toInt(),
                strokeColor = 0xFFFED7AA.toInt(),
                textColor = 0xFFB45309.toInt()
            )
            else -> TagColors(
                bgColor = 0xFFFFEEF2.toInt(),
                strokeColor = 0xFFFFC2D1.toInt(),
                textColor = 0xFFB4235E.toInt()
            )
        }
    }
}
