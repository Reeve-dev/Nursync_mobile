package com.example.nursync

import android.content.Context
import android.os.Bundle
import android.text.Editable
import android.graphics.Color
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextWatcher
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import com.example.nursync.assessment.NewAssessmentGuideFragment
import com.example.nursync.student.assessment.AssessmentGuideDetailFragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import org.json.JSONException
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/* ==============================
 *  DATA MODEL
 * ============================== */

data class AssessmentGuide(
    val id: Int,
    val title: String,
    val summary: String,
    val status: String,
    val updatedAt: String,
    val tags: List<String> = emptyList()
)

/* ==============================
 *  FRAGMENT
 * ============================== */

class AssessmentGuidesFragment : Fragment() {

    // Base URL for the CI assessment guides endpoint
    private val ASSESS_GUIDES_URL = "https://nursync.online/api/v1/assessments/CI_assessment_guides.php"

    private lateinit var requestQueue: RequestQueue

    private lateinit var recyclerGuides: RecyclerView
    private lateinit var layoutLoading: LinearLayout
    private lateinit var layoutEmpty: LinearLayout
    private lateinit var inputSearch: EditText
    private lateinit var btnAssessmentNew: MaterialButton

    private lateinit var adapter: AssessmentGuidesAdapter
    private val allGuides = mutableListOf<AssessmentGuide>()
    private val filteredGuides = mutableListOf<AssessmentGuide>()

