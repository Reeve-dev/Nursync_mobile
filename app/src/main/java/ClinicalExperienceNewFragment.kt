package com.example.nursync

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import com.android.volley.AuthFailureError
import com.android.volley.NetworkResponse
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.Response
import com.android.volley.toolbox.HttpHeaderParser
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import com.google.android.material.button.MaterialButton
import org.json.JSONObject
import java.io.*
import java.nio.charset.StandardCharsets
import java.util.*
import kotlin.collections.HashMap

// ==================== AUTH HELPER FUNCTIONS ====================
// Same functions from other fragments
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
        Log.d("CLINICAL_NEW", "✓ Using DATABASE ID: $userId")
        return userId
    }

    val user_id = safeGetInt("user_id", -1)
    if (user_id > 0) {
        Log.d("CLINICAL_NEW", "✓ Using user_id: $user_id")
        return user_id
    }

    val keyUserId = safeGetInt("KEY_USER_ID", -1)
    if (keyUserId > 0) {
        Log.d("CLINICAL_NEW", "✓ Using KEY_USER_ID: $keyUserId")
        return keyUserId
    }

    Log.e("CLINICAL_NEW", "✗ No valid faculty ID found")
    return -1
}

private fun getAuthToken(context: Context): String? {
    val prefs = getSharedPreferences(context)
    return prefs.getString(AUTH_KEY_AUTH_TOKEN, null)
}

class ClinicalExperienceNewFragment : Fragment() {

    // UI Components
    private lateinit var storyTitle: EditText
    private lateinit var wardSpinner: Spinner
    private lateinit var shortSummary: EditText
    private lateinit var fullStory: EditText
    private lateinit var keyTakeaways: EditText
    private lateinit var statusRadioGroup: RadioGroup
    private lateinit var draftRadio: RadioButton
    private lateinit var publishedRadio: RadioButton
    private lateinit var uploadButton: MaterialButton
    private lateinit var submitButton: Button
    private lateinit var progressBar: ProgressBar
    private lateinit var selectedFilesContainer: LinearLayout

    // Data
    private lateinit var sharedPreferences: SharedPreferences
    private var selectedFiles = mutableListOf<SelectedFile>() // Custom class for better organization
    private var createdClinicalId: Int = 0
    private var isUploading: Boolean = false

    // Volley request queue
    private lateinit var requestQueue: RequestQueue

    // Authentication data
    private var facultyId: Int = -1
    private var authToken: String? = null

    // Ward options
    private val wardOptions = arrayOf(
        "Select a ward/area",
        "ER (Emergency Room)",
        "ICU (Intensive Care Unit)",
        "Pediatrics",
        "Surgery",
        "Cardiology",
        "Oncology",
        "Geriatrics",
        "Neurology",
        "OB-GYN",
        "Psychiatry",
        "NICU (Neonatal ICU)",
        "CCU (Cardiac Care Unit)",
        "Medical Ward",
        "Surgical Ward",
        "Recovery Room",
        "Outpatient Department",
        "Home Care",
        "Community Health",
        "Other"
    )

    // File picker launcher
    private val filePickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.let { data ->
                // Handle single file selection
                data.data?.let { uri ->
                    addSelectedFile(uri)
                }
                // Handle multiple file selection
                data.clipData?.let { clipData ->
                    for (i in 0 until clipData.itemCount) {
                        val uri = clipData.getItemAt(i).uri
                        addSelectedFile(uri)
                    }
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

        facultyId = getCurrentFacultyId(requireContext())
        if (facultyId == -1) {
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
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_clinical_experience_new, container, false)

        // Initialize SharedPreferences
        sharedPreferences = requireContext().getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)

        // Initialize Volley request queue
        requestQueue = Volley.newRequestQueue(requireContext())

        initializeViews(view)
        setupWardSpinner()
        setupClickListeners()

        return view
    }

    override fun onDestroyView() {
        super.onDestroyView()
        // Cancel any pending requests when fragment is destroyed
        requestQueue.cancelAll { true }
    }

    private fun initializeViews(view: View) {
        storyTitle = view.findViewById(R.id.storyTitle)
        wardSpinner = view.findViewById(R.id.wardSpinner)
        shortSummary = view.findViewById(R.id.shortSummary)
        fullStory = view.findViewById(R.id.fullStory)
        keyTakeaways = view.findViewById(R.id.keyTakeaways)
        statusRadioGroup = view.findViewById(R.id.statusRadioGroup)
        draftRadio = view.findViewById(R.id.draftRadio)
        publishedRadio = view.findViewById(R.id.publishedRadio)
        uploadButton = view.findViewById(R.id.uploadButton)
        submitButton = view.findViewById(R.id.submitButton)
        progressBar = view.findViewById(R.id.progressBar)
        selectedFilesContainer = view.findViewById(R.id.selectedFilesContainer)
    }

