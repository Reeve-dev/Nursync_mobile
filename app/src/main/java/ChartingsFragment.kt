package com.example.nursync.chartings

import android.graphics.Color
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.os.Handler
import android.os.Looper
import android.text.TextWatcher
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.nursync.NewPatientDialogFragment
import com.example.nursync.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputLayout
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedWriter
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import cn.pedant.SweetAlert.SweetAlertDialog

class ChartingsFragment : Fragment(),
    ChartingsAdapter.Listener,
    NewPatientDialogFragment.Listener {

    override fun onPatientSaved() {
        // After saving a new patient, refresh list
        loadFromApi()
    }

    private lateinit var rvPatients: RecyclerView
    private lateinit var tilSearch: TextInputLayout
    private lateinit var etSearch: MaterialAutoCompleteTextView
    private lateinit var autoUnit: MaterialAutoCompleteTextView
    private lateinit var autoStatus: MaterialAutoCompleteTextView
    private lateinit var tvEmpty: TextView
    private lateinit var btnNewPatient: MaterialButton
    private lateinit var btnArchives: MaterialButton

    private lateinit var adapter: ChartingsAdapter
    private val allPatients = mutableListOf<ChartingPatient>()

    private val apiUrl = "https://nursync.online/api/v1/chartings/chartings_patients_list.php"
    private val archiveUrl = "https://nursync.online/api/v1/chartings/chartings_patients_archive.php"

    private var facultyId: Int = 0
    private var containerId: Int = 0

    private lateinit var wardOptions: List<String>

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? = inflater.inflate(R.layout.fragment_chartings, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        rvPatients = view.findViewById(R.id.rvPatients)
        tilSearch = view.findViewById(R.id.tilSearch)
        etSearch = view.findViewById(R.id.etSearch)
        autoUnit = view.findViewById(R.id.autoUnit)
        autoStatus = view.findViewById(R.id.autoStatus)
        tvEmpty = view.findViewById(R.id.tvEmpty)
        btnNewPatient = view.findViewById(R.id.btnNewPatient)
        btnArchives = view.findViewById(R.id.btnArchives)

        (view.parent as? ViewGroup)?.let { parent ->
            containerId = parent.id
        }

        // ============ OPTIMIZED: Get faculty_id from SharedPreferences ============
        val prefs = requireContext().getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)

        // Debug: Show all stored preferences
        debugSharedPreferences(prefs)

        // 1. LOGIN CHECK - Must be logged in (check multiple possible keys)
        val isLoggedIn = prefs.getBoolean("isLoggedIn", false) ||
                prefs.getBoolean("is_logged_in", false) ||
                prefs.getBoolean("KEY_IS_LOGGED_IN", false)

        if (!isLoggedIn) {
            Toast.makeText(requireContext(), "Please login first", Toast.LENGTH_LONG).show()

            // Optional: Redirect to login screen
            activity?.run {
                val intent = Intent(this, Class.forName("com.example.nursync.sn_login"))
                startActivity(intent)
                finish()
            }
            return
        }

        // 2. GET FACULTY_ID - Try multiple possible keys
        facultyId = when {
            // First try the specific key from login
            prefs.contains("faculty_id") -> prefs.getInt("faculty_id", 0)
            prefs.contains("KEY_USER_ID") -> prefs.getInt("KEY_USER_ID", 0)
            prefs.contains("userId") -> prefs.getInt("userId", 0)
            prefs.contains("user_id") -> prefs.getInt("user_id", 0)

            // Fallback: Try to get faculty ID string and convert
            prefs.getString("facultyId", null)?.toIntOrNull() ?: 0 > 0 ->
                prefs.getString("facultyId", "0")?.toIntOrNull() ?: 0

            prefs.getString("KEY_FACULTY_ID", null)?.toIntOrNull() ?: 0 > 0 ->
                prefs.getString("KEY_FACULTY_ID", "0")?.toIntOrNull() ?: 0

            // Last resort: check for any integer value that could be an ID
            else -> {
                var foundId = 0
                prefs.all.forEach { (key, value) ->
                    if (value is Int && value > 0 && (key.contains("id", true) || key.contains("faculty", true))) {
                        foundId = value
                        return@forEach
                    }
                    if (value is String && value.toIntOrNull() != null && value.toInt() > 0) {
                        if (key.contains("id", true) || key.contains("faculty", true)) {
                            foundId = value.toInt()
                            return@forEach
                        }
                    }
                }
                foundId
            }
        }

        // 3. VALIDATION - If still 0, show error
        if (facultyId <= 0) {
            Log.e("ChartingsFragment", "CRITICAL: No valid faculty ID found!")
            Log.e("ChartingsFragment", "Available keys: ${prefs.all.keys}")

            Toast.makeText(
                requireContext(),
                "Account error. Please logout and login again.",
                Toast.LENGTH_LONG
            ).show()

            // Show debug dialog
            showDebugDialog(prefs)
            return
        }

        // 4. DEBUG LOG (always useful)
        val userName = prefs.getString("userName",
            prefs.getString("KEY_USER_NAME",
                prefs.getString("user_name", "Unknown User")))

        val userEmail = prefs.getString("userEmail",
            prefs.getString("KEY_USER_EMAIL",
                prefs.getString("user_email", "No email")))

        Log.d("ChartingsFragment", "✓ ===== LOGIN DATA LOADED =====")
        Log.d("ChartingsFragment", "✓ User: $userName")
        Log.d("ChartingsFragment", "✓ Email: $userEmail")
        Log.d("ChartingsFragment", "✓ Faculty ID: $facultyId")
        Log.d("ChartingsFragment", "✓ Logged in: $isLoggedIn")
        Log.d("ChartingsFragment", "✓ ============================")
        // ============ END FIX ============



        // Ward dropdown list
        wardOptions = listOf(
            "All Units/Wards",
            "Medical Ward (MS)",
            "Surgical Ward (SR)",
            "Medical–Surgical Ward",
            "Intensive Care Unit (ICU)",
            "Coronary Care Unit (CCU)",
            "Neonatal ICU (NICU)",
            "Pediatric ICU (PICU)",
            "Obstetrics Ward (OB)",
            "Delivery Room (DR)",
            "Pediatric Ward (PEDIA)",
            "Newborn/Nursery Unit",
            "Emergency Room (ER)",
            "Operating Room (OR)",
            "PACU / Recovery",
            "Oncology Unit",
            "Orthopedic Ward",
            "Neurology Unit",
            "Psychiatric Ward",
            "Geriatric Ward",
            "Rehabilitation Unit",
            "Dialysis Unit",
            "Burn Unit",
            "Community Health Nursing (CHN)",
            "Delivery/Neonatal (DN)",
            "Family/Community NCP (FNCP)",
            "Triage Area",
            "Isolation Ward",
            "Infection Control Unit"
        )

        // attach ward list to the SEARCH field as suggestions
        val searchAdapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_list_item_1,
            wardOptions
        )
        etSearch.setAdapter(searchAdapter)

        // If user picks from dropdown, treat it as search text
        etSearch.setOnItemClickListener { _, _, position, _ ->
            val value = wardOptions[position]
            if (value.startsWith("All")) {
                etSearch.setText("", false)
            } else {
                etSearch.setText(value, false)
            }
            applyFilter()
        }

        setupFilters()
        setupRecycler()
        loadFromApi()
    }

    // ============ HELPER FUNCTIONS ============

    private fun debugSharedPreferences(prefs: android.content.SharedPreferences) {
        Log.d("ChartingsFragment", "=== SHARED PREFS DUMP ===")
        Log.d("ChartingsFragment", "Total entries: ${prefs.all.size}")

        prefs.all.forEach { (key, value) ->
            when (value) {
                is String -> Log.d("ChartingsFragment", "$key: '$value' (String)")
                is Int -> Log.d("ChartingsFragment", "$key: $value (Int)")
                is Boolean -> Log.d("ChartingsFragment", "$key: $value (Boolean)")
                is Float -> Log.d("ChartingsFragment", "$key: $value (Float)")
                is Long -> Log.d("ChartingsFragment", "$key: $value (Long)")
                else -> Log.d("ChartingsFragment", "$key: $value (${value?.javaClass?.simpleName})")
            }
        }
        Log.d("ChartingsFragment", "=== END DUMP ===")
    }

    private fun showDebugDialog(prefs: android.content.SharedPreferences) {
        val dialog = SweetAlertDialog(requireContext(), SweetAlertDialog.WARNING_TYPE)
            .setTitleText("Login Data Missing")
            .setContentText("Cannot find faculty ID in SharedPreferences.")
            .setConfirmText("View Details")
            .setCancelText("OK")
            .showCancelButton(true)

        dialog.setConfirmClickListener { dlg ->
            // Build detailed message
            val builder = StringBuilder()
            builder.append("Stored Data:\n\n")

            prefs.all.entries.sortedBy { it.key }.forEach { (key, value) ->
                builder.append("• $key = $value\n")
            }

            SweetAlertDialog(requireContext(), SweetAlertDialog.NORMAL_TYPE)
                .setTitleText("SharedPreferences Content")
                .setContentText(builder.toString())
                .setConfirmText("OK")
                .setConfirmClickListener { it.dismissWithAnimation() }
                .show()

            dlg.dismissWithAnimation()
        }

        dialog.show()
    }

    // ---------------------------------------------------------
    // Helper function to build API URL with filters for initial load
    // ---------------------------------------------------------
    private fun buildApiUrl(): String {
        val query = etSearch.text.toString().trim()
        val unitFilter = autoUnit.text.toString()
        val statusFilter = autoStatus.text.toString()

        val params = mutableListOf<String>()
        params.add("faculty_id=$facultyId")
        params.add("page=1")
        params.add("per_page=50")

        if (query.isNotEmpty()) {
            params.add("q=${URLEncoder.encode(query, "UTF-8")}")
        }

        if (unitFilter != "All Units/Wards" && unitFilter.isNotEmpty()) {
            params.add("unit=${URLEncoder.encode(unitFilter, "UTF-8")}")
        }

        if (statusFilter != "All Statuses" && statusFilter.isNotEmpty()) {
            val backendStatus = when (statusFilter.lowercase()) {
                "active" -> "active"
                "discharged" -> "discharged"
                "archived" -> "archived"
                else -> statusFilter.lowercase()
            }
            params.add("status=${URLEncoder.encode(backendStatus, "UTF-8")}")
        }

        val url = "$apiUrl?${params.joinToString("&")}"
        Log.d("ChartingsFragment", "Building API URL with faculty_id=$facultyId: $url")
        return url
    }

    private fun showSimpleSuccess(title: String, onDismiss: () -> Unit) {
        if (!isAdded) return

        val dlg = SweetAlertDialog(requireContext(), SweetAlertDialog.SUCCESS_TYPE).apply {
            setTitleText(title)
            setContentText("")
            setCancelable(false)
        }

        dlg.setOnShowListener {
            val okBtn = dlg.getButton(SweetAlertDialog.BUTTON_CONFIRM)
            okBtn?.visibility = View.GONE
        }

        dlg.show()

        Handler(Looper.getMainLooper()).postDelayed({
            if (!isAdded) return@postDelayed

            if (dlg.isShowing) {
                dlg.dismissWithAnimation()
            }

            onDismiss()
        }, 1200)
    }

    private fun styleDialogButtons(dialog: SweetAlertDialog, confirmColor: String) {
        dialog.setOnShowListener {
            val cancelBtn = dialog.getButton(SweetAlertDialog.BUTTON_CANCEL)
            val confirmBtn = dialog.getButton(SweetAlertDialog.BUTTON_CONFIRM)

            fun makeRoundedBg(colorHex: String): android.graphics.drawable.GradientDrawable {
                val radius = 16f * resources.displayMetrics.density
                return android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                    cornerRadius = radius
                    setColor(Color.parseColor(colorHex))
                }
            }

            cancelBtn?.let { btn ->
                btn.background = makeRoundedBg("#6B7280")
                if (btn is com.google.android.material.button.MaterialButton) {
                    btn.backgroundTintList = null
                }
                btn.setTextColor(Color.WHITE)
                btn.textSize = 15f
                btn.setPadding(40, 20, 40, 20)
                btn.isAllCaps = false
                btn.typeface = android.graphics.Typeface.DEFAULT_BOLD
                btn.alpha = 0.95f
            }

            confirmBtn?.let { btn ->
                btn.background = makeRoundedBg(confirmColor)
                if (btn is com.google.android.material.button.MaterialButton) {
                    btn.backgroundTintList = null
                }
                btn.setTextColor(Color.WHITE)
                btn.textSize = 15f
                btn.setPadding(40, 20, 40, 20)
                btn.isAllCaps = false
                btn.typeface = android.graphics.Typeface.DEFAULT_BOLD
                btn.alpha = 0.95f
            }
        }
    }

    private fun setupFilters() {
        autoUnit.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, wardOptions)
        )
        autoUnit.setText(wardOptions[0], false)

        val statuses = listOf("All Statuses", "Active", "Discharged")
        autoStatus.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, statuses)
        )
        autoStatus.setText(statuses[0], false)

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = applyFilter()
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        autoUnit.setOnItemClickListener { _, _, _, _ -> applyFilter() }
        autoStatus.setOnItemClickListener { _, _, _, _ -> applyFilter() }

        btnNewPatient.setOnClickListener {
            val dialog = NewPatientDialogFragment.newInstance()
            dialog.setListener(this)
            dialog.show(parentFragmentManager, "new_patient")
        }

        btnArchives.setOnClickListener {
            val hostId = if (containerId != 0) containerId
            else (view?.parent as? ViewGroup)?.id ?: 0

            if (hostId == 0) {
                Toast.makeText(requireContext(), "Unable to open archives.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            parentFragmentManager.beginTransaction()
                .replace(hostId, ChartingsArchivesFragment())
                .addToBackStack(null)
                .commit()
        }
    }

    private fun setupRecycler() {
        adapter = ChartingsAdapter(emptyList(), this)
        rvPatients.layoutManager = LinearLayoutManager(requireContext())
        rvPatients.adapter = adapter
    }

    private fun loadFromApi() {
        Thread {
            try {
                val fullUrl = buildApiUrl()
                Log.d("ChartingsFragment", "Loading from URL: $fullUrl")

                val conn = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10000
                    readTimeout = 10000
                }

                val code = conn.responseCode
                Log.d("ChartingsFragment", "HTTP Response Code: $code")

                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream.bufferedReader().use { it.readText() }
                conn.disconnect()

                Log.d("ChartingsFragment", "Response Body length: ${body.length} chars")

                if (code !in 200..299) {
                    showError("HTTP $code: ${if (body.length < 200) body else "Response too long"}")
                    return@Thread
                }

                val root = JSONObject(body)
                if (!root.optBoolean("success", false)) {
                    showError(root.optString("error", "Failed to load patients"))
                    return@Thread
                }

                val dataArray = root.optJSONArray("data") ?: JSONArray()
                Log.d("ChartingsFragment", "Data array length: ${dataArray.length()}")

                val loaded = mutableListOf<ChartingPatient>()

                for (i in 0 until dataArray.length()) {
                    val obj = dataArray.optJSONObject(i) ?: continue

                    val statusStr = obj.optString("status", "active").lowercase()

                    // IMPORTANT: Check if this patient belongs to the current faculty
                    val patientFacultyId = obj.optInt("faculty_id", 0)

                    // Log patient faculty ID for debugging
                    if (patientFacultyId != facultyId) {
                        Log.d("ChartingsFragment", "Patient ${obj.optString("full_name")} has faculty_id=$patientFacultyId, current user=$facultyId")
                    }

                    // Only skip if patient has a faculty_id and it doesn't match
                    if (patientFacultyId > 0 && patientFacultyId != facultyId) {
                        continue
                    }

                    if (statusStr == "archived") continue

                    val id = obj.optInt("id", 0)
                    val admittingDiagnosis = obj.optString("admitting_diagnosis", "Not specified")
                    val name = obj.optString("full_name", "Unknown")

                    Log.d("ChartingsFragment", "✓ Loading patient: $name")

                    val hospitalNo = obj.optString("hospital_no", "")
                    val mrnLabel = if (hospitalNo.isNotBlank()) hospitalNo else "No Hospital No"

                    val sex = obj.optString("sex", "").uppercase()
                    val age = if (!obj.isNull("age")) obj.optInt("age", 0) else 0
                    val ageSex = when {
                        age > 0 && sex.isNotBlank() -> "$age yrs / $sex"
                        age > 0 -> "$age yrs"
                        else -> sex.ifBlank { "—" }
                    }

                    val ward = obj.optString("ward", "—")
                    val bedNo = obj.optString("bed_no", "—")
                    val admissionDate = obj.optString("admission_date", "—")
                    val contactNo = obj.optString("contact_no", obj.optString("contact_number", "—"))
                    val address = obj.optString("address", "—")
                    val attending = obj.optString("attending_physician", "Unknown")
                    val updatedLabel = obj.optString("updated_human", obj.optString("updated_at_human", "—"))

                    val status = when (statusStr) {
                        "discharged" -> ChartingPatient.Status.DISCHARGED
                        else -> ChartingPatient.Status.ACTIVE
                    }

                    loaded += ChartingPatient(
                        id = id,
                        name = name,
                        mrnLabel = mrnLabel,
                        ageSex = ageSex,
                        ward = ward,
                        bedNo = bedNo,
                        admissionDate = admissionDate,
                        contactNo = contactNo,
                        address = address,
                        attending = attending,
                        admittingDiagnosis = admittingDiagnosis,
                        status = status,
                        updatedLabel = updatedLabel
                    )
                }

                Log.d("ChartingsFragment", "Loaded ${loaded.size} patients for faculty_id=$facultyId")

                activity?.runOnUiThread {
                    allPatients.clear()
                    allPatients.addAll(loaded)

                    applyFilter()

                    if (loaded.isEmpty()) {
                        Toast.makeText(requireContext(), "No patients found for your account", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(requireContext(), "Loaded ${loaded.size} patients", Toast.LENGTH_SHORT).show()
                    }
                }

            } catch (e: Exception) {
                e.printStackTrace()
                Log.e("ChartingsFragment", "Exception: ${e.message}")
                showError(e.message ?: "Unexpected error")
            }
        }.start()
    }

    private fun showError(message: String) {
        activity?.runOnUiThread {
            Toast.makeText(requireContext(), "Error: $message", Toast.LENGTH_LONG).show()
        }
    }

    private fun applyFilter() {
        val query = etSearch.text.toString().trim().lowercase()
        val unitFilter = autoUnit.text.toString()
        val statusFilter = autoStatus.text.toString()

        Log.d("ChartingsFragment", "applyFilter called - Query: '$query', Unit: '$unitFilter', Status: '$statusFilter'")
        Log.d("ChartingsFragment", "allPatients size: ${allPatients.size}")

        val filtered = allPatients.filter { p ->
            val matchesQuery = query.isEmpty() ||
                    p.name.lowercase().contains(query) ||
                    p.mrnLabel.lowercase().contains(query) ||
                    p.unitBed.lowercase().contains(query) ||
                    p.attending.lowercase().contains(query)

            val matchesUnit = unitFilter == "All Units/Wards" ||
                    p.ward.equals(unitFilter, ignoreCase = true) ||
                    p.ward.lowercase().contains(unitFilter.lowercase()) ||
                    unitFilter.lowercase().contains(p.ward.lowercase())

            val matchesStatus = when (statusFilter) {
                "Active" -> p.status == ChartingPatient.Status.ACTIVE
                "Discharged" -> p.status == ChartingPatient.Status.DISCHARGED
                else -> true
            }

            matchesQuery && matchesUnit && matchesStatus
        }

        Log.d("ChartingsFragment", "Filtered to ${filtered.size} patients")

        adapter.submitList(filtered)
        tvEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }

    override fun onRecords(patient: ChartingPatient) {
        val hostId = if (containerId != 0) containerId
        else (view?.parent as? ViewGroup)?.id ?: 0

        if (hostId == 0) {
            Toast.makeText(requireContext(), "Unable to open records.", Toast.LENGTH_SHORT).show()
            return
        }

        val fragment = PatientRecordsFragment.newInstance(patient, facultyId)
        parentFragmentManager.beginTransaction()
            .replace(hostId, fragment)
            .addToBackStack(null)
            .commit()
    }

    override fun onEdit(patient: ChartingPatient) {
        val hostId = if (containerId != 0) {
            containerId
        } else {
            (view?.parent as? ViewGroup)?.id ?: 0
        }

        if (hostId == 0) {
            Toast.makeText(requireContext(), "Unable to open edit screen.", Toast.LENGTH_SHORT).show()
            return
        }

        val fragment = EditPatientRecordsFragment.newInstance(patient, facultyId)
        parentFragmentManager.beginTransaction()
            .replace(hostId, fragment)
            .addToBackStack(null)
            .commit()
    }

    override fun onArchive(patient: ChartingPatient) {
        val dialog = SweetAlertDialog(requireContext(), SweetAlertDialog.WARNING_TYPE)
            .setTitleText("Archive patient?")
            .setContentText("You are about to archive ${patient.name}.")
            .setCancelText("Cancel")
            .setConfirmText("Archive")
            .showCancelButton(true)

        dialog.setConfirmClickListener { dlg ->
            dlg.dismissWithAnimation()
            postArchive(patient.id)
        }

        dialog.setCancelClickListener { dlg ->
            dlg.dismissWithAnimation()
        }

        styleDialogButtons(dialog, "#F97316")
        dialog.show()
    }

    private fun postArchive(patientId: Int) {
        Thread {
            try {
                val conn = (URL(archiveUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 10000
                    readTimeout = 10000
                    setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                }

                val data = "patient_id=${URLEncoder.encode(patientId.toString(), "UTF-8")}" +
                        "&faculty_id=${URLEncoder.encode(facultyId.toString(), "UTF-8")}"

                Log.d("ChartingsFragment", "Archive data: $data")
                Log.d("ChartingsFragment", "Archive URL: $archiveUrl")

                BufferedWriter(OutputStreamWriter(conn.outputStream, "UTF-8")).use { it.write(data) }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream.bufferedReader().use { it.readText() }
                conn.disconnect()

                Log.d("ChartingsFragment", "Archive response: $body")

                val root = JSONObject(body)
                val success = root.optBoolean("success", false)
                val message = root.optString(
                    "message",
                    if (success) "Record archived successfully." else "Archive failed."
                )

                activity?.runOnUiThread {
                    if (!isAdded) return@runOnUiThread

                    if (success) {
                        showSimpleSuccess("Archived") {
                            loadFromApi()
                        }
                    } else {
                        SweetAlertDialog(requireContext(), SweetAlertDialog.ERROR_TYPE)
                            .setTitleText("Archive failed")
                            .setContentText("$message (HTTP $code)")
                            .setConfirmClickListener { dlg ->
                                dlg.dismissWithAnimation()
                            }
                            .show()
                    }
                }

            } catch (e: Exception) {
                e.printStackTrace()
                Log.e("ChartingsFragment", "Archive exception: ${e.message}")
                showError(e.message ?: "Archive: unexpected error")
            }
        }.start()
    }

    // Helper function to check login status from anywhere
    companion object {
        fun isUserLoggedIn(context: Context): Boolean {
            val prefs = context.getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)
            return prefs.getBoolean("isLoggedIn", false) ||
                    prefs.getBoolean("is_logged_in", false)
        }

        fun getFacultyId(context: Context): Int {
            val prefs = context.getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)
            return prefs.getInt("faculty_id",
                prefs.getInt("user_id",
                    prefs.getInt("KEY_USER_ID", 0)))
        }
    }
}