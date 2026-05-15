package com.example.nursync

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.bumptech.glide.Glide
import com.example.nursync.ui.fragments.ClinicalExperienceEditFragment
import com.example.nursync.utils.TimeUtils
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.gson.Gson

// ==================== AUTH HELPER FUNCTIONS ====================
// These are the same functions from ClinicalExperienceFragment
// (You can extract these to a shared file later if needed)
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
        Log.d("CLINICAL_DETAIL", "✓ Using DATABASE ID: $userId")
        return userId
    }

    val user_id = safeGetInt("user_id", -1)
    if (user_id > 0) {
        Log.d("CLINICAL_DETAIL", "✓ Using user_id: $user_id")
        return user_id
    }

    val keyUserId = safeGetInt("KEY_USER_ID", -1)
    if (keyUserId > 0) {
        Log.d("CLINICAL_DETAIL", "✓ Using KEY_USER_ID: $keyUserId")
        return keyUserId
    }

    Log.e("CLINICAL_DETAIL", "✗ No valid faculty ID found")
    return -1
}

private fun getAuthToken(context: Context): String? {
    val prefs = getSharedPreferences(context)
    return prefs.getString(AUTH_KEY_AUTH_TOKEN, null)
}

class ClinicalExperienceDetailFragment : Fragment() {

    // Existing views
    private lateinit var tvDetailTitle: TextView
    private lateinit var tvDetailWard: TextView
    private lateinit var tvDetailAuthor: TextView
    private lateinit var tvDetailUpdated: TextView
    private lateinit var tvDetailStatus: TextView
    private lateinit var tvDetailSummary: TextView
    private lateinit var tvDetailFullStory: TextView
    private lateinit var tvDetailKeyTakeaways: TextView
    private lateinit var btnEditDetail: MaterialButton

    // Accordion views
    private lateinit var summaryHeader: View
    private lateinit var summaryContent: View
    private lateinit var ivSummaryArrow: ImageView
    private lateinit var fullStoryHeader: View
    private lateinit var fullStoryContent: View
    private lateinit var ivFullStoryArrow: ImageView
    private lateinit var keyTakeawaysHeader: View
    private lateinit var keyTakeawaysContent: View
    private lateinit var ivKeyTakeawaysArrow: ImageView

    // Media viewer views
    private lateinit var cardMediaSection: MaterialCardView
    private lateinit var tvMediaCount: TextView
    private lateinit var mediaContainer: FrameLayout
    private lateinit var ivMainMedia: ImageView
    private lateinit var ivVideoPlay: ImageView
    private lateinit var tvMediaCaption: TextView
    private lateinit var thumbnailsContainer: ViewGroup
    private lateinit var tvMediaPosition: TextView
    private lateinit var btnPrevMedia: ImageView
    private lateinit var btnNextMedia: ImageView

    // Media data
    private var attachments: List<ClinicalAttachment> = emptyList()
    private var currentMediaIndex = 0

    // Add these for authentication
    private var currentUserId: Int = -1

