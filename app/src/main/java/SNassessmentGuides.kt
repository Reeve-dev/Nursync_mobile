package com.example.nursync.student.assessment
import androidx.recyclerview.widget.LinearLayoutManager
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import com.example.nursync.R
import org.json.JSONException
import java.text.ParseException
import java.text.SimpleDateFormat
import com.example.nursync.student.assessment.SNassessmentGuideDetailFragment

import java.util.*
import kotlin.math.abs

/* ==============================
 *  DATA MODEL
 * ============================== */

data class AssessmentGuide(
    val id: Int,
    val title: String,
    val summary: String,
    val status: String,
    val updatedAt: String
)

/* ==============================
 *  FRAGMENT  (RENAMED)
 * ============================== */

class SNassessmentGuidesFragment : Fragment() {

    // TODO: Change this to your real URL
    private val ASSESS_GUIDES_URL =
        "https://nursync.online/api/v1/assessments/ass_guides.php"

    private lateinit var requestQueue: RequestQueue

    private lateinit var recyclerGuides: RecyclerView
    private lateinit var layoutLoading: LinearLayout
    private lateinit var layoutEmpty: LinearLayout
    private lateinit var inputSearch: EditText

    private lateinit var adapter: AssessmentGuidesAdapter
    private val allGuides = mutableListOf<AssessmentGuide>()
    private val filteredGuides = mutableListOf<AssessmentGuide>()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.sn_assessment_guides, container, false)

        // Init Volley queue
        requestQueue = Volley.newRequestQueue(requireContext().applicationContext)

        // Views
        recyclerGuides = view.findViewById(R.id.recyclerGuides)
        layoutLoading = view.findViewById(R.id.layoutLoading)
        layoutEmpty = view.findViewById(R.id.layoutEmpty)
        inputSearch = view.findViewById(R.id.inputSearch)

        // RecyclerView setup (2-column grid like web cards)
        recyclerGuides.layoutManager = LinearLayoutManager(requireContext())
        adapter = AssessmentGuidesAdapter(filteredGuides) { guide ->

            val detailFragment = SNassessmentGuideDetailFragment.newInstance(
                guide.id,
                guide.title,
                guide.summary,
                guide.status,
                guide.updatedAt
            )

            parentFragmentManager.beginTransaction()
                .replace(R.id.fragment_container_sn, detailFragment)  // <-- this exists in activity_sn_main
                .addToBackStack(null)
                .commit()
        }
        recyclerGuides.adapter = adapter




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

    private fun fetchGuides() {
        showLoading(true)
        showEmpty(false)
        recyclerGuides.visibility = View.GONE

        val url = ASSESS_GUIDES_URL

        val req = JsonObjectRequest(
            Request.Method.GET,
            url,
            null,
            { response ->
                try {
                    val success = response.optBoolean("success", false)
                    if (!success) {
                        showError("Failed to load guides.")
                        return@JsonObjectRequest
                    }

                    val dataArr = response.optJSONArray("data")
                    allGuides.clear()

                    if (dataArr != null) {
                        for (i in 0 until dataArr.length()) {
                            val obj = dataArr.getJSONObject(i)

                            val id = obj.optInt("id")
                            val title = obj.optString("title")
                            val summary = obj.optString("summary")
                            val status = obj.optString("status")
                            val updatedAt = obj.optString("updated_at")

                            allGuides.add(
                                AssessmentGuide(
                                    id = id,
                                    title = title,
                                    summary = summary,
                                    status = status,
                                    updatedAt = updatedAt
                                )
                            )
                        }
                    }
                    allGuides.sortByDescending { it.updatedAt }
                    // Apply filter from current search text
                    applyFilter(inputSearch.text?.toString() ?: "")
                    showLoading(false)

                } catch (e: JSONException) {
                    e.printStackTrace()
                    showError("Error parsing server response.")
                }
            },
            { error ->
                error.printStackTrace()
                showError("Network error: ${error.localizedMessage ?: "Unknown"}")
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
                    g.summary.lowercase(Locale.getDefault()).contains(q)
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

    companion object {
        fun newInstance(): SNassessmentGuidesFragment = SNassessmentGuidesFragment()
    }
}

/* ==============================
 *  ADAPTER + VIEW HOLDER
 * ============================== */

class AssessmentGuidesAdapter(
    private val items: List<AssessmentGuide>,
    private val onClick: (AssessmentGuide) -> Unit
) : RecyclerView.Adapter<AssessmentGuidesAdapter.GuideViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): GuideViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_sn_assessment_guide, parent, false)
        return GuideViewHolder(view)
    }

    override fun onBindViewHolder(holder: GuideViewHolder, position: Int) {
        val item = items[position]
        holder.bind(item, onClick)
    }

    override fun getItemCount(): Int = items.size

    class GuideViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {

        private val txtTitle: TextView = itemView.findViewById(R.id.txtTitle)
        private val txtSummary: TextView = itemView.findViewById(R.id.txtSummary)
        private val txtPublished: TextView = itemView.findViewById(R.id.txtPublished)
        private val txtTag: TextView = itemView.findViewById(R.id.txtTag)
        private val txtUpdatedAgo: TextView = itemView.findViewById(R.id.txtUpdatedAgo)
        private val txtPerspective: TextView = itemView.findViewById(R.id.txtPerspective)
        private val btnOpen: TextView = itemView.findViewById(R.id.btnOpen)

        fun bind(item: AssessmentGuide, onClick: (AssessmentGuide) -> Unit) {
            txtTitle.text = item.title.ifBlank { "Untitled guide" }
            txtSummary.text = if (item.summary.isBlank()) "No summary provided" else item.summary

            txtPublished.text = if (item.status == "published") {
                "Published guide"
            } else {
                item.status.replaceFirstChar { it.uppercase() } + " guide"
            }

            txtTag.text = "TEST"   // static for now like your web sample
            txtPerspective.text = "CI evaluation perspective"
            txtUpdatedAgo.text = buildUpdatedText(item.updatedAt)

            itemView.setOnClickListener { onClick(item) }
            btnOpen.setOnClickListener { onClick(item) }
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
            } catch (e: ParseException) {
                null
            }
        }

        private fun plural(value: Long): String = if (abs(value) == 1L) "" else "s"
        private fun plural(value: Int): String = if (abs(value) == 1) "" else "s"
    }
}
