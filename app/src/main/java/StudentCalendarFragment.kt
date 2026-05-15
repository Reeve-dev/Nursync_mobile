package com.example.nursync.ui.calendar

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.android.volley.DefaultRetryPolicy
import com.android.volley.Request
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import com.example.nursync.R
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Student Calendar (MD3 chips, device-time current month).
 * - No separate "Deadline" category.
 * - Any DEADLINE from server is converted into a regular event of its parent type
 *   and placed on the deadline date (with deadline time).
 * - Past items are **NOT** hidden (per request).
 */
class StudentCalendarFragment : Fragment() {

    companion object {
        private const val TAG = "StudentCalendar"

        const val RESULT_OPEN_EVENT = "calendar_open_event"
        /** "server" → Asia/Manila, "device" → device zone (default) */
        const val ARG_CAL_TZ = "cal_tz"

        private const val STATE_MONTH = "state_month"
        private const val STATE_ZONE  = "state_zone"

        private const val STATE_F_DUTY = "state_f_duty"
        private const val STATE_F_DID  = "state_f_did"
        private const val STATE_F_DEMO = "state_f_demo"
    }

    /** Do NOT hide past events now. */
    private val HIDE_PAST_BASE_EVENTS = false
    private val SERVER_ZONE: ZoneId = ZoneId.of("Asia/Manila")

    // ---- Timezone + current month
    private lateinit var calendarZone: ZoneId
    private lateinit var month: YearMonth

    // ====== Models ======
    enum class EventType { DUTY, DIDACTIC, RETURN_DEMO }

    data class CalendarEvent(
        val type: EventType,
        val date: LocalDate,          // display day (deadline day if the event was a deadline)
        val title: String,
        val time: String? = null,     // display time (deadline time if applicable)
        val dueAt: LocalDateTime? = null,  // when it’s due (if present)
        val meta1: String? = null,
        val meta2: String? = null
    )

    data class DayCell(
        val date: LocalDate?,                // null = padding cell
        val events: MutableList<CalendarEvent> = mutableListOf()
    )

    // ====== Repository ======
    interface CalendarRepository {
        suspend fun fetchMonth(
            offeringId: Int,
            studentId: Int,
            start: LocalDate,
            end: LocalDate
        ): List<CalendarEvent>
    }

