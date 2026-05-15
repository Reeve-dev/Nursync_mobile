package com.example.nursync.procedures   // change if needed

import kotlin.math.absoluteValue
import android.content.res.ColorStateList
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.graphics.Color
import android.view.*
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import java.util.TimeZone
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.android.volley.DefaultRetryPolicy
import com.android.volley.Request
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import com.example.nursync.R
import android.view.View
import android.widget.ImageView
import com.google.android.flexbox.FlexboxLayout
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.google.android.material.textfield.TextInputLayout
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale

// ----------------- DATA MODEL -----------------
data class ProcedureItem(
    val id: Int,
    val slug: String?,
    val title: String,
    val description: String?,
    val clinicalWards: String?,
    val status: String?,
    val videoUrl: String?,
    val videoPath: String?,
    val pdfPath: String?,
    val tags: List<String>?,
    val createdAt: String?,
    val updatedAt: String?
)

// ----------------- FRAGMENT -----------------
class ProceduresListFragment : Fragment() {

    private lateinit var recycler: RecyclerView
    private lateinit var swipe: SwipeRefreshLayout
    private lateinit var tvEmpty: TextView
    private lateinit var progress: CircularProgressIndicator
    private lateinit var etSearch: EditText
    private lateinit var tilSearch: TextInputLayout
    private lateinit var chipGroupAreas: ChipGroup
    private lateinit var btnNewProcedure: MaterialButton

    private val items = mutableListOf<ProcedureItem>()
    private lateinit var adapter: ProcedureAdapter

    private var currentQuery: String? = null
    private var currentWardCode: String? = null

    private val baseUrl =
        "https://nursync.online/api/v1/procedures/procedures.php"

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val root = inflater.inflate(R.layout.fragment_procedures_list, container, false)

        recycler = root.findViewById(R.id.recycler)
        swipe = root.findViewById(R.id.swipe)
        tvEmpty = root.findViewById(R.id.tvEmpty)
        progress = root.findViewById(R.id.progress)
        etSearch = root.findViewById(R.id.etSearch)
        tilSearch = root.findViewById(R.id.tilSearch)
        chipGroupAreas = root.findViewById(R.id.cgAreas)
        btnNewProcedure = root.findViewById(R.id.btnNewProcedure)

        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = ProcedureAdapter(
            items,
            onOpen = { item -> openProcedureDetail(item) },
            onAssist = { item -> openAssistMode(item) },
            onEdit = { item -> editProcedure(item) }
        )

        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter

        swipe.setOnRefreshListener {
            fetchProcedures(currentQuery, currentWardCode)
        }

        // With this:
        btnNewProcedure.setOnClickListener {
            // Navigate to CreateProcedureFragment
            navigateToCreateFragment()
        }

