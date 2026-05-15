package com.example.nursync.ui.fragments

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.fragment.app.Fragment
import com.example.nursync.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

// ==================== AUTH HELPER FUNCTIONS ====================
// Same functions from ClinicalExperienceFragment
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
        Log.d("CLINICAL_EDIT", "✓ Using DATABASE ID: $userId")
        return userId
    }

    val user_id = safeGetInt("user_id", -1)
    if (user_id > 0) {
        Log.d("CLINICAL_EDIT", "✓ Using user_id: $user_id")
        return user_id
    }

    val keyUserId = safeGetInt("KEY_USER_ID", -1)
    if (keyUserId > 0) {
        Log.d("CLINICAL_EDIT", "✓ Using KEY_USER_ID: $keyUserId")
        return keyUserId
    }

    Log.e("CLINICAL_EDIT", "✗ No valid faculty ID found")
    return -1
}

private fun getAuthToken(context: Context): String? {
    val prefs = getSharedPreferences(context)
    return prefs.getString(AUTH_KEY_AUTH_TOKEN, null)
}

class ClinicalExperienceEditFragment : Fragment() {

    // UI Components
    private lateinit var etStoryTitle: TextInputEditText
    private lateinit var spinnerWord: Spinner
    private lateinit var spinnerStatus: Spinner
    private lateinit var etShortSummary: TextInputEditText
    private lateinit var etIdeal: TextInputEditText
    private lateinit var etFullStory: TextInputEditText
    private lateinit var tilStoryTitle: TextInputLayout
    private lateinit var tilShortSummary: TextInputLayout
    private lateinit var tilFullStory: TextInputLayout
    private lateinit var buttonRemove: MaterialButton
    private lateinit var buttonChooseFiles: MaterialButton
    private lateinit var buttonUpdateStory: MaterialButton
    private lateinit var mediaAttachmentContainer: LinearLayout
    private lateinit var tvFileName: TextView
    private lateinit var tvFileHash: TextView
    private lateinit var tvDuration: TextView

    // Variables
    private var clinicalExperienceId: Int = -1
    private var selectedFileUri: Uri? = null
    private var currentAttachment: Attachment? = null
    private lateinit var sharedPreferences: SharedPreferences
    private val gson = Gson()
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    // Add these for authentication
    private var currentUserId: Int = -1
    private var authToken: String? = null

    // Constants
    companion object {
        private const val ARG_CLINICAL_EXPERIENCE_ID = "clinical_experience_id"
        private const val API_BASE_URL = "https://nursync.online/api/v1/ClinicalExperience"
        private const val UPLOADS_BASE_URL = "https://nursync.online/api/uploads/clinical_experiences"
        private const val FILE_PICKER_REQUEST_CODE = 1001
        private const val MAX_FILE_SIZE_MB = 50
        private const val MAX_FILE_SIZE_BYTES = MAX_FILE_SIZE_MB * 1024 * 1024

        // Allowed MIME types
        private val ALLOWED_MIME_TYPES = arrayOf(
            "image/jpeg", "image/png", "image/gif", "image/webp",
            "video/mp4", "video/mov", "video/avi", "video/webm"
        )

        fun newInstance(clinicalExperienceId: Int): ClinicalExperienceEditFragment {
            val fragment = ClinicalExperienceEditFragment()
            val args = Bundle()
            args.putInt(ARG_CLINICAL_EXPERIENCE_ID, clinicalExperienceId)
            fragment.arguments = args
            return fragment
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

        authToken = getAuthToken(requireContext())
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_clinical_experience_edit, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Initialize SharedPreferences
        sharedPreferences = requireContext().getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)

        initializeViews(view)
        setupSpinners()
        setupClickListeners()
        loadArguments()
        loadClinicalExperienceData()
    }

    private fun initializeViews(view: View) {
        etStoryTitle = view.findViewById(R.id.etStoryTitle)
        spinnerWord = view.findViewById(R.id.spinnerWord)
        spinnerStatus = view.findViewById(R.id.spinnerStatus)
        etShortSummary = view.findViewById(R.id.etShortSummary)
        etIdeal = view.findViewById(R.id.etIdeal)
        etFullStory = view.findViewById(R.id.etFullStory)
        tilStoryTitle = view.findViewById(R.id.tilStoryTitle)
        tilShortSummary = view.findViewById(R.id.tilShortSummary)
        tilFullStory = view.findViewById(R.id.tilFullStory)
        buttonRemove = view.findViewById(R.id.buttonRemove)
        buttonChooseFiles = view.findViewById(R.id.buttonChooseFiles)
        buttonUpdateStory = view.findViewById(R.id.buttonUpdateStory)
        mediaAttachmentContainer = view.findViewById(R.id.mediaAttachmentContainer)
        tvFileName = view.findViewById(R.id.tvFileName)
        tvFileHash = view.findViewById(R.id.tvFileHash)
        tvDuration = view.findViewById(R.id.tvDuration)
    }

