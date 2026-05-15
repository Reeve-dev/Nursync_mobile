package com.example.nursync

import android.Manifest
import android.app.Activity
import android.content.ContentResolver
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import cn.pedant.SweetAlert.SweetAlertDialog
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

class SnRegistrationActivity : AppCompatActivity() {

    // Data model class
    data class RegistrationData(
        var name: String = "",
        var email: String = "",
        var studentId: String = "",  // For OCR verification
        var password: String = "",
        var confirmPassword: String = "",
        var regcardUri: Uri? = null,
        var regcardFile: File? = null
        // No semester or year level - they come from OCR
    )

    // UI Components for Step 1
    private lateinit var editTextName: EditText
    private lateinit var editTextEmail: EditText
    private lateinit var editTextStudentId: EditText
    private lateinit var editTextPassword: EditText
    private lateinit var editTextConfirmPassword: EditText
    private lateinit var buttonNext: com.google.android.material.button.MaterialButton

    // UI Components for Step 2
    private lateinit var textChosenFile: TextView
    private lateinit var filePickerContainer: LinearLayout
    private lateinit var buttonCreateAccount: com.google.android.material.button.MaterialButton

    // Registration data
    private val registrationData = RegistrationData()

    // File picker constants
    private val REQUEST_SELECT_REGCARD = 100
    private val REQUEST_PERMISSIONS = 101

    // HTTP client with timeout
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val FORM_DATA = "multipart/form-data".toMediaType()

    // API URLs
    private val BASE_URL = "https://nursync.online/api/"
    private val REGISTER_URL = "${BASE_URL}sn_register_upload.php"

    // Supported MIME types
    private val SUPPORTED_MIME_TYPES = arrayOf(
        "image/*",           // All images
        "application/pdf",   // PDF files
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Check which screen to show
        if (intent.getBooleanExtra("isStep2", false)) {
            // Show registration card upload screen
            setContentView(R.layout.next_sn_registration)
            setupStep2()
        } else {
            // Show personal info screen (default)
            setContentView(R.layout.sn_registration)
            setupStep1()
        }
    }

    private fun setupStep1() {
        // Initialize UI components for Step 1
        editTextName = findViewById(R.id.editTextName)
        editTextEmail = findViewById(R.id.editTextEmail)
        editTextStudentId = findViewById(R.id.editTextFacultyID)
        editTextPassword = findViewById(R.id.editTextPassword)
        editTextConfirmPassword = findViewById(R.id.editTextConfirmPassword)
        buttonNext = findViewById(R.id.buttonNext)

        // Setup click listeners
        findViewById<TextView>(R.id.textViewSignIn).setOnClickListener {
            // Go to login activity
            val intent = Intent(this, SnRealLoginActivity::class.java)
            startActivity(intent)
        }

        findViewById<TextView>(R.id.textViewStudentRegistration).setOnClickListener {
            // Handle student registration link
            Toast.makeText(this, "Student registration feature coming soon", Toast.LENGTH_SHORT).show()
        }

        buttonNext.setOnClickListener {
            if (validateStep1()) {
                // Save data and go to Step 2
                saveStep1Data()
                val intent = Intent(this, SnRegistrationActivity::class.java)
                intent.putExtra("isStep2", true)
                startActivity(intent)
            }
        }
    }

    private fun setupStep2() {
        // Initialize UI components for Step 2
        textChosenFile = findViewById(R.id.textChosenFile)
        buttonCreateAccount = findViewById(R.id.buttonCreateAccount)
        filePickerContainer = findViewById(R.id.filePickerContainer)

        // Setup click listeners
        filePickerContainer.setOnClickListener {
            selectRegistrationCard()
        }

        buttonCreateAccount.setOnClickListener {
            if (validateStep2()) {
                uploadRegistration()
            }
        }

        // Initially disable create account button until file is selected
        buttonCreateAccount.isEnabled = false

        // Load registration data from Step 1
        loadRegistrationData()
    }

    private fun validateStep1(): Boolean {
        var isValid = true

        // Validate name
        val name = editTextName.text.toString().trim()
        if (name.isEmpty()) {
            editTextName.error = "Name is required"
            isValid = false
        } else {
            registrationData.name = name
        }

        // Validate email
        val email = editTextEmail.text.toString().trim()
        if (email.isEmpty()) {
            editTextEmail.error = "Email is required"
            isValid = false
        } else if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            editTextEmail.error = "Invalid email format"
            isValid = false
        } else {
            registrationData.email = email
        }

