package com.example.nursync

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.android.volley.DefaultRetryPolicy
import com.android.volley.Request
import com.android.volley.VolleyError
import com.android.volley.toolbox.JsonObjectRequest
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import org.json.JSONArray
import org.json.JSONObject
import java.util.*

class EmergencyProtocolsFragment : Fragment() {

    // --- Views ---
    private lateinit var rv: RecyclerView
    private lateinit var etSearch: EditText
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var tvFooterSummary: TextView

    private lateinit var autoCategory: MaterialAutoCompleteTextView
    private lateinit var autoSeverity: MaterialAutoCompleteTextView
    private lateinit var autoWard: MaterialAutoCompleteTextView
    private lateinit var autoStatus: MaterialAutoCompleteTextView
    private lateinit var autoPerPage: MaterialAutoCompleteTextView
    private lateinit var btnNewProtocol: MaterialButton

    // --- List + adapter ---
    private lateinit var adapter: CiEmergencyProtocolAdapter
    private val items = mutableListOf<EmergencyProtocol>()

    // --- State ---
    private var isLoading = false
    private var currentQuery: String = ""

    private var currentCategory: String? = null
    private var currentSeverity: String? = null
    private var currentWard: String? = null
    private var currentStatus: String = "active"
    private var currentPerPage: Int = 12
    private var currentPage: Int = 1

    // faculty id from SharedPreferences
    private var facultyId: Int = -1