    companion object {
        private const val TAG = "ClinicalExperienceDetail"
        private const val BASE_URL = "https://nursync.online"
        private const val UPLOADS_PATH = "/api/uploads/clinical_experiences/"
        private const val API_PATH = "/api/v1/ClinicalExperience/CI_clinical_experience.php"

        fun newInstance(
            clinicalId: Int,
            title: String,
            ward: String,
            summary: String,
            story: String,
            keyTakeaways: String,
            status: String,
            updatedAtIso: String,
            attachmentsJson: String
        ): ClinicalExperienceDetailFragment {
            return ClinicalExperienceDetailFragment().apply {
                arguments = Bundle().apply {
                    putInt("clinical_id", clinicalId)
                    putString("title", title)
                    putString("ward", ward)
                    putString("summary", summary)
                    putString("story", story)
                    putString("key_takeaways", keyTakeaways)
                    putString("status", status)
                    putString("updated_at_iso", updatedAtIso)
                    putString("attachments", attachmentsJson)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // ✅ Add authentication check like other fragments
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
        val view = inflater.inflate(R.layout.fragment_clinical_experience_detail, container, false)
        initializeViews(view)

        val args = arguments
        if (args != null) {
            displayClinicalData(args)
        }

        setupClickListeners()
        setupAccordions()
        setupMediaViewer()

        return view
    }

    private fun initializeViews(view: View) {
        // Existing views
        tvDetailTitle = view.findViewById(R.id.tvDetailTitle)
        tvDetailWard = view.findViewById(R.id.tvDetailWard)
        tvDetailAuthor = view.findViewById(R.id.tvDetailAuthor)
        tvDetailUpdated = view.findViewById(R.id.tvDetailUpdated)
        tvDetailStatus = view.findViewById(R.id.tvDetailStatus)
        tvDetailSummary = view.findViewById(R.id.tvDetailSummary)
        tvDetailFullStory = view.findViewById(R.id.tvDetailFullStory)
        tvDetailKeyTakeaways = view.findViewById(R.id.tvDetailKeyTakeaways)
        btnEditDetail = view.findViewById(R.id.btnEditDetail)

        // Accordion views
        summaryHeader = view.findViewById(R.id.summaryHeader)
        summaryContent = view.findViewById(R.id.summaryContent)
        ivSummaryArrow = view.findViewById(R.id.ivSummaryArrow)
        fullStoryHeader = view.findViewById(R.id.fullStoryHeader)
        fullStoryContent = view.findViewById(R.id.fullStoryContent)
        ivFullStoryArrow = view.findViewById(R.id.ivFullStoryArrow)
        keyTakeawaysHeader = view.findViewById(R.id.keyTakeawaysHeader)
        keyTakeawaysContent = view.findViewById(R.id.keyTakeawaysContent)
        ivKeyTakeawaysArrow = view.findViewById(R.id.ivKeyTakeawaysArrow)

        // Media viewer views
        cardMediaSection = view.findViewById(R.id.cardMediaSection)
        tvMediaCount = view.findViewById(R.id.tvMediaCount)
        mediaContainer = view.findViewById(R.id.mediaContainer)
        ivMainMedia = view.findViewById(R.id.ivMainMedia)
        ivVideoPlay = view.findViewById(R.id.ivVideoPlay)
        tvMediaCaption = view.findViewById(R.id.tvMediaCaption)
        thumbnailsContainer = view.findViewById(R.id.thumbnailsContainer)
        tvMediaPosition = view.findViewById(R.id.tvMediaPosition)
        btnPrevMedia = view.findViewById(R.id.btnPrevMedia)
        btnNextMedia = view.findViewById(R.id.btnNextMedia)
    }

    private fun displayClinicalData(args: Bundle) {
        // Set basic data
        tvDetailTitle.text = args.getString("title", "")
        tvDetailWard.text = args.getString("ward", "")
        tvDetailSummary.text = args.getString("summary", "")

        // Set full story
        val fullStory = args.getString("story", "")
        tvDetailFullStory.text = if (fullStory.isNotEmpty()) fullStory else "No full story available."

        // Set key takeaways
        tvDetailKeyTakeaways.text = formatKeyTakeaways(args.getString("key_takeaways", ""))

        // Set author - using shared preferences like other fragments
        val sharedPreferences = requireContext().getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)
        tvDetailAuthor.text = sharedPreferences.getString("faculty_name", "Faculty Member")

        // Set status
        val status = args.getString("status", "draft")
        tvDetailStatus.text = status
        setStatusBackground(status)

        // Set updated time
        val updatedAtIso = args.getString("updated_at_iso", "")
        tvDetailUpdated.text = if (updatedAtIso.isNotEmpty()) "Updated ${TimeUtils.getTimeAgo(updatedAtIso)}" else "Recently"

        // Parse attachments
        val attachmentsJson = args.getString("attachments", "")
        Log.d(TAG, "Raw attachments JSON: $attachmentsJson")

        attachments = parseAttachments(attachmentsJson)

        // Debug log all attachments
        Log.d(TAG, "Parsed ${attachments.size} attachments")
        attachments.forEachIndexed { index, attachment ->
            Log.d(TAG, "Attachment $index: type=${attachment.fileType}, url=${attachment.url}")
        }

        // Show/hide media section
        cardMediaSection.visibility = if (attachments.isNotEmpty()) View.VISIBLE else View.GONE

        if (attachments.isNotEmpty()) {
            setupMediaViewerWithData()
        }

        // ✅ EDIT BUTTON ALWAYS VISIBLE - just like CompetencyRequirementsFragment
        // Backend will validate ownership when editing
        btnEditDetail.visibility = View.VISIBLE
    }

    // Update the parseAttachments function to handle all methods:
    private fun parseAttachments(attachmentsJson: String): List<ClinicalAttachment> {
        val attachmentsList = mutableListOf<ClinicalAttachment>()

        val args = arguments ?: return attachmentsList

        Log.d(TAG, "parseAttachments called")
        Log.d(TAG, "attachmentsJson length: ${attachmentsJson.length}")
        Log.d(TAG, "Bundle keys: ${args.keySet().joinToString()}")

        // METHOD 1: Try JSON from attachments_json
        val jsonFromBundle = args.getString("attachments_json", "")
        if (jsonFromBundle.isNotEmpty() && jsonFromBundle.startsWith("[")) {
            Log.d(TAG, "Parsing from JSON string")
            try {
                val gson = Gson()
                val type = object : com.google.gson.reflect.TypeToken<List<Attachment>>() {}.type
                val parsedAttachments = gson.fromJson<List<Attachment>>(jsonFromBundle, type)

                // Convert to ClinicalAttachment
                parsedAttachments?.forEach { attachment ->
                    attachmentsList.add(
                        ClinicalAttachment(
                            id = attachment.id.toIntOrNull() ?: 0,
                            fileType = attachment.file_type,
                            storagePath = attachment.storage_path,
                            url = attachment.url,
                            caption = attachment.caption,
                            isPrimary = attachment.is_primary == "1"
                        )
                    )
                }
                Log.d(TAG, "Parsed ${attachmentsList.size} attachments from JSON")
                return attachmentsList
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing JSON: ${e.message}", e)
            }
        }

        // METHOD 2: Try from individual strings
        val urls = args.getString("attachment_urls", "")
        val types = args.getString("attachment_types", "")
        val ids = args.getString("attachment_ids", "")

        if (urls.isNotEmpty() && types.isNotEmpty() && ids.isNotEmpty()) {
            Log.d(TAG, "Parsing from individual strings")
            val urlList = urls.split("|||")
            val typeList = types.split("|||")
            val idList = ids.split("|||")

            for (i in urlList.indices) {
                if (i < typeList.size && i < idList.size) {
                    attachmentsList.add(
                        ClinicalAttachment(
                            id = idList[i].toIntOrNull() ?: 0,
                            fileType = typeList[i],
                            storagePath = "", // We don't have this in strings method
                            url = urlList[i],
                            caption = "",
                            isPrimary = false
                        )
                    )
                }
            }
            Log.d(TAG, "Parsed ${attachmentsList.size} attachments from strings")
            return attachmentsList
        }

        // METHOD 3: Fall back to original parsing
        if (attachmentsJson.isNotEmpty() && attachmentsJson != "null" && attachmentsJson != "[]") {
            // Your original parsing code here...
        }

        return attachmentsList
    }

    private fun getVideoStreamUrl(storagePath: String): String {
        // Use the streaming endpoint for videos
        val encodedPath = java.net.URLEncoder.encode(storagePath, "UTF-8")
        return "$BASE_URL/api/v1/ClinicalExperience/CI_clinical_experience.php?action=stream_video&filename=$encodedPath"
    }

    private fun setupMediaViewerWithData() {
        tvMediaCount.text = "${attachments.size} media item${if (attachments.size > 1) "s" else ""}"
        loadThumbnails()
        if (attachments.isNotEmpty()) {
            showMedia(0)
        }
        updateMediaNavigation()
    }

    private fun loadThumbnails() {
        thumbnailsContainer.removeAllViews()

        for (i in attachments.indices) {
            val attachment = attachments[i]

            val thumbnailLayout = layoutInflater.inflate(R.layout.item_media_thumbnail, thumbnailsContainer, false)
            val ivThumbnail = thumbnailLayout.findViewById<ImageView>(R.id.ivThumbnail)
            val ivVideoIndicator = thumbnailLayout.findViewById<ImageView>(R.id.ivVideoIndicator)
            val selectedIndicator = thumbnailLayout.findViewById<View>(R.id.selectedIndicator)

            thumbnailLayout.setOnClickListener { showMedia(i) }

            if (attachment.fileType == "video") {
                // Use video thumbnail placeholder
                Glide.with(requireContext())
                    .load(R.drawable.ic_video_placeholder)
                    .centerCrop()
                    .into(ivThumbnail)
                ivVideoIndicator.visibility = View.VISIBLE
            } else {
                // Load image with Glide
                Glide.with(requireContext())
                    .load(attachment.url)
                    .placeholder(R.drawable.ic_image_placeholder)
                    .error(R.drawable.ic_image_placeholder)
                    .centerCrop()
                    .into(ivThumbnail)
                ivVideoIndicator.visibility = View.GONE
            }

            selectedIndicator.visibility = if (i == currentMediaIndex) View.VISIBLE else View.GONE
            thumbnailsContainer.addView(thumbnailLayout)
        }
    }

    private fun showMedia(index: Int) {
        if (index !in attachments.indices) return

        currentMediaIndex = index
        val attachment = attachments[index]

        Log.d(TAG, "Showing media at index $index: type=${attachment.fileType}, url=${attachment.url}")

        tvMediaPosition.text = "${index + 1} / ${attachments.size}"

        if (attachment.fileType == "video") {
            // Show video interface
            ivVideoPlay.visibility = View.VISIBLE
            ivVideoPlay.setOnClickListener { playVideo(attachment) }
            mediaContainer.setOnClickListener { playVideo(attachment) }

            // Set video thumbnail
            Glide.with(requireContext())
                .load(R.drawable.ic_video_placeholder)
                .centerCrop()
                .into(ivMainMedia)
        } else {
            // Show image interface - no click action needed
            ivVideoPlay.visibility = View.GONE
            mediaContainer.setOnClickListener(null)

            // Load image
            Glide.with(requireContext())
                .load(attachment.url)
                .placeholder(R.drawable.ic_image_placeholder)
                .error(R.drawable.ic_image_placeholder)
                .centerCrop()
                .into(ivMainMedia)
        }

        // Set caption
        if (attachment.caption.isNotEmpty()) {
            tvMediaCaption.text = attachment.caption
            tvMediaCaption.visibility = View.VISIBLE
        } else {
            tvMediaCaption.visibility = View.GONE
        }

        updateThumbnailSelection()
        updateMediaNavigation()
    }

    private fun playVideo(attachment: ClinicalAttachment) {
        Log.d(TAG, "Attempting to play video: ${attachment.url}")

        // Try playing with direct URL first
        playVideoWithIntent(attachment.url)
    }

    private fun playVideoWithIntent(videoUrl: String) {
        try {
            // Create URI
            val uri = Uri.parse(videoUrl)

            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "video/*")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            // Check if there's an app that can handle this
            val packageManager = requireContext().packageManager
            if (intent.resolveActivity(packageManager) != null) {
                // Show chooser with custom title
                val chooser = Intent.createChooser(intent, "Play video with...")
                startActivity(chooser)
            } else {
                // No video player found, try browser
                val browserIntent = Intent(Intent.ACTION_VIEW, uri)
                try {
                    startActivity(browserIntent)
                } catch (e: Exception) {
                    Toast.makeText(requireContext(), "No video player or browser found", Toast.LENGTH_SHORT).show()
                    // Offer to copy URL
                    showUrlCopyDialog(videoUrl)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error playing video: ${e.message}", e)
            Toast.makeText(requireContext(), "Error playing video", Toast.LENGTH_SHORT).show()
            showUrlCopyDialog(videoUrl)
        }
    }

    private fun showUrlCopyDialog(url: String) {
        android.app.AlertDialog.Builder(requireContext())
            .setTitle("Cannot Play Video")
            .setMessage("Copy the video URL to clipboard?")
            .setPositiveButton("Copy URL") { dialog, _ ->
                copyToClipboard(url)
                dialog.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun copyToClipboard(text: String) {
        val clipboard = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("Video URL", text)
        clipboard.setPrimaryClip(clip)
        Toast.makeText(requireContext(), "URL copied to clipboard", Toast.LENGTH_SHORT).show()
    }

    private fun updateThumbnailSelection() {
        for (i in 0 until thumbnailsContainer.childCount) {
            val child = thumbnailsContainer.getChildAt(i)
            val selectedIndicator = child.findViewById<View?>(R.id.selectedIndicator)
            selectedIndicator?.visibility = if (i == currentMediaIndex) View.VISIBLE else View.GONE
        }
    }

    private fun updateMediaNavigation() {
        btnPrevMedia.isEnabled = currentMediaIndex > 0
        btnPrevMedia.alpha = if (btnPrevMedia.isEnabled) 1f else 0.3f

        btnNextMedia.isEnabled = currentMediaIndex < attachments.size - 1
        btnNextMedia.alpha = if (btnNextMedia.isEnabled) 1f else 0.3f
    }

    private fun setupMediaViewer() {
        btnPrevMedia.setOnClickListener {
            if (currentMediaIndex > 0) {
                showMedia(currentMediaIndex - 1)
            }
        }

        btnNextMedia.setOnClickListener {
            if (currentMediaIndex < attachments.size - 1) {
                showMedia(currentMediaIndex + 1)
            }
        }
    }

    private fun formatKeyTakeaways(keyTakeaways: String): String {
        if (keyTakeaways.isEmpty()) return "No key takeaways"

        val takeaways = keyTakeaways.split(",", "\n", ";")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        return if (takeaways.isEmpty()) {
            "No key takeaways"
        } else {
            takeaways.joinToString("\n") { "• $it" }
        }
    }

    private fun setStatusBackground(status: String) {
        val context = requireContext()
        when (status.lowercase()) {
            "published" -> {
                tvDetailStatus.setBackgroundResource(R.drawable.bg_icon_green)
                tvDetailStatus.setTextColor(context.getColor(android.R.color.white))
            }
            "draft" -> {
                tvDetailStatus.setBackgroundResource(R.drawable.bg_icon_soft)
                tvDetailStatus.setTextColor(context.getColor(android.R.color.black))
            }
            "archived" -> {
                tvDetailStatus.setBackgroundResource(R.drawable.bg_icon_soft)
                tvDetailStatus.setTextColor(context.getColor(android.R.color.white))
            }
            else -> {
                tvDetailStatus.setBackgroundResource(R.drawable.bg_icon_soft)
                tvDetailStatus.setTextColor(context.getColor(android.R.color.black))
            }
        }
    }

    private fun setupClickListeners() {
        btnEditDetail.setOnClickListener {
            val clinicalId = arguments?.getInt("clinical_id", 0) ?: 0
            if (clinicalId > 0) {
                // Navigate to edit screen - backend will validate ownership
                val fragment = ClinicalExperienceEditFragment.newInstance(clinicalId)
                parentFragmentManager.beginTransaction()
                    .replace(R.id.fragment_container, fragment)
                    .addToBackStack("clinical_edit")
                    .commit()
            }
        }
    }

    private fun setupAccordions() {
        summaryHeader.setOnClickListener { toggleAccordion(summaryContent, ivSummaryArrow) }
        fullStoryHeader.setOnClickListener { toggleAccordion(fullStoryContent, ivFullStoryArrow) }
        keyTakeawaysHeader.setOnClickListener { toggleAccordion(keyTakeawaysContent, ivKeyTakeawaysArrow) }
    }

    private fun toggleAccordion(contentView: View, arrowView: ImageView) {
        val isExpanded = contentView.isVisible
        contentView.isVisible = !isExpanded
        arrowView.rotation = if (!isExpanded) 180f else 0f
    }
}

data class ClinicalAttachment(
    val id: Int,
    val fileType: String,
    val storagePath: String,
    val url: String,
    val caption: String = "",
    val isPrimary: Boolean = false
) : java.io.Serializable