    private fun setupWardSpinner() {
        val adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_item,
            wardOptions
        )
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        wardSpinner.adapter = adapter
    }

    private fun setupClickListeners() {
        uploadButton.setOnClickListener {
            if (!isUploading) {
                openFilePicker()
            }
        }

        submitButton.setOnClickListener {
            if (!isUploading) {
                validateAndSubmit()
            }
        }
    }

    private fun openFilePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(
                "image/*",
                "video/*"
            ))
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        filePickerLauncher.launch(intent)
    }

    private fun addSelectedFile(uri: Uri) {
        // Validate file size first (50MB limit)
        val fileSize = getFileSizeFromUri(uri)
        val maxSize = 50 * 1024 * 1024 // 50MB

        if (fileSize > maxSize) {
            showToast("File exceeds 50MB limit: ${formatFileSize(fileSize)}")
            return
        }

        // Get file info
        val displayName = getFileNameFromUri(uri)
        val mimeType = requireContext().contentResolver.getType(uri) ?: "application/octet-stream"

        // Check if file type is supported
        val isSupported = when {
            mimeType.startsWith("image/") -> true
            mimeType.startsWith("video/") -> true
            else -> false
        }

        if (!isSupported) {
            showToast("File type not supported. Please select images or videos.")
            return
        }

        selectedFiles.add(SelectedFile(uri, displayName, mimeType, fileSize))
        updateFileSelectionUI()
        addFileItemToUI(selectedFiles.last())
    }

    private fun getFileNameFromUri(uri: Uri): String {
        return try {
            requireContext().contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex("_display_name")
                cursor.moveToFirst()
                if (nameIndex != -1) {
                    cursor.getString(nameIndex)
                } else {
                    uri.lastPathSegment ?: "file_${System.currentTimeMillis()}"
                }
            } ?: uri.lastPathSegment ?: "file_${System.currentTimeMillis()}"
        } catch (e: Exception) {
            uri.lastPathSegment ?: "file_${System.currentTimeMillis()}"
        }
    }

    private fun updateFileSelectionUI() {
        val tvSelectedFilesLabel = view?.findViewById<TextView>(R.id.tvSelectedFilesLabel)

        if (selectedFiles.isEmpty()) {
            tvSelectedFilesLabel?.visibility = View.GONE
        } else {
            tvSelectedFilesLabel?.visibility = View.VISIBLE
            tvSelectedFilesLabel?.text = "Selected Files (${selectedFiles.size}):"
        }
    }

    private fun addFileItemToUI(file: SelectedFile) {
        val fileItemView = LayoutInflater.from(requireContext())
            .inflate(R.layout.item_selected_file, selectedFilesContainer, false)

        val tvFileName: TextView = fileItemView.findViewById(R.id.tvFileName)
        val ivFileIcon: ImageView = fileItemView.findViewById(R.id.ivFileIcon)
        val tvFileSize: TextView = fileItemView.findViewById(R.id.tvFileSize)
        val btnRemove: ImageButton = fileItemView.findViewById(R.id.btnRemove)

        tvFileName.text = file.displayName
        tvFileSize.text = formatFileSize(file.size)

        // Set appropriate icon based on file type
        when {
            file.mimeType.startsWith("image/") -> ivFileIcon.setImageResource(R.drawable.ic_instagram)
            file.mimeType.startsWith("video/") -> ivFileIcon.setImageResource(R.drawable.ic_video)
            else -> ivFileIcon.setImageResource(R.drawable.ic_files)
        }

        btnRemove.setOnClickListener {
            selectedFiles.remove(file)
            selectedFilesContainer.removeView(fileItemView)
            updateFileSelectionUI()
        }

        selectedFilesContainer.addView(fileItemView)
    }

    private fun getFileSizeFromUri(uri: Uri): Long {
        return try {
            requireContext().contentResolver.openFileDescriptor(uri, "r")?.use { parcelFileDescriptor ->
                parcelFileDescriptor.statSize
            } ?: 0L
        } catch (e: Exception) {
            0L
        }
    }

    private fun formatFileSize(size: Long): String {
        return when {
            size < 1024 -> "$size B"
            size < 1024 * 1024 -> "${size / 1024} KB"
            size < 1024 * 1024 * 1024 -> "${size / (1024 * 1024)} MB"
            else -> "${size / (1024 * 1024 * 1024)} GB"
        }
    }

    private fun validateAndSubmit() {
        // Validate required fields
        if (storyTitle.text.toString().trim().isEmpty()) {
            showToast("Please enter a story title")
            return
        }

        if (wardSpinner.selectedItemPosition == 0) {
            showToast("Please select a ward/area")
            return
        }

        if (shortSummary.text.toString().trim().isEmpty()) {
            showToast("Please enter a short summary")
            return
        }

        if (fullStory.text.toString().trim().isEmpty()) {
            showToast("Please enter the full story")
            return
        }

        if (keyTakeaways.text.toString().trim().isEmpty()) {
            showToast("Please enter key takeaways")
            return
        }

        // ✅ Use getCurrentFacultyId() result instead of sharedPreferences
        if (facultyId == -1) {
            showToast("Please login first")
            return
        }

        // Get selected status
        val status = when (statusRadioGroup.checkedRadioButtonId) {
            R.id.draftRadio -> "draft"
            R.id.publishedRadio -> "published"
            else -> "draft"
        }

        // Get ward (remove the prefix if it exists)
        var ward = wardSpinner.selectedItem.toString()
        if (ward.contains("(")) {
            ward = ward.substringBefore("(").trim()
        }

        // Create JSON payload
        val jsonPayload = JSONObject().apply {
            // ✅ Include faculty_id in payload for creation (backend will use this for created_by_faculty_id)
            put("faculty_id", facultyId)
            put("title", storyTitle.text.toString().trim())
            put("ward", ward)
            put("summary", shortSummary.text.toString().trim())
            put("story", fullStory.text.toString().trim())
            put("key_takeaways", keyTakeaways.text.toString().trim())
            put("status", status)
        }

        submitClinicalExperience(jsonPayload)
    }

    private fun submitClinicalExperience(jsonPayload: JSONObject) {
        showLoading(true)
        isUploading = true

        val url = "https://nursync.online/api/v1/ClinicalExperience/CI_clinical_experience.php?action=create"

        val request = object : JsonObjectRequest(
            Request.Method.POST, url, jsonPayload,
            { response ->
                if (response.getBoolean("success")) {
                    createdClinicalId = response.optInt("new_id", response.getJSONObject("data").getInt("id"))
                    Log.d("ClinicalNew", "Created clinical experience with ID: $createdClinicalId")

                    // Upload files if any selected
                    if (selectedFiles.isNotEmpty()) {
                        uploadSelectedFiles()
                    } else {
                        // No files to upload, complete submission
                        completeSubmission()
                    }
                } else {
                    isUploading = false
                    showLoading(false)
                    showToast("Error: ${response.getString("error")}")
                }
            },
            { error ->
                isUploading = false
                showLoading(false)
                showToast("Network error. Please try again.")
                Log.e("ClinicalNew", "Create error: ${error.message}")
            }
        ) {
            override fun getHeaders(): MutableMap<String, String> {
                val headers = HashMap<String, String>()
                headers["Content-Type"] = "application/json"
                headers["Accept"] = "application/json"
                authToken?.let {
                    headers["Authorization"] = "Bearer $it"
                }
                // ✅ Also include faculty_id in headers for consistency
                headers["faculty_id"] = facultyId.toString()
                return headers
            }
        }

        // Add request to queue
        requestQueue.add(request)
    }

    private fun uploadSelectedFiles() {
        if (createdClinicalId == 0) {
            showToast("Failed to get clinical experience ID")
            isUploading = false
            showLoading(false)
            return
        }

        // Update UI to show file upload progress
        submitButton.text = "Uploading files... (0/${selectedFiles.size})"
        progressBar.max = selectedFiles.size * 100
        progressBar.progress = 0
        progressBar.isIndeterminate = false

        var completedUploads = 0
        var failedUploads = 0

        // Upload each file sequentially
        selectedFiles.forEachIndexed { index, file ->
            uploadSingleFile(file, index) { success ->
                completedUploads++

                if (!success) {
                    failedUploads++
                }

                progressBar.progress = completedUploads * 100
                submitButton.text = "Uploading files... ($completedUploads/${selectedFiles.size})"

                if (completedUploads == selectedFiles.size) {
                    // All files processed
                    if (failedUploads > 0) {
                        showToast("Upload completed with $failedUploads failed files")
                    } else {
                        showToast("All files uploaded successfully!")
                    }
                    completeSubmission()
                }
            }
        }
    }

    private fun uploadSingleFile(
        file: SelectedFile,
        index: Int,
        onComplete: (Boolean) -> Unit
    ) {
        val url = "https://nursync.online/api/v1/ClinicalExperience/CI_clinical_experience.php?action=upload_attachment"

        try {
            val inputStream = requireContext().contentResolver.openInputStream(file.uri)
            val bytes = inputStream?.readBytes()
            inputStream?.close()

            if (bytes == null) {
                onComplete(false)
                return
            }

            // Create multipart request
            val multipartRequest = object : VolleyMultipartRequest(
                Request.Method.POST, url,
                { response ->
                    try {
                        val responseString = String(response.data, StandardCharsets.UTF_8)
                        val jsonResponse = JSONObject(responseString)

                        if (jsonResponse.getBoolean("success")) {
                            Log.d("FileUpload", "Upload successful: ${file.displayName}")
                            onComplete(true)
                        } else {
                            Log.e("FileUpload", "Upload failed: ${jsonResponse.getString("error")}")
                            onComplete(false)
                        }
                    } catch (e: Exception) {
                        Log.e("FileUpload", "Failed to parse response: ${e.message}")
                        onComplete(false)
                    }
                },
                { error ->
                    Log.e("FileUpload", "Upload failed: ${error.message}")
                    onComplete(false)
                }
            ) {
                override fun getByteData(): Map<String, DataPart> {
                    val params = HashMap<String, DataPart>()

                    // Get file extension from mime type
                    val extension = when {
                        file.mimeType.contains("image/jpeg") -> "jpg"
                        file.mimeType.contains("image/png") -> "png"
                        file.mimeType.contains("image/gif") -> "gif"
                        file.mimeType.contains("image/webp") -> "webp"
                        file.mimeType.contains("video/mp4") -> "mp4"
                        file.mimeType.contains("video/mov") -> "mov"
                        file.mimeType.contains("video/avi") -> "avi"
                        file.mimeType.contains("video/webm") -> "webm"
                        else -> {
                            // Try to get extension from filename
                            val lastDot = file.displayName.lastIndexOf('.')
                            if (lastDot != -1) file.displayName.substring(lastDot + 1) else "file"
                        }
                    }

                    val fileName = "file_${System.currentTimeMillis()}_$index.$extension"

                    params["file"] = DataPart(fileName, bytes, file.mimeType)
                    return params
                }

                override fun getParams(): MutableMap<String, String> {
                    val params = HashMap<String, String>()
                    params["clinical_experience_id"] = createdClinicalId.toString()
                    params["caption"] = file.displayName
                    params["is_primary"] = if (index == 0) "1" else "0" // First file is primary
                    // ✅ Include faculty_id for ownership validation
                    params["faculty_id"] = facultyId.toString()
                    return params
                }

                // ✅ Add headers for authentication
                override fun getHeaders(): MutableMap<String, String> {
                    val headers = HashMap<String, String>()
                    authToken?.let {
                        headers["Authorization"] = "Bearer $it"
                    }
                    headers["faculty_id"] = facultyId.toString()
                    return headers
                }
            }

            requestQueue.add(multipartRequest)

        } catch (e: Exception) {
            Log.e("FileUpload", "Error preparing file: ${e.message}")
            onComplete(false)
        }
    }

    private fun completeSubmission() {
        isUploading = false
        showLoading(false)
        showToast("Clinical experience created successfully!")
        clearForm()

        // Navigate back after a short delay
        Handler(Looper.getMainLooper()).postDelayed({
            parentFragmentManager.popBackStack()
        }, 1500)
    }

    private fun showLoading(show: Boolean) {
        progressBar.visibility = if (show) View.VISIBLE else View.GONE

        // Only show indeterminate during initial save
        if (show && selectedFiles.isEmpty()) {
            progressBar.isIndeterminate = true
            submitButton.text = "Saving..."
        } else if (show) {
            // For file upload, we show determinate progress
            progressBar.isIndeterminate = false
        }

        submitButton.isEnabled = !show
        uploadButton.isEnabled = !show
        storyTitle.isEnabled = !show
        wardSpinner.isEnabled = !show
        shortSummary.isEnabled = !show
        fullStory.isEnabled = !show
        keyTakeaways.isEnabled = !show
        draftRadio.isEnabled = !show
        publishedRadio.isEnabled = !show

        if (!show) {
            submitButton.text = "Save Clinical Experience Story"
        }
    }

    private fun clearForm() {
        storyTitle.text.clear()
        wardSpinner.setSelection(0)
        shortSummary.text.clear()
        fullStory.text.clear()
        keyTakeaways.text.clear()
        publishedRadio.isChecked = true
        selectedFiles.clear()
        selectedFilesContainer.removeAllViews()
        updateFileSelectionUI()
    }

    private fun showToast(message: String) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        fun newInstance(): ClinicalExperienceNewFragment {
            return ClinicalExperienceNewFragment()
        }
    }

    // Data class for better file organization
    private data class SelectedFile(
        val uri: Uri,
        val displayName: String,
        val mimeType: String,
        val size: Long
    )
}

