package com.example.nursync
import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import androidx.core.widget.TextViewCompat
import com.google.android.material.R as MaterialR
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.android.volley.DefaultRetryPolicy
import com.android.volley.Request
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import com.google.android.material.chip.Chip
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class RleDutyFragment : Fragment(R.layout.fragment_list_generic) {

    companion object {
        private const val TAG = "RleDuty"
        private const val BASE_URL = "https://nursynclms.online/Nursync_SN"
        private const val ARG_OFF_ID = "offering_id"

        fun newInstance(offeringId: Int) = RleDutyFragment().apply {
            arguments = Bundle().apply { putInt(ARG_OFF_ID, offeringId) }
        }
    }

    // refresh bus (shared with activity/adapter)
    private val refreshBus: RefreshCoordinator by activityViewModels()

    // --- state/refs ---
    private var offeringId: Int = -1
    private var pageIndex: Int = -1 // set by pager if you want page-targeted refresh

    private lateinit var swipe: SwipeRefreshLayout
    private lateinit var recycler: RecyclerView
    private lateinit var progress: ProgressBar
    private lateinit var empty: TextView

    // optional selection when opened from calendar
    private var selDate: String? = null
    private var selTitle: String? = null
    private var selTime: String? = null

    private val duties = mutableListOf<RleDutyItem>()
    private var header: HeaderData? = null

    private lateinit var headerAdapter: HeaderAdapter
    private lateinit var listAdapter: DutyAdapter
    private lateinit var concatAdapter: ConcatAdapter

    // loading / staleness
    private var isLoading = false
    private var lastLoadedAtMs: Long = 0L

    // --- models ---
    data class Student(val id: Int, val fullName: String)

    data class RleDutyItem(
        val id: Int,
        val weekNum: Int,
        val startDate: String,
        val endDate: String,
        val time: String,              // e.g., "07:00 - 15:00" or "7:00 AM - 3:00 PM"
        val hospitalName: String,
        val unit: String,
        val preceptorName: String,
        val students: List<Student>,
        val studentIds: List<Int>
    )

    data class HeaderData(val line1: String, val line2: String)

    /* =================== lifecycle =================== */

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        swipe   = view.findViewById(R.id.swipeRefresh)
        recycler= view.findViewById(R.id.recycler)
        progress= view.findViewById(R.id.progress)
        empty   = view.findViewById(R.id.empty)

        recycler.layoutManager = LinearLayoutManager(requireContext())
        headerAdapter = HeaderAdapter()
        listAdapter = DutyAdapter(onTap = ::onDutyTap)
        concatAdapter = ConcatAdapter(headerAdapter, listAdapter)
        recycler.adapter = concatAdapter

        recycler.addItemDecoration(object : RecyclerView.ItemDecoration() {
            override fun getItemOffsets(
                outRect: android.graphics.Rect, v: View, parent: RecyclerView, state: RecyclerView.State
            ) {
                val space = (v.resources.displayMetrics.density * 4).toInt()
                outRect.set(0, space, 0, space)
            }
        })

        offeringId = resolveOfferingId()
        pageIndex  = arguments?.getInt("page_index", -1) ?: -1

        // read optional selection from calendar args (if any)
        selDate  = arguments?.getString("date")
        selTitle = arguments?.getString("title")
        selTime  = arguments?.getString("time")

        Log.d(TAG, "Resolved offeringId = $offeringId, pageIndex=$pageIndex, selDate=$selDate")

        if (offeringId <= 0) {
            showInlineError("Invalid offering_id (none passed to fragment)")
            return
        }

        // Pull-to-refresh: refresh *this* page
        swipe.setOnRefreshListener { forceRefresh() }

        // Listen to "refresh ALL" broadcasts
        viewLifecycleOwner.lifecycleScope.launch {
            refreshBus.refreshAll.collect { forceRefresh() }
        }
        // Listen to "refresh ONLY page X" broadcasts
        viewLifecycleOwner.lifecycleScope.launch {
            refreshBus.refreshPage.collect { idx ->
                if (idx == pageIndex || idx < 0) forceRefresh()
            }
        }

        // NOTE: removed shadowing locals:
        // val offeringId = requireArguments().getInt("offering_id")
        // val date = requireArguments().getString("date") ...
        // to avoid diverging values; we already read fields above.

        fetchDuties(userInitiated = false)
    }

    override fun onResume() {
        super.onResume()
        // auto-refresh if data is older than 60s
        if (!isLoading && System.currentTimeMillis() - lastLoadedAtMs > 60_000L) {
            fetchDuties(userInitiated = false)
        }
    }

    /* Public: allow adapter/activity to force a refresh */
    fun forceRefresh() {
        if (!isAdded) return
        if (isLoading) {
            swipe.isRefreshing = true
            return
        }
        swipe.isRefreshing = true
        fetchDuties(userInitiated = true)
    }

    /** Resolve offering id */
    private fun resolveOfferingId(): Int {
        arguments?.getInt(ARG_OFF_ID, -1)?.takeIf { it > 0 }?.let { return it }
        val i = activity?.intent
        val fromIntent = arrayOf("offering_id", "offeringId", "offering", "id")
            .asSequence().map { k -> i?.getIntExtra(k, -1) ?: -1 }.firstOrNull { it > 0 } ?: -1
        if (fromIntent > 0) return fromIntent
        val sp = requireContext().getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)
        return sp.getInt("last_offering_id", -1)
    }

    /** Deduplicate students by id (if >0) else by normalized name. Keeps original order. */
    private fun uniqueStudents(list: List<Student>): List<Student> {
        val seen = LinkedHashSet<String>()
        val out = mutableListOf<Student>()
        for (s in list) {
            val key = if (s.id > 0) "id:${s.id}"
            else "name:${s.fullName.trim().lowercase(Locale.getDefault())}"
            if (key.isNotBlank() && seen.add(key)) out += s
        }
        return out
    }

    /** show full details dialog on tap */
    private fun onDutyTap(item: RleDutyItem) {
        showDutyDetailsDialog(item)
    }

    /** Full, scrollable details + copy action; theme-aware text appearance */
    private fun showDutyDetailsDialog(item: RleDutyItem) {
        val (statusLabel, _) = computeDutyStatus(item.startDate, item.endDate, item.time)
        val uniq = uniqueStudents(item.students)

        val details = buildString {
            appendLine("Week: ${if (item.weekNum > 0) item.weekNum else "—"}")
            appendLine("Status: $statusLabel")
            appendLine("Dates: ${item.startDate.ifBlank { "—" }}${if (item.endDate.isNotBlank()) " → ${item.endDate}" else ""}")
            appendLine("Shift: ${item.time.ifBlank { "—" }}")
            appendLine("Hospital: ${item.hospitalName.ifBlank { "—" }}")
            appendLine("Unit/Ward: ${item.unit.ifBlank { "—" }}")
            appendLine("Preceptor: ${item.preceptorName.ifBlank { "—" }}")
            appendLine()
            appendLine("Students (${uniq.size}):")
            if (uniq.isEmpty()) appendLine("  — none —")
            else uniq.forEachIndexed { idx, s ->
                val label = if (s.fullName.isNotBlank()) s.fullName else "ID: ${s.id}"
                appendLine("  ${idx + 1}. $label")
            }
        }

        val tv = TextView(requireContext()).apply {
            text = details
            setTextIsSelectable(true)
            val pad = (20 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
            TextViewCompat.setTextAppearance(this, MaterialR.style.TextAppearance_Material3_BodyMedium)
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            textSize = 16f
            letterSpacing = 0.02f
        }
        val scroll = ScrollView(requireContext()).apply { addView(tv) }

        AlertDialog.Builder(requireContext())
            .setTitle("RLE Duty Details")
            .setView(scroll)
            .setPositiveButton("OK", null)
            .setNeutralButton("Copy") { _, _ ->
                val cm = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("RLE Duty Details", details))
                Toast.makeText(requireContext(), "Details copied", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    /* =================== networking =================== */

    private fun fetchDuties(userInitiated: Boolean) {
        if (isLoading) return
        isLoading = true

        empty.visibility = View.GONE
        if (!userInitiated && duties.isEmpty()) {
            progress.visibility = View.VISIBLE
        }

        val url = "$BASE_URL/mobile/rle_duty_list.php?offering_id=$offeringId&include_details=1"
        Log.d(TAG, "GET $url")

        val req = object : JsonObjectRequest(
            Request.Method.GET, url, null,
            { res ->
                progress.visibility = View.GONE
                swipe.isRefreshing = false
                isLoading = false
                lastLoadedAtMs = System.currentTimeMillis()

                val dataAny: Any? = when {
                    res.has("status") && res.optString("status").equals("success", true) -> res.opt("data")
                    res.has("items") || res.has("offering_id") -> res
                    res.optJSONArray("items") != null -> res.optJSONArray("items")
                    else -> null
                }

                if (dataAny == null) {
                    showInlineError(res.optString("message", "Failed to load RLE duties"))
                } else {
                    parseAndRender(dataAny)
                }
            },
            { err ->
                progress.visibility = View.GONE
                swipe.isRefreshing = false
                isLoading = false

                val code = err.networkResponse?.statusCode
                val body = err.networkResponse?.data?.let { String(it) }?.take(300)
                val msg = buildString {
                    append("RLE Duty failed")
                    if (code != null) append(" ($code)")
                    if (!body.isNullOrBlank()) append(": ").append(body)
                }
                Log.e(TAG, "Volley error: $msg", err)
                showInlineError(msg.ifBlank { "RLE Duty failed: ${err.message ?: "Network error"}" })
            }
        ) {
            override fun getHeaders(): MutableMap<String, String> =
                mutableMapOf("Accept" to "application/json")
        }.apply {
            setShouldCache(false)
            retryPolicy = DefaultRetryPolicy(8000, 0, 1.0f)
        }

        Volley.newRequestQueue(requireContext().applicationContext).add(req)
    }

    /** Build an extra label when opened from calendar selection */
    private fun selectedFromCalendarLabel(): String? {
        val d = selDate ?: return null
        val pretty = try {
            val inFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            val outFmt = SimpleDateFormat("MMM d, yyyy", Locale.US)
            outFmt.format(inFmt.parse(d)!!)
        } catch (_: Exception) { d }
        val t = selTime?.takeIf { it.isNotBlank() }?.let { " @ $it" } ?: ""
        val title = selTitle?.takeIf { it.isNotBlank() }?.let { " — $it" } ?: ""
        return "Selected from calendar: $pretty$t$title"
    }

    private fun parseAndRender(dataAny: Any) {
        val ctx: JSONObject?
        val arr: JSONArray?

        when (dataAny) {
            is JSONObject -> {
                ctx = dataAny.optJSONObject("context")
                arr = dataAny.optJSONArray("items") ?: dataAny.optJSONArray("duties")
            }
            is JSONArray -> { ctx = null; arr = dataAny }
            else -> { showInlineError("Unexpected response"); return }
        }

        header = ctx?.let {
            val code     = it.optString("course_code").takeIf { s -> s.isNotBlank() }
            val title    = it.optString("course_title").takeIf { s -> s.isNotBlank() }
            val section  = it.optString("section").takeIf { s -> s.isNotBlank() }
            val semester = it.optString("semester").takeIf { s -> s.isNotBlank() }
            val sy       = it.optString("school_year").takeIf { s -> s.isNotBlank() }
            val faculty  = it.optString("faculty_name").takeIf { s -> s.isNotBlank() }

            val line1 = buildString {
                append("RLE schedules")
                faculty?.let { f -> append(" by $f") }
                code?.let { c -> append(" for $c") }
            }
            val right = listOfNotNull(section, semester, sy?.let { "SY: $it" }).joinToString("  •  ")
            val left  = listOfNotNull(title).joinToString("")
            val line2 = buildString {
                if (left.isNotBlank()) append("— $left")
                if (right.isNotBlank()) {
                    if (isNotEmpty()) append("  •  ")
                    append(right)
                }
                selectedFromCalendarLabel()?.let { s ->
                    if (isNotEmpty()) append("  •  ")
                    append(s)
                }
            }
            HeaderData(line1, line2)
        }

        duties.clear()
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue

                val hospital = o.optString("hospital_name").ifBlank { o.optString("area") }

                val timeStr = o.optString("time").ifBlank {
                    val st = o.optString("start_time")
                    val et = o.optString("end_time")
                    if (st.isNotBlank() || et.isNotBlank()) "$st - $et" else ""
                }

                val students = mutableListOf<Student>()
                val sArrObj = o.optJSONArray("assigned_students") ?: o.optJSONArray("students")
                if (sArrObj != null) {
                    for (j in 0 until sArrObj.length()) {
                        val so = sArrObj.optJSONObject(j) ?: continue
                        val sid = so.optInt("id", 0)
                        val sname = so.optString("full_name")
                        if (sid > 0 || sname.isNotBlank()) students.add(Student(sid, sname))
                    }
                } else {
                    val sArr = o.optJSONArray("assigned_student_ids") ?: o.optJSONArray("student_ids")
                    if (sArr != null) {
                        for (j in 0 until sArr.length()) {
                            val sid = sArr.optInt(j, 0)
                            if (sid > 0) students.add(Student(sid, ""))
                        }
                    }
                }

                val studentIds = buildSet {
                    val sArrIds = o.optJSONArray("assigned_student_ids") ?: o.optJSONArray("student_ids")
                    if (sArrIds != null) {
                        for (j in 0 until sArrIds.length()) {
                            val id = sArrIds.optInt(j, 0)
                            if (id > 0) add(id)
                        }
                    } else if (students.isNotEmpty()) {
                        addAll(students.mapNotNull { s -> s.id.takeIf { it > 0 } })
                    }
                }.toList()

                duties.add(
                    RleDutyItem(
                        id = o.optInt("id"),
                        weekNum = o.optInt("week_num"),
                        startDate = o.optString("start_date"),
                        endDate = o.optString("end_date"),
                        time = timeStr,
                        hospitalName = hospital,
                        unit = o.optString("unit"),
                        preceptorName = o.optString("preceptor_name"),
                        students = students,
                        studentIds = studentIds
                    )
                )
            }
        }

        headerAdapter.set(header)
        listAdapter.submit(duties)
        toggleEmpty()
        Log.d(TAG, "Rendered duties: ${duties.size}")
    }

    private fun toggleEmpty() {
        val showEmpty = duties.isEmpty()
        empty.visibility = if (showEmpty) View.VISIBLE else View.GONE
        recycler.visibility = if (showEmpty) View.GONE else View.VISIBLE
        if (showEmpty) empty.text = "No RLE duties for this section."
    }

    private fun showInlineError(msg: String) {
        duties.clear()
        headerAdapter.set(HeaderData("RLE Duty", ""))
        listAdapter.submit(emptyList())
        empty.text = msg
        empty.visibility = View.VISIBLE
        recycler.visibility = View.GONE
        Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
    }

    /* ----------------- inner adapters ----------------- */

    // Header card
    private inner class HeaderAdapter : RecyclerView.Adapter<HeaderAdapter.VH>() {
        private var data: HeaderData? = null
        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val t1: TextView = v.findViewById(R.id.tvHeader1)
            val t2: TextView = v.findViewById(R.id.tvHeader2)
        }
        fun set(h: HeaderData?) { data = h; notifyDataSetChanged() }
        override fun getItemCount() = if (data == null) 0 else 1
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_rle_duty_header, parent, false)
            return VH(v)
        }
        override fun onBindViewHolder(h: VH, pos: Int) {
            val d = data ?: return
            h.t1.text = d.line1
            h.t2.text = d.line2
            h.t1.visibility = if (d.line1.isBlank()) View.GONE else View.VISIBLE
            h.t2.visibility = if (d.line2.isBlank()) View.GONE else View.VISIBLE
        }
    }

    private inner class DutyAdapter(
        private val onTap: (RleDutyItem) -> Unit
    ) : RecyclerView.Adapter<DutyAdapter.VH>() {

        private val data = mutableListOf<RleDutyItem>()

        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val tvDate: TextView = v.findViewById(R.id.tvDate)
            val tvShift: TextView = v.findViewById(R.id.tvShift)
            val tvPlace: TextView = v.findViewById(R.id.tvPlace)
            val tvWard: TextView = v.findViewById(R.id.tvWard)
            val tvHours: TextView = v.findViewById(R.id.tvHours)
            val tvRemarks: TextView = v.findViewById(R.id.tvRemarks)
            val tvStatus: TextView = v.findViewById(R.id.tvStatus)
            val chWeek: Chip = v.findViewById(R.id.chWeek)
        }

        fun submit(list: List<RleDutyItem>) {
            data.clear()
            data.addAll(list)
            notifyDataSetChanged()
        }

        override fun getItemCount() = data.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context)
                .inflate(R.layout.row_rle_duty, parent, false)
            return VH(v)
        }

        override fun onBindViewHolder(h: VH, position: Int) {
            val item = data[position]

            h.tvDate.text  = buildString {
                append(item.startDate.ifBlank { "—" })
                if (item.endDate.isNotBlank()) append(" \u2192 ").append(item.endDate)
            }
            h.tvShift.text = item.time.ifBlank { "—" }
            h.tvPlace.text = item.hospitalName.ifBlank { "—" }
            h.tvWard.text  = item.unit.ifBlank { "—" }

            val weekTxt = if (item.weekNum > 0) "Week ${item.weekNum}" else "Week —"
            h.chWeek.text = weekTxt
            h.tvHours.text = weekTxt

            // Show deduped student count
            val studentCount = uniqueStudents(item.students).size
            h.tvRemarks.text = "Preceptor: ${item.preceptorName.ifBlank { "—" }}  •  Students: $studentCount"

            // Status pill
            val (statusLabel, colorRes) = computeDutyStatus(item.startDate, item.endDate, item.time)
            h.tvStatus.text = statusLabel
            val tint = ContextCompat.getColor(requireContext(), colorRes)
            val bg = DrawableCompat.wrap(h.tvStatus.background.mutate())
            DrawableCompat.setTint(bg, tint)
            h.tvStatus.background = bg

            // Tap = show full details
            h.itemView.setOnClickListener { onTap(item) }
        }
    }

    /** Compute status from dates + time range (robust to various formats). */
    private fun computeDutyStatus(startDate: String, endDate: String, timeRange: String): Pair<String, Int> {
        val tz = TimeZone.getDefault()
        val dayStart = "00:00"
        val dayEnd   = "23:59"

        fun parseTime(t: String): Pair<String?, String?> {
            val cleaned = t.replace("to", "-", true).replace('–', '-')
            val parts = cleaned.split('-').map { it.trim() }.filter { it.isNotBlank() }
            return if (parts.size == 2) parts[0] to parts[1] else null to null
        }

        fun toMillis(date: String, time: String?): Long? {
            if (date.isBlank()) return null
            val patterns = listOfNotNull(
                time?.let { "yyyy-MM-dd HH:mm:ss" },
                time?.let { "yyyy-MM-dd HH:mm" },
                time?.let { "yyyy-MM-dd h:mm a" },
                time?.let { "yyyy-MM-dd hh:mm a" },
                "yyyy-MM-dd"
            )
            val value = if (time.isNullOrBlank()) date else "$date $time"
            for (p in patterns) {
                try {
                    val sdf = SimpleDateFormat(p, Locale.US).apply { timeZone = tz }
                    return sdf.parse(value)?.time
                } catch (_: Exception) {}
            }
            return null
        }

        val (tStart, tEnd) = parseTime(timeRange)
        val sDate = startDate.ifBlank { endDate }
        val eDate = endDate.ifBlank { startDate }

        val startMs = toMillis(sDate, tStart ?: dayStart)
        val endMs   = toMillis(eDate, tEnd ?: dayEnd)
        val now     = System.currentTimeMillis()

        return if (startMs == null || endMs == null) {
            "SCHEDULED" to R.color.u18_blue
        } else when {
            now < startMs -> "SCHEDULED" to R.color.u18_blue
            now > endMs   -> "COMPLETED" to R.color.u18_green
            else          -> "ONGOING"   to R.color.u18_orange
        }
    }
}
