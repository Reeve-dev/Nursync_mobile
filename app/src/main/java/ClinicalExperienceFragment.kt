package com.example.nursync

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.android.volley.Request
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import com.example.nursync.ui.fragments.ClinicalExperienceEditFragment
import com.google.android.material.button.MaterialButton
import com.google.gson.Gson
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.ObjectOutputStream
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

// ==================== AUTH HELPER FUNCTIONS ====================
private const val AUTH_PREF_NAME = "MyAppPref"
private const val AUTH_KEY_IS_LOGGED_IN = "isLoggedIn"
private const val AUTH_KEY_USER_ID = "userId"
private const val AUTH_KEY_AUTH_TOKEN = "authToken"

private fun getSharedPreferences(context: Context): SharedPreferences {
    return context.getSharedPreferences(AUTH_PREF_NAME, Context.MODE_PRIVATE)
}

private fun isUserLoggedIn(context: Context): Boolean {
    val prefs = getSharedPreferences(context)
    return prefs.getBoolean(AUTH_KEY_IS_LOGGED_IN, false)
}

private fun getCurrentFacultyId(context: Context): Int {
    val prefs = getSharedPreferences(context)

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
            default
        }
    }

    val userId = safeGetInt(AUTH_KEY_USER_ID, -1)
    if (userId > 0) {
        Log.d("CLINICAL_EXPERIENCE", "✓ Using DATABASE ID: $userId")
        return userId
    }

    val user_id = safeGetInt("user_id", -1)
    if (user_id > 0) {
        Log.d("CLINICAL_EXPERIENCE", "✓ Using user_id: $user_id")
        return user_id
    }

    val keyUserId = safeGetInt("KEY_USER_ID", -1)
    if (keyUserId > 0) {
        Log.d("CLINICAL_EXPERIENCE", "✓ Using KEY_USER_ID: $keyUserId")
        return keyUserId
    }

    Log.e("CLINICAL_EXPERIENCE", "✗ No valid faculty ID found")
    return -1
}

private fun getAuthToken(context: Context): String? {
    val prefs = getSharedPreferences(context)
    return prefs.getString(AUTH_KEY_AUTH_TOKEN, null)
}

// ==================== MODEL CLASSES ====================
data class Attachment(
    val id: String,
    val file_type: String,
    val storage_path: String,
    val caption: String,
    val is_primary: String,
    val url: String
) : java.io.Serializable

data class ClinicalExperienceModel(
    val id: Int,
    val title: String,
    val summary: String,
    val ward: String,
    val status: String,
    val story: String,
    val keyTakeaways: String,
    val storyType: String,
    val updatedAtIso: String,
    val country: String,
    val createdAt: String,
    val updatedAt: String,
    val attachments: List<Attachment> = emptyList()
) : java.io.Serializable

// ==================== ATTACHMENT DETECTOR ====================
object AttachmentsDetector {
    private const val TAG = "AttachmentsDetector"
    private val imageExtensions = listOf(".jpg", ".jpeg", ".png", ".gif", ".bmp", ".webp", ".svg", ".heic", ".heif")
    private val videoExtensions = listOf(".mp4", ".avi", ".mov", ".wmv", ".flv", ".mkv", ".webm", ".m4v", ".3gp")
    private val audioExtensions = listOf(".mp3", ".wav", ".aac", ".flac", ".ogg", ".m4a", ".wma")
    private val documentExtensions = listOf(".pdf", ".doc", ".docx", ".txt", ".rtf", ".xls", ".xlsx", ".ppt", ".pptx")

    data class AttachmentInfo(
        val hasImages: Boolean = false,
        val hasVideos: Boolean = false,
        val hasAudio: Boolean = false,
        val hasDocuments: Boolean = false,
        val totalAttachments: Int = 0,
        val imageCount: Int = 0,
        val videoCount: Int = 0,
        val audioCount: Int = 0,
        val documentCount: Int = 0,
        val attachmentTypes: String = ""
    )