// Custom Volley Multipart Request class
abstract class VolleyMultipartRequest(
    method: Int,
    url: String,
    private val listener: Response.Listener<NetworkResponse>,
    errorListener: Response.ErrorListener
) : Request<NetworkResponse>(method, url, errorListener) {

    private val boundary = "apiclient-" + System.currentTimeMillis()
    private val lineEnd = "\r\n"
    private val twoHyphens = "--"

    override fun getHeaders(): MutableMap<String, String> {
        val headers = HashMap<String, String>()
        headers["Content-Type"] = "multipart/form-data; boundary=$boundary"
        return headers
    }

    @Throws(AuthFailureError::class)
    override fun getBodyContentType(): String {
        return "multipart/form-data; boundary=$boundary"
    }

    override fun parseNetworkResponse(response: NetworkResponse?): Response<NetworkResponse> {
        return Response.success(response, HttpHeaderParser.parseCacheHeaders(response))
    }

    override fun deliverResponse(response: NetworkResponse) {
        listener.onResponse(response)
    }

    @Throws(AuthFailureError::class)
    override fun getBody(): ByteArray {
        val bos = ByteArrayOutputStream()
        val dos = DataOutputStream(bos)

        try {
            // Populate text payload
            val params = params
            if (params != null && params.isNotEmpty()) {
                for ((key, value) in params) {
                    buildTextPart(dos, key, value)
                }
            }

            // Populate data payload
            val data = getByteData()
            if (data != null && data.isNotEmpty()) {
                for (entry in data.entries) {
                    buildDataPart(dos, entry.value, entry.key)
                }
            }

            // Close multipart form data
            dos.writeBytes(twoHyphens + boundary + twoHyphens + lineEnd)
            return bos.toByteArray()
        } catch (e: IOException) {
            Log.e("MultipartRequest", "Error building request body: ${e.message}")
        }
        return bos.toByteArray()
    }

    @Throws(IOException::class)
    private fun buildTextPart(dataOutputStream: DataOutputStream, parameterName: String, parameterValue: String) {
        dataOutputStream.writeBytes(twoHyphens + boundary + lineEnd)
        dataOutputStream.writeBytes("Content-Disposition: form-data; name=\"$parameterName\"$lineEnd")
        dataOutputStream.writeBytes(lineEnd)
        dataOutputStream.writeBytes(parameterValue + lineEnd)
    }

    @Throws(IOException::class)
    private fun buildDataPart(
        dataOutputStream: DataOutputStream,
        dataFile: DataPart,
        inputName: String
    ) {
        dataOutputStream.writeBytes(twoHyphens + boundary + lineEnd)
        dataOutputStream.writeBytes(
            "Content-Disposition: form-data; name=\"$inputName\"; filename=\"${dataFile.fileName}\"$lineEnd"
        )
        dataOutputStream.writeBytes("Content-Type: ${dataFile.type}$lineEnd")
        dataOutputStream.writeBytes("Content-Transfer-Encoding: binary$lineEnd")
        dataOutputStream.writeBytes(lineEnd)

        val fileBytes = dataFile.content
        dataOutputStream.write(fileBytes)

        dataOutputStream.writeBytes(lineEnd)
    }

    // Changed from abstract property to abstract function
    abstract fun getByteData(): Map<String, DataPart>?

    data class DataPart(
        val fileName: String,
        val content: ByteArray,
        val type: String = "image/jpeg"
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (javaClass != other?.javaClass) return false

            other as DataPart

            if (fileName != other.fileName) return false
            if (!content.contentEquals(other.content)) return false
            if (type != other.type) return false

            return true
        }

        override fun hashCode(): Int {
            var result = fileName.hashCode()
            result = 31 * result + content.contentHashCode()
            result = 31 * result + type.hashCode()
            return result
        }
    }
}