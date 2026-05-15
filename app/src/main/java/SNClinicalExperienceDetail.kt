package com.example.nursync
import com.example.nursync.utils.TimeUtils
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.android.volley.Request
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import com.bumptech.glide.Glide
import org.json.JSONException

class SNClinicalExperienceDetail : Fragment() {

    private lateinit var mediaContainer: LinearLayout
    private lateinit var tvDetailTitle: TextView
    private lateinit var tvDetailWard: TextView
    private lateinit var tvDetailAuthor: TextView
    private lateinit var tvDetailUpdated: TextView
    private lateinit var tvDetailStatus: TextView
    private lateinit var tvDetailSummary: TextView
    private lateinit var tvDetailFullStory: TextView
    private lateinit var tvDetailKeyTakeaways: TextView

    private var experienceId: Int = 0

    companion object {
        private const val TAG = "ClinicalExpDetail"
        private const val BASE_URL = "https://nursync.online/api/v1/ClinicalExperience/Clinical_Experience.php"

        fun newInstance(experienceId: Int): SNClinicalExperienceDetail {
            val fragment = SNClinicalExperienceDetail()
            val args = Bundle()
            args.putInt("EXPERIENCE_ID", experienceId)
            fragment.arguments = args
            return fragment
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_sn_clinical_experience_detail, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        experienceId = arguments?.getInt("EXPERIENCE_ID") ?: 0

        initViews(view)
        setupAccordions()

        if (experienceId > 0) {
            fetchExperienceDetails()
        } else {
            Toast.makeText(requireContext(), "Invalid experience", Toast.LENGTH_SHORT).show()
            requireActivity().onBackPressed()
        }
    }

    private fun initViews(view: View) {
        mediaContainer = view.findViewById(R.id.mediaContainer)
        tvDetailTitle = view.findViewById(R.id.tvDetailTitle)
        tvDetailWard = view.findViewById(R.id.tvDetailWard)
        tvDetailAuthor = view.findViewById(R.id.tvDetailAuthor)
        tvDetailUpdated = view.findViewById(R.id.tvDetailUpdated)
        tvDetailStatus = view.findViewById(R.id.tvDetailStatus)
        tvDetailSummary = view.findViewById(R.id.tvDetailSummary)
        tvDetailFullStory = view.findViewById(R.id.tvDetailFullStory)
        tvDetailKeyTakeaways = view.findViewById(R.id.tvDetailKeyTakeaways)
    }

    private fun setupAccordions() {
        val summaryHeader = view?.findViewById<LinearLayout>(R.id.summaryHeader)
        val summaryContent = view?.findViewById<LinearLayout>(R.id.summaryContent)
        val fullStoryHeader = view?.findViewById<LinearLayout>(R.id.fullStoryHeader)
        val fullStoryContent = view?.findViewById<LinearLayout>(R.id.fullStoryContent)
        val keyTakeawaysHeader = view?.findViewById<LinearLayout>(R.id.keyTakeawaysHeader)
        val keyTakeawaysContent = view?.findViewById<LinearLayout>(R.id.keyTakeawaysContent)

        summaryHeader?.setOnClickListener {
            val isVisible = summaryContent?.visibility == View.VISIBLE
            summaryContent?.visibility = if (isVisible) View.GONE else View.VISIBLE
            val arrow = view?.findViewById<ImageView>(R.id.ivSummaryArrow)
            arrow?.rotation = if (isVisible) 0f else 180f
        }

        fullStoryHeader?.setOnClickListener {
            val isVisible = fullStoryContent?.visibility == View.VISIBLE
            fullStoryContent?.visibility = if (isVisible) View.GONE else View.VISIBLE
            val arrow = view?.findViewById<ImageView>(R.id.ivFullStoryArrow)
            arrow?.rotation = if (isVisible) 0f else 180f
        }

        keyTakeawaysHeader?.setOnClickListener {
            val isVisible = keyTakeawaysContent?.visibility == View.VISIBLE
            keyTakeawaysContent?.visibility = if (isVisible) View.GONE else View.VISIBLE
            val arrow = view?.findViewById<ImageView>(R.id.ivKeyTakeawaysArrow)
            arrow?.rotation = if (isVisible) 0f else 180f
        }
    }

    private fun fetchExperienceDetails() {
        val url = "$BASE_URL?id=$experienceId"

        val requestQueue = Volley.newRequestQueue(requireContext())
        val jsonObjectRequest = JsonObjectRequest(
            Request.Method.GET, url, null,
            { response ->
                try {
                    Log.d(TAG, "FULL DETAIL RESPONSE: ${response.toString(2)}")

                    if (response.getString("status") == "success") {
                        val data = response.getJSONObject("data")

                        // DEBUG: Check all keys
                        val keys = data.keys()
                        while (keys.hasNext()) {
                            val key = keys.next()
                            Log.d(TAG, "Key: $key = ${data.opt(key)}")
                        }

                        displayExperienceData(data)
                    } else {
                        val errorMsg = response.optString("message", "Unknown error")
                        showError("Failed to load details: $errorMsg")
                    }
                } catch (e: JSONException) {
                    Log.e(TAG, "JSON parsing error: ${e.message}")
                    showError("Data format error")
                }
            },
            { error ->
                Log.e(TAG, "Volley error: ${error.message}")
                showError("Network error: ${error.message}")
            }
        )

        requestQueue.add(jsonObjectRequest)
    }

    private fun displayExperienceData(data: org.json.JSONObject) {
        // Basic info
        tvDetailTitle.text = data.getString("title")
        tvDetailWard.text = data.optString("ward", "N/A")
        tvDetailStatus.text = data.getString("status").replaceFirstChar { it.uppercase() }

        // Author name (from PHP)
        tvDetailAuthor.text = data.optString("faculty_name", "Unknown Author")

        // Time ago format
        val updatedAt = data.getString("updated_at")
        tvDetailUpdated.text = "Updated ${TimeUtils.getTimeAgo(updatedAt)}"

        // Text content
        tvDetailSummary.text = data.optString("summary", "No summary available")
        tvDetailFullStory.text = data.getString("story")

        val keyTakeaways = data.optString("key_takeaways", "")
        tvDetailKeyTakeaways.text = if (keyTakeaways.isNotBlank()) {
            formatKeyTakeaways(keyTakeaways)
        } else {
            "No key takeaways available"
        }

        // Display attachments
        val attachmentsArray = data.optJSONArray("attachments")
        if (attachmentsArray != null && attachmentsArray.length() > 0) {
            displayAttachments(attachmentsArray)
        } else {
            mediaContainer.visibility = View.GONE
        }
    }

    private fun displayAttachments(attachmentsArray: org.json.JSONArray) {
        mediaContainer.removeAllViews()
        mediaContainer.visibility = View.VISIBLE

        // Add "Media" title
        val mediaTitle = TextView(requireContext()).apply {
            text = "Media (${attachmentsArray.length()})"
            textSize = 18f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, 0, 0, 16.dpToPx())
        }
        mediaContainer.addView(mediaTitle)

        // Add each attachment
        for (i in 0 until attachmentsArray.length()) {
            val attachment = attachmentsArray.getJSONObject(i)
            val mediaItem = createMediaItem(attachment)
            mediaContainer.addView(mediaItem)
        }
    }