    /** Real backend impl calling /mobile/calendar_month.php */
    private class NetworkRepo(
        private val fragment: Fragment,
        private val baseUrl: String = "https://nursynclms.online/Nursync_SN",
        private val serverZone: ZoneId = ZoneId.of("Asia/Manila")
    ) : CalendarRepository {

        override suspend fun fetchMonth(
            offeringId: Int,
            studentId: Int,
            start: LocalDate,
            end: LocalDate
        ): List<CalendarEvent> = suspendCancellableCoroutine { cont ->
            val appCtx = fragment.context?.applicationContext
            if (appCtx == null) {
                cont.resumeWithException(IllegalStateException("Fragment not attached"))
                return@suspendCancellableCoroutine
            }

            val url = Uri.parse("$baseUrl/mobile/calendar_month.php")
                .buildUpon()
                .appendQueryParameter("offering_id", offeringId.toString())
                .appendQueryParameter("start", start.toString())
                .appendQueryParameter("end", end.toString())
                .appendQueryParameter("tz", ZoneId.systemDefault().id)
                .apply { if (studentId > 0) appendQueryParameter("student_id", studentId.toString()) }
                .build()
                .toString()

            Log.d(TAG, "HTTP GET $url")

            val req = object : JsonObjectRequest(
                Request.Method.GET, url, null,
                { res ->
                    try {
                        val ok = res.optString("status").equals("success", true)
                        if (!ok) {
                            val msg = res.optString("message", "Request failed")
                            cont.resumeWithException(IllegalStateException(msg))
                        } else {
                            val data  = res.optJSONObject("data") ?: JSONObject()
                            val items = data.optJSONArray("items") ?: JSONArray()
                            cont.resume(parseAndTransform(items))
                        }
                    } catch (t: Throwable) {
                        cont.resumeWithException(t)
                    }
                },
                { err ->
                    val code = err.networkResponse?.statusCode
                    val body = err.networkResponse?.data?.let { String(it) }?.take(200)
                    val msg = buildString {
                        append("Calendar load failed")
                        if (code != null) append(" ($code)")
                        if (!body.isNullOrBlank()) append(": ").append(body)
                    }
                    cont.resumeWithException(RuntimeException(msg))
                }
            ) {
                override fun getHeaders(): MutableMap<String, String> =
                    mutableMapOf("Accept" to "application/json")
            }.apply {
                setShouldCache(false)
                retryPolicy = DefaultRetryPolicy(8000, 0, 1.0f)
            }

            cont.invokeOnCancellation { req.cancel() }
            Volley.newRequestQueue(appCtx).add(req)
        }

        /** Convert server items into ONLY base-type events. */
        private fun parseAndTransform(items: JSONArray): List<CalendarEvent> {
            fun asType(s: String): EventType? = when (s.uppercase(Locale.ROOT)) {
                "DUTY"        -> EventType.DUTY
                "DIDACTIC"    -> EventType.DIDACTIC
                "RETURN_DEMO" -> EventType.RETURN_DEMO
                else -> null
            }

            val out = mutableListOf<CalendarEvent>()

            for (i in 0 until items.length()) {
                val o = items.optJSONObject(i) ?: continue
                val typeStr = o.optString("type").uppercase(Locale.ROOT)

                if (typeStr == "DEADLINE") {
                    val parent = asType(o.optString("subtype")) ?: continue
                    val dueAt: LocalDateTime? = o.optString("deadline_at")
                        .takeIf { it.isNotBlank() }
                        ?.let { iso ->
                            runCatching { OffsetDateTime.parse(iso).atZoneSameInstant(serverZone).toLocalDateTime() }
                                .getOrNull()
                        }
                        ?: run {
                            val d = runCatching { LocalDate.parse(o.optString("date")) }.getOrNull()
                            val t = o.optString("time").takeIf { it.isNotBlank() }
                                ?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
                            if (d != null && t != null) LocalDateTime.of(d, t) else null
                        }

                    val due = dueAt ?: continue
                    val title = o.optString("title").ifBlank { "Due" }
                    out += CalendarEvent(
                        type = parent,
                        date = due.toLocalDate(),
                        title = "Due: $title",
                        time = due.toLocalTime().toString(),
                        dueAt = due
                    )
                    continue
                }

                val base = asType(typeStr) ?: continue
                val date = runCatching { LocalDate.parse(o.optString("date")) }.getOrNull() ?: continue
                val title = o.optString("title").ifBlank { base.name }
                val time  = o.optString("time").takeIf { it.isNotBlank() }
                val dueAt = o.optString("deadline_at").takeIf { it.isNotBlank() }?.let { iso ->
                    runCatching { OffsetDateTime.parse(iso).atZoneSameInstant(serverZone).toLocalDateTime() }
                        .getOrNull()
                }

                val meta1 = o.optString("meta1").takeIf { it.isNotBlank() }
                val meta2 = o.optString("meta2").takeIf { it.isNotBlank() }

                out += CalendarEvent(base, date, title, time, dueAt, meta1, meta2)
            }

            Log.d(TAG, "Parsed + transformed ${out.size} events")
            return out
        }
    }

    // ====== Views & state ======
    private lateinit var rv: RecyclerView
    private lateinit var tvTitle: TextView

    private lateinit var chips: ChipGroup
    private lateinit var chAll: Chip
    private lateinit var chDuty: Chip
    private lateinit var chDidactic: Chip
    private lateinit var chDemo: Chip
    private var chDeadline: Chip? = null // may exist in layout; we hide it

    private var fDuty = true
    private var fDidactic = true
    private var fDemo = true

    private var fullGrid: List<DayCell> = emptyList()
    private var legendAdded = false

    private val adapter = CalendarAdapter { ev -> onOpenEvent(ev) }
    private val repo: CalendarRepository by lazy { NetworkRepo(this, serverZone = SERVER_ZONE) }

    private val headerFmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val tzArg = (arguments?.getString(ARG_CAL_TZ)?.lowercase(Locale.ROOT)) ?: "device"
        calendarZone = if (tzArg == "server") SERVER_ZONE else ZoneId.systemDefault()

        month = YearMonth.now(calendarZone)
        Log.d(TAG, "onCreate: zone=$calendarZone, month=$month")

        if (savedInstanceState != null) {
            fDuty     = savedInstanceState.getBoolean(STATE_F_DUTY, true)
            fDidactic = savedInstanceState.getBoolean(STATE_F_DID,  true)
            fDemo     = savedInstanceState.getBoolean(STATE_F_DEMO, true)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_MONTH, month.toString())
        outState.putString(STATE_ZONE,  calendarZone.id)
        outState.putBoolean(STATE_F_DUTY, fDuty)
        outState.putBoolean(STATE_F_DID,  fDidactic)
        outState.putBoolean(STATE_F_DEMO, fDemo)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val v = inflater.inflate(R.layout.fragment_student_calendar, container, false)
        rv = v.findViewById(R.id.calGrid)
        tvTitle = v.findViewById(R.id.calTitle)