    fun detectAttachments(attachments: List<Attachment>): AttachmentInfo {
        if (attachments.isEmpty()) return AttachmentInfo()

        var imageCount = 0
        var videoCount = 0
        var audioCount = 0
        var documentCount = 0

        attachments.forEach { attachment ->
            val url = attachment.url.lowercase()
            val type = attachment.file_type.lowercase()
            val storagePath = attachment.storage_path.lowercase()

            when {
                isImage(url, storagePath, type) -> imageCount++
                isVideo(url, storagePath, type) -> videoCount++
                isAudio(url, storagePath, type) -> audioCount++
                isDocument(url, storagePath, type) -> documentCount++
            }
        }

        val total = imageCount + videoCount + audioCount + documentCount
        val types = mutableListOf<String>()
        if (imageCount > 0) types.add("📷 $imageCount")
        if (videoCount > 0) types.add("🎥 $videoCount")
        if (audioCount > 0) types.add("🎵 $audioCount")
        if (documentCount > 0) types.add("📄 $documentCount")

        return AttachmentInfo(
            hasImages = imageCount > 0,
            hasVideos = videoCount > 0,
            hasAudio = audioCount > 0,
            hasDocuments = documentCount > 0,
            totalAttachments = total,
            imageCount = imageCount,
            videoCount = videoCount,
            audioCount = audioCount,
            documentCount = documentCount,
            attachmentTypes = if (types.isNotEmpty()) types.joinToString(" | ") else ""
        )
    }

    private fun isImage(url: String, path: String, type: String): Boolean {
        if (type.contains("image", ignoreCase = true)) return true
        if (url.isNotBlank() && imageExtensions.any { url.endsWith(it, ignoreCase = true) }) return true
        if (path.isNotBlank() && imageExtensions.any { path.endsWith(it, ignoreCase = true) }) return true
        return false
    }

    private fun isVideo(url: String, path: String, type: String): Boolean {
        if (type.contains("video", ignoreCase = true)) return true
        if (url.isNotBlank() && videoExtensions.any { url.endsWith(it, ignoreCase = true) }) return true
        if (path.isNotBlank() && videoExtensions.any { path.endsWith(it, ignoreCase = true) }) return true
        return false
    }

    private fun isAudio(url: String, path: String, type: String): Boolean {
        if (type.contains("audio", ignoreCase = true)) return true
        if (url.isNotBlank() && audioExtensions.any { url.endsWith(it, ignoreCase = true) }) return true
        if (path.isNotBlank() && audioExtensions.any { path.endsWith(it, ignoreCase = true) }) return true
        return false
    }

    private fun isDocument(url: String, path: String, type: String): Boolean {
        if (type.contains("pdf", ignoreCase = true) ||
            type.contains("document", ignoreCase = true) ||
            type.contains("text", ignoreCase = true)
        ) return true
        if (url.isNotBlank() && documentExtensions.any { url.endsWith(it, ignoreCase = true) }) return true
        if (path.isNotBlank() && documentExtensions.any { path.endsWith(it, ignoreCase = true) }) return true
        return false
    }
}

// ==================== HELPER FUNCTION ====================
fun Any.toLogString(): String {
    return when (this) {
        is List<*> -> {
            "List[size=${this.size}, elements=${this.take(3).joinToString()}" +
                    if (this.size > 3) " ...]" else "]"
        }
        is Bundle -> {
            "Bundle[keys=${this.keySet().joinToString()}]"
        }
        else -> this.toString()
    }
}

// ==================== CLINICAL EXPERIENCE FRAGMENT ====================
class ClinicalExperienceFragment : Fragment() {
    private lateinit var tvClinicalTitle: TextView
    private lateinit var tvClinicalSubtitle: TextView
    private lateinit var btnNewStory: MaterialButton
    private lateinit var etSearch: EditText
    private lateinit var tvWard: TextView
    private lateinit var tvStatus: TextView
    private lateinit var rvClinicalStories: RecyclerView

