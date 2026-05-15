// app/src/main/java/com/example/nursync/procedures/ProcedureGuideFragment.kt
package com.example.nursync.procedures

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.android.volley.DefaultRetryPolicy
import com.android.volley.Request
import com.android.volley.toolbox.StringRequest
import com.android.volley.toolbox.Volley
import com.example.nursync.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.progressindicator.CircularProgressIndicator
import org.json.JSONObject
import android.content.res.ColorStateList

class ProcedureGuideFragment : Fragment(R.layout.activity_procedure_guide) {

    private val queue by lazy { Volley.newRequestQueue(requireContext().applicationContext) }

    // Top area
    private lateinit var btnBack: MaterialButton
    private lateinit var tvTitle: TextView
    private lateinit var tvDesc: TextView          // Overview description (card)
    private var tvTitleDesc: TextView? = null      // Subtitle under main title

    // Header chips
    private lateinit var chipWard: TextView
    private lateinit var chipStatus: TextView
    private lateinit var chipUpdated: TextView

    // Tags + demo video
    private lateinit var chipGroupTags: ChipGroup
    private lateinit var btnDemoVideo: MaterialButton

    // Left column
    private lateinit var tvHazards: TextView
    private lateinit var tvPpe: TextView

    // Quick Meta (right side labels)
    private lateinit var tvMetaWard: TextView
    private lateinit var tvMetaStatus: TextView
    private lateinit var tvMetaSteps: TextView

    // Steps list
    private lateinit var rvSteps: RecyclerView
    private lateinit var stepsAdapter: StepsAdapter

    // Loader
    private lateinit var progress: CircularProgressIndicator

    // Procedure-level links
    private var videoUrl: String? = null   // external (YouTube, etc.)
    private var videoPath: String? = null  // uploaded file (mp4 on server)

    private var procedureId: Int = 0

    // Ward display mapping
    private val WARD_ITEMS = listOf(
        "— Select area —" to "",
        "Community Health (CHN)" to "CHN",
        "OB Ward" to "OB",
        "Delivery Room (DR)" to "DR",
        "Nursery" to "NURSERY",
        "Pediatrics (PEDIA)" to "PEDIA",
        "Medical-Surgical (MS)" to "MS",
        "ICU" to "ICU",
        "Oncology" to "ONCO",
        "Isolation Unit" to "ISOLATION",
        "Endocrine Unit" to "ENDO",
        "Neurology Unit" to "NEURO",
        "Psychiatric (PSYCH)" to "PSYCH",
        "Emergency Room (ER)" to "ER",
        "Operating Room (OR)" to "OR",
        "Trauma Unit" to "TRAUMA",
        "Disaster Response / Community Field" to "DISASTER"
    )

    private fun wardDisplayFromToken(token: String): String =
        WARD_ITEMS.firstOrNull { it.second.equals(token, ignoreCase = true) }?.first
            ?: token.ifBlank { "—" }

    private val BASE_API   = "https://nursync.online/api"
    private val BASE_FILES = "https://nursync.online"

    private fun viewUrl(id: Int)  = "$BASE_API/v1/procedures/procedures.php?action=view&id=$id"
    private fun stepsUrl(id: Int) = "$BASE_API/v1/procedures/procedures.php?action=steps&procedure_id=$id"

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        procedureId = requireArguments().getInt(EXTRA_ID, 0)
        if (procedureId <= 0) {
            Toast.makeText(requireContext(), "Missing procedure id", Toast.LENGTH_SHORT).show()
            requireActivity().onBackPressedDispatcher.onBackPressed()
            return
        }

        // Bind views
        btnBack      = view.findViewById(R.id.btnBack)
        tvTitle      = view.findViewById(R.id.tvTitle)
        tvDesc       = view.findViewById(R.id.tvDesc)
        tvTitleDesc  = view.findViewById(R.id.tvTitleDesc)

