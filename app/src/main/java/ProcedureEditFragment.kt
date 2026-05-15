package com.example.nursync.procedures

import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.activity.result.contract.ActivityResultContracts
import com.android.volley.DefaultRetryPolicy
import com.android.volley.NetworkResponse
import com.android.volley.Request
import com.android.volley.Response
import com.android.volley.toolbox.HttpHeaderParser
import com.android.volley.toolbox.StringRequest
import com.android.volley.toolbox.Volley
import com.example.nursync.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException

class ProcedureEditFragment : Fragment(R.layout.activity_procedure_edit) {

    /* ---------------- Config / endpoints ---------------- */
    private val BASE_URL = "https://nursync.online/api"
    private fun viewUrl(id: Int)   = "$BASE_URL/v1/procedures/procedures.php?action=view&id=$id"
    private fun stepsUrl(pid: Int) = "$BASE_URL/v1/procedures/procedures.php?action=steps&procedure_id=$pid"
    private fun updateProcedureUrl() = "$BASE_URL/v1/procedures/procedures.php?action=update_procedure"
    private fun updateStepUrl() = "$BASE_URL/v1/procedures/procedures.php?action=update_step"
    private fun uploadVideoUrl() = "$BASE_URL/v1/procedures/procedures.php?action=upload_video"

    private val queue by lazy { Volley.newRequestQueue(requireContext().applicationContext) }