    private lateinit var adapter: ClinicalExperienceAdapter
    private val clinicalList = mutableListOf<ClinicalExperienceModel>()
    private val isoFormatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).apply {
        timeZone = TimeZone.getTimeZone("Asia/Manila")
    }

    // Current user ID for filtering
    private var currentUserId: Int = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Check authentication like CompetencyRequirementsFragment
        if (!isUserLoggedIn(requireContext())) {
            Toast.makeText(
                requireContext(),
                "Session expired. Please log in again.",
                Toast.LENGTH_LONG
            ).show()
            requireActivity().finish()
            return
        }

        currentUserId = getCurrentFacultyId(requireContext())
        if (currentUserId == -1) {
            Toast.makeText(
                requireContext(),
                "Unable to verify user identity. Please log in again.",
                Toast.LENGTH_LONG
            ).show()
            requireActivity().finish()
            return
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_clinical_experience, container, false)

        tvClinicalTitle = view.findViewById(R.id.tvClinicalTitle)
        tvClinicalSubtitle = view.findViewById(R.id.tvClinicalSubtitle)
        btnNewStory = view.findViewById(R.id.btnNewStory)
        etSearch = view.findViewById(R.id.etSearch)
        tvWard = view.findViewById(R.id.tvWard)
        tvStatus = view.findViewById(R.id.tvStatus)
        rvClinicalStories = view.findViewById(R.id.rvClinicalStories)

        // ✅ BUTTON ALWAYS VISIBLE - just like CompetencyRequirementsFragment
        btnNewStory.visibility = View.VISIBLE

        rvClinicalStories.layoutManager = LinearLayoutManager(requireContext())

        adapter = ClinicalExperienceAdapter(clinicalList, isoFormatter, parentFragmentManager)

        rvClinicalStories.adapter = adapter

        fetchClinicalExperiences()

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filterClinicalList(s.toString())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        btnNewStory.setOnClickListener {
            openNewClinicalExperienceForm()
        }

        tvWard.setOnClickListener {
            showWardFilterDialog()
        }

        tvStatus.setOnClickListener {
            showStatusFilterDialog()
        }

        return view
    }

    private fun openNewClinicalExperienceForm() {
        // Just like CompetencyRequirementsFragment - always allow opening form
        // Backend will validate and assign created_by_faculty_id
        val fragment = ClinicalExperienceNewFragment.newInstance()
        parentFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .addToBackStack("new_clinical_experience")
            .commit()
    }

    private fun fetchClinicalExperiences() {
        // Build URL EXACTLY like CompetencyRequirementsFragment
        val baseUrl = "https://nursync.online/api/v1/ClinicalExperience/CI_clinical_experience.php"
        val url = "$baseUrl?action=list&faculty_id=$currentUserId"

        Log.d("CLINICAL_EXPERIENCE", "DEBUG: Calling URL: $url")
        Log.d("CLINICAL_EXPERIENCE", "DEBUG: Using faculty_id: $currentUserId")

        val authToken = getAuthToken(requireContext())

        val queue = Volley.newRequestQueue(requireContext())
        val request = object : JsonObjectRequest(
            Request.Method.GET,
            url,
            null,
            { response ->
                try {
                    Log.d("CLINICAL_EXPERIENCE", "DEBUG: Response received")

                    if (response.getBoolean("success")) {
                        val dataArray = response.getJSONArray("data")
                        clinicalList.clear()

                        for (i in 0 until dataArray.length()) {
                            val item: JSONObject = dataArray.getJSONObject(i)
                            val attachmentsArray = item.optJSONArray("attachments")

                            // Parse attachments
                            val attachmentsList = mutableListOf<Attachment>()
                            if (attachmentsArray != null) {
                                for (j in 0 until attachmentsArray.length()) {
                                    val attachmentObj = attachmentsArray.getJSONObject(j)
                                    attachmentsList.add(
                                        Attachment(
                                            id = attachmentObj.optString("id", ""),
                                            file_type = attachmentObj.optString("file_type", ""),
                                            storage_path = attachmentObj.optString("storage_path", ""),
                                            caption = attachmentObj.optString("caption", ""),
                                            is_primary = attachmentObj.optString("is_primary", "0"),
                                            url = attachmentObj.optString("url", "")
                                        )
                                    )
                                }
                            }

                            clinicalList.add(
                                ClinicalExperienceModel(
                                    id = item.getInt("id"),
                                    title = item.getString("title"),
                                    summary = item.getString("summary"),
                                    story = item.getString("story"),
                                    ward = item.getString("ward"),
                                    status = item.getString("status"),
                                    keyTakeaways = item.getString("key_takeaways"),
                                    storyType = item.getString("story_type"),
                                    updatedAtIso = item.getString("updated_at_iso"),
                                    country = item.getString("country"),
                                    createdAt = item.getString("created_at"),
                                    updatedAt = item.getString("updated_at"),
                                    attachments = attachmentsList
                                )
                            )
                        }

                        adapter.updateList(clinicalList)
                        updateEmptyState(clinicalList.isEmpty())

                    } else {
                        val error = response.optString("error", "Unknown error")
                        Log.e("CLINICAL_EXPERIENCE", "API Error: $error")
                        Toast.makeText(requireContext(), "Error: $error", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    Log.e("CLINICAL_EXPERIENCE", "Error parsing response", e)
                    Toast.makeText(requireContext(), "Error parsing data", Toast.LENGTH_SHORT).show()
                }
            },
            { error ->
                Log.e("CLINICAL_EXPERIENCE", "Network error", error)

                // Handle auth errors like CompetencyRequirementsFragment
                if (error.networkResponse?.statusCode == 401) {
                    Toast.makeText(
                        requireContext(),
                        "Session expired. Please log in again.",
                        Toast.LENGTH_LONG
                    ).show()
                    requireActivity().finish()
                } else {
                    Toast.makeText(requireContext(), "Network error. Please try again.", Toast.LENGTH_SHORT).show()
                }
                updateEmptyState(true)
            }
        ) {
            override fun getHeaders(): MutableMap<String, String> {
                val headers = HashMap<String, String>()
                headers["Content-Type"] = "application/json"
                headers["Accept"] = "application/json"
                authToken?.let {
                    headers["Authorization"] = "Bearer $it"
                }
                return headers
            }
        }

        queue.add(request)
    }

    private fun filterClinicalList(query: String) {
        Log.d("CLINICAL_EXPERIENCE", "DEBUG: filterClinicalList called with query: '$query'")

        if (query.isEmpty()) {
            Log.d("CLINICAL_EXPERIENCE", "DEBUG: Query empty, showing all ${clinicalList.size} items")
            adapter.updateList(clinicalList)
            return
        }

        val filtered = clinicalList.filter {
            it.title.contains(query, ignoreCase = true) ||
                    it.ward.contains(query, ignoreCase = true) ||
                    it.keyTakeaways.contains(query, ignoreCase = true) ||
                    it.summary.contains(query, ignoreCase = true)
        }

        Log.d("CLINICAL_EXPERIENCE", "DEBUG: Filtered to ${filtered.size} items")
        adapter.updateList(filtered)
    }

    private fun showWardFilterDialog() {
        val wards = listOf("All wards", "ER", "ICU", "Pediatrics", "Surgery", "Cardiology", "Oncology")
        val builder = android.app.AlertDialog.Builder(requireContext())
        builder.setTitle("Select Ward")
        builder.setItems(wards.toTypedArray()) { dialog, which ->
            tvWard.text = wards[which]
            filterByWard(wards[which])
            dialog.dismiss()
        }
        builder.show()
    }

    private fun showStatusFilterDialog() {
        val statuses = listOf("All status", "Draft", "Published", "Archived")
        val builder = android.app.AlertDialog.Builder(requireContext())
        builder.setTitle("Select Status")
        builder.setItems(statuses.toTypedArray()) { dialog, which ->
            tvStatus.text = statuses[which]
            filterByStatus(statuses[which])
            dialog.dismiss()
        }
        builder.show()
    }

    private fun filterByWard(ward: String) {
        Log.d("CLINICAL_EXPERIENCE", "DEBUG: filterByWard called with: '$ward'")

        if (ward == "All wards") {
            Log.d("CLINICAL_EXPERIENCE", "DEBUG: Showing all wards")
            adapter.updateList(clinicalList)
            return
        }

        val filtered = clinicalList.filter { it.ward.equals(ward, ignoreCase = true) }
        Log.d("CLINICAL_EXPERIENCE", "DEBUG: Filtered to ${filtered.size} items for ward: $ward")
        adapter.updateList(filtered)
    }

    private fun filterByStatus(status: String) {
        Log.d("CLINICAL_EXPERIENCE", "DEBUG: filterByStatus called with: '$status'")

        if (status == "All status") {
            Log.d("CLINICAL_EXPERIENCE", "DEBUG: Showing all statuses")
            adapter.updateList(clinicalList)
            return
        }

        val filtered = clinicalList.filter { it.status.equals(status, ignoreCase = true) }
        Log.d("CLINICAL_EXPERIENCE", "DEBUG: Filtered to ${filtered.size} items for status: $status")
        adapter.updateList(filtered)
    }

    private fun updateEmptyState(isEmpty: Boolean) {
        if (isEmpty) {
            Toast.makeText(requireContext(), "No clinical experiences found", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        fetchClinicalExperiences()
    }
}

// ==================== TIME UTILS ====================
object ClinicalTimeUtils {
    private val asiaManilaTimeZone = TimeZone.getTimeZone("Asia/Manila")

    fun getTimeAgo(isoDate: String): String {
        return try {
            val formats = arrayOf(
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()),
                SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault()),
                SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS", Locale.getDefault()),
                SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            )

            var pastDate: Date? = null
            for (format in formats) {
                format.timeZone = asiaManilaTimeZone
                try {
                    pastDate = format.parse(isoDate)
                    if (pastDate != null) break
                } catch (e: Exception) {
                    continue
                }
            }

            if (pastDate == null) return "Recently"

            val now = Calendar.getInstance(asiaManilaTimeZone).time
            val diff = abs(now.time - pastDate.time)

            val seconds = diff / 1000
            val minutes = seconds / 60
            val hours = minutes / 60
            val days = hours / 24
            val weeks = days / 7
            val months = days / 30
            val years = days / 365

            when {
                seconds < 60 -> "just now"
                minutes < 60 -> "$minutes ${if (minutes == 1L) "minute" else "minutes"} ago"
                hours < 24 -> "$hours ${if (hours == 1L) "hour" else "hours"} ago"
                days < 7 -> "$days ${if (days == 1L) "day" else "days"} ago"
                weeks < 4 -> "$weeks ${if (weeks == 1L) "week" else "weeks"} ago"
                months < 12 -> "$months ${if (months == 1L) "month" else "months"} ago"
                else -> "$years ${if (years == 1L) "year" else "years"} ago"
            }
        } catch (e: Exception) {
            "Recently"
        }
    }

    fun formatReadableDate(isoDate: String): String {
        return try {
            val formats = arrayOf(
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()),
                SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault()),
                SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS", Locale.getDefault()),
                SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            )

            var date: Date? = null
            for (format in formats) {
                format.timeZone = asiaManilaTimeZone
                try {
                    date = format.parse(isoDate)
                    if (date != null) break
                } catch (e: Exception) {
                    continue
                }
            }

            if (date == null) return "Unknown date"

            val outputFormat = SimpleDateFormat("MMM dd, yyyy 'at' hh:mm a", Locale.getDefault())
            outputFormat.timeZone = asiaManilaTimeZone
            outputFormat.format(date)
        } catch (e: Exception) {
            "Unknown date"
        }
    }
}

