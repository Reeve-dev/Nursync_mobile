package com.example.nursync

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.*
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.android.volley.DefaultRetryPolicy
import com.android.volley.Request
import com.android.volley.VolleyError
import com.android.volley.toolbox.JsonObjectRequest
import com.example.nursync.emergency.SnEmergencyProtocolDetailFragment
import com.google.android.material.button.MaterialButton
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.max

// ---------- Data model ----------
data class EmergencyProtocol(
    val id: Int,
    val title: String,
    val slug: String,
    val category: String,
    val ward: String,
    val severity: String,
    val summary: String,
    val description: String,
    val status: String,
    val viewCount: Int,
    val videoUrl: String?,
    val pdfUrl: String?,
    val updatedAt: String?
)

// ---------- Fragment ----------
class SnEmergencyProtocolsFragment : Fragment() {

    private lateinit var rv: RecyclerView
    private lateinit var etSearch: EditText

    private lateinit var adapter: EmergencyProtocolAdapter
    private val items = mutableListOf<EmergencyProtocol>()

    private var isLoading = false
    private var currentQuery: String = ""

    companion object {
        private const val API_URL =
            "https://nursync.online/api/v1/emergency/emergency_protocols.php"
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.sn_emergency_protocols, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        rv = view.findViewById(R.id.rvEmergencyProtocols)
        etSearch = view.findViewById(R.id.etSearchEp)

        rv.layoutManager = LinearLayoutManager(requireContext())
        adapter = EmergencyProtocolAdapter(
            data = items,
            onOpen = { ep -> openDetail(ep) },
            onPractice = { ep -> practiceWithCI(ep) }
        )
        rv.adapter = adapter

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun afterTextChanged(s: Editable?) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                currentQuery = s?.toString()?.trim() ?: ""
                // For now, reload from server each time
                loadData()
            }
        })

        loadData()
    }

    private fun loadData() {
        if (isLoading) return
        isLoading = true

        val url = buildString {
            append(API_URL)
            append("?status=published&limit=24")
            if (currentQuery.isNotEmpty()) {
                append("&q=").append(Uri.encode(currentQuery))
            }
        }

        val req = JsonObjectRequest(
            Request.Method.GET, url, null,
            { res ->
                isLoading = false
                if (!res.optString("status").equals("success", true)) {
                    Toast.makeText(
                        requireContext(),
                        res.optString("message", "Failed to load protocols"),
                        Toast.LENGTH_LONG
                    ).show()
                    return@JsonObjectRequest
                }

                val dataArr: JSONArray = res.optJSONArray("data") ?: JSONArray()
                items.clear()
                for (i in 0 until dataArr.length()) {
                    val obj: JSONObject = dataArr.optJSONObject(i) ?: continue
                    items.add(
                        EmergencyProtocol(
                            id = obj.optInt("id"),
                            title = obj.optString("title"),
                            slug = obj.optString("slug"),
                            category = obj.optString("category"),
                            ward = obj.optString("ward"),
                            severity = obj.optString("severity"),
                            summary = obj.optString("summary"),
                            description = obj.optString("description"),
                            status = obj.optString("status"),
                            viewCount = obj.optInt("view_count"),
                            videoUrl = obj.optString("video_url").takeIf { it.isNotBlank() },
                            pdfUrl = obj.optString("pdf_url").takeIf { it.isNotBlank() },
                            updatedAt = obj.optString("updated_at").takeIf { it.isNotBlank() }
                        )
                    )
                }
                adapter.notifyDataSetChanged()
            },
            { err -> handleError(err) }
        ).apply {
            retryPolicy = DefaultRetryPolicy(10000, 1, 1f)
            setShouldCache(false)
        }

        RequestQueueSingleton.getInstance(requireContext()).addToRequestQueue(req)
    }

    private fun handleError(err: VolleyError) {
        isLoading = false
        Toast.makeText(
            requireContext(),
            "Error loading protocols: ${err.message ?: "Unknown"}",
            Toast.LENGTH_LONG
        ).show()
    }

    /** 🔥 Open the STUDENT detail fragment instead of direct URL */
    private fun openDetail(ep: EmergencyProtocol) {
        val frag = SnEmergencyProtocolDetailFragment.newInstance(ep.id)

        parentFragmentManager.beginTransaction()
            .replace(R.id.fragment_container_sn, frag)
            .addToBackStack(null)
            .commit()
    }

    private fun practiceWithCI(ep: EmergencyProtocol) {
        // Placeholder for now
        Toast.makeText(
            requireContext(),
            "Practice mode for \"${ep.title}\" coming soon.",
            Toast.LENGTH_SHORT
        ).show()
    }
}