    /* ------------ EXACT ENUM list from DB (display strings) ------------ */
    private val WARDS_ENUM = arrayOf(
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

    /* --- Legacy tokens → display mapping (for old rows) --- */
    private val tokenToDisplay = mapOf(
        "CHN" to "Community Health (CHN)",
        "OB" to "OB Ward",
        "DR" to "Delivery Room (DR)",
        "NURSERY" to "Nursery",
        "PEDIA" to "Pediatrics (PEDIA)",
        "MS" to "Medical-Surgical (MS)",
        "ICU" to "ICU",
        "ONCO" to "Oncology",
        "ISOLATION" to "Isolation Unit",
        "ENDO" to "Endocrine Unit",
        "NEURO" to "Neurology Unit",
        "PSYCH" to "Psychiatric (PSYCH)",
        "ER" to "Emergency Room (ER)",
        "OR" to "Operating Room (OR)",
        "TRAUMA" to "Trauma Unit",
        "DISASTER" to "Disaster Response / Community Field"
    )

    /* ---------------- Views ---------------- */
    private lateinit var progress: CircularProgressIndicator

    private lateinit var etTitle: TextInputEditText
    private lateinit var spnWard: MaterialAutoCompleteTextView
    private lateinit var spnStatus: MaterialAutoCompleteTextView
    private lateinit var etDescription: TextInputEditText
    private lateinit var etVideoUrl: TextInputEditText
    private lateinit var btnPickVideo: MaterialButton
    private lateinit var etHazards: TextInputEditText
    private lateinit var etPpe: TextInputEditText
    private lateinit var etTags: TextInputEditText

    private lateinit var rvSteps: RecyclerView
    private lateinit var tvStepsEmpty: TextView
    private lateinit var stepsProgress: CircularProgressIndicator
    private lateinit var btnAddStep: MaterialButton
    private lateinit var fabSave: MaterialButton
    private val stepAdapter = StepEditAdapter(
        onPickVideo = { position -> pickStepVideo(position) },
        onMoveUp = { position -> moveStep(position, -1) },
        onMoveDown = { position -> moveStep(position, +1) },
        onRemove = { position -> removeStep(position) },
    )

    /* ---------------- State ---------------- */
    private var procedureId: Int = 0
    private var pickedMainVideo: Uri? = null
    private var pendingStepVideoIndex: Int = -1

    private val pickMainVideoLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            pickedMainVideo = uri
            Toast.makeText(requireContext(), "Selected main video: $uri", Toast.LENGTH_SHORT).show()
        }
    }

    private val pickStepVideoLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val idx = pendingStepVideoIndex
        if (uri != null && idx in 0 until stepAdapter.itemCount) {
            // Show in UI
            stepAdapter.setPickedVideo(idx, uri)
            // 🔥 Immediately upload and store video_path + url
            uploadStepVideo(idx, uri)
        }
        pendingStepVideoIndex = -1
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        procedureId = requireArguments().getInt(EXTRA_ID, 0)
        if (procedureId <= 0) {
            Toast.makeText(requireContext(), "Missing procedure id", Toast.LENGTH_SHORT).show()
            requireActivity().onBackPressedDispatcher.onBackPressed()
            return
        }

        progress = view.findViewById(R.id.progress)

        etTitle = view.findViewById(R.id.etTitle)
        spnWard = view.findViewById(R.id.spnWard)
        spnStatus = view.findViewById(R.id.spnStatus)
        etDescription = view.findViewById(R.id.etDescription)
        etVideoUrl = view.findViewById(R.id.etVideoUrl)
        btnPickVideo = view.findViewById(R.id.btnPickVideo)
        etHazards = view.findViewById(R.id.etHazards)
        etPpe = view.findViewById(R.id.etPpe)
        etTags = view.findViewById(R.id.etTags)
        tvStepsEmpty = view.findViewById(R.id.tvStepsEmpty)
        stepsProgress = view.findViewById(R.id.stepsProgress)
        rvSteps = view.findViewById(R.id.rvSteps)
        btnAddStep = view.findViewById(R.id.btnAddStep)
        fabSave = view.findViewById(R.id.fabSave)

        // Dropdowns
        spnWard.setSimpleItems(WARDS_ENUM)
        spnStatus.setSimpleItems(arrayOf("Draft", "Published"))

        // Open dropdown on tap/focus; stop free typing
        spnWard.setOnClickListener { spnWard.showDropDown() }
        spnWard.setOnFocusChangeListener { _, hasFocus -> if (hasFocus) spnWard.showDropDown() }
        spnWard.keyListener = null

        rvSteps.layoutManager = LinearLayoutManager(requireContext())
        rvSteps.adapter = stepAdapter

        btnAddStep.setOnClickListener {
            stepAdapter.addStep(StepForm())
            rvSteps.post { rvSteps.smoothScrollToPosition(stepAdapter.itemCount - 1) }
        }
        fabSave.setOnClickListener { saveAll() }
        btnPickVideo.setOnClickListener { pickMainVideo() }

        fetchView()
        fetchSteps()
    }

    /* ---------------- picks ---------------- */

    private fun pickMainVideo() {
        pickMainVideoLauncher.launch("video/*")
    }

    private fun pickStepVideo(index: Int) {
        pendingStepVideoIndex = index
        pickStepVideoLauncher.launch("video/*")
    }

    /* ---------- upload step video (calls PHP upload_video) ---------- */

    private fun uploadStepVideo(stepIndex: Int, uri: Uri) {
        val ctx = requireContext()
        val cr = ctx.contentResolver
        val input = try {
            cr.openInputStream(uri)
        } catch (e: Exception) {
            Toast.makeText(ctx, "Cannot open video: ${e.message}", Toast.LENGTH_SHORT).show()
            return
        } ?: run {
            Toast.makeText(ctx, "Cannot open video input stream", Toast.LENGTH_SHORT).show()
            return
        }

        val bytes = try {
            input.use { it.readBytes() }
        } catch (e: IOException) {
            Toast.makeText(ctx, "Failed reading video: ${e.message}", Toast.LENGTH_SHORT).show()
            return
        }

        if (bytes.isEmpty()) {
            Toast.makeText(ctx, "Empty video file", Toast.LENGTH_SHORT).show()
            return
        }

        stepsProgress.isVisible = true

        val filename = (uri.lastPathSegment ?: "step_video.mp4").substringAfterLast('/')

        val req = SimpleMultipartRequest(
            url = uploadVideoUrl(),
            fileField = "video",
            filename = filename,
            data = bytes,
            listener = Response.Listener { raw ->
                stepsProgress.isGone = true
                try {
                    val obj = JSONObject(raw)
                    if (!obj.optBoolean("ok")) {
                        Toast.makeText(ctx, "Upload failed: ${obj.optString("error")}", Toast.LENGTH_SHORT).show()
                        return@Listener
                    }

                    val path = obj.optString("path")    // e.g. /api/upload/procedure_videos/...
                    val url  = obj.optString("url")     // full https://...

                    if (stepIndex !in stepAdapter.current.indices) return@Listener
                    val model = stepAdapter.current[stepIndex]
                    // Store both: url for playback; path for DB column
                    model.videoUrl = url
                    model.videoPath = path

                    Toast.makeText(ctx, "Video uploaded", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(ctx, "Parse error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            },
            errorListener = Response.ErrorListener { err ->
                stepsProgress.isGone = true
                Toast.makeText(ctx, "Upload error: ${err.message}", Toast.LENGTH_SHORT).show()
            }
        )

        // Slightly bigger timeout for uploads
        req.retryPolicy = DefaultRetryPolicy(30_000, 1, 1.5f)
        queue.add(req)
    }

    /* ---------------- fetch ---------------- */

    private fun fetchView() {
        progress.isVisible = true
        val req = object : StringRequest(Method.GET, viewUrl(procedureId),
            { raw ->
                val root = tryParse(raw)
                if (root != null && root.optBoolean("ok")) {
                    val item = root.getJSONObject("item")

                    etTitle.setText(item.optString("title"))

                    // Normalize clinical_wards to display string
                    val cwRaw = item.optString("clinical_wards")
                    val cwDisplay = when {
                        WARDS_ENUM.any { it.equals(cwRaw, true) } -> cwRaw
                        tokenToDisplay.containsKey(cwRaw) -> tokenToDisplay[cwRaw]
                        else -> null
                    } ?: WARDS_ENUM.first()
                    spnWard.setText(cwDisplay, false)

                    spnStatus.setText(item.optString("status"), false)
                    etDescription.setText(item.optString("description"))
                    etVideoUrl.setText(item.optString("video_url"))
                    etHazards.setText(item.optString("hazards_text"))

                    // PPE -> comma string
                    val ppe = item.opt("ppe")
                    val ppeText =
                        if (ppe is JSONArray) {
                            (0 until ppe.length()).joinToString(", ") { ppe.optString(it) }
                        } else if (ppe is JSONObject && ppe.has("items")) {
                            val arr = ppe.optJSONArray("items")
                            if (arr != null) (0 until arr.length()).joinToString(", ") { arr.optString(it) } else ""
                        } else ""
                    etPpe.setText(ppeText)

                    // Tags -> comma string
                    val tags = item.opt("tags")
                    val tagsText =
                        if (tags is JSONArray) {
                            (0 until tags.length()).joinToString(", ") { tags.optString(it) }
                        } else if (tags is JSONObject && tags.has("items")) {
                            val arr = tags.optJSONArray("items")
                            if (arr != null) (0 until arr.length()).joinToString(", ") { arr.optString(it) } else ""
                        } else ""
                    etTags.setText(tagsText)
                } else {
                    Toast.makeText(requireContext(), "Failed to load procedure.", Toast.LENGTH_SHORT).show()
                }
                progress.isGone = true
            },
            {
                progress.isGone = true
                Toast.makeText(requireContext(), "Network error loading procedure.", Toast.LENGTH_SHORT).show()
            }
        ) {
            override fun getHeaders(): MutableMap<String, String> =
                hashMapOf("Accept" to "application/json")
        }

        req.retryPolicy = DefaultRetryPolicy(10_000, 1, 1.5f)
        queue.add(req)
    }

    private fun fetchSteps() {
        val req = object : StringRequest(Method.GET, stepsUrl(procedureId),
            { raw ->
                val root = tryParse(raw)
                val forms = ArrayList<StepForm>()
                if (root != null && root.optBoolean("ok")) {
                    val arr = root.optJSONArray("steps") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val s = arr.getJSONObject(i)
                        forms.add(
                            StepForm(
                                id          = s.optInt("id"),
                                stepNo      = s.optInt("step_no", i + 1),
                                title       = s.optString("title"),
                                durationSec = s.optInt("duration_seconds"),
                                body        = s.optString("body"),
                                rationale   = s.optString("rationale"),
                                caution     = s.optString("caution"),
                                videoUrl    = s.optString("video_url"),
                                pdfUrl      = s.optString("pdf_url"),
                                // backend already returns absolute url here (absolute_file_url)
                                videoPath   = s.optString("video_path")
                            )
                        )
                    }
                    stepAdapter.submit(forms)
                } else {
                    Toast.makeText(requireContext(), "Failed to load steps.", Toast.LENGTH_SHORT).show()
                }
            },
            {
                Toast.makeText(requireContext(), "Network error loading steps.", Toast.LENGTH_SHORT).show()
            }
        ) {
            override fun getHeaders(): MutableMap<String, String> =
                hashMapOf("Accept" to "application/json")
        }

        req.retryPolicy = DefaultRetryPolicy(10_000, 1, 1.5f)
        queue.add(req)
    }

    /* ---------------- save ---------------- */

    private fun saveAll() {
        saveProcedure {
            saveEachStep()
        }
    }

    private fun saveProcedure(onDone: () -> Unit) {
        progress.isVisible = true

        val wardDisplay = spnWard.text?.toString()?.trim().orEmpty()
        if (wardDisplay.isEmpty() || WARDS_ENUM.none { it.equals(wardDisplay, true) }) {
            spnWard.error = "Choose a value from the list"
            spnWard.requestFocus()
            progress.isGone = true
            return
        }

        val params = HashMap<String, String>().apply {
            put("id", procedureId.toString())
            put("title", etTitle.text?.toString()?.trim().orEmpty())

            // Save EXACT ENUM display string
            put("clinical_wards", wardDisplay)
            // Optional aliases for backward-compat on your PHP:
            put("level", wardDisplay)
            put("ward", wardDisplay)

            put("status", spnStatus.text?.toString()?.trim().orEmpty())
            put("description", etDescription.text?.toString()?.trim().orEmpty())
            put("video_url", etVideoUrl.text?.toString()?.trim().orEmpty())
            put("hazards_text", etHazards.text?.toString()?.trim().orEmpty())

            put("ppe_json", toJsonArrayString(etPpe.text?.toString()))
            put("tags_json", toJsonArrayString(etTags.text?.toString()))
        }

        val req = object : StringRequest(Method.POST, updateProcedureUrl(),
            { _ ->
                progress.isGone = true
                Toast.makeText(requireContext(), "Saved procedure.", Toast.LENGTH_SHORT).show()
                onDone()
            },
            {
                progress.isGone = true
                Toast.makeText(requireContext(), "Failed to save procedure.", Toast.LENGTH_SHORT).show()
            }
        ) {
            override fun getParams(): MutableMap<String, String> = params
        }
        req.retryPolicy = DefaultRetryPolicy(10_000, 1, 1.5f)
        queue.add(req)
    }

    private fun saveEachStep() {
        if (stepAdapter.current.isEmpty()) {
            Toast.makeText(requireContext(), "Saved.", Toast.LENGTH_SHORT).show()
            return
        }
        fun postAt(i: Int) {
            if (i >= stepAdapter.current.size) {
                Toast.makeText(requireContext(), "All steps saved.", Toast.LENGTH_SHORT).show()
                return
            }
            val s = stepAdapter.current[i]
            val params = HashMap<String, String>().apply {
                put("id", s.id.toString())
                put("procedure_id", procedureId.toString())
                put("step_no", s.stepNo.toString())
                put("title", s.title)
                put("body", s.body)
                put("rationale", s.rationale)
                put("caution", s.caution)
                put("duration_seconds", s.durationSec.toString())
                put("video_url", s.videoUrl)   // full url (from backend or upload response)
                put("pdf_url", s.pdfUrl)
                put("video_path", s.videoPath) // what we want stored in DB column
            }

            val req = object : StringRequest(Method.POST, updateStepUrl(),
                { _ -> postAt(i + 1) },
                {
                    Toast.makeText(requireContext(), "Failed saving step ${s.stepNo}", Toast.LENGTH_SHORT).show()
                    postAt(i + 1)
                }
            ) {
                override fun getParams(): MutableMap<String, String> = params
            }
            req.retryPolicy = DefaultRetryPolicy(10_000, 1, 1.5f)
            queue.add(req)
        }
        postAt(0)
    }

    /* ---------------- list ops ---------------- */

    private fun moveStep(position: Int, delta: Int) {
        val to = position + delta
        stepAdapter.move(position, to)
        stepAdapter.resequence()
    }

    private fun removeStep(position: Int) {
        stepAdapter.removeAt(position)
        stepAdapter.resequence()
    }

    /* ---------------- utils ---------------- */

    private fun tryParse(raw: String): JSONObject? =
        try { if (raw.trimStart().startsWith("{")) JSONObject(raw) else null } catch (_: Exception) { null }

    private fun toJsonArrayString(src: CharSequence?): String {
        val parts = src?.toString()?.split(",")?.mapNotNull { it.trim().takeIf { t -> t.isNotEmpty() } } ?: emptyList()
        val arr = JSONArray()
        parts.forEach { arr.put(it) }
        return arr.toString()
    }

    companion object {
        private const val EXTRA_ID = "extra_id"
        fun newInstance(id: Int): ProcedureEditFragment {
            val f = ProcedureEditFragment()
            f.arguments = Bundle().apply { putInt(EXTRA_ID, id) }
            return f
        }
    }
}

/* ---------------- models ---------------- */

data class StepForm(
    var id: Int = 0,
    var stepNo: Int = 1,
    var title: String = "",
    var durationSec: Int = 0,
    var body: String = "",
    var rationale: String = "",
    var caution: String = "",
    var videoUrl: String = "",   // final playable URL
    var pdfUrl: String = "",
    var videoPath: String = "",  // what goes into DB video_path column
    var pickedVideo: Uri? = null
)

/* ---------------- adapter ---------------- */

private class StepEditAdapter(
    private val onPickVideo: (Int) -> Unit,
    private val onMoveUp: (Int) -> Unit,
    private val onMoveDown: (Int) -> Unit,
    private val onRemove: (Int) -> Unit
) : RecyclerView.Adapter<StepVH>() {

    val current = ArrayList<StepForm>()

    fun submit(items: List<StepForm>) {
        current.clear()
        current.addAll(items)
        notifyDataSetChanged()
    }

    fun addStep(s: StepForm) {
        s.stepNo = current.size + 1
        current.add(s)
        notifyItemInserted(current.lastIndex)
    }

    fun move(from: Int, to: Int) {
        if (from !in current.indices || to !in current.indices) return
        val tmp = current.removeAt(from)
        current.add(to, tmp)
        notifyItemMoved(from, to)
        notifyItemRangeChanged(minOf(from, to), kotlin.math.abs(to - from) + 1)
    }

    fun removeAt(position: Int) {
        if (position !in current.indices) return
        current.removeAt(position)
        notifyItemRemoved(position)
        notifyItemRangeChanged(position, current.size - position)
    }

    fun resequence() {
        current.forEachIndexed { idx, s -> s.stepNo = idx + 1 }
        notifyDataSetChanged()
    }

    fun setPickedVideo(index: Int, uri: Uri) {
        if (index !in current.indices) return
        current[index].pickedVideo = uri
        notifyItemChanged(index, "picked")
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StepVH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_step_edit, parent, false)
        return StepVH(v, onPickVideo, onMoveUp, onMoveDown, onRemove) { pos ->
            if (pos !in current.indices) return@StepVH null
            current[pos]
        }
    }

    override fun onBindViewHolder(h: StepVH, position: Int) {
        h.bind(current[position])
    }

    override fun onBindViewHolder(h: StepVH, position: Int, payloads: MutableList<Any>) {
        if (payloads.contains("picked")) {
            h.showPickedVideo(current[position].pickedVideo)
            return
        }
        super.onBindViewHolder(h, position, payloads)
    }

    override fun getItemCount(): Int = current.size
}

private class StepVH(
    itemView: View,
    private val onPickVideo: (Int) -> Unit,
    private val onMoveUp: (Int) -> Unit,
    private val onMoveDown: (Int) -> Unit,
    private val onRemove: (Int) -> Unit,
    private val getItem: (Int) -> StepForm?
) : RecyclerView.ViewHolder(itemView) {

    private val tvHeader: TextView = itemView.findViewById(R.id.tvStepHeader)
    private val btnUp: MaterialButton = itemView.findViewById(R.id.btnUp)
    private val btnDown: MaterialButton = itemView.findViewById(R.id.btnDown)
    private val btnRemove: MaterialButton = itemView.findViewById(R.id.btnRemove)

    private val etTitle: TextInputEditText = itemView.findViewById(R.id.etStepTitle)
    private val etDuration: TextInputEditText = itemView.findViewById(R.id.etDuration)
    private val etBody: TextInputEditText = itemView.findViewById(R.id.etBody)
    private val etRationale: TextInputEditText = itemView.findViewById(R.id.etRationale)
    private val etCaution: TextInputEditText = itemView.findViewById(R.id.etCaution)
    private val etVideoUrl: TextInputEditText = itemView.findViewById(R.id.etStepVideoUrl)
    private val btnPick: MaterialButton = itemView.findViewById(R.id.btnPickStepVideo)

    private val watchers = mutableListOf<TextWatcher>()

    fun bind(model: StepForm) {
        tvHeader.text = "Step ${model.stepNo}"

        watchers.forEach { w ->
            etTitle.removeTextChangedListener(w)
            etDuration.removeTextChangedListener(w)
            etBody.removeTextChangedListener(w)
            etRationale.removeTextChangedListener(w)
            etCaution.removeTextChangedListener(w)
            etVideoUrl.removeTextChangedListener(w)
        }
        watchers.clear()

        etTitle.setText(model.title)
        etDuration.setText(if (model.durationSec > 0) model.durationSec.toString() else "")
        etBody.setText(model.body)
        etRationale.setText(model.rationale)
        etCaution.setText(model.caution)
        etVideoUrl.setText(model.videoUrl)

        fun TextInputEditText.watch(apply: (Editable?) -> Unit) {
            val w = object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { apply(s) }
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            }
            addTextChangedListener(w)
            watchers.add(w)
        }

        etTitle.watch { model.title = it?.toString().orEmpty() }
        etDuration.watch { model.durationSec = it?.toString()?.toIntOrNull() ?: 0 }
        etBody.watch { model.body = it?.toString().orEmpty() }
        etRationale.watch { model.rationale = it?.toString().orEmpty() }
        etCaution.watch { model.caution = it?.toString().orEmpty() }
        etVideoUrl.watch { model.videoUrl = it?.toString().orEmpty() }

        btnPick.setOnClickListener {
            val pos = bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION) onPickVideo(pos)
        }
        btnUp.setOnClickListener {
            val pos = bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION) onMoveUp(pos)
        }
        btnDown.setOnClickListener {
            val pos = bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION) onMoveDown(pos)
        }
        btnRemove.setOnClickListener {
            val pos = bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION) onRemove(pos)
        }

        showPickedVideo(model.pickedVideo)
    }

    fun showPickedVideo(uri: Uri?) {
        btnPick.text = if (uri != null) "Picked: ${uri.lastPathSegment}" else "Upload Step Video (optional)"
    }
}