        // Chips
        chips = v.findViewById(R.id.filtersGroup)
        chAll = v.findViewById(R.id.chAll)
        chDuty = v.findViewById(R.id.chDuty)
        chDidactic = v.findViewById(R.id.chDidactic)
        chDemo = v.findViewById(R.id.chDemo)
        // If layout still has a "Deadline" chip, hide it.
        chDeadline = (v.findViewById<View>(R.id.chDeadline) as? Chip)?.apply { visibility = View.GONE }

        // restore UI to flags
        chDuty.isChecked = fDuty
        chDidactic.isChecked = fDidactic
        chDemo.isChecked = fDemo
        chAll.isChecked = fDuty && fDidactic && fDemo

        v.findViewById<View>(R.id.btnPrev).setOnClickListener { month = month.minusMonths(1); load() }
        v.findViewById<View>(R.id.btnNext).setOnClickListener { month = month.plusMonths(1); load() }
        v.findViewById<View>(R.id.btnToday).setOnClickListener { jumpToCurrentMonth() }

        fun applyFiltersFromChips(trigger: View? = null) {
            fDuty     = chDuty.isChecked
            fDidactic = chDidactic.isChecked
            fDemo     = chDemo.isChecked
            val allOn = fDuty && fDidactic && fDemo
            if (chAll.isChecked != allOn) chAll.isChecked = allOn
            trigger?.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            render(fullGrid)
        }

        // Master toggle
        chAll.setOnCheckedChangeListener { button: CompoundButton, isChecked: Boolean ->
            if (!button.isPressed) return@setOnCheckedChangeListener
            chDuty.isChecked = isChecked
            chDidactic.isChecked = isChecked
            chDemo.isChecked = isChecked
            applyFiltersFromChips(button)
        }
        // Individual toggles
        chDuty.setOnCheckedChangeListener { b, _ -> if (b.isPressed) applyFiltersFromChips(b) }
        chDidactic.setOnCheckedChangeListener { b, _ -> if (b.isPressed) applyFiltersFromChips(b) }
        chDemo.setOnCheckedChangeListener { b, _ -> if (b.isPressed) applyFiltersFromChips(b) }

        rv.layoutManager = GridLayoutManager(requireContext(), 7)
        rv.adapter = adapter

        // Add legend row under the grid
        addLegendFooterIfPossible(v)