        // Add this helper method at the end of the class (before the closing brace):
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                currentQuery = s?.toString()?.trim().orEmpty()
                fetchProcedures(currentQuery, currentWardCode)
            }

            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        chipGroupAreas.setOnCheckedStateChangeListener { _, checkedIds ->
            val id = checkedIds.firstOrNull() ?: View.NO_ID

            currentWardCode = when (id) {
                R.id.chipAll -> null
                R.id.chipCommunityHealth -> "CHN"
                R.id.chipOBWard -> "OB"
                R.id.chipDeliveryRoom -> "DR"
                R.id.chipNursery -> "NURSERY"
                R.id.chipPediatrics -> "PEDIA"
                R.id.chipMedSurg -> "MS"
                R.id.chipICU -> "ICU"
                R.id.chipOncology -> "ONCOLOGY"
                R.id.chipIsolation -> "ISOLATION"
                R.id.chipEndocrine -> "ENDOCRINE"
                R.id.chipNeurology -> "NEUROLOGY"
                R.id.chipPsych -> "PSYCH"
                R.id.chipER -> "ER"
                R.id.chipOR -> "OR"
                R.id.chipTrauma -> "TRAUMA"
                R.id.chipDisaster -> "DISASTER"
                else -> null
            }

            fetchProcedures(currentQuery, currentWardCode)
        }



        fetchProcedures()
    }

    private fun navigateToCreateFragment() {
        val fragment = CreateProcedureFragment()

        // Use FragmentTransaction to replace/add the fragment
        parentFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)  // Use your container ID
            .addToBackStack("procedures_list")  // Add to back stack for back navigation
            .commit()
    }

    private fun showLoading(isLoading: Boolean) {
        progress.isVisible = isLoading && !swipe.isRefreshing
    }

    private fun showEmpty(show: Boolean) {
        tvEmpty.isVisible = show
        recycler.isVisible = !show
    }

    private fun fetchProcedures(
        query: String? = null,
        wardCode: String? = null,
        status: String? = null,
        order: String = "new"
    ) {
        showLoading(true)
        showEmpty(false)

        val params = mutableListOf(
            "action=list",
            "student=0",
            "all=1",
            "order=$order"
        )
        if (!query.isNullOrBlank()) params += "q=${encode(query)}"
        if (!wardCode.isNullOrBlank()) params += "clinical_wards=${encode(wardCode)}"
        if (!status.isNullOrBlank()) params += "status=${encode(status)}"

        val url = "$baseUrl?${params.joinToString("&")}"

        val queue = Volley.newRequestQueue(requireContext().applicationContext)
        val req = JsonObjectRequest(
            Request.Method.GET,
            url,
            null,
            { res ->
                swipe.isRefreshing = false
                showLoading(false)
                handleListResponse(res)
            },
            { err ->
                swipe.isRefreshing = false
                showLoading(false)
                Toast.makeText(requireContext(), "Failed to load procedures", Toast.LENGTH_SHORT)
                    .show()
                err.printStackTrace()
                showEmpty(items.isEmpty())
            }
        ).apply {
            retryPolicy = DefaultRetryPolicy(
                10_000,
                2,
                DefaultRetryPolicy.DEFAULT_BACKOFF_MULT
            )
        }

        queue.add(req)
    }

    private fun handleListResponse(json: JSONObject) {
        val ok = json.optBoolean("ok", false)
        if (!ok) {
            showEmpty(true)
            return
        }

        val arr = json.optJSONArray("items") ?: run {
            showEmpty(true)
            return
        }

        items.clear()

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue

            fun optNullableString(key: String): String? {
                val v = obj.optString(key, null)
                return if (v.isNullOrBlank()) null else v
            }

            val tagsList: List<String>? = parseTags(obj.opt("tags"))

            val item = ProcedureItem(
                id = obj.optInt("id"),
                slug = optNullableString("slug"),
                title = obj.optString("title", "").ifBlank { "Untitled procedure" },
                description = optNullableString("description"),
                clinicalWards = optNullableString("clinical_wards"),
                status = optNullableString("status"),
                videoUrl = optNullableString("video_url"),
                videoPath = optNullableString("video_path"),
                pdfPath = optNullableString("pdf_path"),
                tags = tagsList,
                createdAt = optNullableString("created_at"),
                updatedAt = optNullableString("updated_at")
            )
            items.add(item)
        }

        adapter.notifyDataSetChanged()
        showEmpty(items.isEmpty())
    }

    private fun parseTags(raw: Any?): List<String>? {
        if (raw == null || raw == JSONObject.NULL) return null

        return when (raw) {
            is JSONArray -> {
                val out = mutableListOf<String>()
                for (i in 0 until raw.length()) {
                    val t = raw.optString(i, "").trim()
                    if (t.isNotEmpty()) out.add(t)
                }
                if (out.isEmpty()) null else out
            }
            is String -> {
                val split = raw.split(",")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                if (split.isEmpty()) null else split
            }
            else -> null
        }
    }

    private fun encode(raw: String): String =
        java.net.URLEncoder.encode(raw, "UTF-8")

    private fun openProcedureDetail(item: ProcedureItem) {
        // TODO: replace with real navigation
        // ex. open a detail fragment
        val fragment = ProcedureGuideFragment.newInstance(item.id)

        parentFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)  // use your container ID
            .addToBackStack(null)
            .commit()
    }

    private fun openAssistMode(item: ProcedureItem) {
        Toast.makeText(requireContext(), "Assist: ${item.title}", Toast.LENGTH_SHORT).show()
    }

    private fun editProcedure(item: ProcedureItem) {
        // ex. open Edit screen
        val fragment = ProcedureEditFragment.newInstance(item.id)

        parentFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .addToBackStack(null)
            .commit()
    }
}