/* -------- simple multipart request for uploading the video file -------- */

private class SimpleMultipartRequest(
    url: String,
    private val fileField: String,
    private val filename: String,
    private val data: ByteArray,
    private val listener: Response.Listener<String>,
    errorListener: Response.ErrorListener
) : Request<String>(Method.POST, url, errorListener) {

    private val boundary = "----NurSyncBoundary${System.currentTimeMillis()}"

    override fun getBodyContentType(): String =
        "multipart/form-data; boundary=$boundary"

    override fun getBody(): ByteArray {
        val bos = ByteArrayOutputStream()
        val lineEnd = "\r\n"
        val twoHyphens = "--"

        // file part
        bos.write((twoHyphens + boundary + lineEnd).toByteArray())
        bos.write("Content-Disposition: form-data; name=\"$fileField\"; filename=\"$filename\"$lineEnd"
            .toByteArray())
        bos.write("Content-Type: video/mp4$lineEnd$lineEnd".toByteArray())
        bos.write(data)
        bos.write(lineEnd.toByteArray())

        // end boundary
        bos.write((twoHyphens + boundary + twoHyphens + lineEnd).toByteArray())

        return bos.toByteArray()
    }

    override fun parseNetworkResponse(response: NetworkResponse): Response<String> {
        val parsed = String(response.data, Charsets.UTF_8)
        return Response.success(parsed, HttpHeaderParser.parseCacheHeaders(response))
    }

    override fun deliverResponse(response: String) {
        listener.onResponse(response)
    }
}