        return v
    }

    override fun onResume() {
        super.onResume()
        ensureCurrentMonth()
        load()
    }

    /** Snap to current month in configured zone (device by default) if out-of-sync */
    private fun ensureCurrentMonth() {
        val nowMonth = YearMonth.now(calendarZone)
        Log.d(TAG, "ensureCurrentMonth: have=$month, now=$nowMonth, zone=$calendarZone")
        if (month != nowMonth) month = nowMonth
    }

    /** Jump to the current month */
    private fun jumpToCurrentMonth() {
        month = YearMonth.now(calendarZone)
        Log.d(TAG, "jumpToCurrentMonth -> $month ($calendarZone)")
        load()
    }

    private fun load() {
        if (!isAdded) return

        val start = month.atDay(1)
        val end = month.atEndOfMonth()
        tvTitle.text = start.format(headerFmt)
        Log.d(TAG, "load(): title=${tvTitle.text}, start=$start, end=$end, zone=$calendarZone")

        val grid = buildBlankGrid(start)
        adapter.submit(grid) // skeleton

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val allEvents = withContext(Dispatchers.IO) {
                    repo.fetchMonth(
                        offeringId = arguments?.getInt("offering_id") ?: 0,
                        studentId  = arguments?.getInt("student_id") ?: 0,
                        start = start, end = end
                    )
                }

                // When HIDE_PAST_BASE_EVENTS=false we keep everything (past items included)
                val visible = if (HIDE_PAST_BASE_EVENTS) {
                    val nowServerDT = LocalDateTime.now(SERVER_ZONE)
                    val todayServer = nowServerDT.toLocalDate()
                    allEvents.filter { ev ->
                        val cutoff = ev.dueAt ?: LocalDateTime.of(
                            ev.date,
                            ev.time?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: LocalTime.of(23, 59)
                        )
                        if (ev.dueAt != null) !cutoff.isBefore(nowServerDT) else !ev.date.isBefore(todayServer)
                    }
                } else {
                    allEvents
                }

                val grouped = visible.groupBy { it.date }
                grid.forEach { c -> c.date?.let { d -> grouped[d]?.let { c.events.addAll(it) } } }

                if (!isAdded) return@launch

                fullGrid = grid.map { it.copy(events = it.events.toMutableList()) }
                adapter.submit(fullGrid)
                render(fullGrid)

            } catch (t: Throwable) {
                if (!isAdded) return@launch
                context?.let { ctx ->
                    Toast.makeText(ctx, t.message ?: "Failed to load calendar", Toast.LENGTH_LONG).show()
                }
                fullGrid = grid.map { it.copy(events = it.events.toMutableList()) }
                adapter.submit(fullGrid)
                render(fullGrid)
            }
        }
    }

    private fun render(source: List<DayCell>) {
        if (!isAdded) return
        if (source.isEmpty()) { adapter.submit(emptyList()); return }

        val showDuty  = fDuty
        val showDidac = fDidactic
        val showDemo  = fDemo

        val filtered = source.map { c ->
            if (c.date == null) c else c.copy(
                events = c.events.filter {
                    when (it.type) {
                        EventType.DUTY        -> showDuty
                        EventType.DIDACTIC    -> showDidac
                        EventType.RETURN_DEMO -> showDemo
                    }
                }.toMutableList()
            )
        }
        adapter.submit(filtered)
    }

    private fun buildBlankGrid(monthStart: LocalDate): MutableList<DayCell> {
        val firstDow = monthStart.dayOfWeek.value % 7 // Sun=0
        val daysIn = month.lengthOfMonth()
        val list = mutableListOf<DayCell>()
        repeat(firstDow) { list.add(DayCell(null)) }
        for (d in 1..daysIn) list.add(DayCell(month.atDay(d)))
        while (list.size % 7 != 0) list.add(DayCell(null))
        Log.d(TAG, "Rendered grid for ${monthStart.year}-${"%02d".format(monthStart.monthValue)} — days=$daysIn")
        return list
    }

    /** Bubble the chosen event to the host via FragmentResult */
    private fun onOpenEvent(ev: CalendarEvent) {
        val whenDate = ev.date.toString()
        val whenTime = ev.time ?: ev.dueAt?.toLocalTime()?.toString() ?: ""

        parentFragmentManager.setFragmentResult(
            RESULT_OPEN_EVENT,
            bundleOf(
                "type" to ev.type.name,
                "rawType" to ev.type.name,
                "date" to whenDate,
                "time" to whenTime,
                "title" to ev.title,
                "offering_id" to (arguments?.getInt("offering_id") ?: 0),
                "student_id" to (arguments?.getInt("student_id") ?: 0)
            )
        )
    }

    // ---- Legend row (colored circular dots like the screenshot) ----
    private fun addLegendFooterIfPossible(root: View) {
        if (legendAdded) return
        val parent = root as? ViewGroup ?: return
        val density = resources.displayMetrics.density

        fun Int.dp() = (this * density).toInt()

        // Colors (Duty blue, Return Demo purple, Didactics green)
        val dutyBlue   = Color.parseColor("#29B6F6")
        val demoPurple = Color.parseColor("#7E57C2")
        val didacGreen = Color.parseColor("#2E7D32")

        fun dot(color: Int): View {
            val g = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color)
                setSize(10.dp(), 10.dp())
            }
            return View(requireContext()).apply {
                layoutParams = LinearLayout.LayoutParams(10.dp(), 10.dp())
                background = g
            }
        }

        fun label(text: String): TextView = TextView(requireContext()).apply {
            this.text = text
            setPadding(6.dp(), 0, 0, 0)
        }

        fun bullet(): TextView = TextView(requireContext()).apply {
            text = "  •  "
            alpha = 0.6f
        }

        val row = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            val lp = ViewGroup.MarginLayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = 8.dp()
            lp.marginStart = 12.dp()
            lp.marginEnd = 12.dp()
            layoutParams = lp
            setPadding(8.dp(), 4.dp(), 8.dp(), 12.dp())
        }

        fun addItem(color: Int, text: String, isLast: Boolean) {
            row.addView(dot(color))
            row.addView(label(text))
            if (!isLast) row.addView(bullet())
        }

        addItem(dutyBlue,   "RLE Duty",    false)
        addItem(demoPurple, "Return Demo", false)
        addItem(didacGreen, "Didactics",   true)

        // Add directly after the RecyclerView when parent is a vertical LinearLayout
        if (parent is LinearLayout && parent.orientation == LinearLayout.VERTICAL) {
            val idx = parent.indexOfChild(rv)
            if (idx >= 0) {
                parent.addView(row, idx + 1)
                legendAdded = true
            }
        }
    }

    // ====== Adapter (ListAdapter + Diff) ======
    private class CalendarAdapter(
        private val onOpen: (CalendarEvent) -> Unit
    ) : ListAdapter<DayCell, VH>(Diff()) {

        var source: List<DayCell> = emptyList()
            private set

        fun submit(data: List<DayCell>) {
            source = data.map { it.copy(events = it.events.toMutableList()) }
            submitList(source)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_calendar_day, parent, false)
            return VH(v) { day ->
                val ctx = parent.context
                if (day.events.isEmpty()) {
                    MaterialAlertDialogBuilder(ctx)
                        .setTitle(day.date?.format(DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy")) ?: "")
                        .setMessage("No events.")
                        .setPositiveButton("OK", null)
                        .show()
                } else {
                    val labels = day.events.map { ev ->
                        buildString {
                            append(
                                when (ev.type) {
                                    EventType.DUTY        -> "Duty • "
                                    EventType.RETURN_DEMO -> "Return Demo • "
                                    EventType.DIDACTIC    -> "Didactic • "
                                }
                            )
                            append(ev.title)
                            if (!ev.time.isNullOrBlank()) append(" (${ev.time})")
                        }
                    }.toTypedArray()

                    MaterialAlertDialogBuilder(ctx)
                        .setTitle(day.date?.format(DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy")) ?: "")
                        .setItems(labels) { _, index -> onOpen(day.events[index]) }
                        .setNegativeButton("Cancel", null)
                        .show()
                }
            }
        }

        override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(getItem(position))
    }

    private class VH(itemView: View, val onClick: (DayCell) -> Unit) : RecyclerView.ViewHolder(itemView) {
        private val tvDate: TextView = itemView.findViewById(R.id.tvDate)
        private val list: ViewGroup = itemView.findViewById(R.id.eventContainer)
        private val tvMore: TextView? = itemView.findViewById(R.id.tvMore)

        companion object { private const val MAX_BARS = 3 }

        // Colors for badges
        private val dutyBlue   = Color.parseColor("#29B6F6")
        private val demoPurple = Color.parseColor("#7E57C2")
        private val didacGreen = Color.parseColor("#2E7D32")

        private val density = itemView.resources.displayMetrics.density
        private fun Float.dp() = this * density

        private fun makeBadge(color: Int): GradientDrawable =
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 6f.dp()
                setColor(color)
            }

        fun bind(cell: DayCell) {
            list.removeAllViews()
            tvMore?.isVisible = false

            if (cell.date == null) {
                tvDate.text = ""
                itemView.alpha = 0.45f
                itemView.isClickable = false
                return
            }
            itemView.alpha = 1f
            itemView.isClickable = true
            tvDate.text = cell.date.dayOfMonth.toString()

            val inf = LayoutInflater.from(itemView.context)
            val toShow = cell.events.take(MAX_BARS)

            toShow.forEach { ev ->
                val bar = inf.inflate(R.layout.item_calendar_indicator, list, false)
                // Programmatic colored badge to match legend
                val color = when (ev.type) {
                    EventType.DUTY        -> dutyBlue
                    EventType.RETURN_DEMO -> demoPurple
                    EventType.DIDACTIC    -> didacGreen
                }
                bar.background = makeBadge(color)

                bar.contentDescription = buildString {
                    append(
                        when (ev.type) {
                            EventType.DUTY -> "Duty: "
                            EventType.RETURN_DEMO -> "Return Demo: "
                            EventType.DIDACTIC -> "Didactic: "
                        }
                    )
                    append(ev.title)
                    if (!ev.time.isNullOrBlank()) append(" at ${ev.time}")
                }
                list.addView(bar)
            }

            val more = cell.events.size - toShow.size
            if (more > 0 && tvMore != null) {
                tvMore.text = "+$more"
                tvMore.isVisible = true
            }

            itemView.setOnClickListener { onClick(cell) }
        }
    }

    private class Diff : DiffUtil.ItemCallback<DayCell>() {
        override fun areItemsTheSame(o: DayCell, n: DayCell) = o.date == n.date
        override fun areContentsTheSame(o: DayCell, n: DayCell) = o == n
    }
}