        // Validate student ID
        val studentId = editTextStudentId.text.toString().trim()
        if (studentId.isEmpty()) {
            editTextStudentId.error = "Student ID is required"
            isValid = false
        } else {
            registrationData.studentId = studentId
        }

        // Validate password
        val password = editTextPassword.text.toString()
        if (password.length < 6) {
            editTextPassword.error = "Password must be at least 6 characters"
            isValid = false
        } else {
            registrationData.password = password
        }

        // Validate confirm password
        val confirmPassword = editTextConfirmPassword.text.toString()
        if (confirmPassword != password) {
            editTextConfirmPassword.error = "Passwords do not match"
            isValid = false
        } else {
            registrationData.confirmPassword = confirmPassword
        }

        return isValid
    }

    private fun saveStep1Data() {
        // Save to SharedPreferences
        val sharedPref = getSharedPreferences("registration", MODE_PRIVATE)
        with(sharedPref.edit()) {
            putString("name", registrationData.name)
            putString("email", registrationData.email)
            putString("studentId", registrationData.studentId)
            putString("password", registrationData.password)
            apply()
        }
    }

    private fun loadRegistrationData() {
        // Load data from SharedPreferences
        val sharedPref = getSharedPreferences("registration", MODE_PRIVATE)
        registrationData.name = sharedPref.getString("name", "") ?: ""
        registrationData.email = sharedPref.getString("email", "") ?: ""
        registrationData.studentId = sharedPref.getString("studentId", "") ?: ""
        registrationData.password = sharedPref.getString("password", "") ?: ""
    }

    private fun validateStep2(): Boolean {
        if (registrationData.regcardFile == null && registrationData.regcardUri == null) {
            Toast.makeText(this, "Please select registration card file", Toast.LENGTH_SHORT).show()
            return false
        }

        // Validate file size (max 10MB as per PHP)
        val file = registrationData.regcardFile
        if (file != null) {
            val fileSizeMB = file.length() / (1024 * 1024)
            if (fileSizeMB > 10) {
                Toast.makeText(this, "File too large. Maximum size is 10MB", Toast.LENGTH_LONG).show()
                return false
            }
        }

        return true
    }

    private fun selectRegistrationCard() {
        // For Android 11+, use the modern file picker without permissions
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            openModernFilePicker()
        } else {
            // For older versions, check if we need storage permission
            checkAndRequestStoragePermission()
        }
    }

    private fun openModernFilePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, SUPPORTED_MIME_TYPES)
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, false)
        }

        startActivityForResult(intent, REQUEST_SELECT_REGCARD)
    }

    private fun checkAndRequestStoragePermission() {
        // For Android < 11, we need READ_EXTERNAL_STORAGE permission
        if (ContextCompat.checkSelfPermission(this,
                Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {

            ActivityCompat.requestPermissions(this,
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE),
                REQUEST_PERMISSIONS
            )
        } else {
            openLegacyFilePicker()
        }
    }

    private fun openLegacyFilePicker() {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, SUPPORTED_MIME_TYPES)
            addCategory(Intent.CATEGORY_OPENABLE)
        }

        val chooser = Intent.createChooser(intent, "Select Registration Card File")
        startActivityForResult(chooser, REQUEST_SELECT_REGCARD)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (resultCode == Activity.RESULT_OK && requestCode == REQUEST_SELECT_REGCARD) {
            data?.data?.let { uri ->
                handleSelectedFile(uri)
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == REQUEST_PERMISSIONS) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                openLegacyFilePicker()
            } else {
                Toast.makeText(this,
                    "Storage permission is required to select files",
                    Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun handleSelectedFile(uri: Uri) {
        try {
            val file = createFileFromUri(uri)
            if (file != null && file.length() > 0) {
                registrationData.regcardUri = uri
                registrationData.regcardFile = file

                // Update UI with file info
                val fileName = getFileName(uri)
                val fileSize = formatFileSize(file.length())
                textChosenFile.text = "Selected: $fileName ($fileSize)"

                // Enable create account button
                buttonCreateAccount.isEnabled = true
                Toast.makeText(this, "Registration file selected successfully", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Failed to load file or file is empty", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
            Log.e("Registration", "Error handling file", e)
        }
    }

    private fun getFileName(uri: Uri): String {
        return try {
            var fileName = "Unknown"
            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && nameIndex != -1) {
                    fileName = cursor.getString(nameIndex)
                }
            }
            fileName
        } catch (e: Exception) {
            uri.lastPathSegment ?: "registration_card"
        }
    }

    private fun formatFileSize(size: Long): String {
        return when {
            size < 1024 -> "$size B"
            size < 1024 * 1024 -> "${size / 1024} KB"
            else -> "${size / (1024 * 1024)} MB"
        }
    }

    private fun createFileFromUri(uri: Uri): File? {
        return try {
            val contentResolver: ContentResolver = contentResolver
            val inputStream: InputStream? = contentResolver.openInputStream(uri)

            // Create a temporary file with appropriate extension
            val timeStamp: String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val mimeType = contentResolver.getType(uri) ?: ""
            val extension = getFileExtension(mimeType)
            val fileName = "regcard_${timeStamp}.$extension"

            val storageDir: File? = cacheDir
            val file = File(storageDir, fileName)

            // Copy file content
            inputStream?.use { input ->
                FileOutputStream(file).use { output ->
                    input.copyTo(output)
                }
            }

            file
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun getFileExtension(mimeType: String): String {
        return when {
            mimeType.startsWith("image/") -> {
                when (mimeType) {
                    "image/jpeg" -> "jpg"
                    "image/png" -> "png"
                    "image/gif" -> "gif"
                    else -> "jpg"
                }
            }
            mimeType == "application/pdf" -> "pdf"
            else -> "dat"
        }
    }

    private fun uploadRegistration() {
        if (registrationData.regcardFile == null) {
            Toast.makeText(this, "Please select registration card first", Toast.LENGTH_SHORT).show()
            return
        }

        // Check network connectivity
        if (!isNetworkAvailable()) {
            SweetAlertDialog(this, SweetAlertDialog.ERROR_TYPE)
                .setTitleText("No Internet Connection")
                .setContentText("Please check your network and try again.")
                .setConfirmText("OK")
                .show()

            return
        }

        // Show loading
        buttonCreateAccount.isEnabled = false
        buttonCreateAccount.text = "Uploading..."

        // IMPORTANT: Parameters MUST match PHP exactly
        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("name", registrationData.name)  // For OCR verification
            .addFormDataPart("email", registrationData.email)  // For account
            .addFormDataPart("password", registrationData.password)  // For account
            .addFormDataPart("id_number", registrationData.studentId)  // For OCR verification
            .addFormDataPart(
                "regcard_file",
                "registration_card_${System.currentTimeMillis()}.jpg",
                registrationData.regcardFile!!.asRequestBody("image/jpeg".toMediaType())
            )
            .build()

        // Log what we're sending
        Log.d("UPLOAD_DEBUG", "Sending to: $REGISTER_URL")
        Log.d("UPLOAD_DEBUG", "Name: ${registrationData.name}")
        Log.d("UPLOAD_DEBUG", "Email: ${registrationData.email}")
        Log.d("UPLOAD_DEBUG", "Student ID: ${registrationData.studentId}")
        Log.d("UPLOAD_DEBUG", "File: ${registrationData.regcardFile?.name ?: "No file"}")

        val request = Request.Builder()
            .url(REGISTER_URL)
            .post(requestBody)
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    buttonCreateAccount.isEnabled = true
                    buttonCreateAccount.text = "Create Account"
                    Toast.makeText(this@SnRegistrationActivity,
                        "Network error: ${e.message}", Toast.LENGTH_LONG).show()
                    Log.e("UPLOAD_DEBUG", "Network error", e)
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val responseBody = response.body?.string()
                val statusCode = response.code

                runOnUiThread {
                    Log.d("UPLOAD_DEBUG", "Response Code: $statusCode")
                    Log.d("UPLOAD_DEBUG", "Response Body: $responseBody")

                    buttonCreateAccount.isEnabled = true
                    buttonCreateAccount.text = "Create Account"

                    try {
                        if (responseBody.isNullOrEmpty()) {
                            Toast.makeText(this@SnRegistrationActivity,
                                "Empty response from server", Toast.LENGTH_LONG).show()
                            return@runOnUiThread
                        }

                        val json = JSONObject(responseBody)
                        val status = json.getString("status")
                        val message = json.getString("message")

                        Log.d("UPLOAD_DEBUG", "Status: $status, Message: $message")

                        when (status) {
                            "success" -> {
                                // Registration successful
                                val data = json.getJSONObject("data")
                                val accountStatus = data.getString("account_status")
                                val canLogin = data.getBoolean("can_login")
                                val expiresAt = data.optString("expires_at", "")

                                // Show appropriate dialog
                                if (accountStatus == "approved" && canLogin) {  // Changed from "active" to "approved"
                                    showSuccessDialog(expiresAt)
                                } else if (accountStatus == "pending") {
                                    showPendingDialog()
                                } else {
                                    Toast.makeText(this@SnRegistrationActivity,
                                        "Account status: $accountStatus", Toast.LENGTH_LONG).show()
                                }
                            }

                            "validation_failed" -> {
                                // Registration card validation failed
                                val errorsArray = json.optJSONArray("errors")
                                val errors = if (errorsArray != null) {
                                    val list = mutableListOf<String>()
                                    for (i in 0 until errorsArray.length()) {
                                        list.add(errorsArray.getString(i))
                                    }
                                    list
                                } else {
                                    listOf("Registration card validation failed")
                                }

                                showValidationErrorDialog(errors)
                            }

                            "error" -> {
                                // General error - show details if available
                                val detail = json.optString("detail", "")
                                val missingFields = json.optJSONArray("missing_fields")

                                var errorMsg = message
                                if (detail.isNotEmpty()) {
                                    errorMsg += "\n$detail"
                                }
                                if (missingFields != null && missingFields.length() > 0) {
                                    // FIXED: Manually join JSONArray elements
                                    val missingList = mutableListOf<String>()
                                    for (i in 0 until missingFields.length()) {
                                        missingList.add(missingFields.getString(i))
                                    }
                                    errorMsg += "\nMissing: ${missingList.joinToString(", ")}"
                                }

                                Toast.makeText(this@SnRegistrationActivity,
                                    "Error: $errorMsg", Toast.LENGTH_LONG).show()
                            }
                        }
                    } catch (e: Exception) {
                        Log.e("UPLOAD_DEBUG", "Parse error: ${e.message}")
                        Log.e("UPLOAD_DEBUG", "Raw response: $responseBody")

                        // Try to show the raw response if parsing fails
                        val displayText = if (responseBody != null && responseBody.length > 200) {
                            responseBody.substring(0, 200) + "..."
                        } else {
                            responseBody ?: "No response"
                        }
                        Toast.makeText(this@SnRegistrationActivity,
                            "Server response: $displayText", Toast.LENGTH_LONG).show()
                    }
                }
            }
        })
    }

    private fun isNetworkAvailable(): Boolean {
        val connectivityManager = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val networkInfo = connectivityManager.activeNetworkInfo
        return networkInfo != null && networkInfo.isConnected
    }

    private fun showSuccessDialog(expiryDate: String) {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        val displayFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())

        val expiryText = if (expiryDate.isNotEmpty()) {
            try {
                val date = dateFormat.parse(expiryDate)
                "Your registration is valid until: ${displayFormat.format(date)}"
            } catch (e: Exception) {
                "Your account is now approved!"
            }
        } else {
            "Your account is now approved!"
        }

        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Registration Successful! 🎉")
            .setMessage("$expiryText\n\nYou can now login with your credentials.")
            .setPositiveButton("Go to Login") { dialog, _ ->
                dialog.dismiss()
                // Clear registration data
                clearRegistrationData()
                // Go to login activity
                val intent = Intent(this, SnRealLoginActivity::class.java)
                startActivity(intent)
                finish()
            }
            .setCancelable(false)
            .show()
    }

    private fun showPendingDialog() {
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Registration Submitted")
            .setMessage("Your registration has been submitted for verification. You will receive an email once your account is approved.")
            .setPositiveButton("OK") { dialog, _ ->
                dialog.dismiss()
                // Go to login activity
                val intent = Intent(this, SnRealLoginActivity::class.java)
                startActivity(intent)
                finish()
            }
            .setCancelable(false)
            .show()
    }

    private fun showValidationErrorDialog(errors: List<String>) {
        val errorMessage = errors.joinToString("\n• ", "• ")

        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Registration Card Issue")
            .setMessage("Please check your registration card:\n$errorMessage\n\nPlease upload a clear photo of your valid registration card.")
            .setPositiveButton("Re-upload") { dialog, _ ->
                dialog.dismiss()
                // Clear file selection
                registrationData.regcardFile = null
                registrationData.regcardUri = null
                textChosenFile.text = "Choose File No file chosen"
                buttonCreateAccount.isEnabled = false
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun clearRegistrationData() {
        // Clear SharedPreferences
        val sharedPref = getSharedPreferences("registration", MODE_PRIVATE)
        with(sharedPref.edit()) {
            clear()
            apply()
        }

        // Clear current registration data
        registrationData.name = ""
        registrationData.email = ""
        registrationData.studentId = ""
        registrationData.password = ""
        registrationData.confirmPassword = ""
        registrationData.regcardFile = null
        registrationData.regcardUri = null
    }
}