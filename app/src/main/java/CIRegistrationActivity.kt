package com.example.nursync

import android.content.Intent
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

class CIRegistrationActivity : AppCompatActivity() {

    private lateinit var registrationData: RegistrationData

    // Declare UI elements
    private lateinit var editTextName: TextInputEditText
    private lateinit var editTextEmail: TextInputEditText
    private lateinit var editTextFacultyID: TextInputEditText
    private lateinit var spinnerNurseType: AutoCompleteTextView // ADD THIS
    private lateinit var editTextPassword: TextInputEditText
    private lateinit var editTextConfirmPassword: TextInputEditText
    private lateinit var buttonNext: MaterialButton
    private lateinit var textViewSignIn: TextView
    private lateinit var textViewStudentRegistration: TextView

    // TextInputLayouts for error handling
    private lateinit var nameInputLayout: TextInputLayout
    private lateinit var emailInputLayout: TextInputLayout
    private lateinit var facultyIDInputLayout: TextInputLayout
    private lateinit var nurseTypeInputLayout: TextInputLayout
    private lateinit var passwordInputLayout: TextInputLayout
    private lateinit var confirmPasswordInputLayout: TextInputLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.ci_registration)

        registrationData = RegistrationData()

        // Initialize UI elements
        initializeViews()

        setupClickListeners()
    }

    private fun initializeViews() {
        // EditTexts
        editTextName = findViewById(R.id.editTextName)
        editTextEmail = findViewById(R.id.editTextEmail)
        editTextFacultyID = findViewById(R.id.editTextFacultyID)
        editTextPassword = findViewById(R.id.editTextPassword)
        editTextConfirmPassword = findViewById(R.id.editTextConfirmPassword)

        // Spinner
        spinnerNurseType = findViewById(R.id.spinnerNurseType) // ADD THIS

        // Buttons and TextViews
        buttonNext = findViewById(R.id.buttonNext)
        textViewSignIn = findViewById(R.id.textViewSignIn)
        textViewStudentRegistration = findViewById(R.id.textViewStudentRegistration)

        // TextInputLayouts - FIXED EMAIL ID
        nameInputLayout = findViewById(R.id.nameInputLayout)
        emailInputLayout = findViewById(R.id.EmailInputLayout) // CHANGED FROM EnameInputLayout
        facultyIDInputLayout = findViewById(R.id.FacultyIDInputLayout)
        nurseTypeInputLayout = findViewById(R.id.nurseTypeInputLayout) // NOW EXISTS
        passwordInputLayout = findViewById(R.id.passwordInputLayout)
        confirmPasswordInputLayout = findViewById(R.id.confirmPasswordInputLayout)

        // Set up nurse type dropdown
        setupNurseTypeDropdown()
    }

    private fun setupNurseTypeDropdown() {
        val nurseTypes = resources.getStringArray(R.array.nurse_types)
        val adapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, nurseTypes)
        spinnerNurseType.setAdapter(adapter)

        // Optional: Set default selection or hint
        spinnerNurseType.hint = "Select nurse type"
    }

    private fun setupClickListeners() {
        // Next button click
        buttonNext.setOnClickListener {
            if (validateForm()) {
                saveFormData()
                navigateToNextScreen()
            }
        }

        // Sign in link
        textViewSignIn.setOnClickListener {
            val intent = Intent(this, sn_login::class.java)
            startActivity(intent)
            finish() // Optional: close current activity
        }

        // Student registration link
        textViewStudentRegistration.setOnClickListener {
            val intent = Intent(this, SnRegistrationActivity::class.java)
            startActivity(intent)
            finish() // Optional: close current activity
        }
    }

    private fun validateForm(): Boolean {
        // Get all input values
        val fullName = editTextName.text.toString().trim()
        val email = editTextEmail.text.toString().trim()
        val facultyId = editTextFacultyID.text.toString().trim()
        val nurseType = spinnerNurseType.text.toString().trim() // ADD THIS
        val password = editTextPassword.text.toString().trim()
        val confirmPassword = editTextConfirmPassword.text.toString().trim()

        // Validate each field
        if (fullName.isEmpty()) {
            nameInputLayout.error = "Full name is required"
            return false
        }
        nameInputLayout.error = null

        if (email.isEmpty() || !android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            emailInputLayout.error = "Valid email is required"
            return false
        }
        emailInputLayout.error = null

        if (facultyId.isEmpty()) {
            facultyIDInputLayout.error = "Faculty ID is required"
            return false
        }
        facultyIDInputLayout.error = null

        // Check if nurse type is selected
        if (nurseType.isEmpty() || nurseType == "Select nurse type") {
            nurseTypeInputLayout.error = "Please select nurse type"
            return false
        }
        nurseTypeInputLayout.error = null

        if (password.isEmpty() || password.length < 6) {
            passwordInputLayout.error = "Password must be at least 6 characters"
            return false
        }
        passwordInputLayout.error = null

        if (confirmPassword.isEmpty() || password != confirmPassword) {
            confirmPasswordInputLayout.error = "Passwords do not match"
            return false
        }
        confirmPasswordInputLayout.error = null

        return true
    }

    private fun saveFormData() {
        registrationData.fullName = editTextName.text.toString().trim()
        registrationData.email = editTextEmail.text.toString().trim()
        registrationData.facultyId = editTextFacultyID.text.toString().trim()
        registrationData.nurseType = spinnerNurseType.text.toString().trim() // ADD THIS
        registrationData.password = editTextPassword.text.toString().trim()
    }

    private fun navigateToNextScreen() {
        val intent = Intent(this, NextCIRegistrationActivity::class.java).apply {
            putExtra("registrationData", registrationData)
        }
        startActivity(intent)
    }

    // Data class to hold registration information
    data class RegistrationData(
        var fullName: String = "",
        var email: String = "",
        var facultyId: String = "",
        var nurseType: String = "",
        var password: String = "",
        var cardDensity: String = "standard", // Default value
        var profileImage: String? = null,
        var idFilePath: String? = null
    ) : java.io.Serializable
}