    private fun createMediaItem(attachment: org.json.JSONObject): FrameLayout {
        val mediaItem = FrameLayout(requireContext())

        val layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        )
        layoutParams.setMargins(0, 0, 0, 16.dpToPx())
        mediaItem.layoutParams = layoutParams

        // Get and clean file URL
        val rawFileUrl = attachment.optString("full_url", "")
        val fileUrl = if (rawFileUrl.isNotBlank()) {
            // Clean up any JSON escaped slashes
            rawFileUrl.replace("\\/", "/")
        } else {
            // Fallback URL
            "https://nursync.online/api/v1/uploads/clinical_experiences/" +
                    attachment.optString("storage_path", "")
        }

        Log.d(TAG, "Attachment URL: $fileUrl")
        Log.d(TAG, "Attachment type: ${attachment.optString("mime_type")}")

        val mimeType = attachment.optString("mime_type", "")
        val fileType = attachment.optString("file_type", "")
        val isVideo = mimeType.startsWith("video/") || fileType == "video"

        if (isVideo) {
            // For videos, create a thumbnail with play button
            createVideoThumbnail(mediaItem, fileUrl, attachment)
        } else {
            // For images
            createImageThumbnail(mediaItem, fileUrl, attachment)
        }

        // Add caption if available
        val caption = attachment.optString("caption", "")
        if (caption.isNotBlank()) {
            val captionView = TextView(requireContext()).apply {
                val captionParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
                captionParams.gravity = android.view.Gravity.BOTTOM
                setLayoutParams(captionParams)
                text = caption
                setTextColor(android.graphics.Color.WHITE)
                setBackgroundColor(0x80000000.toInt())
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f)
                setPadding(12.dpToPx(), 8.dpToPx(), 12.dpToPx(), 8.dpToPx())
            }
            mediaItem.addView(captionView)
        }

        return mediaItem
    }

    private fun createVideoThumbnail(
        container: FrameLayout,
        videoUrl: String,
        attachment: org.json.JSONObject
    ) {
        // Create thumbnail container
        val imageView = ImageView(requireContext()).apply {
            val params = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                200.dpToPx()
            )
            setLayoutParams(params)
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(android.graphics.Color.parseColor("#1A1A1A"))
        }

        // Set a video placeholder
        imageView.setImageResource(R.drawable.ic_video_placeholder)

        container.addView(imageView)

        // Add play button overlay
        val playButton = ImageView(requireContext()).apply {
            val playParams = FrameLayout.LayoutParams(
                64.dpToPx(),
                64.dpToPx()
            )
            playParams.gravity = android.view.Gravity.CENTER
            setLayoutParams(playParams)
            setImageResource(R.drawable.ic_play_circle)
            imageTintList = android.content.res.ColorStateList.valueOf(
                android.graphics.Color.WHITE
            )
            elevation = 8f
        }

        container.addView(playButton)

        // Set click listener for video playback
        container.setOnClickListener {
            playVideo(videoUrl)
        }

        container.isClickable = true
        container.isFocusable = true
        container.foreground = requireContext().getDrawable(android.R.drawable.list_selector_background)
    }

    private fun createImageThumbnail(
        container: FrameLayout,
        imageUrl: String,
        attachment: org.json.JSONObject
    ) {
        val imageView = ImageView(requireContext()).apply {
            val params = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                200.dpToPx()
            )
            setLayoutParams(params)
            scaleType = ImageView.ScaleType.CENTER_CROP
        }

        // Load image with Glide
        Glide.with(this)
            .load(imageUrl)
            .placeholder(R.drawable.ic_placeholder)
            .error(R.drawable.ic_placeholder)
            .into(imageView)

        container.addView(imageView)

        // Make image clickable to view full size
        container.setOnClickListener {
            val caption = attachment.optString("caption", "Image")
            Toast.makeText(requireContext(), "Viewing: $caption", Toast.LENGTH_SHORT).show()

            // Open image in browser
            try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(imageUrl))
                startActivity(intent)
            } catch (e: Exception) {
                Toast.makeText(requireContext(), "Cannot open image", Toast.LENGTH_SHORT).show()
            }
        }

        container.isClickable = true
    }

    private fun playVideo(videoUrl: String) {
        try {
            Log.d(TAG, "Attempting to play video: $videoUrl")

            // Clean the URL - remove any query parameters and clean slashes
            val cleanUrl = videoUrl
                .replace("\\/", "/")
                .split('?')
                .first()
                .trim()

            Log.d(TAG, "Cleaned URL: $cleanUrl")

            // Create URI
            val uri = Uri.parse(cleanUrl)

            // Create intent for video player with proper flags (same as working code)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "video/*")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            // Check if there's an app that can handle this
            val packageManager = requireContext().packageManager
            val activities = packageManager.queryIntentActivities(intent, 0)

            if (activities.isNotEmpty()) {
                // Show chooser with custom title
                val chooser = Intent.createChooser(intent, "Play video with...")
                startActivity(chooser)
                Log.d(TAG, "Video player chooser shown")
            } else {
                Log.w(TAG, "No video player app found. Trying browser...")

                // Fallback: Try to open in browser
                val browserIntent = Intent(Intent.ACTION_VIEW, uri)
                if (browserIntent.resolveActivity(packageManager) != null) {
                    startActivity(browserIntent)
                    Toast.makeText(
                        requireContext(),
                        "Opening in browser...",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    // Last resort: Copy URL to clipboard
                    showUrlCopyDialog(cleanUrl)
                }
            }

        } catch (e: ActivityNotFoundException) {
            Log.e(TAG, "No video player found", e)
            showUrlCopyDialog(videoUrl)

        } catch (e: Exception) {
            Log.e(TAG, "Video play error: ${e.message}", e)
            Log.e(TAG, "Stack trace:", e)

            Toast.makeText(
                requireContext(),
                "Cannot play video: ${e.localizedMessage}",
                Toast.LENGTH_LONG
            ).show()

            // Offer to copy URL
            showUrlCopyDialog(videoUrl)
        }
    }

    private fun showUrlCopyDialog(url: String) {
        android.app.AlertDialog.Builder(requireContext())
            .setTitle("Cannot Play Video")
            .setMessage("No video player app found. Copy the video URL to clipboard?")
            .setPositiveButton("Copy URL") { dialog, _ ->
                copyToClipboard(url)
                dialog.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun copyToClipboard(text: String) {
        try {
            val clipboard = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = ClipData.newPlainText("Video URL", text)
            clipboard.setPrimaryClip(clip)
            Toast.makeText(requireContext(), "URL copied to clipboard", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "Failed to copy URL", Toast.LENGTH_SHORT).show()
        }
    }

    private fun formatKeyTakeaways(text: String): String {
        // Convert comma-separated or newline-separated text to bullet points
        val points = text.split(",", "\n")
            .map { it.trim() }
            .filter { it.isNotBlank() }

        return if (points.size == 1 && !points[0].startsWith("•")) {
            "• ${points[0]}"
        } else {
            points.joinToString("\n") { point ->
                if (point.startsWith("•")) point else "• $point"
            }
        }
    }

    private fun formatTimeAgo(dateString: String): String {
        return try {
            // Set timezone to Asia/Manila
            val timeZone = java.util.TimeZone.getTimeZone("Asia/Manila")

            // Parse date in Manila timezone
            val sdf = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
            sdf.timeZone = timeZone

            val past = sdf.parse(dateString)

            if (past == null) {
                return "recently"
            }

            // Get current time in Manila timezone
            val now = java.util.Calendar.getInstance(timeZone).timeInMillis
            val diff = now - past.time

            // Calculate time units
            val seconds = (diff / 1000).toInt()
            val minutes = (seconds / 60).toInt()
            val hours = (minutes / 60).toInt()
            val days = (hours / 24).toInt()
            val weeks = (days / 7).toInt()
            val months = (days / 30).toInt()
            val years = (days / 365).toInt()

            // Return appropriate string
            when {
                seconds < 60 -> "just now"
                minutes == 1 -> "1 minute ago"
                minutes < 60 -> "$minutes minutes ago"
                hours == 1 -> "1 hour ago"
                hours < 24 -> "$hours hours ago"
                days == 1 -> "1 day ago"
                days < 7 -> "$days days ago"
                weeks == 1 -> "1 week ago"
                weeks < 4 -> "$weeks weeks ago"
                months == 1 -> "1 month ago"
                months < 12 -> "$months months ago"
                years == 1 -> "1 year ago"
                else -> "$years years ago"
            }

        } catch (e: Exception) {
            Log.e(TAG, "Date parsing error for '$dateString': ${e.message}")
            // Fallback to simple date format
            formatSimpleDate(dateString)
        }
    }

    private fun formatSimpleDate(dateString: String): String {
        return try {
            val timeZone = java.util.TimeZone.getTimeZone("Asia/Manila")
            val inputFormat = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
            inputFormat.timeZone = timeZone

            val outputFormat = java.text.SimpleDateFormat("MMM dd, yyyy 'at' hh:mm a", java.util.Locale.getDefault())
            outputFormat.timeZone = timeZone

            val date = inputFormat.parse(dateString)
            outputFormat.format(date)
        } catch (e: Exception) {
            "recently"
        }
    }

    private fun Int.dpToPx(): Int {
        return (this * resources.displayMetrics.density).toInt()
    }

    private fun showError(message: String) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }
}