// ==================== ADAPTER ====================
class ClinicalExperienceAdapter(
    private var items: List<ClinicalExperienceModel>,
    private val dateFormatter: SimpleDateFormat,
    private val fragmentManager: androidx.fragment.app.FragmentManager  // Add this parameter
) : RecyclerView.Adapter<ClinicalExperienceAdapter.VH>() {


    inner class VH(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val tvTitle: TextView = itemView.findViewById(R.id.tvTitle)
        val tvSummary: TextView = itemView.findViewById(R.id.tvSummary)
        val tvWard: TextView = itemView.findViewById(R.id.tvCountry)
        val tvStatus: TextView = itemView.findViewById(R.id.tvStatus)
        val tvKeyLessons: TextView = itemView.findViewById(R.id.tvKeyLessons)
        val tvStoryType: TextView = itemView.findViewById(R.id.tvStoryType)
        val tvUpdated: TextView = itemView.findViewById(R.id.tvUpdated)
        val tvMedia: TextView = itemView.findViewById(R.id.tvmedia)
        val tvMedias: TextView = itemView.findViewById(R.id.tvmedias)
        val btnEdit: Button = itemView.findViewById(R.id.btnEdit)
        val btnView: Button = itemView.findViewById(R.id.btnView)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_clinical_experience, parent, false)
        return VH(view)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.tvTitle.text = item.title
        holder.tvSummary.text = item.summary
        holder.tvWard.text = item.ward

        val timeAgo = ClinicalTimeUtils.getTimeAgo(item.updatedAtIso)
        holder.tvUpdated.text = "Updated $timeAgo"

        holder.tvStatus.text = item.status
        holder.tvKeyLessons.text = "Key lessons: ${item.keyTakeaways}"
        holder.tvStoryType.text = item.storyType

        when (item.status.lowercase()) {
            "published" -> {
                holder.tvStatus.setBackgroundResource(R.drawable.bg_icon_green)
                holder.tvStatus.setTextColor(android.graphics.Color.BLACK)
            }
            "draft" -> {
                holder.tvStatus.setBackgroundResource(R.drawable.bg_icon_soft)
                holder.tvStatus.setTextColor(android.graphics.Color.BLACK)
            }
            "archived" -> {
                holder.tvStatus.setBackgroundResource(R.drawable.bg_icon_soft)
                holder.tvStatus.setTextColor(android.graphics.Color.BLACK)
            }
        }

        // DETECT AND DISPLAY ATTACHMENTS
        val attachmentInfo = AttachmentsDetector.detectAttachments(item.attachments)
        Log.d("ClinicalExperience", "DEBUG: Item ${item.id} has ${attachmentInfo.totalAttachments} attachments")

        if (attachmentInfo.totalAttachments > 0) {
            holder.tvMedia.visibility = View.VISIBLE
            holder.tvMedias.visibility = View.VISIBLE

            when {
                attachmentInfo.hasImages && !attachmentInfo.hasVideos && !attachmentInfo.hasAudio && !attachmentInfo.hasDocuments -> {
                    holder.tvMedia.text = "📷 ${attachmentInfo.imageCount} photo${if (attachmentInfo.imageCount > 1) "s" else ""}"
                }
                attachmentInfo.hasVideos && !attachmentInfo.hasImages && !attachmentInfo.hasAudio && !attachmentInfo.hasDocuments -> {
                    holder.tvMedia.text = "🎥 ${attachmentInfo.videoCount} video${if (attachmentInfo.videoCount > 1) "s" else ""}"
                }
                attachmentInfo.hasAudio && !attachmentInfo.hasImages && !attachmentInfo.hasVideos && !attachmentInfo.hasDocuments -> {
                    holder.tvMedia.text = "🎵 ${attachmentInfo.audioCount} audio${if (attachmentInfo.audioCount > 1) "s" else ""}"
                }
                attachmentInfo.hasDocuments && !attachmentInfo.hasImages && !attachmentInfo.hasVideos && !attachmentInfo.hasAudio -> {
                    holder.tvMedia.text = "📄 ${attachmentInfo.documentCount} doc${if (attachmentInfo.documentCount > 1) "s" else ""}"
                }
                else -> {
                    holder.tvMedia.text = "${attachmentInfo.totalAttachments} attachment${if (attachmentInfo.totalAttachments > 1) "s" else ""}"
                }
            }

            if (attachmentInfo.attachmentTypes.isNotEmpty()) {
                holder.tvMedias.text = attachmentInfo.attachmentTypes
                holder.tvMedias.visibility = View.VISIBLE
            } else {
                holder.tvMedias.visibility = View.GONE
            }

        } else {
            holder.tvMedia.visibility = View.GONE
            holder.tvMedias.visibility = View.GONE
        }

        // ✅ EDIT BUTTON ALWAYS VISIBLE - backend will validate ownership
        holder.btnEdit.visibility = View.VISIBLE
        holder.btnEdit.setOnClickListener {
            val fragment = ClinicalExperienceEditFragment.newInstance(item.id)
            // Use the fragmentManager passed from the fragment
            fragmentManager.beginTransaction()
                .replace(R.id.fragment_container, fragment)
                .addToBackStack("clinical_edit")
                .commit()
        }

        // View button - pass attachments as JSON string
        holder.btnView.setOnClickListener {
            Log.d("ClinicalDebug", "===== DEBUGGING ATTACHMENTS =====")
            Log.d("ClinicalDebug", "Item ID: ${item.id}, Title: ${item.title}")
            Log.d("ClinicalDebug", "Attachments count: ${item.attachments.size}")

            // Debug each attachment
            item.attachments.forEachIndexed { index, attachment ->
                Log.d("ClinicalDebug", "Attachment $index:")
                Log.d("ClinicalDebug", "  ID: ${attachment.id}")
                Log.d("ClinicalDebug", "  Type: ${attachment.file_type}")
                Log.d("ClinicalDebug", "  URL: ${attachment.url}")
                Log.d("ClinicalDebug", "  URL contains \\/? ${attachment.url.contains("\\/")}")
                Log.d("ClinicalDebug", "  Is Serializable? ${attachment is java.io.Serializable}")
            }

            // Try to serialize manually to see if it works
            try {
                val byteStream = ByteArrayOutputStream()
                val out = ObjectOutputStream(byteStream)
                out.writeObject(ArrayList(item.attachments))
                out.close()
                Log.d("ClinicalDebug", "Serialization SUCCESS! Size: ${byteStream.size()} bytes")
            } catch (e: Exception) {
                Log.e("ClinicalDebug", "Serialization FAILED: ${e.message}", e)
            }

            // METHOD 1: Use JSON (recommended and safe)
            val gson = Gson()
            val attachmentsJson = gson.toJson(item.attachments)
            Log.d("ClinicalDebug", "JSON method - attachmentsJson length: ${attachmentsJson.length}")
            Log.d("ClinicalDebug", "JSON preview: ${attachmentsJson.take(100)}...")

            // METHOD 2: Try passing as individual strings (alternative)
            val attachmentUrls = item.attachments.joinToString("|||") { it.url }
            val attachmentTypes = item.attachments.joinToString("|||") { it.file_type }
            val attachmentIds = item.attachments.joinToString("|||") { it.id }

            val bundle = Bundle().apply {
                putInt("clinical_id", item.id)
                putString("title", item.title)
                putString("summary", item.summary)
                putString("ward", item.ward)
                putString("story", item.story)
                putString("status", item.status)
                putString("key_takeaways", item.keyTakeaways)
                putString("updated_at_iso", item.updatedAtIso)

                // Use JSON method (safest)
                putString("attachments_json", attachmentsJson)
                Log.d("ClinicalDebug", "Using JSON method for attachments")

                // Also pass as individual strings for backup
                putString("attachment_urls", attachmentUrls)
                putString("attachment_types", attachmentTypes)
                putString("attachment_ids", attachmentIds)

                // Try Serializable only if really needed
                try {
                    val serializableList = ArrayList<Attachment>()
                    serializableList.addAll(item.attachments)
                    putSerializable("attachments_list_serializable", serializableList)
                    Log.d("ClinicalDebug", "Added Serializable backup")
                } catch (e: Exception) {
                    Log.e("ClinicalDebug", "Failed to add Serializable: ${e.message}")
                }
            }

            Log.d("ClinicalDebug", "Bundle created. Keys: ${bundle.keySet().joinToString()}")

            val fragment = com.example.nursync.ClinicalExperienceDetailFragment().apply {
                arguments = bundle
            }

            // Use the fragmentManager passed from the fragment
            fragmentManager.beginTransaction()
                .replace(R.id.fragment_container, fragment)
                .addToBackStack("clinical_detail")
                .commit()
        }

        holder.itemView.setOnClickListener {
            Toast.makeText(holder.itemView.context, "Selected: ${item.title}", Toast.LENGTH_SHORT).show()
        }
    }

    override fun getItemCount(): Int = items.size

    fun updateList(newItems: List<ClinicalExperienceModel>) {
        Log.d("ClinicalExperienceAdapter", "DEBUG: updateList called with ${newItems.size} items")
        for (item in newItems) {
            Log.d("ClinicalExperienceAdapter", "  Item ID: ${item.id}, Title: ${item.title}")
        }

        items = newItems
        notifyDataSetChanged()

        Log.d("ClinicalExperienceAdapter", "DEBUG: items size after update = ${items.size}")
    }
}