// ----------------- ADAPTER -----------------
class ProcedureAdapter(
    private val items: List<ProcedureItem>,
    private val onOpen: (ProcedureItem) -> Unit,
    private val onAssist: (ProcedureItem) -> Unit,
    private val onEdit: (ProcedureItem) -> Unit
) : RecyclerView.Adapter<ProcedureAdapter.ProcedureViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ProcedureViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_procedure_card, parent, false)
        return ProcedureViewHolder(view)
    }

    override fun onBindViewHolder(holder: ProcedureViewHolder, position: Int) {
        holder.bind(items[position], onOpen, onAssist, onEdit)
    }

    override fun getItemCount(): Int = items.size

    class ProcedureViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {

        private val cardRoot: View = itemView.findViewById(R.id.cardRoot)
        private val tvTitle: TextView = itemView.findViewById(R.id.tvTitle)
        private val tvDesc: TextView = itemView.findViewById(R.id.tvDesc)
        private val chipArea: Chip = itemView.findViewById(R.id.chipArea)
        private val badgeStatus: TextView = itemView.findViewById(R.id.badgeStatus)

        private val tvFlagStatus: TextView = itemView.findViewById(R.id.tvFlagStatus)
        private val iconFlagStatus: ImageView = itemView.findViewById(R.id.iconFlagStatus)

        private val layoutFlagVideo: View = itemView.findViewById(R.id.layoutFlagVideo)
        private val tvFlagVideo: TextView = itemView.findViewById(R.id.tvFlagVideo)

        private val layoutTags: FlexboxLayout = itemView.findViewById(R.id.layoutTags)
        private val tvUpdated: TextView = itemView.findViewById(R.id.tvUpdated)

        private val btnOpen: MaterialButton = itemView.findViewById(R.id.btnOpen)
        private val btnAssist: MaterialButton = itemView.findViewById(R.id.btnAssist)
        private val btnEdit: MaterialButton = itemView.findViewById(R.id.btnEdit)

        companion object {
            private data class TagPalette(
                val bg: Int,
                val border: Int,
                val text: Int
            )

            // Pastel palettes for random-ish tag colors
            private val TAG_PALETTES = listOf(
                TagPalette(
                    bg = Color.parseColor("#E0F2FE"),   // blue bg
                    border = Color.parseColor("#93C5FD"),
                    text = Color.parseColor("#1D4ED8")
                ),
                TagPalette(
                    bg = Color.parseColor("#FEE2E2"),   // red/pink
                    border = Color.parseColor("#FCA5A5"),
                    text = Color.parseColor("#B91C1C")
                ),
                TagPalette(
                    bg = Color.parseColor("#ECFCCB"),   // green
                    border = Color.parseColor("#BEF264"),
                    text = Color.parseColor("#4D7C0F")
                ),
                TagPalette(
                    bg = Color.parseColor("#EDE9FE"),   // purple
                    border = Color.parseColor("#C4B5FD"),
                    text = Color.parseColor("#5B21B6")
                ),
                TagPalette(
                    bg = Color.parseColor("#FFFBEB"),   // amber
                    border = Color.parseColor("#FCD34D"),
                    text = Color.parseColor("#92400E")
                )
            )
        }

        fun bind(
            item: ProcedureItem,
            onOpen: (ProcedureItem) -> Unit,
            onAssist: (ProcedureItem) -> Unit,
            onEdit: (ProcedureItem) -> Unit
        ) {
            tvTitle.text = item.title
            tvDesc.text = item.description ?: "No description provided."

            val wardCode = item.clinicalWards
            val wardLabel = mapWardLabel(wardCode)

            // Text label
            chipArea.text = wardLabel
            // Colors (background + text)
            styleChipArea(wardCode)
            // Icon based on ward
            applyWardChipDesign(wardLabel)

            /* ------------------------------------
             * STATUS FLAG (PUBLISHED / DRAFT)
             * ------------------------------------ */
            val rawStatus = item.status?.lowercase(Locale.ROOT)
            val statusLabel = when (rawStatus) {
                "published" -> "Published"
                "draft"     -> "Draft"
                else        -> "Draft"
            }

            // Big pill
            badgeStatus.text = statusLabel

            // Small top flag text
            tvFlagStatus.text = statusLabel

            // Small top flag icon
            if (statusLabel == "Published") {
                iconFlagStatus.setImageResource(R.drawable.ic_lock)
            } else {
                iconFlagStatus.setImageResource(R.drawable.ic_unlock)
            }

            /* ------------------------------------
             * VIDEO FLAG (show only if video exists)
             * ------------------------------------ */
            val videoUrl = item.videoUrl?.trim()
            val videoPath = item.videoPath?.trim()

            val hasVideo =
                (!videoUrl.isNullOrEmpty() && !videoUrl.equals("null", ignoreCase = true)) ||
                        (!videoPath.isNullOrEmpty() && !videoPath.equals("null", ignoreCase = true))

            if (hasVideo) {
                layoutFlagVideo.visibility = View.VISIBLE
                tvFlagVideo.text = "Video"
            } else {
                layoutFlagVideo.visibility = View.GONE
            }

            /* ------------------------------------
             * TAG CHIPS – pastel, multi-colored
             * ------------------------------------ */
            layoutTags.removeAllViews()
            val tags = item.tags
            layoutTags.visibility = if (tags.isNullOrEmpty()) View.GONE else View.VISIBLE

            if (!tags.isNullOrEmpty()) {
                val density = itemView.resources.displayMetrics.density

                for (label in tags) {
                    val palette = TAG_PALETTES[
                        label.hashCode().absoluteValue % TAG_PALETTES.size
                    ]

                    val chip = Chip(itemView.context).apply {
                        text = label
                        isCheckable = false
                        isClickable = false
                        textSize = 11f

                        setPadding(
                            (20f * density).toInt(),
                            (6f * density).toInt(),
                            (20f * density).toInt(),
                            (6f * density).toInt()
                        )

                        chipCornerRadius = 999f

                        chipBackgroundColor = ColorStateList.valueOf(palette.bg)
                        chipStrokeColor = ColorStateList.valueOf(palette.border)
                        chipStrokeWidth = 1.1f * density
                        setTextColor(palette.text)

                        layoutParams = FlexboxLayout.LayoutParams(
                            FlexboxLayout.LayoutParams.WRAP_CONTENT,
                            FlexboxLayout.LayoutParams.WRAP_CONTENT
                        ).apply {
                            rightMargin = (8 * density).toInt()
                            bottomMargin = (8 * density).toInt()
                        }
                    }

                    layoutTags.addView(chip)
                }
            }

            /* ------------------------------------
             * UPDATED TIME (flexible)
             * ------------------------------------ */
            val ts = item.updatedAt ?: item.createdAt
            tvUpdated.text = if (!ts.isNullOrBlank()) {
                formatFlexibleTime(ts)
            } else {
                "Updated recently"
            }

            /* ------------------------------------
             * CLICK ACTIONS
             * ------------------------------------ */
            cardRoot.setOnClickListener { onOpen(item) }
            btnOpen.setOnClickListener { onOpen(item) }
            btnAssist.setOnClickListener { onAssist(item) }
            btnEdit.setOnClickListener { onEdit(item) }
        }

        // ---------- Ward icon only (chipArea) ----------
        private fun applyWardChipDesign(wardRaw: String?) {
            if (wardRaw.isNullOrBlank()) {
                chipArea.setChipIconResource(R.drawable.ic_clinic)
                chipArea.chipIconTint = ColorStateList.valueOf(Color.WHITE)
                chipArea.isChipIconVisible = true
                return
            }

            val key = wardRaw.uppercase(Locale.ROOT)

            val iconRes = when {
                key.contains("CHN") || key.contains("COMMUNITY") ->
                    R.drawable.ic_clinic
                key == "OB" || key.contains("OB WARD") ->
                    R.drawable.ic_clinic
                key.contains("DELIVERY") || key.contains("(DR)") || key == "DR" ->
                    R.drawable.ic_clinic
                key.contains("NURSERY") ->
                    R.drawable.ic_clinic
                key.contains("PEDIA") ->
                    R.drawable.ic_clinic
                key.contains("MEDICAL-SURGICAL") || key == "MS" ->
                    R.drawable.ic_clinic
                key.contains("ICU") ->
                    R.drawable.ic_clinic
                key.contains("ONCO") ->
                    R.drawable.ic_clinic
                key.contains("ISOLATION") ->
                    R.drawable.ic_clinic
                key.contains("ENDOCRINE") ->
                    R.drawable.ic_clinic
                key.contains("NEURO") ->
                    R.drawable.ic_clinic
                key.contains("PSYCH") ->
                    R.drawable.ic_clinic
                key.contains("EMERGENCY") || key.contains("(ER)") || key == "ER" ->
                    R.drawable.ic_clinic
                key.contains("OPERATING") || key.contains("(OR)") || key == "OR" ->
                    R.drawable.ic_clinic
                key.contains("TRAUMA") ->
                    R.drawable.ic_clinic
                key.contains("DISASTER") ->
                    R.drawable.ic_clinic
                else ->
                    R.drawable.ic_clinic
            }

            chipArea.setChipIconResource(iconRes)
            chipArea.chipIconTint = ColorStateList.valueOf(Color.WHITE)
            chipArea.isChipIconVisible = true
        }

        private fun formatFlexibleTime(ts: String): String {
            return try {
                val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")   // backend = UTC
                }

                val parsed = sdf.parse(ts) ?: return "Updated recently"

                val now = System.currentTimeMillis()
                var diff = now - parsed.time
                if (diff < 0) diff = 0L

                val minutes = diff / (1000 * 60)
                val hours   = minutes / 60
                val days    = hours / 24
                val weeks   = days / 7
                val months  = days / 30
                val years   = days / 365

                when {
                    minutes < 1 -> "Updated just now"
                    minutes < 60 ->
                        "Updated $minutes minute${if (minutes != 1L) "s" else ""} ago"
                    hours < 24 ->
                        "Updated $hours hour${if (hours != 1L) "s" else ""} ago"
                    days == 1L -> "Updated yesterday"
                    days < 7 ->
                        "Updated $days day${if (days != 1L) "s" else ""} ago"
                    weeks < 4 ->
                        "Updated $weeks week${if (weeks != 1L) "s" else ""} ago"
                    months < 12 ->
                        "Updated $months month${if (months != 1L) "s" else ""} ago"
                    years >= 1 ->
                        "Updated $years year${if (years != 1L) "s" else ""} ago"
                    else -> "Updated recently"
                }
            } catch (e: Exception) {
                "Updated recently"
            }
        }

        private fun styleChipArea(raw: String?) {
            if (raw.isNullOrBlank()) return

            val key = raw.uppercase(Locale.ROOT)

            val (bgColor, textColor) = when (key) {

                // Greens
                "CHN", "COMMUNITY HEALTH (CHN)" ->
                    0xFFE9FFF1.toInt() to 0xFF0F8F4F.toInt()
                "MS", "MEDICAL-SURGICAL (MS)" ->
                    0xFFE8EEF5.toInt() to 0xFF1F2933.toInt()

                // Pinks / Reds
                "OB", "OB WARD",
                "DR", "DELIVERY ROOM (DR)",
                "NURSERY" ->
                    0xFFFFE6F4.toInt() to 0xFFC61D99.toInt()
                "ICU" ->
                    0xFFFFE6EB.toInt() to 0xFFC61D36.toInt()
                "TRAUMA", "TRAUMA UNIT" ->
                    0xFFFFE8E5.toInt() to 0xFFDC2626.toInt()
                "ER", "EMERGENCY ROOM (ER)" ->
                    0xFFFFF0E6.toInt() to 0xFFEA580C.toInt()

                // Blues / Teal
                "PEDIA", "PEDIATRICS (PEDIA)" ->
                    0xFFE6F4FF.toInt() to 0xFF1D74C6.toInt()
                "ENDOCRINE", "ENDOCRINE UNIT" ->
                    0xFFE6FBFF.toInt() to 0xFF0284C7.toInt()
                "ISOLATION", "ISOLATION UNIT" ->
                    0xFFFFF7E6.toInt() to 0xFFD97706.toInt()
                "OR", "OPERATING ROOM (OR)" ->
                    0xFFE6FFEF.toInt() to 0xFF0F9C50.toInt()
                "DISASTER", "DISASTER RESPONSE / COMMUNITY FIELD" ->
                    0xFFFFF7E6.toInt() to 0xFFB45309.toInt()

                // Purples / Magentas
                "ONCOLOGY" ->
                    0xFFFCE6FF.toInt() to 0xFFD946EF.toInt()
                "NEUROLOGY", "NEUROLOGY UNIT" ->
                    0xFFECE6FF.toInt() to 0xFF5B21C6.toInt()
                "PSYCH", "PSYCHIATRIC (PSYCH)" ->
                    0xFFEDE9FE.toInt() to 0xFF7C3AED.toInt()

                else ->
                    0xFFE6EEF5.toInt() to 0xFF334155.toInt()
            }

            chipArea.chipBackgroundColor = ColorStateList.valueOf(bgColor)
            chipArea.setTextColor(textColor)

            chipArea.chipStrokeWidth = 0f
            chipArea.chipCornerRadius = 999f
        }

        private fun mapWardLabel(raw: String?): String {
            if (raw.isNullOrBlank()) return "General Ward"

            val key = raw.uppercase(Locale.ROOT)

            return when (key) {
                "CHN", "COMMUNITY HEALTH (CHN)"      -> "Community Health (CHN)"
                "OB", "OB WARD"                      -> "OB Ward"
                "DR", "DELIVERY ROOM (DR)"           -> "Delivery Room (DR)"
                "NURSERY"                            -> "Nursery"
                "PEDIA", "PEDIATRICS (PEDIA)"        -> "Pediatrics (PEDIA)"
                "MS", "MEDICAL-SURGICAL (MS)"        -> "Medical-Surgical (MS)"
                "ICU"                                -> "ICU"
                "ONCOLOGY"                           -> "Oncology"
                "ISOLATION", "ISOLATION UNIT"        -> "Isolation Unit"
                "ENDOCRINE", "ENDOCRINE UNIT"        -> "Endocrine Unit"
                "NEUROLOGY", "NEUROLOGY UNIT"        -> "Neurology Unit"
                "PSYCH", "PSYCHIATRIC (PSYCH)"       -> "Psychiatric (PSYCH)"
                "ER", "EMERGENCY ROOM (ER)"          -> "Emergency Room (ER)"
                "OR", "OPERATING ROOM (OR)"          -> "Operating Room (OR)"
                "TRAUMA", "TRAUMA UNIT"              -> "Trauma Unit"
                "DISASTER", "DISASTER RESPONSE / COMMUNITY FIELD" ->
                    "Disaster Response / Community Field"

                else -> raw
            }
        }
    }
}
