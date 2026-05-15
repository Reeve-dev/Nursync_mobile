package com.example.nursync

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.text.method.LinkMovementMethod
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.text.HtmlCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.android.volley.DefaultRetryPolicy
import com.android.volley.Request
import com.android.volley.VolleyError
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputLayout
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Locale

/* ---------- models ---------- */
data class Announcement(
    val id: Int,
    val title: String,
    val body: String,
    val createdAt: String,
    val offeringId: Int = 0,
    val courseCode: String = "",
    val courseTitle: String = "",
    val section: String = ""
)

class AnnouncementsFragment : Fragment(R.layout.fragment_list_generic) {

    companion object {
        private const val BASE_URL = "https://nursynclms.online/Nursync_SN"
        private const val COLLAPSED_LINES = 4

        fun newInstance(offeringId: Int) = AnnouncementsFragment().apply {
            arguments = Bundle().apply { putInt("offering_id", offeringId) }
        }
    }

    /* ---------- views ---------- */
    private lateinit var recycler: RecyclerView
    private lateinit var progress: ProgressBar
    private lateinit var empty: TextView

    /* ---------- args / state ---------- */
    private var offeringId: Int = -1

    private val allItems = mutableListOf<Announcement>()
    private val items = mutableListOf<Announcement>()
    private var currentQuery: String = ""

    /* ---------- read/unread filter ---------- */
    private enum class ReadFilter { ALL, UNREAD, READ }
    private var readFilter: ReadFilter = ReadFilter.ALL

    // per-student read-state
    private var studentIdForPrefs: Int = -1
    private val prefs by lazy {
        requireContext().getSharedPreferences("ann_read_state", Context.MODE_PRIVATE)
    }
    private fun readKey(): String = "read_ann_v1_${studentIdForPrefs.takeIf { it > 0 } ?: 0}"
    private fun getReadSet(): MutableSet<String> =
        HashSet(prefs.getStringSet(readKey(), emptySet()) ?: emptySet())
    private fun isRead(id: Int): Boolean =
        prefs.getStringSet(readKey(), emptySet())?.contains(id.toString()) == true
    private fun markRead(id: Int) {
        val s = getReadSet()
        if (s.add(id.toString())) prefs.edit().putStringSet(readKey(), s).apply()
    }

    /* ---------- header ---------- */
    private data class HeaderData(val lineTop: String, val lineBottom: String)
    private lateinit var headerAdapter: HeaderAdapter

    /* ---------- search infra ---------- */
    private data class SearchIndex(
        val title: String,
        val body: String,
        val course: String,
        val whenMs: Long
    )
    private val index = mutableMapOf<Int, SearchIndex>()
    private val searchHandler = Handler(Looper.getMainLooper())
    private var pendingSearch: Runnable? = null

    private lateinit var searchAdapter: SearchAdapter
    private lateinit var listAdapter: AnnouncementAdapter

    /* ================================================================ */

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        offeringId = requireArguments().getInt("offering_id", -1)

        recycler = view.findViewById(R.id.recycler)
        progress = view.findViewById(R.id.progress)
        empty = view.findViewById(R.id.empty)

        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.setHasFixedSize(true)
        recycler.itemAnimator = null