        chipWard       = view.findViewById(R.id.chipWard)
        chipStatus     = view.findViewById(R.id.chipStatus)
        chipUpdated    = view.findViewById(R.id.chipUpdated)
        chipGroupTags  = view.findViewById(R.id.chipGroupTags)

        btnDemoVideo   = view.findViewById(R.id.btnDemoVideo)

        tvHazards      = view.findViewById(R.id.tvHazards)
        tvPpe          = view.findViewById(R.id.tvPpe)

        tvMetaWard     = view.findViewById(R.id.tvMetaWard)
        tvMetaStatus   = view.findViewById(R.id.tvMetaStatus)
        tvMetaSteps    = view.findViewById(R.id.tvMetaSteps)

        rvSteps        = view.findViewById(R.id.rvSteps)
        progress       = view.findViewById(R.id.progress)

        btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        stepsAdapter = StepsAdapter { url -> openExternal(url) }
        rvSteps.layoutManager = LinearLayoutManager(requireContext())
        rvSteps.adapter = stepsAdapter
        rvSteps.isNestedScrollingEnabled = false

        btnDemoVideo.setOnClickListener {
            val url = videoUrl ?: videoPath
            if (url.isNullOrBlank()) {
                Toast.makeText(requireContext(), "No demo video available.", Toast.LENGTH_SHORT).show()
            } else {
                openExternal(url)
            }
        }