    companion object {
        private const val API_URL = "https://nursync.online/api/v1/emergency/emergency_protocol_ci.php"
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.emergency_protocol, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // ============ UPDATED: Get faculty ID using safe method ============
        facultyId = getCurrentFacultyId(requireContext())

        if (facultyId <= 0) {
            Toast.makeText(
                requireContext(),
                "Please login first",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        Log.d("EmergencyProtocols", "Faculty ID loaded: $facultyId")
        // ============ END UPDATE ============

        // --- bind views ---
        rv = view.findViewById(R.id.rvProtocols)
        etSearch = view.findViewById(R.id.etSearch)
        swipeRefresh = view.findViewById(R.id.swipeRefreshProtocols)
        tvFooterSummary = view.findViewById(R.id.tvFooterSummary)

        autoCategory = view.findViewById(R.id.autoCategory)
        autoSeverity = view.findViewById(R.id.autoSeverity)
        autoWard = view.findViewById(R.id.autoWard)
        autoStatus = view.findViewById(R.id.autoStatus)
        autoPerPage = view.findViewById(R.id.autoPerPage)

        btnNewProtocol = view.findViewById(R.id.btnNewProtocol)
        btnNewProtocol.setOnClickListener {
            val frag = EmergencyProtocolNewFragment()
            parentFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, frag)
                .addToBackStack(null)
                .commit()
        }

        // --- RecyclerView setup ---
        rv.layoutManager = LinearLayoutManager(requireContext())
        adapter = CiEmergencyProtocolAdapter(
            items = items,
            onView = { ep -> openDetail(ep) },
            onEdit = { ep -> openEdit(ep) },
            onArchive = { ep -> archiveProtocol(ep) }
        )
        rv.adapter = adapter

        // --- Search: live (like the web search box) ---
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun afterTextChanged(s: Editable?) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                currentQuery = s?.toString()?.trim() ?: ""
                currentPage = 1
                loadData()
            }
        })

        // --- Swipe to refresh ---
        swipeRefresh.setOnRefreshListener {
            currentPage = 1
            loadData()
        }

        // --- Setup dropdowns to mirror the CI web filters ---
        setupDropdowns()

        // Initial load
        loadData()
    }

    // ============ SAFE HELPER FUNCTIONS ============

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
                Log.e("EmergencyProtocols", "Error getting $key: ${e.message}")
                default
            }
        }

        // First priority: userId (database ID - e.g., 63)
        Log.d("EmergencyProtocols", "=== Getting faculty ID ===")

        val userId = safeGetInt("userId", -1)
        if (userId > 0) {
            Log.d("EmergencyProtocols", "✓ Using userId: $userId")
            return userId
        }

        val user_id = safeGetInt("user_id", -1)
        if (user_id > 0) {
            Log.d("EmergencyProtocols", "✓ Using user_id: $user_id")
            return user_id
        }

        val keyUserId = safeGetInt("KEY_USER_ID", -1)
        if (keyUserId > 0) {
            Log.d("EmergencyProtocols", "✓ Using KEY_USER_ID: $keyUserId")
            return keyUserId
        }

        // Second priority: faculty_id
        val faculty_id = safeGetInt("faculty_id", -1)
        if (faculty_id > 0) {
            Log.d("EmergencyProtocols", "✓ Using faculty_id: $faculty_id")
            return faculty_id
        }

        // Last resort: facultyId (employee number - e.g., "252008")
        val facultyId = safeGetInt("facultyId", -1)
        if (facultyId > 0) {
            Log.d("EmergencyProtocols", "✓ Using facultyId (employee number): $facultyId")
            return facultyId
        }

        Log.e("EmergencyProtocols", "✗ No valid faculty ID found")
        return -1
    }

    /* -------------------------------------------------------- */
    /*  Dropdowns                                                */
    /* -------------------------------------------------------- */
    private fun setupDropdownBehavior(view: MaterialAutoCompleteTextView) {
        // Disable manual typing but keep it focusable
        view.keyListener = null

        // Always show dropdown when clicked
        view.setOnClickListener {
            view.showDropDown()
        }

        // Also show when it gains focus (optional but nice)
        view.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                view.showDropDown()
            }
        }
    }

    private fun setupDropdowns() {
        // Categories
        val categories = arrayOf(
            "All categories",
            "RESPIRATORY",
            "Testtype"
        )
        autoCategory.setSimpleItems(categories)
        autoCategory.setText(categories[0], false)
        setupDropdownBehavior(autoCategory)
        autoCategory.setOnItemClickListener { _, _, position, _ ->
            val value = categories[position]
            currentCategory = if (value.startsWith("All", ignoreCase = true)) null else value
            currentPage = 1
            loadData()
        }

        // Severities
        val severities = arrayOf(
            "All severities",
            "Critical",
            "Moderate",
            "Mild"
        )
        autoSeverity.setSimpleItems(severities)
        autoSeverity.setText(severities[0], false)
        setupDropdownBehavior(autoSeverity)
        autoSeverity.setOnItemClickListener { _, _, position, _ ->
            val value = severities[position]
            currentSeverity = if (value.startsWith("All", ignoreCase = true)) null else value
            currentPage = 1
            loadData()
        }

        // Wards
        val wards = arrayOf(
            "All wards",
            "Community Health (CHN)",
            "OB Ward",
            "Delivery Room (DR)",
            "Nursery",
            "Pediatrics (PEDIA)",
            "Medical-Surgical (MS)",
            "ICU",
            "Oncology",
            "Isolation Unit",
            "Endocrine Unit",
            "Neurology Unit",
            "Psychiatric (PSYCH)",
            "Emergency Room (ER)",
            "Operating Room (OR)",
            "Trauma Unit",
            "Disaster Response / Community Field"
        )
        autoWard.setSimpleItems(wards)
        autoWard.setText(wards[0], false)
        setupDropdownBehavior(autoWard)
        autoWard.setOnItemClickListener { _, _, position, _ ->
            val value = wards[position]
            currentWard = if (value.startsWith("All", ignoreCase = true)) null else value
            currentPage = 1
            loadData()
        }

        // Status
        val statuses = arrayOf(
            "Active (Draft + Published)",
            "Draft only",
            "Published only",
            "Archived"
        )
        autoStatus.setSimpleItems(statuses)
        autoStatus.setText(statuses[0], false)
        setupDropdownBehavior(autoStatus)
        autoStatus.setOnItemClickListener { _, _, position, _ ->
            when (statuses[position]) {
                "Active (Draft + Published)" -> currentStatus = "active"
                "Draft only" -> currentStatus = "draft"
                "Published only" -> currentStatus = "published"
                "Archived" -> currentStatus = "archived"
            }
            currentPage = 1
            loadData()
        }

        // Per-page
        val perPageOptions = arrayOf("6 / page", "12 / page", "24 / page", "48 / page")
        autoPerPage.setSimpleItems(perPageOptions)
        autoPerPage.setText(perPageOptions[1], false)
        currentPerPage = 12
        setupDropdownBehavior(autoPerPage)
        autoPerPage.setOnItemClickListener { _, _, position, _ ->
            val text = perPageOptions[position]
            currentPerPage = text.substringBefore(" ").toIntOrNull() ?: 12
            currentPage = 1
            loadData()
        }
    }

    /* -------------------------------------------------------- */
    /*  Network – list                                           */
    /* -------------------------------------------------------- */

    private fun buildUrl(): String {
        val builder = Uri.parse(API_URL).buildUpon()
        builder.appendQueryParameter("action", "list")
        builder.appendQueryParameter("faculty_id", facultyId.toString())
        builder.appendQueryParameter("status", currentStatus)
        builder.appendQueryParameter("per_page", currentPerPage.toString())
        builder.appendQueryParameter("page", currentPage.toString())

        if (currentQuery.isNotEmpty()) {
            builder.appendQueryParameter("q", currentQuery)
        }
        currentCategory?.let { builder.appendQueryParameter("category", it) }
        currentSeverity?.let { builder.appendQueryParameter("severity", it) }
        currentWard?.let { builder.appendQueryParameter("ward", it) }

        val url = builder.build().toString()
        Log.d("EP_LIST_URL", "Loading protocols with URL: $url")
        return url
    }

    private fun loadData() {
        if (isLoading) return
        isLoading = true
        swipeRefresh.isRefreshing = true

        val url = buildUrl()

        val req = JsonObjectRequest(
            Request.Method.GET,
            url,
            null,
            { res -> handleResponse(res) },
            { err -> handleError(err) }
        ).apply {
            retryPolicy = DefaultRetryPolicy(10000, 1, 1f)
            setShouldCache(false)
        }

        RequestQueueSingleton.getInstance(requireContext()).addToRequestQueue(req)
    }

    private fun handleResponse(res: JSONObject) {
        isLoading = false
        swipeRefresh.isRefreshing = false

        Log.d("EP_LIST", "Response: ${res.toString().take(500)}...")

        val ok = when {
            res.has("ok") -> res.optBoolean("ok", false)
            res.optString("status").equals("success", true) -> true
            else -> false
        }

        if (!ok) {
            Toast.makeText(
                requireContext(),
                res.optString("error", res.optString("message", "Failed to load protocols")),
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val rootForList: JSONObject = when {
            res.has("protocols") -> res
            res.has("data") && res.optJSONObject("data")?.has("protocols") == true ->
                res.optJSONObject("data")!!
            else -> res
        }

        val dataArr: JSONArray = rootForList.optJSONArray("protocols") ?: JSONArray()
        val paginationObj: JSONObject? =
            rootForList.optJSONObject("pagination") ?: res.optJSONObject("pagination")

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
                    videoUrl = null,
                    pdfUrl = null,
                    updatedAt = obj.optString("updated_at").takeIf { it.isNotBlank() }
                )
            )
        }

        adapter.update(items)

        val page = paginationObj?.optInt("page") ?: 1
        val perPage = paginationObj?.optInt("per_page") ?: dataArr.length()
        val total = paginationObj?.optInt("total") ?: dataArr.length()

        val start = if (total == 0) 0 else ((page - 1) * perPage) + 1
        val end = if (total == 0) 0 else start + dataArr.length() - 1

        tvFooterSummary.text = "Showing $start – $end of $total protocols"

        if (dataArr.length() == 0) {
            Toast.makeText(requireContext(), "No protocols found for your account", Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleError(err: VolleyError) {
        isLoading = false
        swipeRefresh.isRefreshing = false

        Log.e("EP_LIST_ERROR", "Volley error: ${err.message}")
        Toast.makeText(
            requireContext(),
            "Error loading protocols: ${err.message ?: "Unknown"}",
            Toast.LENGTH_LONG
        ).show()
    }

    /* -------------------------------------------------------- */
    /*  Actions                                                  */
    /* -------------------------------------------------------- */

    private fun openDetail(ep: EmergencyProtocol) {
        val frag = CiEmergencyProtocolDetailFragment.newInstance(ep.id)

        parentFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, frag)
            .addToBackStack(null)
            .commit()
    }

    private fun openEdit(ep: EmergencyProtocol) {
        val frag = EmergencyProtocolEditFragment.newInstance(ep.id)

        parentFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, frag)
            .addToBackStack(null)
            .commit()
    }

    private fun archiveProtocol(ep: EmergencyProtocol) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Archive protocol?")
            .setMessage("This will move \"${ep.title}\" to Archived. You can still view it under the Archived status filter.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Archive") { _, _ ->
                doArchiveRequest(ep)
            }
            .show()
    }

    private fun doArchiveRequest(ep: EmergencyProtocol) {
        val ctx = requireContext()
        val url = "$API_URL?action=archive"

        val body = JSONObject().apply {
            put("id", ep.id)
            put("faculty_id", facultyId)
            put("protocol_id", ep.id)
        }

        val req = object : JsonObjectRequest(
            Request.Method.POST,
            url,
            body,
            { res ->
                val ok = res.optBoolean("ok", false)
                if (ok) {
                    Toast.makeText(ctx, "Protocol archived.", Toast.LENGTH_SHORT).show()
                    currentPage = 1
                    loadData()
                } else {
                    val msg = res.optString("error", "Failed to archive protocol")
                    Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                    Log.e("EP_ARCHIVE", "Archive failed: $res")
                }
            },
            { err ->
                Log.e("EP_ARCHIVE_ERROR", "Volley error: ${err.message}", err)
                Toast.makeText(
                    ctx,
                    "Error archiving protocol: ${err.message ?: "Unknown"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        ) {
            override fun getBodyContentType(): String = "application/json; charset=utf-8"
        }.apply {
            retryPolicy = DefaultRetryPolicy(10000, 1, 1f)
            setShouldCache(false)
        }

        RequestQueueSingleton.getInstance(ctx).addToRequestQueue(req)
    }
}

/* ===========================================================
 *  CI EmergencyProtocolAdapter
 * ===========================================================
 */

class CiEmergencyProtocolAdapter(
    private var items: List<EmergencyProtocol>,
    private val onView: (EmergencyProtocol) -> Unit,
    private val onEdit: (EmergencyProtocol) -> Unit,
    private val onArchive: (EmergencyProtocol) -> Unit
) : RecyclerView.Adapter<CiEmergencyProtocolAdapter.EPViewHolder>() {

    inner class EPViewHolder(v: View) : RecyclerView.ViewHolder(v) {
        val tvTitle: TextView = v.findViewById(R.id.tvEpTitle)
        val tvSummary: TextView = v.findViewById(R.id.tvEpSummary)
        val tvCategory: TextView = v.findViewById(R.id.tvEpCategoryChip)
        val tvSeverity: TextView = v.findViewById(R.id.tvEpSeverityChip)
        val tvStatus: TextView = v.findViewById(R.id.tvEpStatusChip)
        val tvWard: TextView = v.findViewById(R.id.tvEpWardChip)
        val tvViews: TextView = v.findViewById(R.id.tvEpViews)
        val tvUpdated: TextView = v.findViewById(R.id.tvEpUpdated)

        val btnView: MaterialButton = v.findViewById(R.id.btnEpView)
        val btnEdit: MaterialButton = v.findViewById(R.id.btnEpEdit)
        val btnArchive: MaterialButton = v.findViewById(R.id.btnEpArchive)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): EPViewHolder {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_emergency_protocol, parent, false)
        return EPViewHolder(v)
    }

    override fun onBindViewHolder(holder: EPViewHolder, position: Int) {
        val item = items[position]

        holder.tvTitle.text = item.title
        holder.tvSummary.text = item.summary
        holder.tvCategory.text = item.category
        holder.tvSeverity.text = item.severity
        holder.tvWard.text = item.ward
        holder.tvViews.text = "${item.viewCount} views"
        holder.tvUpdated.text = item.updatedAt ?: ""

        // Status pill styling
        styleStatusChip(holder.tvStatus, item.status)

        holder.btnView.setOnClickListener { onView(item) }
        holder.btnEdit.setOnClickListener { onEdit(item) }
        holder.btnArchive.setOnClickListener { onArchive(item) }
    }

    private fun styleStatusChip(tv: TextView, rawStatus: String?) {
        val ctx = tv.context
        val normalized = rawStatus?.trim()?.lowercase(Locale.ROOT) ?: ""

        when (normalized) {
            "published" -> {
                tv.text = "Published"
                tv.setTextColor(0xFF15803D.toInt())
                tv.background = ContextCompat.getDrawable(ctx, R.drawable.bg_icon_green)
            }
            "draft" -> {
                tv.text = "Draft"
                tv.setTextColor(0xFF4B5563.toInt())
                tv.background = ContextCompat.getDrawable(ctx, R.drawable.bg_icon_soft)
            }
            "archived" -> {
                tv.text = "Archived"
                tv.setTextColor(0xFF4B5563.toInt())
                tv.background = ContextCompat.getDrawable(ctx, R.drawable.bg_icon_soft)
            }
            else -> {
                tv.text = rawStatus ?: "Unknown"
                tv.setTextColor(0xFF4B5563.toInt())
                tv.background = ContextCompat.getDrawable(ctx, R.drawable.bg_icon_soft)
            }
        }
    }

    override fun getItemCount(): Int = items.size

    fun update(newItems: List<EmergencyProtocol>) {
        items = newItems
        notifyDataSetChanged()
    }
}