    // State - Consistent with other fragments
    private var facultyDbId: Int = -1  // Numeric database ID from login.php

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.assessment_guides, container, false)

        // Get faculty ID using the same method as other fragments
        facultyDbId = getCurrentFacultyId(requireContext())

        if (facultyDbId == -1) {
            Toast.makeText(
                requireContext(),
                "Error: No user session found. Please log in again.",
                Toast.LENGTH_LONG
            ).show()
            parentFragmentManager.popBackStack()
            return view
        }

        Log.d("ASSESS_GUIDES", "=== DEBUG INFO ===")
        Log.d("ASSESS_GUIDES", "Faculty DB ID: $facultyDbId")
        Log.d("ASSESS_GUIDES", "==================")

        // Init Volley queue
        requestQueue = Volley.newRequestQueue(requireContext().applicationContext)

        // Views
        recyclerGuides = view.findViewById(R.id.recyclerGuides)
        layoutLoading = view.findViewById(R.id.layoutLoading)
        layoutEmpty = view.findViewById(R.id.layoutEmpty)
        inputSearch = view.findViewById(R.id.inputSearch)
        btnAssessmentNew = view.findViewById(R.id.btnAssessmentNew)
        val dropStatusFilter = view.findViewById<MaterialAutoCompleteTextView>(R.id.dropStatusFilter)

        // Status filter setup
        val statusesDisplay = listOf("All statuses", "Draft", "Published")
        val statusesValues = listOf("", "draft", "published")   // "" means ALL

        val adapterStatus = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_list_item_1,
            statusesDisplay
        )

        dropStatusFilter.setAdapter(adapterStatus)
        dropStatusFilter.setText("All statuses", false)

        dropStatusFilter.setOnItemClickListener { _, _, position, _ ->
            val selected = statusesValues[position]
            filterByStatus(selected)
        }

        // RecyclerView setup
        recyclerGuides.layoutManager = LinearLayoutManager(requireContext())
        adapter = AssessmentGuidesAdapter(
            items = filteredGuides,
            onClick = { guide ->
                openGuideDetail(guide)
            },
            onEditClick = { guide ->
                openGuideEdit(guide)
            }
        )
        recyclerGuides.adapter = adapter

        // New guide button
        btnAssessmentNew.setOnClickListener {
            openNewGuide()
        }

        // Search listener (local filter)
        inputSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                applyFilter(s?.toString() ?: "")
            }
        })

        // Load data
        fetchGuides()

        return view
    }

    /* ------------------------------------------------------ */
    /*  SAFE HELPER FUNCTION - SAME AS OTHER FRAGMENTS       */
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
                Log.e("ASSESS_GUIDES", "Error getting $key: ${e.message}")
                default
            }
        }

        Log.d("ASSESS_GUIDES", "=== Getting faculty ID ===")

        // First priority: userId (database ID - e.g., 63)
        val userId = safeGetInt("userId", -1)
        if (userId > 0) {
            Log.d("ASSESS_GUIDES", "✓ Using userId: $userId")
            return userId
        }

        val user_id = safeGetInt("user_id", -1)
        if (user_id > 0) {
            Log.d("ASSESS_GUIDES", "✓ Using user_id: $user_id")
            return user_id
        }

        val keyUserId = safeGetInt("KEY_USER_ID", -1)
        if (keyUserId > 0) {
            Log.d("ASSESS_GUIDES", "✓ Using KEY_USER_ID: $keyUserId")
            return keyUserId
        }

        // Second priority: faculty_id
        val faculty_id = safeGetInt("faculty_id", -1)
        if (faculty_id > 0) {
            Log.d("ASSESS_GUIDES", "✓ Using faculty_id: $faculty_id")
            return faculty_id
        }

        // Last resort: facultyId (employee number - e.g., "252008")
        val facultyId = safeGetInt("facultyId", -1)
        if (facultyId > 0) {
            Log.d("ASSESS_GUIDES", "✓ Using facultyId (employee number): $facultyId")
            return facultyId
        }

        Log.e("ASSESS_GUIDES", "✗ No valid faculty ID found")
        return -1
    }

    private fun filterByStatus(status: String) {
        filteredGuides.clear()

        filteredGuides.addAll(
            allGuides.filter { guide ->
                if (status.isBlank()) true   // "All statuses"
                else guide.status.equals(status, ignoreCase = true)
            }
        )

        adapter.notifyDataSetChanged()

        if (filteredGuides.isEmpty()) {
            recyclerGuides.visibility = View.GONE
            showEmpty(true)
        } else {
            recyclerGuides.visibility = View.VISIBLE
            showEmpty(false)
        }
    }

    // Cleans weird leftovers like ['Common'] -> Common
    private fun cleanTag(raw: String): String {
        return raw
            .replace("[", "")
            .replace("]", "")
            .replace("'", "")
            .trim()
    }

    private fun fetchGuides() {
        showLoading(true)
        showEmpty(false)
        recyclerGuides.visibility = View.GONE

        if (facultyDbId == -1) {
            showError("Faculty ID not found. Please log in again.")
            return
        }

        val url = "$ASSESS_GUIDES_URL?action=list&faculty_id=$facultyDbId"
        Log.d("ASSESS_GUIDES", "Fetching from URL: $url")

        val req = JsonObjectRequest(
            Request.Method.GET,
            url,
            null,
            { response ->
                try {
                    Log.d("ASSESS_GUIDES", "Response received: ${response.toString().take(500)}...")

                    val ok = response.optBoolean("ok", false)
                    if (!ok) {
                        val errorMsg = response.optString("error", response.optString("message", "Failed to load guides"))
                        showError(errorMsg)
                        return@JsonObjectRequest
                    }

                    val dataArr = response.optJSONArray("guides")
                    allGuides.clear()

                    if (dataArr != null) {
                        for (i in 0 until dataArr.length()) {
                            val obj = dataArr.getJSONObject(i)

                            // read tags array from PHP
                            val tagsList = mutableListOf<String>()
                            val tagsArr = obj.optJSONArray("tags")
                            if (tagsArr != null) {
                                for (j in 0 until tagsArr.length()) {
                                    val rawTag = tagsArr.optString(j)
                                    val tag = cleanTag(rawTag)
                                    if (tag.isNotBlank()) {
                                        tagsList.add(tag)
                                    }
                                }
                            }

                            allGuides.add(
                                AssessmentGuide(
                                    id = obj.optInt("id"),
                                    title = obj.optString("title"),
                                    summary = obj.optString("summary"),
                                    status = obj.optString("status"),
                                    updatedAt = obj.optString("updated_at"),
                                    tags = tagsList
                                )
                            )
                        }
                    }

                    allGuides.sortByDescending { it.updatedAt }
                    applyFilter(inputSearch.text?.toString() ?: "")
                    showLoading(false)

                } catch (e: JSONException) {
                    e.printStackTrace()
                    showError("Error parsing server response: ${e.message}")
                }
            },
            { error ->
                error.printStackTrace()
                showError("Network error: ${error.localizedMessage ?: "Unknown"}")
                Log.e("ASSESS_GUIDES", "Volley error: ${error.message}")
            }
        )

        requestQueue.add(req)
    }

    private fun applyFilter(query: String) {
        val q = query.trim().lowercase(Locale.getDefault())
        filteredGuides.clear()

        if (q.isEmpty()) {
            filteredGuides.addAll(allGuides)
        } else {
            for (g in allGuides) {
                if (g.title.lowercase(Locale.getDefault()).contains(q) ||
                    g.summary.lowercase(Locale.getDefault()).contains(q) ||
                    g.tags.any { it.lowercase(Locale.getDefault()).contains(q) }
                ) {
                    filteredGuides.add(g)
                }
            }
        }

        adapter.notifyDataSetChanged()

        if (filteredGuides.isEmpty()) {
            recyclerGuides.visibility = View.GONE
            showEmpty(true)
        } else {
            recyclerGuides.visibility = View.VISIBLE
            showEmpty(false)
        }
    }

    private fun showLoading(show: Boolean) {
        layoutLoading.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun showEmpty(show: Boolean) {
        layoutEmpty.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun showError(msg: String) {
        showLoading(false)
        Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
        if (filteredGuides.isEmpty() && allGuides.isEmpty()) {
            showEmpty(true)
        }
    }

    /* ------------------------------------------------------ */
    /*  Navigation functions                                  */
    /* ------------------------------------------------------ */

    private fun openGuideDetail(guide: AssessmentGuide) {
        // Try to open with just ID (most common case)
        try {
            // First, try the simple version with just ID
            val detailFragment = AssessmentGuideDetailFragment.newInstance(guide.id)

            parentFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, detailFragment)
                .addToBackStack(null)
                .commit()
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(
                requireContext(),
                "Cannot open guide detail: ${e.message}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun openGuideEdit(guide: AssessmentGuide) {
        // Try to open with just ID (most common case)
        try {
            // First, try the simple version with just ID
            val editFragment = AssessmentGuideEditFragment.newInstance(guide.id)

            parentFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, editFragment)
                .addToBackStack(null)
                .commit()
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(
                requireContext(),
                "Cannot open editor: ${e.message}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun openNewGuide() {
        // Use the imported class directly
        val newFragment = NewAssessmentGuideFragment.newInstance()

        parentFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, newFragment)
            .addToBackStack(null)
            .commit()
    }
    companion object {
        fun newInstance(): AssessmentGuidesFragment = AssessmentGuidesFragment()
    }
}

/* ==============================
 *  ADAPTER + VIEW HOLDER
 * ============================== */

class AssessmentGuidesAdapter(
    private val items: List<AssessmentGuide>,
    private val onClick: (AssessmentGuide) -> Unit,
    private val onEditClick: (AssessmentGuide) -> Unit
) : RecyclerView.Adapter<AssessmentGuidesAdapter.GuideViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): GuideViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_assessment_guide, parent, false)
        return GuideViewHolder(view)
    }

    override fun onBindViewHolder(holder: GuideViewHolder, position: Int) {
        val item = items[position]
        holder.bind(item, onClick, onEditClick)
    }

    override fun getItemCount(): Int = items.size

    class GuideViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {

        private val txtTitle: TextView = itemView.findViewById(R.id.txtTitle)
        private val txtSummary: TextView = itemView.findViewById(R.id.txtSummary)
        private val txtPublished: TextView = itemView.findViewById(R.id.txtPublished)
        private val txtTag: TextView = itemView.findViewById(R.id.txtTag)
        private val txtUpdatedAgo: TextView = itemView.findViewById(R.id.txtUpdatedAgo)
        private val txtPerspective: TextView = itemView.findViewById(R.id.txtPerspective)
        private val btnOpen: MaterialButton = itemView.findViewById(R.id.btnOpen)
        private val btnEdit: MaterialButton = itemView.findViewById(R.id.btnEdit)

        fun bind(
            item: AssessmentGuide,
            onClick: (AssessmentGuide) -> Unit,
            onEditClick: (AssessmentGuide) -> Unit
        ) {
            txtTitle.text = item.title.ifBlank { "Untitled guide" }
            txtSummary.text =
                if (item.summary.isBlank()) "No summary provided" else item.summary

            txtPublished.text = if (item.status == "published") {
                "Published guide"
            } else {
                item.status.replaceFirstChar { it.uppercase() } + " guide"
            }

            txtPerspective.text = "CI evaluation perspective"
            txtUpdatedAgo.text = buildUpdatedText(item.updatedAt)

            // ----- TAG CARDS INSIDE txtTag -----
            if (item.tags.isNotEmpty()) {
                val sb = SpannableStringBuilder()

                item.tags.forEachIndexed { index, tag ->
                    if (tag.isBlank()) return@forEachIndexed

                    if (sb.isNotEmpty()) {
                        // small gap between chips
                        sb.append("  ")
                    }

                    val start = sb.length
                    sb.append(tag)
                    val end = sb.length

                    val (bg, textColor) = pickTagColors(index)

                    sb.setSpan(
                        TagChipSpan(
                            bgColor = bg,
                            textColor = textColor,
                            radius = 24f,
                            paddingH = 24f,
                            paddingV = 10f
                        ),
                        start,
                        end,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }

                txtTag.visibility = View.VISIBLE
                txtTag.text = sb
            } else {
                txtTag.visibility = View.GONE
            }

            itemView.setOnClickListener { onClick(item) }
            btnOpen.setOnClickListener { onClick(item) }
            btnEdit.setOnClickListener { onEditClick(item) }
        }

        private fun pickTagColors(index: Int): Pair<Int, Int> {
            // cycle 4 colors similar to your sample
            return when (index % 4) {
                0 -> Color.parseColor("#ECFCCB") to Color.parseColor("#3F6212") // green-ish
                1 -> Color.parseColor("#E0F2FE") to Color.parseColor("#075985") // blue-ish
                2 -> Color.parseColor("#E0EAFF") to Color.parseColor("#3730A3") // indigo
                else -> Color.parseColor("#FFE4E6") to Color.parseColor("#BE123C") // pink
            }
        }

        private fun buildUpdatedText(updatedAt: String): String {
            val relative = toRelativeTime(updatedAt)
            return if (relative != null) {
                "Updated $relative"
            } else {
                "Updated at $updatedAt"
            }
        }

        private fun toRelativeTime(serverDate: String): String? {
            if (serverDate.isBlank()) return null
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            sdf.timeZone = TimeZone.getTimeZone("UTC")

            return try {
                val date = sdf.parse(serverDate) ?: return null
                val now = Date()
                val diffMillis = now.time - date.time
                if (diffMillis <= 0) return "just now"

                val seconds = diffMillis / 1000
                val minutes = seconds / 60
                val hours = minutes / 60
                val days = hours / 24

                when {
                    minutes < 1 -> "just now"
                    minutes < 60 -> "$minutes minute${plural(minutes)} ago"
                    hours < 24 -> "$hours hour${plural(hours)} ago"
                    days < 7 -> "$days day${plural(days)} ago"
                    days < 30 -> {
                        val weeks = days / 7
                        "$weeks week${plural(weeks)} ago"
                    }
                    else -> {
                        val months = days / 30
                        "$months month${plural(months)} ago"
                    }
                }
            } catch (_: ParseException) {
                null
            }
        }

        private fun plural(value: Long): String = if (abs(value) == 1L) "" else "s"
        private fun plural(value: Int): String = if (abs(value) == 1) "" else "s"
    }
}