        fetchView(procedureId)
        fetchSteps(procedureId)
    }

    override fun onStop() {
        super.onStop()
        queue.cancelAll { true }
    }

    /* ------------ Networking ------------ */

    private fun fetchView(id: Int) {
        progress.isVisible = true
        val req = StringRequest(Request.Method.GET, viewUrl(id), { raw ->
            try {
                val root = JSONObject(raw)
                if (!root.optBoolean("ok")) {
                    tvTitle.text = "Not found"
                    return@StringRequest
                }

                val item = root.getJSONObject("item")

                val title   = item.optString("title", "(Untitled)")
                val desc    = item.optString("description", "")

                val wardTok = item.optString("clinical_wards", "")
                val wardStr = wardDisplayFromToken(wardTok)
                val status  = item.optString("status", "")
                val hazards = item.optString("hazards_text", "")

                // PPE from JSON array
                val ppeList = item.optJSONArray("ppe")
                val ppeText = if (ppeList != null && ppeList.length() > 0) {
                    buildString {
                        for (i in 0 until ppeList.length()) {
                            val entry = ppeList.optString(i).trim()
                            if (entry.isNotEmpty()) {
                                if (isNotEmpty()) append("\n")
                                append("• ").append(entry)
                            }
                        }
                    }
                } else ""

                videoPath = normalizeUrl(item.optString("video_path", null))
                videoUrl  = normalizeUrl(item.optString("video_url",  null))

                // Header
                tvTitle.text = title
                tvTitleDesc?.text = if (desc.isBlank()) "None" else desc

                // Overview card description
                tvDesc.text  = if (desc.isBlank()) "—" else desc

                // Quick Meta values (right side)
                tvMetaWard.text   = wardStr.ifBlank { "—" }
                tvMetaStatus.text = status.ifBlank { "—" }

                // Ward chip
                chipWard.text = wardStr.ifBlank { "—" }
                styleChipWard(chipWard, wardTok)

                // Status chip
                chipStatus.text = if (status.isBlank()) "—" else status

                // Updated-at label
                val updatedRaw = item.optString("updated_at", null)
                chipUpdated.text = formatFlexibleTime(updatedRaw)
                chipUpdated.setCompoundDrawablesWithIntrinsicBounds(
                    R.drawable.ic_time_16, 0, 0, 0
                )
                chipUpdated.compoundDrawableTintList =
                    ColorStateList.valueOf(android.graphics.Color.parseColor("#6B7280"))

                // Tags – each tag becomes its own chip
                val tagsArr = item.optJSONArray("tags")
                chipGroupTags.removeAllViews()

                if (tagsArr != null && tagsArr.length() > 0) {
                    for (i in 0 until tagsArr.length()) {
                        val rawTag = tagsArr.optString(i).trim()
                        if (rawTag.isNotEmpty()) {
                            val idx = kotlin.math.abs(rawTag.hashCode()) % TAG_COLOR_PALETTE.size
                            val chip = buildTagChip(rawTag, idx)
                            chipGroupTags.addView(chip)
                        }
                    }
                } else {
                    val chip = buildTagChip("General", 0)
                    chipGroupTags.addView(chip)
                }

                // Hazards + PPE
                tvHazards.text = if (hazards.isBlank()) "—" else hazards
                tvPpe.text     = if (ppeText.isBlank()) "—" else ppeText

                // Show/hide demo button
                btnDemoVideo.isVisible = !(videoUrl.isNullOrBlank() && videoPath.isNullOrBlank())
            } finally {
                progress.isGone = true
            }
        }, {
            progress.isGone = true
        }).apply {
            retryPolicy = DefaultRetryPolicy(10_000, 1, 1.5f)
        }

        queue.add(req)
    }

    private fun fetchSteps(id: Int) {
        val req = StringRequest(Request.Method.GET, stepsUrl(id), { raw ->
            try {
                val root = JSONObject(raw)
                if (!root.optBoolean("ok")) return@StringRequest

                val stepsJson = root.getJSONArray("steps")
                val list = ArrayList<StepRow>(stepsJson.length())

                for (i in 0 until stepsJson.length()) {
                    val s = stepsJson.getJSONObject(i)

                    val stepVideoUrl  = normalizeUrl(s.optString("video_url", null))
                    val stepVideoPath = normalizeUrl(s.optString("video_path", null))

                    list.add(
                        StepRow(
                            stepNo    = s.optInt("step_no"),
                            title     = s.optString("title", ""),
                            body      = s.optString("body", ""),
                            rationale = s.optString("rationale", ""),
                            caution   = s.optString("caution", ""),
                            videoUrl  = stepVideoUrl,
                            videoPath = stepVideoPath,
                            isExpanded = false
                        )
                    )
                }

                stepsAdapter.submit(list)

                // Update "Total steps" label on Quick Meta card
                val total = list.size
                tvMetaSteps.text = total.toString()

            } catch (_: Exception) { }
        }, { })
        queue.add(req)
    }

    /* ------------ Helpers ------------ */

    // Palette for tag chips (bgColor to textColor)
    private val TAG_COLOR_PALETTE = listOf(
        0xFFEFF6FF.toInt() to 0xFF1D4ED8.toInt(), // blue-ish
        0xFFEDE9FE.toInt() to 0xFF7C3AED.toInt(), // violet
        0xFFFFE4E6.toInt() to 0xFFBE123C.toInt(), // rose
        0xFFECFDF5.toInt() to 0xFF047857.toInt(), // emerald
        0xFFFFFBEB.toInt() to 0xFFB45309.toInt(), // amber
        0xFFE0F2FE.toInt() to 0xFF0369A1.toInt()  // sky
    )

    private fun buildTagChip(label: String, index: Int): Chip {
        val (bgColor, textColor) = TAG_COLOR_PALETTE[index % TAG_COLOR_PALETTE.size]

        return Chip(requireContext()).apply {
            text = label
            isClickable = false
            isCheckable = false

            chipBackgroundColor = ColorStateList.valueOf(bgColor)
            setTextColor(textColor)
            chipStrokeWidth = 0f
            chipCornerRadius = 999f
            textSize = 12f

            chipIcon = requireContext().getDrawable(R.drawable.ic_tag_16)
            isChipIconVisible = true
            chipIconTint = ColorStateList.valueOf(textColor)

            iconStartPadding = 6f
            iconEndPadding = 4f
        }
    }

    private fun normalizeUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null

        val s = raw.trim()
        if (s.equals("null", ignoreCase = true)) return null

        if (s.startsWith("http", ignoreCase = true)) {
            val lower = s.lowercase()

            if (lower.contains("youtube.com/embed/") || lower.contains("youtube-nocookie.com/embed/")) {
                val idx = lower.indexOf("/embed/")
                if (idx != -1) {
                    val after = s.substring(idx + "/embed/".length)
                    val videoId = after.substringBefore('?').substringBefore('&')
                    if (videoId.isNotBlank()) {
                        return "https://www.youtube.com/watch?v=$videoId"
                    }
                }
            }

            if (lower.contains("youtu.be/")) {
                val idx = lower.indexOf("youtu.be/")
                if (idx != -1) {
                    val after = s.substring(idx + "youtu.be/".length)
                    val videoId = after.substringBefore('?').substringBefore('&')
                    if (videoId.isNotBlank()) {
                        return "https://www.youtube.com/watch?v=$videoId"
                    }
                }
            }

            return s
        }

        return if (s.startsWith("/")) {
            "$BASE_FILES$s"
        } else null
    }

    private fun formatFlexibleTime(raw: String?): String {
        if (raw.isNullOrBlank() || raw.equals("null", ignoreCase = true)) {
            return "Updated —"
        }

        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            // If server uses UTC:
            // sdf.timeZone = TimeZone.getTimeZone("UTC")

            val date: Date = sdf.parse(raw) ?: return "Updated —"
            val now    = System.currentTimeMillis()
            val diffMs = now - date.time

            val minutes = diffMs / 60_000
            val hours   = diffMs / (60_000 * 60)
            val days    = diffMs / (60_000 * 60 * 24)

            when {
                minutes < 1      -> "Updated just now"
                minutes < 60     -> "Updated ${minutes} min ago"
                hours < 24       -> "Updated ${hours} hour${if (hours == 1L) "" else "s"} ago"
                days == 1L       -> "Updated yesterday"
                days < 7         -> "Updated ${days} days ago"
                else -> {
                    val out = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
                    "Updated on ${out.format(date)}"
                }
            }
        } catch (_: Exception) {
            "Updated —"
        }
    }

    private fun openExternal(url: String) {
        if (url.isBlank()) {
            Toast.makeText(requireContext(), "Invalid video link", Toast.LENGTH_SHORT).show()
            return
        }

        val uri = Uri.parse(url)
        val host = uri.host?.lowercase() ?: ""

        if (host.contains("youtube.com") || host.contains("youtu.be")) {
            val ytIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                setPackage("com.google.android.youtube")
            }
            try {
                startActivity(ytIntent)
                return
            } catch (_: ActivityNotFoundException) {
                // fall through to browser
            }
        }

        val viewIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            startActivity(viewIntent)
            return
        } catch (_: ActivityNotFoundException) {
            if (url.endsWith(".mp4", true) ||
                url.endsWith(".mov", true) ||
                url.endsWith(".mkv", true)
            ) {
                val videoIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "video/*")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    startActivity(videoIntent)
                    return
                } catch (_: ActivityNotFoundException) {
                    // ignore
                }
            }

            Toast.makeText(requireContext(), "No app available to open this link.", Toast.LENGTH_SHORT).show()
        }
    }

    // Ward pill styling
    private fun styleChipWard(chip: TextView, raw: String?) {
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
            "ENDO", "ENDOCRINE UNIT" ->
                0xFFE6FBFF.toInt() to 0xFF0284C7.toInt()
            "ISOLATION", "ISOLATION UNIT" ->
                0xFFFFF7E6.toInt() to 0xFFD97706.toInt()
            "OR", "OPERATING ROOM (OR)" ->
                0xFFE6FFEF.toInt() to 0xFF0F9C50.toInt()
            "DISASTER", "DISASTER RESPONSE / COMMUNITY FIELD" ->
                0xFFFFF7E6.toInt() to 0xFFB45309.toInt()

            // Purples / Magentas
            "ONCO", "ONCOLOGY" ->
                0xFFFCE6FF.toInt() to 0xFFD946EF.toInt()
            "NEURO", "NEUROLOGY UNIT" ->
                0xFFECE6FF.toInt() to 0xFF5B21C6.toInt()
            "PSYCH", "PSYCHIATRIC (PSYCH)" ->
                0xFFEDE9FE.toInt() to 0xFF7C3AED.toInt()

            else ->
                0xFFE6EEF5.toInt() to 0xFF334155.toInt()
        }

        chip.setBackgroundColor(bgColor)
        chip.setTextColor(textColor)
        chip.background = chip.background?.mutate()
        chip.setPadding(24, 10, 24, 10)
    }

    companion object {
        private const val EXTRA_ID = "extra_id"
        fun newInstance(id: Int): ProcedureGuideFragment =
            ProcedureGuideFragment().apply {
                arguments = Bundle().apply { putInt(EXTRA_ID, id) }
            }
    }
}