// ---------- Adapter ----------
class EmergencyProtocolAdapter(
    private val data: List<EmergencyProtocol>,
    private val onOpen: (EmergencyProtocol) -> Unit,
    private val onPractice: (EmergencyProtocol) -> Unit
) : RecyclerView.Adapter<EmergencyProtocolAdapter.VH>() {

    inner class VH(v: View) : RecyclerView.ViewHolder(v) {
        val title: TextView = v.findViewById(R.id.tvEpTitle)
        val summary: TextView = v.findViewById(R.id.tvEpSummary)

        val category: TextView = v.findViewById(R.id.tvEpCategoryChip)
        val ward: TextView = v.findViewById(R.id.tvEpWardChip)
        val severity: TextView = v.findViewById(R.id.tvEpSeverityChip)
        val status: TextView = v.findViewById(R.id.tvEpStatusChip)

        val views: TextView = v.findViewById(R.id.tvEpViews)
        val updated: TextView = v.findViewById(R.id.tvEpUpdated)

        val footerNote: TextView = v.findViewById(R.id.tvEpFooterNote)

        val btnOpen: MaterialButton = v.findViewById(R.id.btnEpOpen)
        val btnPractice: MaterialButton = v.findViewById(R.id.btnEpPractice)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_sn_emergency_protocol, parent, false)
        return VH(view)
    }

    override fun onBindViewHolder(h: VH, position: Int) {
        val item = data[position]

        h.title.text = item.title
        h.summary.text = item.summary

        h.category.text = if (item.category.isNotBlank()) item.category else "General"
        h.ward.text = if (item.ward.isNotBlank()) item.ward else "All wards"
        h.severity.text = item.severity.ifBlank { "—" }
        h.status.text = item.status.ifBlank { "Published" }

        val sevLower = item.severity.lowercase(Locale.getDefault())
        val sevColor = when {
            "critical" in sevLower -> 0xFFB91C1C.toInt()
            "moderate" in sevLower -> 0xFFD97706.toInt()
            "mild" in sevLower -> 0xFF0369A1.toInt()
            else -> 0xFF4B5563.toInt()
        }
        h.severity.setTextColor(sevColor)

        h.views.text = "${max(0, item.viewCount)} views"
        h.updated.text = formatUpdatedAgo(item.updatedAt)

        h.btnOpen.setOnClickListener { onOpen(item) }
        h.btnPractice.setOnClickListener { onPractice(item) }
        h.itemView.setOnClickListener { onOpen(item) }
    }

    override fun getItemCount(): Int = data.size

    private fun formatUpdatedAgo(raw: String?): String {
        if (raw.isNullOrBlank()) return "Updated recently"
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            val date = sdf.parse(raw) ?: return "Updated recently"
            val now = Date()
            val diff = now.time - date.time
            val minutes = diff / (1000L * 60L)
            val hours = diff / (1000L * 60L * 60L)
            val days = diff / (1000L * 60L * 60L * 24L)

            when {
                minutes < 1L -> "Updated just now"
                minutes < 60L -> "Updated ${minutes} min ago"
                hours < 24L -> "Updated ${hours} h ago"
                days == 1L -> "Updated 1 day ago"
                else -> "Updated ${days} days ago"
            }
        } catch (e: Exception) {
            "Updated recently"
        }
    }
}