    private fun loadArguments() {
        clinicalExperienceId = arguments?.getInt(ARG_CLINICAL_EXPERIENCE_ID, -1) ?: -1
    }

    private fun setupSpinners() {
        // Word/Area spinner
        val wordOptions = arrayOf("Select word", "Medical", "Surgical", "Pediatric", "Psychiatric",
            "ICU", "ER", "OR", "Cardiology", "Neurology", "Oncology", "Orthopedics", "Obstetrics")
        val wordAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, wordOptions)
        wordAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerWord.adapter = wordAdapter

        // Status spinner
        val statusOptions = arrayOf("Published", "Draft", "Archived", "Pending Review")
        val statusAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, statusOptions)
        statusAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerStatus.adapter = statusAdapter
    }

    private fun setupClickListeners() {
        buttonRemove.setOnClickListener {
            showRemoveConfirmationDialog()
        }

        buttonChooseFiles.setOnClickListener {
            openFilePicker()
        }

        buttonUpdateStory.setOnClickListener {
            validateAndUpdateStory()
        }

        // Add click to play video if it's a video
        mediaAttachmentContainer.setOnClickListener {
            currentAttachment?.let { attachment ->
                if (attachment.fileType == "video") {
                    openVideoPlayer(attachment)
                }
            }
        }
    }

    private fun openVideoPlayer(attachment: Attachment) {
        val videoUrl = attachment.url ?: "$UPLOADS_BASE_URL/${attachment.storagePath}"
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(videoUrl), "video/*")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(intent)
        } catch (e: Exception) {
            showError("Cannot play video: ${e.message}")
        }
    }

    private fun loadClinicalExperienceData() {
        if (clinicalExperienceId == -1) {
            showError("Invalid clinical experience ID")
            return
        }

        scope.launch {
            try {
                showLoading(true, "Loading...")

                // ✅ Use the same URL pattern as ClinicalExperienceFragment
                val url = "$API_BASE_URL/CI_clinical_experience.php?action=get&id=$clinicalExperienceId"

                // ✅ Add authentication headers to NetworkUtils call
                val headers = mutableMapOf<String, String>()
                authToken?.let {
                    headers["Authorization"] = "Bearer $it"
                }
                if (currentUserId > 0) {
                    headers["faculty_id"] = currentUserId.toString()
                }

                val result = withContext(Dispatchers.IO) {
                    NetworkUtils.makeGetRequestWithHeaders(url, headers)
                }

                if (result.success) {
                    val json = JSONObject(result.response)
                    if (json.getBoolean("success")) {
                        val dataJson = json.getJSONObject("data")
                        val clinicalExperience = gson.fromJson(dataJson.toString(), ClinicalExperience::class.java)
                        populateFormData(clinicalExperience)
                    } else {
                        showError("Failed to load data: ${json.getString("error")}")
                    }
                } else {
                    showError("Network error: ${result.errorMessage}")
                }
            } catch (e: Exception) {
                showError("Error loading data: ${e.message}")
            } finally {
                showLoading(false, "Update Story")
            }
        }
    }

    private fun populateFormData(experience: ClinicalExperience) {
        println("=== DEBUG LOADED DATA ===")
        println("ID: ${experience.id}")
        println("Title: ${experience.title}")
        println("Summary: ${experience.summary}")
        println("Ward: ${experience.ward}")
        println("Status: ${experience.status}")
        println("Story: ${experience.story}")
        println("Key Takeaways: ${experience.keyTakeaways}")
        println("=========================")

        etStoryTitle.setText(experience.title)
        etShortSummary.setText(experience.summary)
        etIdeal.setText(experience.keyTakeaways ?: "")
        etFullStory.setText(experience.story)

        setSpinnerSelection(spinnerWord, experience.ward ?: "")
        setSpinnerSelection(spinnerStatus, experience.status ?: "draft")

        // Update media info if exists
        if (!experience.attachments.isNullOrEmpty()) {
            val attachment = experience.attachments!!.first()
            currentAttachment = attachment
            updateMediaDisplay(attachment)
        }
    }

    private fun setSpinnerSelection(spinner: Spinner, value: String) {
        val adapter = spinner.adapter
        for (i in 0 until adapter.count) {
            if (adapter.getItem(i).toString().equals(value, ignoreCase = true)) {
                spinner.setSelection(i)
                break
            }
        }
    }

    // ==================== FILE PICKER & UPLOAD ====================
    private fun openFilePicker() {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, ALLOWED_MIME_TYPES)
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, false)
            addCategory(Intent.CATEGORY_OPENABLE)
        }

        try {
            startActivityForResult(Intent.createChooser(intent, "Select File"), FILE_PICKER_REQUEST_CODE)
        } catch (e: Exception) {
            showError("No file picker available: ${e.message}")
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == FILE_PICKER_REQUEST_CODE && resultCode == android.app.Activity.RESULT_OK) {
            data?.data?.let { uri ->
                validateAndUploadFile(uri)
            }
        }
    }

    private fun validateAndUploadFile(fileUri: Uri) {
        try {
            val fileName = getFileNameFromUri(fileUri)
            val fileSize = getFileSizeFromUri(fileUri)
            val mimeType = requireContext().contentResolver.getType(fileUri) ?: ""

            // Validate file size
            if (fileSize > MAX_FILE_SIZE_BYTES) {
                showError("File size (${fileSize / (1024 * 1024)}MB) exceeds ${MAX_FILE_SIZE_MB}MB limit")
                return
            }

            // Validate MIME type
            if (!ALLOWED_MIME_TYPES.contains(mimeType)) {
                showError("File type not supported. Allowed: Images (JPEG, PNG, GIF, WebP) and Videos (MP4, MOV, AVI, WebM)")
                return
            }

            selectedFileUri = fileUri
            uploadSelectedFile(fileUri)

        } catch (e: Exception) {
            showError("Error validating file: ${e.message}")
        }
    }

    private fun uploadSelectedFile(fileUri: Uri) {
        scope.launch {
            try {
                showLoading(true, "Uploading...")
                buttonChooseFiles.isEnabled = false
                buttonChooseFiles.text = "Uploading..."

                val contentResolver = requireContext().contentResolver
                val fileName = getFileNameFromUri(fileUri)
                val mimeType = contentResolver.getType(fileUri) ?: "application/octet-stream"
                val fileSize = getFileSizeFromUri(fileUri)

                println("=== DEBUG UPLOAD INFO ===")
                println("File Name: $fileName")
                println("MIME Type: $mimeType")
                println("File Size: $fileSize bytes")
                println("Experience ID: $clinicalExperienceId")
                println("Expected Upload Path: $UPLOADS_BASE_URL/")

                // Read file content
                val inputStream = contentResolver.openInputStream(fileUri)
                val fileContent = inputStream?.readBytes()
                inputStream?.close()

                if (fileContent == null) {
                    showError("Failed to read file")
                    return@launch
                }

                // Create temporary file
                val tempFile = File.createTempFile("upload_", "_${System.currentTimeMillis()}", requireContext().cacheDir)
                tempFile.writeBytes(fileContent)

                // ✅ Use getCurrentFacultyId() instead of sharedPreferences
                val facultyId = currentUserId
                if (facultyId == -1) {
                    showError("Please login first")
                    return@launch
                }

                val params = mapOf(
                    "clinical_experience_id" to clinicalExperienceId.toString(),
                    "faculty_id" to facultyId.toString(), // ✅ Send faculty_id for validation
                    "caption" to "", // Optional caption
                    "is_primary" to "0"
                )

                println("=== DEBUG UPLOAD PARAMS ===")
                params.forEach { (key, value) -> println("$key: $value") }
                println("==========================")

                // Upload file
                val url = "$API_BASE_URL/CI_clinical_experience.php?action=upload_attachment"
                println("DEBUG - Upload URL: $url")

                // ✅ Add authentication headers to the upload
                val headers = mutableMapOf<String, String>()
                authToken?.let {
                    headers["Authorization"] = "Bearer $it"
                }

                val result = withContext(Dispatchers.IO) {
                    NetworkUtils.makeMultipartRequestWithFileAndHeaders(
                        url = url,
                        file = tempFile,
                        fileFieldName = "file",
                        originalFileName = fileName,
                        mimeType = mimeType,
                        otherParams = params,
                        headers = headers
                    )
                }

                // Debug the response
                println("=== DEBUG UPLOAD RESPONSE ===")
                println("Success: ${result.success}")
                println("Status Code: ${result.statusCode}")
                println("Full Response: ${result.response}")
                println("Error: ${result.errorMessage}")
                println("==========================")

                // Clean up temp file
                tempFile.delete()

                if (result.success) {
                    try {
                        val json = JSONObject(result.response)
                        if (json.getBoolean("success")) {
                            Toast.makeText(requireContext(), "File uploaded successfully", Toast.LENGTH_SHORT).show()

                            val attachmentJson = json.getJSONObject("data")
                            println("=== DEBUG ATTACHMENT DATA ===")
                            println("Attachment JSON: ${attachmentJson.toString(2)}")

                            val attachment = gson.fromJson(attachmentJson.toString(), Attachment::class.java)

                            // Debug the storage path
                            println("=== DEBUG STORAGE INFO ===")
                            println("Storage Path from API: ${attachment.storagePath}")
                            println("Expected Base URL: $UPLOADS_BASE_URL")

                            // Construct the full URL
                            val fullUrl = if (attachment.url != null && attachment.url!!.isNotEmpty()) {
                                attachment.url
                            } else {
                                // Build the URL based on your pattern
                                val uploadedFileName = attachment.storagePath
                                if (uploadedFileName != null && uploadedFileName.isNotEmpty()) {
                                    "$UPLOADS_BASE_URL/$uploadedFileName"
                                } else {
                                    null
                                }
                            }

                            println("Final URL for file: $fullUrl")
                            println("==========================")

                            // Update the JSON with the full URL if we constructed it
                            if (fullUrl != null && (attachment.url == null || attachment.url!!.isEmpty())) {
                                attachmentJson.put("url", fullUrl)
                            }

                            val updatedAttachment = gson.fromJson(attachmentJson.toString(), Attachment::class.java)
                            currentAttachment = updatedAttachment
                            updateMediaDisplay(updatedAttachment)

                        } else {
                            val errorMsg = json.optString("error", "Unknown upload error")
                            showError("Upload failed: $errorMsg")
                        }
                    } catch (e: Exception) {
                        println("=== DEBUG PARSE ERROR ===")
                        e.printStackTrace()
                        showError("Error parsing upload response: ${e.message}")
                    }
                } else {
                    when (result.statusCode) {
                        400 -> {
                            showError("Upload failed: Bad request (400)")
                            if (result.response.isNotEmpty()) {
                                try {
                                    val errorJson = JSONObject(result.response)
                                    val errorMsg = errorJson.optString("error", result.response)
                                    showError("Upload error: $errorMsg")
                                } catch (e: Exception) {
                                    showError("Server response: ${result.response}")
                                }
                            }
                        }
                        401 -> showError("Unauthorized (401). Please login again.")
                        403 -> showError("Access denied (403). You don't have permission to upload.")
                        else -> showError("Upload network error: ${result.errorMessage}")
                    }
                }

            } catch (e: Exception) {
                println("=== DEBUG UPLOAD EXCEPTION ===")
                e.printStackTrace()
                println("=============================")
                showError("Upload error: ${e.message}")
            } finally {
                buttonChooseFiles.isEnabled = true
                buttonChooseFiles.text = "Choose files"
                showLoading(false, "Update Story")
            }
        }
    }

    private fun updateMediaDisplay(attachment: Attachment) {
        val displayName = attachment.originalName ?: attachment.storagePath ?: "Uploaded file"
        tvFileName.text = displayName

        // Format file size
        val fileSizeKB = (attachment.fileSize ?: 0) / 1024
        val fileSizeMB = fileSizeKB / 1024.0
        tvFileHash.text = if (fileSizeMB >= 1) {
            String.format("%.1f MB", fileSizeMB)
        } else {
            "$fileSizeKB KB"
        }

        if (attachment.fileType == "video") {
            tvDuration.text = "🎥 Video"
            mediaAttachmentContainer.isClickable = true

            // Show the actual URL for debugging
            val actualUrl = attachment.url ?: "$UPLOADS_BASE_URL/${attachment.storagePath}"
            println("=== DEBUG MEDIA URL ===")
            println("File will be accessible at: $actualUrl")
            println("Storage Path: ${attachment.storagePath}")
            println("File Type: ${attachment.fileType}")
            println("=========================")
        } else {
            tvDuration.text = "🖼️ Image"
            mediaAttachmentContainer.isClickable = false
        }

        mediaAttachmentContainer.visibility = View.VISIBLE
        buttonRemove.visibility = View.VISIBLE
    }

    // ==================== MEDIA REMOVAL ====================
    private fun showRemoveConfirmationDialog() {
        if (currentAttachment == null) {
            showError("No media to remove")
            return
        }

        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Remove Media")
            .setMessage("Are you sure you want to permanently remove this media file?")
            .setPositiveButton("Remove") { dialog, _ ->
                dialog.dismiss()
                removeMediaFile()
            }
            .setNegativeButton("Cancel") { dialog, _ ->
                dialog.dismiss()
            }
            .show()
    }

    private fun removeMediaFile() {
        val attachment = currentAttachment ?: run {
            showError("No media to remove")
            return
        }

        scope.launch {
            try {
                showLoading(true, "Removing...")

                val url = "$API_BASE_URL/CI_clinical_experience.php?action=delete_attachment"
                val deleteData = JSONObject().apply {
                    put("id", attachment.id)
                }

                // ✅ Add authentication headers
                val headers = mutableMapOf<String, String>()
                authToken?.let {
                    headers["Authorization"] = "Bearer $it"
                }
                if (currentUserId > 0) {
                    headers["faculty_id"] = currentUserId.toString()
                }

                val result = withContext(Dispatchers.IO) {
                    NetworkUtils.makeDeleteRequestWithHeaders(url, deleteData.toString(), headers)
                }

                if (result.success) {
                    val json = JSONObject(result.response)
                    if (json.getBoolean("success")) {
                        Toast.makeText(requireContext(), "Media removed successfully", Toast.LENGTH_SHORT).show()

                        // Clear UI
                        currentAttachment = null
                        mediaAttachmentContainer.visibility = View.GONE
                        selectedFileUri = null

                    } else {
                        showError("Failed to remove media: ${json.optString("error", "Unknown error")}")
                    }
                } else {
                    showError("Network error: ${result.errorMessage}")
                }

            } catch (e: Exception) {
                showError("Error removing media: ${e.message}")
            } finally {
                showLoading(false, "Update Story")
            }
        }
    }

    // ==================== VALIDATION & UPDATE ====================
    private fun validateAndUpdateStory() {
        clearErrors()

        val storyTitle = etStoryTitle.text.toString().trim()
        val shortSummary = etShortSummary.text.toString().trim()
        val fullStory = etFullStory.text.toString().trim()
        val selectedWord = spinnerWord.selectedItem as? String ?: ""
        val selectedStatus = spinnerStatus.selectedItem as? String ?: ""

        var isValid = true

        // Title validation
        if (storyTitle.isEmpty()) {
            tilStoryTitle.error = "Story title is required"
            isValid = false
        } else if (storyTitle.length < 3) {
            tilStoryTitle.error = "Title must be at least 3 characters"
            isValid = false
        } else if (storyTitle.length > 200) {
            tilStoryTitle.error = "Title must not exceed 200 characters"
            isValid = false
        }

        // Summary validation
        if (shortSummary.isEmpty()) {
            tilShortSummary.error = "Short summary is required"
            isValid = false
        } else if (shortSummary.length < 10) {
            tilShortSummary.error = "Summary must be at least 10 characters"
            isValid = false
        } else if (shortSummary.length > 500) {
            tilShortSummary.error = "Summary must not exceed 500 characters"
            isValid = false
        }

        // Full story validation
        if (fullStory.isEmpty()) {
            tilFullStory.error = "Full story is required"
            isValid = false
        } else if (fullStory.length < 50) {
            tilFullStory.error = "Story must be at least 50 characters"
            isValid = false
        } else if (fullStory.length > 10000) {
            tilFullStory.error = "Story must not exceed 10,000 characters"
            isValid = false
        }

        // Word/Area validation
        if (selectedWord == "Select word" || selectedWord.isEmpty()) {
            Toast.makeText(requireContext(), "Please select a word/area", Toast.LENGTH_SHORT).show()
            isValid = false
        }

        // File validation (if selected)
        selectedFileUri?.let { uri ->
            try {
                val fileSize = getFileSizeFromUri(uri)
                if (fileSize > MAX_FILE_SIZE_BYTES) {
                    Toast.makeText(requireContext(), "Selected file exceeds ${MAX_FILE_SIZE_MB}MB limit", Toast.LENGTH_SHORT).show()
                    isValid = false
                }
            } catch (e: Exception) {
                showError("Error validating file: ${e.message}")
                isValid = false
            }
        }

        if (!isValid) return

        // Gather all data
        val ideal = etIdeal.text.toString().trim()

        // Create update payload
        val updateData = JSONObject().apply {
            put("id", clinicalExperienceId)
            put("title", storyTitle)
            put("ward", selectedWord)
            put("summary", shortSummary)
            put("story", fullStory)
            put("key_takeaways", ideal)
            put("status", selectedStatus.lowercase())
            // ✅ DO NOT put faculty_id here - backend will validate from auth headers
        }

        // Update clinical experience
        updateClinicalExperience(updateData)
    }

    private fun updateClinicalExperience(updateData: JSONObject) {
        scope.launch {
            try {
                showLoading(true, "Updating...")

                val url = "$API_BASE_URL/CI_clinical_experience.php?action=update"

                // ✅ Add authentication headers
                val headers = mutableMapOf<String, String>()
                authToken?.let {
                    headers["Authorization"] = "Bearer $it"
                }
                if (currentUserId > 0) {
                    headers["faculty_id"] = currentUserId.toString()
                }

                // Debug logging
                println("=== DEBUG UPDATE REQUEST ===")
                println("URL: $url")
                println("Method: POST")
                println("Headers: $headers")
                println("Body: ${updateData.toString(2)}")
                println("==========================")

                // First try POST with headers
                var result = withContext(Dispatchers.IO) {
                    NetworkUtils.makePostRequestWithHeaders(url, updateData.toString(), headers)
                }

                // If POST returns 400, try PUT
                if (result.statusCode == 400) {
                    println("POST returned 400, trying PUT...")
                    result = withContext(Dispatchers.IO) {
                        NetworkUtils.makePutRequestWithHeaders(url, updateData.toString(), headers)
                    }
                }

                // Debug log the response
                println("=== DEBUG UPDATE RESPONSE ===")
                println("Success: ${result.success}")
                println("Status Code: ${result.statusCode}")
                println("Response: ${result.response}")
                println("Error: ${result.errorMessage}")
                println("==========================")

                if (result.success) {
                    try {
                        val json = JSONObject(result.response)
                        if (json.getBoolean("success")) {
                            Toast.makeText(
                                requireContext(),
                                "Clinical experience updated successfully!",
                                Toast.LENGTH_LONG
                            ).show()

                            // Navigate back
                            requireActivity().onBackPressed()

                        } else {
                            val errorMsg = json.optString("error", "Update failed")
                            // Check if it's a permission error
                            if (errorMsg.contains("permission", ignoreCase = true) ||
                                errorMsg.contains("own", ignoreCase = true)) {
                                showError("You can only edit your own clinical experiences")
                            } else {
                                showError("Update failed: $errorMsg")
                            }
                        }
                    } catch (e: Exception) {
                        showError("Error parsing response: ${e.message}")
                    }
                } else {
                    when (result.statusCode) {
                        401 -> showError("Unauthorized (401). Please login again.")
                        403 -> showError("Access denied (403). You can only edit your own clinical experiences.")
                        404 -> showError("Not found (404). The clinical experience may have been deleted.")
                        500 -> showError("Server error (500). Please try again later.")
                        else -> showError("Network error: ${result.errorMessage}")
                    }
                }

            } catch (e: Exception) {
                println("=== DEBUG EXCEPTION ===")
                e.printStackTrace()
                println("=======================")
                showError("Error updating: ${e.message}")
            } finally {
                showLoading(false, "Update Story")
            }
        }
    }

    // ==================== HELPER METHODS ====================
    private fun getFileNameFromUri(uri: Uri): String {
        return try {
            requireContext().contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                cursor.moveToFirst()
                cursor.getString(nameIndex)
            } ?: "unknown_file"
        } catch (e: Exception) {
            "unknown_file"
        }
    }

    private fun getFileSizeFromUri(uri: Uri): Long {
        return try {
            requireContext().contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val sizeIndex = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                cursor.moveToFirst()
                cursor.getLong(sizeIndex)
            } ?: 0L
        } catch (e: Exception) {
            0L
        }
    }

    private fun showLoading(isLoading: Boolean, buttonText: String = "Update Story") {
        buttonUpdateStory.isEnabled = !isLoading
        buttonUpdateStory.text = buttonText
        buttonChooseFiles.isEnabled = !isLoading
        buttonRemove.isEnabled = !isLoading
    }

    private fun clearErrors() {
        tilStoryTitle.error = null
        tilShortSummary.error = null
        tilFullStory.error = null
    }

    private fun showError(message: String) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        scope.cancel()
    }

    // ==================== MODELS ====================
    data class ClinicalExperience(
        val id: Int,
        val title: String,
        val summary: String,
        val ward: String?,
        val status: String?,
        val story: String,
        @SerializedName("key_takeaways") val keyTakeaways: String?,
        @SerializedName("story_type") val storyType: String?,
        @SerializedName("updated_at_iso") val updatedAtIso: String?,
        val country: String?,
        @SerializedName("created_at") val createdAt: String?,
        @SerializedName("updated_at") val updatedAt: String?,
        val attachments: List<Attachment>?
    )

    data class Attachment(
        val id: Int,
        @SerializedName("clinical_experience_id") val clinicalExperienceId: Int,
        @SerializedName("file_type") val fileType: String,
        @SerializedName("storage_path") val storagePath: String,
        @SerializedName("original_name") val originalName: String?,
        @SerializedName("mime_type") val mimeType: String?,
        @SerializedName("file_size") val fileSize: Long?,
        val caption: String?,
        @SerializedName("is_primary") val isPrimary: Int,
        @SerializedName("sort_order") val sortOrder: Int,
        val url: String?,
        @SerializedName("created_at") val createdAt: String?,
        @SerializedName("updated_at") val updatedAt: String?
    )

    // ==================== NETWORK UTILS (UPDATED WITH HEADERS) ====================
    object NetworkUtils {
        private val client = OkHttpClient.Builder()
            .connectTimeout(60, TimeUnit.SECONDS) // Increased timeout for uploads
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()

        data class NetworkResult(
            val success: Boolean,
            val response: String,
            val errorMessage: String? = null,
            val statusCode: Int? = null
        )

        // Enhanced multipart request with headers
        fun makeMultipartRequestWithFileAndHeaders(
            url: String,
            file: File,
            fileFieldName: String,
            originalFileName: String? = null,
            mimeType: String = "application/octet-stream",
            otherParams: Map<String, String> = emptyMap(),
            headers: Map<String, String> = emptyMap()
        ): NetworkResult {
            return try {
                println("=== DEBUG MULTIPART REQUEST ===")
                println("URL: $url")
                println("Headers: $headers")
                println("File: ${file.name}, Size: ${file.length()} bytes")
                println("MIME Type: $mimeType")
                println("Parameters:")
                otherParams.forEach { (k, v) -> println("  $k: $v") }
                println("==============================")

                val requestBody = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)

                // Add other parameters FIRST
                otherParams.forEach { (key, value) ->
                    requestBody.addFormDataPart(key, value)
                }

                // Add the file with proper content type
                val fileBody = file.asRequestBody(mimeType.toMediaTypeOrNull())
                val fileNameToUse = originalFileName ?: file.name

                requestBody.addFormDataPart(
                    fileFieldName,
                    fileNameToUse,
                    fileBody
                )

                val multipartBody = requestBody.build()

                val requestBuilder = Request.Builder()
                    .url(url)
                    .post(multipartBody)

                // Add headers
                headers.forEach { (key, value) ->
                    requestBuilder.addHeader(key, value)
                }
                requestBuilder.addHeader("User-Agent", "NurSync-Android-App")
                requestBuilder.addHeader("Accept", "application/json")

                val request = requestBuilder.build()

                println("DEBUG - Executing upload request...")

                val response = client.newCall(request).execute()
                val responseBody = response.body?.string() ?: ""

                println("DEBUG - Upload response code: ${response.code}")
                println("DEBUG - Upload response (first 500 chars): ${responseBody.take(500)}...")

                NetworkResult(
                    success = response.isSuccessful,
                    response = responseBody,
                    errorMessage = if (!response.isSuccessful) "HTTP ${response.code}" else null,
                    statusCode = response.code
                )
            } catch (e: IOException) {
                println("DEBUG - Multipart IOException: ${e.message}")
                e.printStackTrace()
                NetworkResult(false, "", e.message ?: "Network error")
            } catch (e: Exception) {
                println("DEBUG - Multipart Exception: ${e.message}")
                e.printStackTrace()
                NetworkResult(false, "", e.message ?: "Unknown error")
            }
        }

        // GET request with headers
        fun makeGetRequestWithHeaders(url: String, headers: Map<String, String> = emptyMap()): NetworkResult {
            return try {
                val requestBuilder = Request.Builder()
                    .url(url)
                    .get()

                // Add headers
                headers.forEach { (key, value) ->
                    requestBuilder.addHeader(key, value)
                }
                requestBuilder.addHeader("Accept", "application/json")
                requestBuilder.addHeader("User-Agent", "NurSync-Android-App")

                val request = requestBuilder.build()

                val response = client.newCall(request).execute()
                val responseBody = response.body?.string() ?: ""

                NetworkResult(
                    success = response.isSuccessful,
                    response = responseBody,
                    errorMessage = if (!response.isSuccessful) "HTTP ${response.code}" else null,
                    statusCode = response.code
                )
            } catch (e: IOException) {
                NetworkResult(false, "", e.message ?: "Network error")
            }
        }

        // POST request with headers
        fun makePostRequestWithHeaders(url: String, jsonBody: String, headers: Map<String, String> = emptyMap()): NetworkResult {
            return try {
                val mediaType = "application/json; charset=utf-8".toMediaType()
                val body = jsonBody.toRequestBody(mediaType)

                val requestBuilder = Request.Builder()
                    .url(url)
                    .post(body)

                // Add headers
                headers.forEach { (key, value) ->
                    requestBuilder.addHeader(key, value)
                }
                requestBuilder.addHeader("Content-Type", "application/json")
                requestBuilder.addHeader("Accept", "application/json")
                requestBuilder.addHeader("User-Agent", "NurSync-Android-App")

                val request = requestBuilder.build()

                println("DEBUG - Making POST request to: $url")
                println("DEBUG - Request body: $jsonBody")

                val response = client.newCall(request).execute()
                val responseBody = response.body?.string() ?: ""

                println("DEBUG - Response code: ${response.code}")
                println("DEBUG - Response body: $responseBody")

                NetworkResult(
                    success = response.isSuccessful,
                    response = responseBody,
                    errorMessage = if (!response.isSuccessful) "HTTP ${response.code}" else null,
                    statusCode = response.code
                )
            } catch (e: IOException) {
                println("DEBUG - IOException: ${e.message}")
                NetworkResult(false, "", e.message ?: "Network error")
            } catch (e: Exception) {
                println("DEBUG - Exception: ${e.message}")
                NetworkResult(false, "", e.message ?: "Unknown error")
            }
        }

        // PUT request with headers
        fun makePutRequestWithHeaders(url: String, jsonBody: String, headers: Map<String, String> = emptyMap()): NetworkResult {
            return try {
                val mediaType = "application/json; charset=utf-8".toMediaType()
                val body = jsonBody.toRequestBody(mediaType)

                val requestBuilder = Request.Builder()
                    .url(url)
                    .put(body)

                // Add headers
                headers.forEach { (key, value) ->
                    requestBuilder.addHeader(key, value)
                }
                requestBuilder.addHeader("Content-Type", "application/json")
                requestBuilder.addHeader("Accept", "application/json")
                requestBuilder.addHeader("User-Agent", "NurSync-Android-App")

                val request = requestBuilder.build()

                println("DEBUG - Making PUT request to: $url")
                println("DEBUG - Request body: $jsonBody")

                val response = client.newCall(request).execute()
                val responseBody = response.body?.string() ?: ""

                println("DEBUG - PUT Response code: ${response.code}")
                println("DEBUG - PUT Response body: $responseBody")

                NetworkResult(
                    success = response.isSuccessful,
                    response = responseBody,
                    errorMessage = if (!response.isSuccessful) "HTTP ${response.code}" else null,
                    statusCode = response.code
                )
            } catch (e: IOException) {
                println("DEBUG - PUT IOException: ${e.message}")
                NetworkResult(false, "", e.message ?: "Network error")
            } catch (e: Exception) {
                println("DEBUG - PUT Exception: ${e.message}")
                NetworkResult(false, "", e.message ?: "Unknown error")
            }
        }

        // DELETE request with headers
        fun makeDeleteRequestWithHeaders(url: String, jsonBody: String, headers: Map<String, String> = emptyMap()): NetworkResult {
            return try {
                val mediaType = "application/json; charset=utf-8".toMediaType()
                val body = jsonBody.toRequestBody(mediaType)

                val requestBuilder = Request.Builder()
                    .url(url)
                    .delete(body)

                // Add headers
                headers.forEach { (key, value) ->
                    requestBuilder.addHeader(key, value)
                }
                requestBuilder.addHeader("Content-Type", "application/json")
                requestBuilder.addHeader("Accept", "application/json")
                requestBuilder.addHeader("User-Agent", "NurSync-Android-App")

                val request = requestBuilder.build()

                val response = client.newCall(request).execute()
                val responseBody = response.body?.string() ?: ""

                NetworkResult(
                    success = response.isSuccessful,
                    response = responseBody,
                    errorMessage = if (!response.isSuccessful) "HTTP ${response.code}" else null,
                    statusCode = response.code
                )
            } catch (e: IOException) {
                NetworkResult(false, "", e.message ?: "Network error")
            }
        }
    }
}