/* ---------- Recycler bits ---------- */

data class StepRow(
    val stepNo: Int,
    val title: String,
    val body: String,
    val rationale: String?,
    val caution: String?,
    val videoUrl: String?,
    val videoPath: String?,
    var isExpanded: Boolean = false,
)

private class StepsAdapter(
    private val onStepVideoClick: (String) -> Unit,
) : RecyclerView.Adapter<StepsVH>() {

    private val items = ArrayList<StepRow>()

    fun submit(newItems: List<StepRow>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): StepsVH {
        val v = android.view.LayoutInflater.from(parent.context)
            .inflate(R.layout.item_step_card, parent, false)
        return StepsVH(v, onStepVideoClick)
    }

    override fun onBindViewHolder(holder: StepsVH, position: Int) {
        val item = items[position]
        holder.bind(item)

        holder.cardStep.setOnClickListener {
            val pos = holder.bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION) {
                val row = items[pos]
                row.isExpanded = !row.isExpanded
                notifyItemChanged(pos)
            }
        }
    }

    override fun getItemCount(): Int = items.size
}

private class StepsVH(
    itemView: View,
    private val onStepVideoClick: (String) -> Unit,
) : RecyclerView.ViewHolder(itemView) {

    val cardStep: MaterialCardView = itemView.findViewById(R.id.cardStep)
    private val tvStep: TextView = itemView.findViewById(R.id.tvStep)
    private val tvTitle: TextView = itemView.findViewById(R.id.tvTitle)
    private val tvBody: TextView = itemView.findViewById(R.id.tvBody)
    private val tvRationale: TextView = itemView.findViewById(R.id.tvRationale)
    private val tvCaution: TextView = itemView.findViewById(R.id.tvCaution)
    private val layoutExpandable: View = itemView.findViewById(R.id.layoutExpandable)
    private val ivChevron: ImageView = itemView.findViewById(R.id.ivChevron)
    private val ivVideoThumb: ImageView = itemView.findViewById(R.id.ivVideoThumbnail)

    fun bind(s: StepRow) {
        tvStep.text = "Step ${s.stepNo}"
        tvTitle.text = s.title
        tvBody.text = s.body.ifBlank { "—" }

        tvRationale.apply {
            if (s.rationale.isNullOrBlank()) isGone = true
            else {
                isVisible = true
                text = "Rationale: ${s.rationale}"
            }
        }
        tvCaution.apply {
            if (s.caution.isNullOrBlank()) isGone = true
            else {
                isVisible = true
                text = "Caution: ${s.caution}"
            }
        }

        val stepVideo = s.videoUrl ?: s.videoPath
        val hasVideo  = !stepVideo.isNullOrBlank()

        layoutExpandable.isVisible = hasVideo && s.isExpanded
        ivChevron.rotation = if (s.isExpanded) 180f else 0f

        if (hasVideo) {
            ivVideoThumb.isVisible = true
            ivVideoThumb.setOnClickListener {
                stepVideo?.let { url -> onStepVideoClick(url) }
            }
        } else {
            ivVideoThumb.isGone = true
            ivVideoThumb.setOnClickListener(null)
        }
    }
}
