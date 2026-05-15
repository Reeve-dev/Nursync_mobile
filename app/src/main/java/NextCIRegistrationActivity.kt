package com.example.nursync

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Log
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import cn.pedant.SweetAlert.SweetAlertDialog
import com.google.android.material.button.MaterialButton
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class NextCIRegistrationActivity : AppCompatActivity() {

    private lateinit var registrationData: CIRegistrationActivity.RegistrationData
    private var selectedFileUri: Uri? = null
    private var selectedFileName: String? = null

    // UI elements
    private lateinit var textChosenFile: TextView
    private lateinit var buttonCreateAccount: MaterialButton
    private lateinit var textViewSignIn: TextView
    private lateinit var textViewStudentRegistration: TextView

    companion object {
        private const val PICK_FILE_REQUEST_CODE = 100
        private const val MAX_FILE_SIZE = 8 * 1024 * 1024 // 8MB
        private val ALLOWED_MIME_TYPES = arrayOf(
            "application/pdf",
            "image/jpeg",
            "image/jpg",
            "image/png"
        )

        // Update this URL to match your server
        // For Android Emulator (local XAMPP/WAMP):
        private const val SERVER_URL = "https://nursync.online/api/ci_registration.php"

    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.next_ci_registration)

        // Get registration data from previous screen
        registrationData = intent.getSerializableExtra("registrationData")
                as CIRegistrationActivity.RegistrationData

        // Initialize UI elements
        initializeViews()

        setupClickListeners()
    }

    private fun initializeViews() {
        textChosenFile = findViewById(R.id.textChosenFile)
        buttonCreateAccount = findViewById(R.id.buttonCreateAccount)
        textViewSignIn = findViewById(R.id.textViewSignIn)
        textViewStudentRegistration = findViewById(R.id.textViewStudentRegistration)
    }

    private fun setupClickListeners() {
        // File picker container click
        textChosenFile.setOnClickListener {
            openFilePicker()
        }

        // Create Account button click
        buttonCreateAccount.setOnClickListener {
            if (validateForm()) {
                uploadFileAndRegister()
            }
        }

        // Sign in link
        // Sign in link
        textViewSignIn.setOnClickListener {
            val intent = Intent(this, sn_login::class.java)
            startActivity(intent)
            finish() // Optional: close current activity
        }

        // Student registration link
        textViewStudentRegistration.setOnClickListener {
            Toast.makeText(this, "Navigate to Student Registration", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openFilePicker() {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "*/*"
            addCategory(Intent.CATEGORY_OPENABLE)
            putExtra(Intent.EXTRA_MIME_TYPES, ALLOWED_MIME_TYPES)
        }

        startActivityForResult(
            Intent.createChooser(intent, "Select Faculty ID Document (PDF or Image)"),
            PICK_FILE_REQUEST_CODE
        )
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == PICK_FILE_REQUEST_CODE && resultCode == Activity.RESULT_OK) {
            data?.data?.let { uri ->
                handleSelectedFile(uri)
            }
        }
    }

    private fun handleSelectedFile(uri: Uri) {
        try {
            // Get file info
            val cursor = contentResolver.query(uri, null, null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    val displayNameIndex = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = it.getColumnIndex(OpenableColumns.SIZE)

                    selectedFileName = it.getString(displayNameIndex)
                    val fileSize = it.getLong(sizeIndex)

                    // Check file size
                    if (fileSize > MAX_FILE_SIZE) {
                        Toast.makeText(this, "File must be less than 8MB", Toast.LENGTH_LONG).show()
                        resetFileSelection()
                        return
                    }

                    // Check file type by extension
                    selectedFileName?.let { fileName ->
                        val fileExtension = fileName.substringAfterLast('.', "").lowercase()
                        if (!isValidFileExtension(fileExtension)) {
                            Toast.makeText(this, "Only PDF, JPG, JPEG, PNG files are allowed", Toast.LENGTH_LONG).show()
                            resetFileSelection()
                            return
                        }
                    }

                    // Update UI
                    selectedFileUri = uri
                    textChosenFile.text = "Selected: $selectedFileName"
                }
            }
        } catch (e: Exception) {
            Log.e("FilePicker", "Error handling file", e)
            Toast.makeText(this, "Error selecting file", Toast.LENGTH_SHORT).show()
            resetFileSelection()
        }
    }

    private fun isValidFileExtension(extension: String): Boolean {
        return extension in setOf("pdf", "jpg", "jpeg", "png")
    }

    private fun getMimeTypeFromExtension(extension: String): String {
        return when (extension.lowercase()) {
            "pdf" -> "application/pdf"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            else -> "application/octet-stream"
        }
    }

    private fun resetFileSelection() {
        selectedFileUri = null
        selectedFileName = null
        textChosenFile.text = "Choose File No file chosen"
    }

    private fun validateForm(): Boolean {
        if (selectedFileUri == null) {
            Toast.makeText(this, "Please select Faculty ID document", Toast.LENGTH_LONG).show()
            return false
        }
        return true
    }

    private fun uploadFileAndRegister() {
        if (selectedFileUri == null) return

        // Show loading state
        buttonCreateAccount.isEnabled = false
        buttonCreateAccount.text = "Creating Account..."

        Thread {
            try {
                // Create a temporary file from URI
                val inputStream = contentResolver.openInputStream(selectedFileUri!!)
                val tempFile = File.createTempFile("faculty_id_", ".tmp", cacheDir)
                FileOutputStream(tempFile).use { outputStream ->
                    inputStream?.copyTo(outputStream)
                }

                // Get file extension and MIME type
                val fileExtension = selectedFileName?.substringAfterLast('.', "")?.lowercase() ?: ""
                val mimeType = getMimeTypeFromExtension(fileExtension)

                // Prepare multipart request
                val requestBody = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("full_name", registrationData.fullName)
                    .addFormDataPart("nurse_type", registrationData.nurseType)
                    .addFormDataPart("email", registrationData.email)
                    .addFormDataPart("password", registrationData.password)
                    .addFormDataPart("card_density", registrationData.cardDensity)
                    .addFormDataPart("faculty_id", registrationData.facultyId)
                    .addFormDataPart("profile_image", registrationData.profileImage ?: "")
                    .addFormDataPart(
                        "id_file",
                        selectedFileName ?: "faculty_id.$fileExtension",
                        tempFile.asRequestBody(mimeType.toMediaTypeOrNull())
                    )
                    .build()

                // Create request
                val request = Request.Builder()
                    .url(SERVER_URL)
                    .post(requestBody)
                    .build()

                // Execute request synchronously (in background thread)
                val client = OkHttpClient.Builder()
                    .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                    .writeTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                    .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                    .build()

                val response = client.newCall(request).execute()

                runOnUiThread {
                    buttonCreateAccount.isEnabled = true
                    buttonCreateAccount.text = "Create Account"

                    try {
                        val responseBody = response.body?.string()

                        if (responseBody == null) {
                            Toast.makeText(
                                this,
                                "Empty response from server",
                                Toast.LENGTH_LONG
                            ).show()
                            return@runOnUiThread
                        }

                        Log.d("Registration", "Response: $responseBody")

                        val jsonResponse = JSONObject(responseBody)
                        val status = jsonResponse.optString("status", "error")
                        val message = jsonResponse.optString("message", "Unknown error")

                        if (response.isSuccessful && status == "success") {
                            // Registration successful
                            val data = jsonResponse.optJSONObject("data")
                            data?.let {
                                val facultyId = it.optString("faculty_id", "")
                                val name = it.optString("full_name", "")

                                // Show success details with SweetAlertDialog
                                val successMessage = """
                                                Registration Successful!
                                                
                                                Faculty ID: $facultyId
                                                Name: $name
                                                Status: Pending Approval
                                                
                                                You will receive an email once your account is approved.
                                            """.trimIndent()

                                SweetAlertDialog(this, SweetAlertDialog.SUCCESS_TYPE)
                                    .setTitleText("Registration Successful ✅")
                                    .setContentText(successMessage)
                                    .setConfirmText("OK")
                                    .setConfirmClickListener { dialog ->
                                        dialog.dismissWithAnimation()
                                        navigateAfterSuccess()
                                    }
                                    .show()
                            }
                        }
                        else {
                            // Registration failed
                            val errorDetail = jsonResponse.optString("detail", "")
                            val errorMessage = if (errorDetail.isNotEmpty()) {
                                "$message\n$errorDetail"
                            } else {
                                message
                            }

                            Toast.makeText(
                                this,
                                errorMessage,
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    } catch (e: Exception) {
                        Log.e("Registration", "Error parsing response", e)
                        Toast.makeText(
                            this,
                            "Error: ${e.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }

                // Delete temporary file
                tempFile.delete()

            } catch (e: IOException) {
                runOnUiThread {
                    buttonCreateAccount.isEnabled = true
                    buttonCreateAccount.text = "Create Account"
                    Toast.makeText(
                        this,
                        "Network error: ${e.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    buttonCreateAccount.isEnabled = true
                    buttonCreateAccount.text = "Create Account"
                    Toast.makeText(
                        this,
                        "Error: ${e.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }.start()
    }

    private fun navigateAfterSuccess() {
        // Clear the activity stack and go to login screen
        val intent = Intent(this, sn_login::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK
        startActivity(intent)
        finish()
    }
}