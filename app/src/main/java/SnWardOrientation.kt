// SnWardOrientation.kt
package com.example.nursync.student.wardorientation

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
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.json.JSONException
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

/* ============================================================
 *  DATA MODEL
 * ============================================================ */

data class WardOrientation(
    val id: Int,
    val wardCode: String,
    val wardName: String,
    val title: String,
    val shortLabel: String,
    val durationLabel: String,
    val narratorLabel: String,
    val updatedAgo: String,
    val tags: List<String>  // still kept for future use; not bound to UI now
)

/* ============================================================
 *  ADAPTER
 * ============================================================ */

class WardOrientationAdapter(
    private val items: MutableList<WardOrientation>,
    private val onOpenClicked: (WardOrientation) -> Unit
) : RecyclerView.Adapter<WardOrientationAdapter.WardOrientationVH>() {

    inner class WardOrientationVH(view: View) : RecyclerView.ViewHolder(view) {
        val card: MaterialCardView = view.findViewById(R.id.cardWardOrientation)
        val txtTitle: TextView = view.findViewById(R.id.txtTitle)
        val txtShortLabel: TextView = view.findViewById(R.id.txtShortLabel)
        val txtWardName: TextView = view.findViewById(R.id.txtWardName)
        val txtDuration: TextView = view.findViewById(R.id.txtDuration)
        val txtNarrator: TextView = view.findViewById(R.id.txtNarrator)
        val txtUpdatedAgo: TextView = view.findViewById(R.id.txtUpdatedAgo)
        val btnOpenOrientation: MaterialButton = view.findViewById(R.id.btnOpenOrientation)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): WardOrientationVH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_sn_ward_orientation, parent, false)
        return WardOrientationVH(view)
    }

    override fun onBindViewHolder(holder: WardOrientationVH, position: Int) {
        val item = items[position]

        holder.txtTitle.text = item.title
        holder.txtShortLabel.text = item.shortLabel
        holder.txtWardName.text = item.wardName
        holder.txtDuration.text = item.durationLabel
        holder.txtNarrator.text = item.narratorLabel
        holder.txtUpdatedAgo.text = item.updatedAgo

        // Tags are now static in XML, so nothing to bind here.

        holder.card.setOnClickListener { onOpenClicked(item) }
        holder.btnOpenOrientation.setOnClickListener { onOpenClicked(item) }
    }

    override fun getItemCount(): Int = items.size

    fun replaceData(newItems: List<WardOrientation>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }
}

/* ============================================================
 *  FRAGMENT
 * ============================================================ */

class SnWardOrientationFragment : Fragment() {

    private val wardApiUrl =
        "https://nursync.online/api/v1/wards_orientations/ward_orient.php?status=published&per_page=200"

    private lateinit var requestQueue: RequestQueue

    private lateinit var recycler: RecyclerView
    private lateinit var editSearch: EditText
    private lateinit var layoutWardFilter: LinearLayout
    private lateinit var txtWardFilterLabel: TextView

    private lateinit var adapter: WardOrientationAdapter

    private val allItems = mutableListOf<WardOrientation>()
    private var selectedWardCode: String? = null
    private var currentSearchQuery: String = ""

    // ward_code -> pretty name
    private val wardNames = mapOf(
        "CHN" to "Community Health Nursing",
        "OB" to "Obstetrics",
        "DR" to "Delivery Room",
        "PEDIA" to "Pediatrics",
        "CDN" to "Community/Department of Nursing",
        "ONCO" to "Oncology",
        "MS" to "Medical-Surgical",
        "OR" to "Operating Room",
        "GERIA" to "Geriatric",
        "ORTHO" to "Orthopedic",
        "PSYCH" to "Psychiatric",
        "ICU" to "Intensive Care Unit",
        "ER" to "Emergency Room",
        "DN" to "Dialysis/Nephro",
        "MEDICINE" to "Medicine Ward",
        "SURGERY" to "Surgery Ward"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestQueue = Volley.newRequestQueue(requireContext())
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        // Make sure your XML file is named sn_ward_orientation.xml
        val root = inflater.inflate(R.layout.sn_ward_orientation, container, false)

        recycler = root.findViewById(R.id.recyclerWardOrientations)
        editSearch = root.findViewById(R.id.editSearch)
        layoutWardFilter = root.findViewById(R.id.layoutWardFilter)
        txtWardFilterLabel = root.findViewById(R.id.txtWardFilterLabel)

        setupRecycler()
        setupSearch()
        setupWardFilter()

        fetchWardOrientations()

        return root
    }

    /* --------------------- UI setup --------------------- */

    private fun setupRecycler() {
        adapter = WardOrientationAdapter(mutableListOf()) { item ->
            val detailFragment = SnWardOrientationDetailFragment.newInstance(
                id = item.id,
                title = item.title,
                summary = item.shortLabel,
                wardName = item.wardName,
                durationLabel = item.durationLabel
            )

            parentFragmentManager.beginTransaction()
                .replace(R.id.fragment_container_sn, detailFragment) // <-- use your actual container ID
                .addToBackStack(null)
                .commit()
        }


        recycler.layoutManager = GridLayoutManager(requireContext(), 1)
        recycler.adapter = adapter
    }