        // student id for read-state key
        studentIdForPrefs = requireContext()
            .getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)
            .getInt("user_id", -1)

        headerAdapter = HeaderAdapter().apply { setHasStableIds(true) }

        searchAdapter = SearchAdapter(
            onQueryCommit = { q -> applyFilter(q) },
            onFilterChanged = { f ->
                readFilter = f
                applyFilter(currentQuery)
            }
        ).apply { setHasStableIds(true) }

        listAdapter = AnnouncementAdapter(items).apply { setHasStableIds(true) }

        val cfg = ConcatAdapter.Config.Builder()
            .setStableIdMode(ConcatAdapter.Config.StableIdMode.SHARED_STABLE_IDS)
            .build()
        recycler.adapter = ConcatAdapter(cfg, headerAdapter, searchAdapter, listAdapter)

        // visible immediately; static "Announcements" title is in XML
        headerAdapter.set(HeaderData("", ""))

        // ensure header context if we know the offering
        if (offeringId > 0) ensureHeader(offeringId)

        // load announcements
        if (offeringId > 0) {
            fetchByOffering(offeringId)
        } else {
            fetchForStudent()
        }
    }

    /* =============================== Networking =============================== */

    /** Inside a specific course: pull student feed and filter by offeringId */
    private fun fetchByOffering(offeringId: Int) {
        progress.visibility = View.VISIBLE
        empty.visibility = View.GONE

        val sp = requireContext().getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)
        val studentId = sp.getInt("user_id", -1)

        val url = if (studentId > 0)
            "$BASE_URL/mobile/announcements_for_student.php?student_id=$studentId"
        else
            "$BASE_URL/mobile/announcements.php?offering_id=$offeringId"

        val req = JsonObjectRequest(
            Request.Method.GET, url, null,
            { res ->
                progress.visibility = View.GONE
                if (!res.optString("status").equals("success", true)) {
                    showInlineError(res.optString("message", "Failed to load announcements"))
                    return@JsonObjectRequest
                }

                val data = res.opt("data")
                val allArr = when (data) {
                    is JSONArray  -> data
                    is JSONObject -> data.optJSONArray("items")
                        ?: data.optJSONArray("announcements")
                        ?: JSONArray()
                    else -> JSONArray()
                }

                // filter to this offering
                val filtered = JSONArray()
                for (i in 0 until allArr.length()) {
                    val o = allArr.optJSONObject(i) ?: continue
                    if (o.optInt("offering_id") == offeringId) filtered.put(o)
                }

                // header context
                val ctx = (data as? JSONObject)?.optJSONObject("context")
                    ?: guessHeaderContextFromArray(filtered)
                buildHeaderFromContext(ctx)?.also { headerAdapter.set(it) }

                // rows
                bindItemsFromArray(filtered)
                if (filtered.length() == 0) {
                    ensureHeader(offeringId)
                    empty.text = "No announcements found."
                    empty.visibility = View.VISIBLE
                } else {
                    empty.visibility = View.GONE
                }
            },
            { err ->
                progress.visibility = View.GONE
                ensureHeader(offeringId)
                val code = err.networkResponse?.statusCode
                showInlineError("Announcements failed${code?.let { " (HTTP $it)" } ?: ""}.")
            }
        )

        Volley.newRequestQueue(requireContext()).add(req)
    }

    /** Build context from first row */
    private fun guessHeaderContextFromArray(arr: JSONArray): JSONObject? {
        if (arr.length() == 0) return null
        val o = arr.optJSONObject(0) ?: return null
        return JSONObject().apply {
            put("course_code",  o.optString("course_code"))
            put("course_title", o.optString("course_title"))
            put("section",      o.optString("section"))
            put("semester",     o.optString("semester"))
            put("school_year",  o.optString("school_year"))
            put("faculty_name", o.optString("faculty_name"))
        }
    }

    /** Dashboard-wide announcements */
    private fun fetchForStudent() {
        val sp = requireContext().getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)
        val studentId = sp.getInt("user_id", -1)
        if (studentId <= 0) {
            Toast.makeText(requireContext(), "Not logged in (no student id)", Toast.LENGTH_LONG).show()
            return
        }

        progress.visibility = View.VISIBLE
        empty.visibility = View.GONE

        val url = "$BASE_URL/mobile/announcements_for_student.php?student_id=$studentId"
        val req = object : JsonObjectRequest(Request.Method.GET, url, null,
            JsonObjectRequest@{ res ->
                progress.visibility = View.GONE
                if (!res.optString("status").equals("success", true)) {
                    showInlineError(res.optString("message", "Failed to load announcements"))
                    return@JsonObjectRequest
                }

                val arr = res.optJSONArray("data") ?: JSONArray()

                if (arr.length() > 0) {
                    val first = arr.optJSONObject(0)
                    val ctxGuess = JSONObject().apply {
                        put("course_code", first.optString("course_code"))
                        put("course_title", first.optString("course_title"))
                        put("section", first.optString("section"))
                        put("semester", first.optString("semester"))
                        put("school_year", first.optString("school_year"))
                        put("faculty_name", first.optString("faculty_name"))
                    }
                    buildHeaderFromContext(ctxGuess)?.also { headerAdapter.set(it) }
                }

                bindItemsFromArray(arr)
                if (allItems.isEmpty()) {
                    empty.text = "No announcements found."
                    empty.visibility = View.VISIBLE
                }
            },
            { err ->
                progress.visibility = View.GONE
                showInlineError("Announcements failed: ${volleyErrorToMessage(err)}")
            }
        ) {
            override fun getHeaders(): MutableMap<String, String> =
                mutableMapOf("Accept" to "application/json")
        }.apply {
            setShouldCache(false)
            retryPolicy = DefaultRetryPolicy(8000, 0, 1.0f)
        }

        Volley.newRequestQueue(requireContext()).add(req)
    }

    /** If there are no announcements, pull course context */
    private fun ensureHeader(offeringId: Int) {
        val url = "$BASE_URL/mobile/return_demo_list.php?offering_id=$offeringId"
        val req = object : JsonObjectRequest(Request.Method.GET, url, null,
            { res ->
                val ctx = res.optJSONObject("data")?.optJSONObject("context")
                buildHeaderFromContext(ctx)?.also { headerAdapter.set(it) }
            },
            { /* ignore */ }
        ) {
            override fun getHeaders(): MutableMap<String, String> =
                mutableMapOf("Accept" to "application/json")
        }.apply {
            setShouldCache(false)
            retryPolicy = DefaultRetryPolicy(8000, 0, 1.0f)
        }
        Volley.newRequestQueue(requireContext()).add(req)
    }

    /* ---------- bind list & index ---------- */

    private fun bindItemsFromArray(arr: JSONArray) {
        allItems.clear()
        items.clear()
        index.clear()

        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val created = o.optString("posted_at").ifBlank { o.optString("created_at") }
            val ann = Announcement(
                id         = o.optInt("id"),
                title      = o.optString("title"),
                body       = o.optString("body_html").ifBlank { o.optString("body") },
                createdAt  = created,
                offeringId = o.optInt("offering_id"),
                courseCode = o.optString("course_code"),
                courseTitle= o.optString("course_title"),
                section    = o.optString("section")
            )
            allItems.add(ann)

            val plainBody = HtmlCompat.fromHtml(ann.body, HtmlCompat.FROM_HTML_MODE_LEGACY).toString()
            index[ann.id] = SearchIndex(
                title  = norm(ann.title),
                body   = norm(plainBody),
                course = norm(listOf(ann.courseCode, ann.courseTitle, ann.section)
                    .filter { it.isNotBlank() }.joinToString(" ")),
                whenMs = parseTimeMillis(ann.createdAt)
            )
        }

        applyFilter(currentQuery)
        // dropdown counts live in the search row now:
        searchAdapter.notifyItemChanged(0)
    }

    /* ---------- header builder ---------- */

    private fun buildHeaderFromContext(ctx: JSONObject?): HeaderData? {
        if (ctx == null) return null

        val code     = ctx.optString("course_code")
        val title    = ctx.optString("course_title")
        val section  = ctx.optString("section")
        val semester = ctx.optString("semester")
        val sy       = ctx.optString("school_year")
        val faculty  = ctx.optString("faculty_name")

        val top = buildString {
            append("Announcements")
            if (faculty.isNotBlank()) append(" by ").append(faculty)
            if (code.isNotBlank()) {
                if (isNotEmpty()) append(" for ")
                append(code)
            }
        }

        val right = buildList {
            if (title.isNotBlank())    add(title)
            if (section.isNotBlank())  add(section)
            if (semester.isNotBlank()) add(semester)
            if (sy.isNotBlank())       add("SY: $sy")
        }.joinToString("  •  ")
        val bottom = if (right.isNotBlank()) "— $right" else ""

        return HeaderData(top, bottom)
    }

    /* =============================== UX helpers =============================== */

    private fun showInlineError(msg: String) {
        items.clear()
        listAdapter.notifyDataSetChanged()
        empty.text = msg
        empty.visibility = View.VISIBLE
        recycler.visibility = View.VISIBLE
        Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
    }

    /** Turn Volley error into readable text */
    private fun volleyErrorToMessage(err: VolleyError): String {
        val code = err.networkResponse?.statusCode
        val body = err.networkResponse?.data?.let {
            try { String(it) } catch (_: Exception) { null }
        }?.replace(Regex("\\s+"), " ")?.take(300)

        return buildString {
            if (code != null) append("HTTP $code")
            if (!err.message.isNullOrBlank()) {
                if (isNotEmpty()) append(" – ")
                append(err.message)
            }
            if (!body.isNullOrBlank()) {
                if (isNotEmpty()) append(": ")
                append(body)
            }

        }.ifBlank { "Unknown error" }
    }

    /* =============================== Search + Read Filter =============================== */

    private fun applyFilter(qRaw: String) {
        currentQuery = qRaw
        val q = parseQuery(qRaw)

        val ranked: List<Pair<Announcement, Int>> = if (q.isBlank) {
            allItems.sortedByDescending { index[it.id]?.whenMs ?: 0L }.map { it to 0 }
        } else {
            allItems.mapNotNull { a ->
                val ix = index[a.id] ?: return@mapNotNull null
                if (!matches(ix, q)) return@mapNotNull null
                val sc = score(ix, q)
                a to sc
            }.sortedWith(
                compareByDescending<Pair<Announcement, Int>> { it.second }
                    .thenByDescending { index[it.first.id]?.whenMs ?: 0L }
                    .thenBy { it.first.title.lowercase(Locale.ROOT) }
            )
        }

        val filtered = ranked.map { it.first }.filter { a ->
            when (readFilter) {
                ReadFilter.ALL    -> true
                ReadFilter.UNREAD -> !isRead(a.id)
                ReadFilter.READ   ->  isRead(a.id)
            }
        }

        items.clear()
        items.addAll(filtered)
        listAdapter.notifyDataSetChanged()

        // dropdown counts are in the search row
        searchAdapter.notifyItemChanged(0)

        empty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        recycler.visibility = View.VISIBLE
    }

    private fun norm(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace("\\p{Mn}+".toRegex(), "")
            .lowercase(Locale.ROOT)
            .replace("\\s+".toRegex(), " ")
            .trim()

    private fun parseTimeMillis(s: String): Long {
        val cand = listOf(
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd",
            "MMM d, yyyy h:mm a",
            "MMM d, yyyy"
        )
        for (f in cand) {
            try { return SimpleDateFormat(f, Locale.US).parse(s)?.time ?: continue }
            catch (_: Exception) {}
        }
        return 0L
    }

    private data class Query(
        val terms: List<String>,
        val phrases: List<String>,
        val orTerms: List<String>,
        val excludes: List<String>,
        val fields: Set<Field>,
        val isBlank: Boolean
    )
    private enum class Field { TITLE, BODY, COURSE }

    private fun parseQuery(input: String): Query {
        val raw = norm(input)
        if (raw.isBlank()) return Query(emptyList(), emptyList(), emptyList(), emptyList(), emptySet(), true)

        val phraseRx = "\"([^\"]+)\"".toRegex()
        var rest = raw
        val phrases = phraseRx.findAll(raw).map { it.groupValues[1] }.toList()
        rest = rest.replace(phraseRx, "").trim()

        val fields = mutableSetOf<Field>()
        val fieldRx = "(title:|body:|course:)".toRegex()
        rest = rest.replace(fieldRx) { m ->
            when (m.value.removeSuffix(":")) {
                "title"  -> fields.add(Field.TITLE)
                "body"   -> fields.add(Field.BODY)
                "course" -> fields.add(Field.COURSE)
            }
            ""
        }.trim()

        val excludes = rest.split(" ")
            .filter { it.startsWith("-") && it.length > 1 }
            .map { it.removePrefix("-") }
        rest = rest.split(" ").filterNot { it.startsWith("-") }.joinToString(" ")

        val parts = rest.split(" or ").map { it.trim() }.filter { it.isNotEmpty() }
        val terms = if (parts.isNotEmpty()) parts.first().split(" ").filter { it.isNotBlank() } else emptyList()
        val orTerms = if (parts.size > 1) parts.drop(1).flatMap { it.split(" ") }.filter { it.isNotBlank() } else emptyList()

        return Query(terms, phrases, orTerms, excludes, fields, false)
    }

    private fun fieldsOrAll(q: Query): Set<Field> =
        if (q.fields.isEmpty()) setOf(Field.TITLE, Field.BODY, Field.COURSE) else q.fields

    private fun matches(ix: SearchIndex, q: Query): Boolean {
        val f = fieldsOrAll(q)

        if (q.excludes.any { ex ->
                (Field.TITLE in f && ix.title.contains(ex)) ||
                        (Field.BODY  in f && ix.body.contains(ex))  ||
                        (Field.COURSE in f && ix.course.contains(ex))
            }) return false

        for (ph in q.phrases) {
            val ok = (Field.TITLE in f && ix.title.contains(ph)) ||
                    (Field.BODY  in f && ix.body.contains(ph))  ||
                    (Field.COURSE in f && ix.course.contains(ph))
            if (!ok) return false
        }

        for (t in q.terms) {
            val ok = (Field.TITLE in f && ix.title.contains(t)) ||
                    (Field.BODY  in f && ix.body.contains(t))  ||
                    (Field.COURSE in f && ix.course.contains(t))
            if (!ok) return false
        }

        if (q.orTerms.isNotEmpty()) {
            val anyOr = q.orTerms.any { t ->
                (Field.TITLE in f && ix.title.contains(t)) ||
                        (Field.BODY  in f && ix.body.contains(t))  ||
                        (Field.COURSE in f && ix.course.contains(t))
            }
            if (!anyOr) return false
        }
        return true
    }

    private fun score(ix: SearchIndex, q: Query): Int {
        val f = fieldsOrAll(q)
        var s = 0

        fun count(hay: String, needle: String): Int {
            var i = 0; var from = 0
            while (true) {
                val j = hay.indexOf(needle, from)
                if (j < 0) break
                i++; from = j + needle.length
            }
            return i
        }

        for (ph in q.phrases) {
            if (Field.TITLE in f && ix.title.contains(ph))   s += 50
            if (Field.BODY  in f && ix.body.contains(ph))    s += 20
            if (Field.COURSE in f && ix.course.contains(ph)) s += 15
        }

        for (t in q.terms) {
            if (Field.TITLE in f)   s += 12 * count(ix.title, t)
            if (Field.BODY  in f)   s +=  4 * count(ix.body,  t)
            if (Field.COURSE in f)  s +=  8 * count(ix.course, t)
        }

        for (t in q.orTerms) {
            if (Field.TITLE in f && ix.title.contains(t))   s += 8
            if (Field.BODY  in f && ix.body.contains(t))    s += 3
            if (Field.COURSE in f && ix.course.contains(t)) s += 5
        }

        val days = if (ix.whenMs <= 0) 9999 else ((System.currentTimeMillis() - ix.whenMs) / 86_400_000L).toInt()
        s += when {
            days <= 1  -> 10
            days <= 7  -> 6
            days <= 30 -> 3
            else       -> 0
        }
        return s
    }

    /* =============================== Adapters =============================== */

    /** Header (item_announcements_header.xml: static title + tvHeader1/tvHeader2) */
    private inner class HeaderAdapter : RecyclerView.Adapter<HeaderAdapter.VH>() {
        private var data: HeaderData = HeaderData("", "")
        init { setHasStableIds(true) }
        override fun getItemId(position: Int) = 100L
        override fun getItemCount(): Int = 1

        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val t1: TextView = v.findViewById(R.id.tvHeader1)
            val t2: TextView = v.findViewById(R.id.tvHeader2)
        }

        fun set(h: HeaderData?) { if (h != null) data = h; notifyItemChanged(0) }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_announcements_header, parent, false)
            return VH(v)
        }

        override fun onBindViewHolder(h: VH, pos: Int) {
            h.t1.text = data.lineTop
            h.t2.text = data.lineBottom
            h.t1.visibility = if (data.lineTop.isBlank()) View.GONE else View.VISIBLE
            h.t2.visibility = if (data.lineBottom.isBlank()) View.GONE else View.VISIBLE
        }
    }

    /** Search row (item_announcements_search.xml with @id/etQuery + @id/tilFilter/@id/etFilter) */
    private inner class SearchAdapter(
        private val onQueryCommit: (String) -> Unit,
        private val onFilterChanged: (ReadFilter) -> Unit
    ) : RecyclerView.Adapter<SearchAdapter.VH>() {
        private var programmaticSet = false
        init { setHasStableIds(true) }
        override fun getItemId(position: Int) = 1L
        override fun getItemCount() = 1

        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val etQuery: EditText = v.findViewById(R.id.etQuery)
            val tilFilter: TextInputLayout? = v.findViewById(R.id.tilFilter)
            val etFilter: AutoCompleteTextView? = v.findViewById(R.id.etFilter)

            private val watcher = object : android.text.TextWatcher {
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    if (programmaticSet) return
                    val q = s?.toString() ?: ""
                    pendingSearch?.let { searchHandler.removeCallbacks(it) }
                    pendingSearch = Runnable { onQueryCommit(q) }
                    searchHandler.postDelayed(pendingSearch!!, 250)
                }
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun afterTextChanged(s: android.text.Editable?) {}
            }
            init { etQuery.addTextChangedListener(watcher) }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_announcements_search, parent, false)
            return VH(v)
        }

        override fun onBindViewHolder(h: VH, pos: Int) {
            // keep search field in sync
            val want = currentQuery
            val have = h.etQuery.text?.toString() ?: ""
            if (want != have) {
                programmaticSet = true
                h.etQuery.setText(want)
                h.etQuery.setSelection(h.etQuery.text?.length ?: 0)
                programmaticSet = false
            }

            // --- Dropdown (All / Unread / Read) now lives here ---
            val unreadCount = allItems.count { !isRead(it.id) }
            val readCount   = allItems.size - unreadCount
            val labels = listOf(
                "All",
                if (unreadCount > 0) "Unread ($unreadCount)" else "Unread",
                if (readCount   > 0) "Read ($readCount)"     else "Read"
            )

            val ctx = h.itemView.context
            val adapter = ArrayAdapter(ctx, android.R.layout.simple_list_item_1, labels).apply {
                setDropDownViewResource(android.R.layout.simple_list_item_1)
            }
            h.etFilter?.setAdapter(adapter)

            val wanted = when (readFilter) {
                ReadFilter.ALL    -> "All"
                ReadFilter.UNREAD -> if (unreadCount > 0) "Unread ($unreadCount)" else "Unread"
                ReadFilter.READ   -> if (readCount   > 0) "Read ($readCount)"     else "Read"
            }
            val haveSel = h.etFilter?.text?.toString() ?: ""
            if (wanted != haveSel) h.etFilter?.setText(wanted, false)

            h.etFilter?.setOnItemClickListener { _, _, which, _ ->
                val picked = adapter.getItem(which) ?: return@setOnItemClickListener
                val newFilter = when {
                    picked.startsWith("Unread") -> ReadFilter.UNREAD
                    picked.startsWith("Read")   -> ReadFilter.READ
                    else                        -> ReadFilter.ALL
                }
                if (newFilter != readFilter) onFilterChanged(newFilter)
            }
        }
    }

    /** Announcement rows (row_announcement.xml) */
    private inner class AnnouncementAdapter(
        private val data: List<Announcement>
    ) : RecyclerView.Adapter<AnnouncementAdapter.VH>() {

        init { setHasStableIds(true) }
        override fun getItemId(position: Int) = data[position].id.toLong()
        override fun getItemCount() = data.size

        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val tTitle:  TextView? = v.findViewById(R.id.tvTitle)
            val tBody:   TextView  = v.findViewById(R.id.tvBody)
            val tMeta:   TextView  = v.findViewById(R.id.tvMeta)
            val tCourse: TextView  = v.findViewById(R.id.tvCourse)
            val unreadDot: View?   = v.findViewById(R.id.unreadDot)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context)
                .inflate(R.layout.row_announcement, parent, false)
            return VH(v)
        }

        override fun onBindViewHolder(h: VH, position: Int) {
            val a = data[position]

            h.tTitle?.text = a.title.ifBlank { "Untitled" }

            val bodyText = HtmlCompat.fromHtml(a.body, HtmlCompat.FROM_HTML_MODE_LEGACY).toString()
            h.tBody.text = bodyText.ifBlank { "—" }
            h.tBody.maxLines = COLLAPSED_LINES
            h.tBody.ellipsize = TextUtils.TruncateAt.END

            h.tMeta.text = a.createdAt.ifBlank { "—" }

            val courseBits = listOf(a.courseCode, a.courseTitle, a.section).filter { it.isNotBlank() }
            if (courseBits.isNotEmpty()) {
                h.tCourse.visibility = View.VISIBLE
                h.tCourse.text = courseBits.joinToString(" • ")
            } else {
                h.tCourse.visibility = View.GONE
            }

            // unread styling
            val read = isRead(a.id)
            h.unreadDot?.visibility = if (read) View.GONE else View.VISIBLE
            h.tTitle?.setTypeface(
                h.tTitle.typeface,
                if (read) android.graphics.Typeface.NORMAL else android.graphics.Typeface.BOLD
            )

            val click: (View) -> Unit = {
                showAnnouncementDialog(a)
                markRead(a.id)                     // mark as read on open
                searchAdapter.notifyItemChanged(0) // update dropdown counts immediately
                applyFilter(currentQuery)          // re-filter + refresh list
            }
            h.itemView.setOnClickListener(click)
            h.tBody.setOnClickListener(click)
            h.tTitle?.setOnClickListener(click)
        }
    }

    /* ---------- dialog ---------- */

    private fun showAnnouncementDialog(a: Announcement) {
        val v = LayoutInflater.from(requireContext())
            .inflate(R.layout.dialog_announcement, null, false)

        val tTitle  = v.findViewById<TextView>(R.id.tvTitleDialog)
        val tMeta   = v.findViewById<TextView>(R.id.tvMetaDialog)
        val tCourse = v.findViewById<TextView>(R.id.tvCourseDialog)
        val tBody   = v.findViewById<TextView>(R.id.tvBodyFull)

        tTitle.text = a.title.ifBlank { "Announcement" }
        tMeta.text  = a.createdAt.ifBlank { "" }

        val courseBits = listOf(a.courseCode, a.courseTitle, a.section).filter { it.isNotBlank() }
        if (courseBits.isNotEmpty()) {
            tCourse.visibility = View.VISIBLE
            tCourse.text = courseBits.joinToString(" • ")
        } else {
            tCourse.visibility = View.GONE
        }

        val spanned = HtmlCompat.fromHtml(a.body, HtmlCompat.FROM_HTML_MODE_LEGACY)
        tBody.text = spanned
        tBody.movementMethod = LinkMovementMethod.getInstance()

        MaterialAlertDialogBuilder(requireContext())
            .setView(v)
            .setPositiveButton("OK", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        pendingSearch?.let { searchHandler.removeCallbacks(it) }
        pendingSearch = null
    }
}