    private fun setupSearch() {
        editSearch.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                currentSearchQuery = s?.toString()?.trim() ?: ""
                applyFilters()
            }

            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })
    }

    private fun setupWardFilter() {
        val wardLabels = mutableListOf("All wards")
        val wardCodes = mutableListOf<String?>()
        wardCodes.add(null)

        val orderedCodes = listOf(
            "CHN", "OB", "DR", "PEDIA", "CDN", "ONCO", "MS", "OR",
            "GERIA", "ORTHO", "PSYCH", "ICU", "ER", "DN",
            "MEDICINE", "SURGERY"
        )
        for (code in orderedCodes) {
            val label = wardNames[code] ?: code
            wardLabels.add("$label ($code)")
            wardCodes.add(code)
        }

        layoutWardFilter.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Filter by ward")
                .setItems(wardLabels.toTypedArray()) { _, which ->
                    selectedWardCode = wardCodes[which]
                    txtWardFilterLabel.text =
                        selectedWardCode?.let { wardNames[it] ?: it } ?: "All wards"
                    applyFilters()
                }
                .show()
        }
    }

    /* --------------------- Networking --------------------- */

    private fun fetchWardOrientations() {
        val request = JsonObjectRequest(
            Request.Method.GET,
            wardApiUrl,
            null,
            { response ->
                try {
                    val success = response.optBoolean("success", false)
                    if (!success) {
                        Toast.makeText(
                            requireContext(),
                            response.optString("message", "Failed to load orientations."),
                            Toast.LENGTH_SHORT
                        ).show()
                        return@JsonObjectRequest
                    }

                    val itemsArr = response.optJSONArray("items") ?: return@JsonObjectRequest
                    allItems.clear()

                    for (i in 0 until itemsArr.length()) {
                        val obj = itemsArr.getJSONObject(i)

                        val wardCode = obj.optString("ward_code", "")
                        val wardName = wardNames[wardCode] ?: wardCode

                        val title = obj.optString("title", "Untitled")
                        val summary = obj.optString("summary", "")
                        val culture = obj.optString("culture_text", "")
                        val routines = obj.optString("routines_text", "")
                        val cases = obj.optString("patient_cases_text", "")
                        val workload = obj.optString("workload_text", "")
                        val emergencies = obj.optString("emergencies_text", "")
                        val layoutLoc = obj.optString("layout_locations_text", "")
                        val tips = obj.optString("tips_text", "")
                        val minutes = if (obj.isNull("estimated_watch_minutes"))
                            null else obj.optInt("estimated_watch_minutes")
                        val updatedAt = obj.optString("updated_at", "")

                        val tags = mutableListOf<String>()
                        if (culture.isNotBlank()) tags.add("Ward culture")
                        if (routines.isNotBlank()) tags.add("Daily routines")
                        if (cases.isNotBlank()) tags.add("Typical cases")
                        if (workload.isNotBlank()) tags.add("Workload management")
                        if (emergencies.isNotBlank()) tags.add("Emergencies")
                        if (layoutLoc.isNotBlank()) tags.add("Layout & locations")
                        if (tips.isNotBlank()) tags.add("Practical tips")

                        val durationLabel = minutes?.let { "~$it mins" } ?: "~30 mins"
                        val updatedAgo = formatUpdatedAgo(updatedAt)

                        val item = WardOrientation(
                            id = obj.optInt("id"),
                            wardCode = wardCode,
                            wardName = wardName,
                            title = title,
                            shortLabel = if (summary.isNotBlank()) summary else "Nurse-led orientation",
                            durationLabel = durationLabel,
                            narratorLabel = "Nurse-led orientation",
                            updatedAgo = updatedAgo,
                            tags = tags
                        )

                        allItems.add(item)
                    }

                    applyFilters()
                } catch (e: JSONException) {
                    e.printStackTrace()
                    Toast.makeText(requireContext(), "Parse error.", Toast.LENGTH_SHORT).show()
                }
            },
            { error ->
                error.printStackTrace()
                Toast.makeText(requireContext(), "Network error.", Toast.LENGTH_SHORT).show()
            }
        )

        requestQueue.add(request)
    }

    /* --------------------- Filtering --------------------- */

    private fun applyFilters() {
        val q = currentSearchQuery.lowercase(Locale.getDefault())

        val filtered = allItems.filter { item ->
            val wardOk = selectedWardCode?.let { code ->
                item.wardCode.equals(code, ignoreCase = true)
            } ?: true

            val searchOk = if (q.isBlank()) {
                true
            } else {
                (item.title.lowercase(Locale.getDefault()).contains(q) ||
                        item.shortLabel.lowercase(Locale.getDefault()).contains(q) ||
                        item.wardName.lowercase(Locale.getDefault()).contains(q))
            }

            wardOk && searchOk
        }

        adapter.replaceData(filtered)
    }

    /* --------------------- Helpers --------------------- */

    private fun formatUpdatedAgo(updatedAt: String): String {
        if (updatedAt.isBlank()) return "Updated recently"

        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        return try {
            val date = sdf.parse(updatedAt) ?: return "Updated recently"
            val now = Date()
            val diffMillis = kotlin.math.abs(now.time - date.time)

            val minutes = diffMillis / (60 * 1000)
            val hours = diffMillis / (60 * 60 * 1000)
            val days = diffMillis / (24 * 60 * 60 * 1000)

            val label = when {
                minutes < 60 -> "$minutes min ago"
                hours < 24 -> "$hours hours ago"
                days < 7 -> "$days days ago"
                else -> "on ${SimpleDateFormat("MMM d", Locale.getDefault()).format(date)}"
            }

            "Updated $label"
        } catch (e: ParseException) {
            "Updated recently"
        }
    }
}
