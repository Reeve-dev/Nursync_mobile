package com.example.nursync.chartings

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.core.graphics.toColorInt
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import cn.pedant.SweetAlert.SweetAlertDialog
import com.example.nursync.R
import com.google.android.material.button.MaterialButton
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedWriter
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

// ---------------------------------------------------------------------
// Row wrapper
// ---------------------------------------------------------------------
data class Row(
    val id: Int,
    val patient: ChartingPatient,
    val displayStatus: String, // "Active" | "Discharged" | "Archived"
)

// ---------------------------------------------------------------------
// Archives-only adapter
// ---------------------------------------------------------------------
class ChartingsArchivesAdapter(
    private var items: List<Row>,
    private val listener: Listener,
) : RecyclerView.Adapter<ChartingsArchivesAdapter.ArchivesVH>() {

    interface Listener {
        fun onRecords(row: Row)
        fun onRestore(row: Row)
        fun onDelete(row: Row)
    }

    fun submitList(newItems: List<Row>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ArchivesVH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_charting_patient_archives, parent, false)
        return ArchivesVH(v, listener)
    }

    override fun onBindViewHolder(holder: ArchivesVH, position: Int) {
        holder.bind(items[position])
    }

    class ArchivesVH(
        itemView: View,
        private val listener: Listener,
    ) : RecyclerView.ViewHolder(itemView) {

        private val tvName: TextView = itemView.findViewById(R.id.tvName)
        private val tvSubInfo: TextView = itemView.findViewById(R.id.tvSubInfo)
        private val tvUnitBed: TextView = itemView.findViewById(R.id.tvUnitBed)
        private val tvAdmitted: TextView = itemView.findViewById(R.id.tvAdmitted)
        private val tvAttending: TextView = itemView.findViewById(R.id.tvAttending)
        private val tvUpdated: TextView = itemView.findViewById(R.id.tvUpdated)

        private val chipWard: TextView = itemView.findViewById(R.id.chipWard)
        private val chipStatus: TextView = itemView.findViewById(R.id.chipStatus)

        private val btnRecords: MaterialButton = itemView.findViewById(R.id.btnRecords)
        private val btnRestore: MaterialButton = itemView.findViewById(R.id.btnRestore)
        private val btnDelete: MaterialButton = itemView.findViewById(R.id.btnDelete)

        private fun makeRoundedBg(bgColor: String): android.graphics.drawable.GradientDrawable {
            val shape = android.graphics.drawable.GradientDrawable()
            shape.cornerRadius = 999f
            shape.setColor(bgColor.toColorInt())
            return shape
        }

        private fun styleWardChip(tv: TextView, ward: String) {
            tv.setPadding(26, 12, 26, 12)
            tv.textSize = 12f
            tv.typeface = android.graphics.Typeface.DEFAULT_BOLD

            tv.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_building_resize, 0, 0, 0)
            tv.compoundDrawablePadding = 12

            val w = ward.lowercase()

            when {
                w.contains("pedia") -> {
                    tv.background = makeRoundedBg("#E0F2FF")
                    tv.setTextColor("#0284C7".toColorInt())
                    tv.compoundDrawableTintList =
                        android.content.res.ColorStateList.valueOf("#0284C7".toColorInt())
                }
                w.contains("dr") || w.contains("delivery") -> {
                    tv.background = makeRoundedBg("#FFE4F0")
                    tv.setTextColor("#DB2777".toColorInt())
                    tv.compoundDrawableTintList =
                        android.content.res.ColorStateList.valueOf("#DB2777".toColorInt())
                }
                w.contains("nicu") -> {
                    tv.background = makeRoundedBg("#F1F5F9")
                    tv.setTextColor("#475569".toColorInt())
                    tv.compoundDrawableTintList =
                        android.content.res.ColorStateList.valueOf("#475569".toColorInt())
                }
                else -> {
                    tv.background = makeRoundedBg("#EEF2FF")
                    tv.setTextColor("#4338CA".toColorInt())
                    tv.compoundDrawableTintList =
                        android.content.res.ColorStateList.valueOf("#4338CA".toColorInt())
                }
            }
        }

        private fun styleStatusPill(tv: TextView, status: String) {
            tv.setPadding(28, 12, 28, 12)
            tv.textSize = 12f
            tv.typeface = android.graphics.Typeface.DEFAULT_BOLD

            when (status.lowercase()) {
                "active" -> {
                    tv.text = "Active"
                    tv.setTextColor("#1D7A3A".toColorInt())
                    tv.background = makeRoundedBg("#E6F8EC")
                }
                "discharged" -> {
                    tv.text = "Discharged"
                    tv.setTextColor(Color.parseColor("#075985"))
                    tv.background = makeRoundedBg("#E0F2FE")
                }
                else -> {
                    tv.text = "Archived"
                    tv.setTextColor(Color.parseColor("#D46321"))
                    tv.background = makeRoundedBg("#FFF6EC")
                }
            }
        }

        private fun formatDate(input: String): String {
            if (input.isBlank() || input == "—") return "—"

            val patterns = listOf(
                "yyyy-MM-dd HH:mm:ss",
                "yyyy-MM-dd"
            )

            for (pattern in patterns) {
                try {
                    val sdf = java.text.SimpleDateFormat(pattern, java.util.Locale.US)
                    val date = sdf.parse(input)
                    val out = java.text.SimpleDateFormat("MMM dd, yyyy", java.util.Locale.US)
                    return out.format(date!!)
                } catch (_: Exception) {
                }
            }

            return input
        }

        private fun boldLabel(label: String, value: String): CharSequence {
            val full = "$label $value"
            val span = android.text.SpannableString(full)
            span.setSpan(
                android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                0,
                label.length,
                android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            return span
        }

        fun bind(row: Row) {
            val p = row.patient

            tvName.text = p.name
            tvSubInfo.text = "${p.mrnLabel} • ${p.ageSex}"

            chipWard.text = p.ward.ifBlank { "—" }
            styleWardChip(chipWard, p.ward)

            tvUnitBed.text = boldLabel("Unit/Bed:", "${p.ward} — ${p.bedNo}")
            tvAdmitted.text = boldLabel("Admitted:", formatDate(p.admissionDate))
            tvAttending.text = boldLabel("Attending:", p.attending)
            tvUpdated.text = boldLabel("Updated:", p.updatedLabel)

            styleStatusPill(chipStatus, row.displayStatus)

            btnRecords.setOnClickListener { listener.onRecords(row) }
            btnRestore.setOnClickListener { listener.onRestore(row) }
            btnDelete.setOnClickListener { listener.onDelete(row) }
        }
    }
}

// ---------------------------------------------------------------------
// Fragment
// ---------------------------------------------------------------------
class ChartingsArchivesFragment :
    Fragment(),
    ChartingsArchivesAdapter.Listener {

    private lateinit var rvArchived: RecyclerView
    private lateinit var tvEmpty: TextView

    private lateinit var adapter: ChartingsArchivesAdapter
    private val archivedRows = mutableListOf<Row>()

    private val listUrl    = "https://nursync.online/api/v1/chartings/chartings_patients_list.php"
    private val restoreUrl = "https://nursync.online/api/v1/chartings/chartings_patients_restore.php"
    private val deleteUrl  = "https://nursync.online/api/v1/chartings/chartings_patients_delete.php"

    private var facultyId: Int = 0
    private var containerId: Int = 0

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View? = inflater.inflate(R.layout.fragment_chartings_archives, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        rvArchived = view.findViewById(R.id.rvArchived)
        tvEmpty    = view.findViewById(R.id.tvEmpty)

        (view.parent as? ViewGroup)?.let { parent ->
            containerId = parent.id
        }

        // ============ UPDATED: GET FACULTY_ID FROM SHAREDPREFERENCES ============
        val prefs = requireContext().getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)
        debugAllSharedPreferences() // Add this line
        // 1. LOGIN CHECK (updated for new login system)
        val isLoggedIn = isUserLoggedIn(prefs)
        if (!isLoggedIn) {
            Toast.makeText(requireContext(), "Please login first", Toast.LENGTH_LONG).show()
            return
        }

        // 2. GET FACULTY_ID SAFELY
        facultyId = getCurrentFacultyId(prefs)

        // 3. DEBUG LOG
        Log.d("ChartingsArchives", "=== LOADING ARCHIVES ===")
        Log.d("ChartingsArchives", "Logged in: $isLoggedIn")
        Log.d("ChartingsArchives", "Faculty ID: $facultyId")
        Log.d("ChartingsArchives", "User name: ${prefs.getString("userName", "Unknown")}")

        // 4. VALIDATION
        if (facultyId <= 0) {
            Toast.makeText(
                requireContext(),
                "Account error. Please login again.",
                Toast.LENGTH_LONG
            ).show()
            Log.e("ChartingsArchives", "Invalid faculty_id: $facultyId")
            return
        }
        // ============ END UPDATED ============

        setupRecycler()
        loadArchivedPatients()
    }

    // ============ SAFE HELPER FUNCTIONS ============
    private fun debugAllSharedPreferences() {
        val prefs = requireContext().getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)
        Log.d("ChartingsArchives", "=== FULL SHAREDPREFS DUMP ===")
        prefs.all.entries.sortedBy { it.key }.forEach { (key, value) ->
            // This safely gets the type without causing a ClassCastException
            val typeName = when (value) {
                is String -> "String"
                is Int -> "Int"
                is Long -> "Long"
                is Boolean -> "Boolean"
                is Float -> "Float"
                is Set<*> -> "Set"
                else -> "Unknown (${value?.javaClass?.simpleName})"
            }
            Log.d("ChartingsArchives", "KEY: '$key' = VALUE: '$value' (TYPE: $typeName)")
        }
        Log.d("ChartingsArchives", "=== END DUMP ===")
    }

    private fun isUserLoggedIn(prefs: android.content.SharedPreferences): Boolean {
        // Safe boolean getter
        fun safeGetBoolean(key: String, default: Boolean = false): Boolean {
            return try {
                when (val value = prefs.all[key]) {
                    is Boolean -> value
                    is String -> value.equals("true", ignoreCase = true)
                    is Int -> value == 1
                    else -> default
                }
            } catch (e: Exception) {
                Log.e("ChartingsArchives", "Error getting boolean $key: ${e.message}")
                default
            }
        }

        // Check all possible login keys from your new login system
        return safeGetBoolean("isLoggedIn") ||
                safeGetBoolean("is_logged_in") ||
                safeGetBoolean("KEY_IS_LOGGED_IN")
    }

    private fun getCurrentFacultyId(prefs: android.content.SharedPreferences): Int {
        Log.d("ChartingsArchives", "=== DEBUG: Starting getCurrentFacultyId ===")

        // SAFE method that handles any data type with detailed logging
        fun safeGetInt(key: String, default: Int = -1): Int {
            return try {
                val value = prefs.all[key]
                Log.d("ChartingsArchives", "Checking key: '$key' - Value: $value (Type: ${value?.javaClass?.simpleName ?: "null"})")

                val result = when (value) {
                    is Int -> {
                        Log.d("ChartingsArchives", "  -> Found as Int: $value")
                        value
                    }
                    is String -> {
                        Log.d("ChartingsArchives", "  -> Found as String: '$value'")
                        val intValue = value.toIntOrNull()
                        if (intValue != null) {
                            Log.d("ChartingsArchives", "  -> Successfully converted to Int: $intValue")
                            intValue
                        } else {
                            Log.d("ChartingsArchives", "  -> Failed to convert to Int, using default: $default")
                            default
                        }
                    }
                    is Long -> {
                        Log.d("ChartingsArchives", "  -> Found as Long: $value, converting to Int: ${value.toInt()}")
                        value.toInt()
                    }
                    is Float -> {
                        Log.d("ChartingsArchives", "  -> Found as Float: $value, converting to Int: ${value.toInt()}")
                        value.toInt()
                    }
                    else -> {
                        Log.d("ChartingsArchives", "  -> Unknown type or null, using default: $default")
                        default
                    }
                }
                result
            } catch (e: Exception) {
                Log.e("ChartingsArchives", "Error getting $key: ${e.message}")
                default
            }
        }

        // ✅ FIRST: Try userId (this is your database ID - 63)
        Log.d("ChartingsArchives", "--- PRIMARY: Trying userId keys ---")
        val userId = safeGetInt("userId", -1)
        if (userId > 0) {
            Log.d("ChartingsArchives", "✓ PRIMARY: Using userId (database ID): $userId")
            Log.d("ChartingsArchives", "=== DEBUG: Ending getCurrentFacultyId ===")
            return userId
        }

        val userId2 = safeGetInt("user_id", -1)
        if (userId2 > 0) {
            Log.d("ChartingsArchives", "✓ PRIMARY: Using user_id (database ID): $userId2")
            Log.d("ChartingsArchives", "=== DEBUG: Ending getCurrentFacultyId ===")
            return userId2
        }

        val userId3 = safeGetInt("KEY_USER_ID", -1)
        if (userId3 > 0) {
            Log.d("ChartingsArchives", "✓ PRIMARY: Using KEY_USER_ID (database ID): $userId3")
            Log.d("ChartingsArchives", "=== DEBUG: Ending getCurrentFacultyId ===")
            return userId3
        }

        // ✅ SECOND: Try faculty_id (only if no userId found)
        Log.d("ChartingsArchives", "--- SECONDARY: Trying faculty_id ---")
        val facultyId = safeGetInt("faculty_id", -1)
        if (facultyId > 0) {
            Log.d("ChartingsArchives", "✓ SECONDARY: Using faculty_id: $facultyId")
            Log.d("ChartingsArchives", "=== DEBUG: Ending getCurrentFacultyId ===")
            return facultyId
        }
        Log.d("ChartingsArchives", "✗ faculty_id not found or invalid: $facultyId")

        // ✅ THIRD: Try facultyId (string employee number)
        Log.d("ChartingsArchives", "--- TERTIARY: Trying facultyId (employee number) ---")
        val facultyId2 = safeGetInt("facultyId", -1)
        if (facultyId2 > 0) {
            Log.d("ChartingsArchives", "✓ TERTIARY: Using facultyId (employee number): $facultyId2")
            Log.d("ChartingsArchives", "=== DEBUG: Ending getCurrentFacultyId ===")
            return facultyId2
        }
        Log.d("ChartingsArchives", "✗ facultyId not found or invalid: $facultyId2")

        Log.d("ChartingsArchives", "✗ No valid ID found in any key")
        Log.d("ChartingsArchives", "=== DEBUG: Ending getCurrentFacultyId ===")
        return -1
    }

    private fun setupRecycler() {
        adapter = ChartingsArchivesAdapter(emptyList(), this)
        rvArchived.layoutManager = LinearLayoutManager(requireContext())
        rvArchived.adapter = adapter
    }

    private fun loadArchivedPatients() {
        Thread {
            try {
                // Build URL with proper parameters
                val fullUrl = "$listUrl?faculty_id=$facultyId&status=archived&page=1&per_page=100"

                Log.d("ChartingsArchives", "Loading from URL: $fullUrl")

                val conn = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10000
                    readTimeout = 10000
                }

                val code = conn.responseCode
                Log.d("ChartingsArchives", "HTTP Response Code: $code")

                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream.bufferedReader().use { it.readText() }
                conn.disconnect()

                Log.d("ChartingsArchives", "Response Body length: ${body.length} chars")

                if (code !in 200..299) {
                    showError("HTTP $code: ${if (body.length < 200) body else "Response too long"}")
                    return@Thread
                }

                val root = JSONObject(body)
                if (!root.optBoolean("success", false)) {
                    showError(root.optString("error", "Failed to load archived patients"))
                    return@Thread
                }

                val dataArray: JSONArray = root.optJSONArray("data") ?: JSONArray()
                val meta = root.optJSONObject("meta")
                val total = meta?.optInt("total", 0) ?: 0

                Log.d("ChartingsArchives", "Found $total archived patients (showing ${dataArray.length()})")

                val loaded = mutableListOf<Row>()

                for (i in 0 until dataArray.length()) {
                    val obj = dataArray.optJSONObject(i) ?: continue

                    val id = obj.optInt("id", 0)
                    val name = obj.optString("full_name", "Unknown")

                    // IMPORTANT: Check if this patient belongs to the current faculty
                    val patientFacultyId = obj.optInt("faculty_id", 0)
                    if (patientFacultyId > 0 && patientFacultyId != facultyId) {
                        Log.d("ChartingsArchives", "Skipping patient $name - faculty_id mismatch: $patientFacultyId != $facultyId")
                        continue
                    }

                    Log.d("ChartingsArchives", "Processing patient: $name (ID: $id)")

                    val hospitalNo = obj.optString("hospital_no", "").ifBlank { "—" }

                    val sex = obj.optString("sex", "").uppercase()
                    val age = if (!obj.isNull("age")) obj.optInt("age", 0) else 0
                    val ageSex = when {
                        age > 0 && sex.isNotBlank() -> "$age yrs / $sex"
                        age > 0 -> "$age yrs"
                        sex.isNotBlank() -> sex
                        else -> "—"
                    }

                    val ward    = obj.optString("ward", "—")
                    val bedNo   = obj.optString("bed_no", "—")
                    val admissionDate = obj.optString("admission_date", "—")

                    val contactNo = obj.optString(
                        "contact_no",
                        obj.optString("contact_number", "—")
                    )
                    val address = obj.optString("address", "—")
                    val attending = obj.optString("attending_physician", "Unknown")

                    // Check both status_display and status fields
                    val rawStatus = obj.optString("status", "archived").lowercase()
                    val statusDisplay = obj.optString("status_display", "")

                    Log.d("ChartingsArchives", "Patient $name - status: $rawStatus, display: $statusDisplay")

                    val displayStatus = when {
                        statusDisplay.isNotBlank() -> statusDisplay
                        rawStatus == "active" -> "Active"
                        rawStatus == "discharged" -> "Discharged"
                        else -> "Archived"
                    }

                    val enumStatus = when (displayStatus) {
                        "Discharged" -> ChartingPatient.Status.DISCHARGED
                        else -> ChartingPatient.Status.ACTIVE
                    }

                    val admittingDiagnosis = obj.optString(
                        "admitting_diagnosis",
                        "Not specified"
                    )

                    val updatedLabel = obj.optString(
                        "updated_human",
                        obj.optString("updated_at_human", "—")
                    )

                    val patient = ChartingPatient(
                        id = id,
                        name = name,
                        mrnLabel = hospitalNo,
                        ageSex = ageSex,
                        ward = ward,
                        bedNo = bedNo,
                        admissionDate = admissionDate,
                        contactNo = contactNo,
                        address = address,
                        attending = attending,
                        admittingDiagnosis = admittingDiagnosis,
                        status = enumStatus,
                        updatedLabel = updatedLabel
                    )

                    loaded += Row(
                        id = id,
                        patient = patient,
                        displayStatus = displayStatus
                    )
                }

                Log.d("ChartingsArchives", "Loaded ${loaded.size} archived patients for faculty_id=$facultyId")

                activity?.runOnUiThread {
                    archivedRows.clear()
                    archivedRows.addAll(loaded)
                    adapter.submitList(archivedRows)
                    tvEmpty.visibility = if (archivedRows.isEmpty()) View.VISIBLE else View.GONE

                    // Show user feedback
                    if (loaded.isEmpty()) {
                        Toast.makeText(
                            requireContext(),
                            "No archived patients found for your account",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        Toast.makeText(
                            requireContext(),
                            "Loaded ${loaded.size} archived patients",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }

            } catch (e: Exception) {
                e.printStackTrace()
                Log.e("ChartingsArchives", "Exception: ${e.message}")
                showError(e.message ?: "Unexpected error")
            }
        }.start()
    }

    private fun showError(message: String) {
        activity?.runOnUiThread {
            Toast.makeText(requireContext(), "Error: $message", Toast.LENGTH_LONG).show()
        }
    }

    // ====== Archives actions ======
    override fun onRecords(row: Row) {
        val hostId = if (containerId != 0) containerId
        else (view?.parent as? ViewGroup)?.id ?: 0

        if (hostId == 0) {
            Toast.makeText(requireContext(), "Unable to open records.", Toast.LENGTH_SHORT).show()
            return
        }

        val frag = PatientRecordsFragment.newInstance(
            row.patient,
            facultyId,
            row.displayStatus
        )

        parentFragmentManager.beginTransaction()
            .replace(hostId, frag)
            .addToBackStack(null)
            .commit()
    }

    override fun onRestore(row: Row) {
        val dialog = SweetAlertDialog(requireContext(), SweetAlertDialog.CUSTOM_IMAGE_TYPE)
            .setTitleText("Restore patient?")
            .setContentText("This will move ${row.patient.name} back to Active.")
            .setCancelText("Cancel")
            .setConfirmText("Restore")
            .showCancelButton(true)

        dialog.setCustomImage(R.drawable.ic_question_round)

        dialog.setConfirmClickListener { dlg ->
            dlg.dismissWithAnimation()
            postRestore(row.id)
        }

        dialog.setCancelClickListener { dlg ->
            dlg.dismissWithAnimation()
        }

        styleDialogButtons(dialog, "#22C55E")
        dialog.show()
    }

    override fun onDelete(row: Row) {
        val dialog = SweetAlertDialog(requireContext(), SweetAlertDialog.ERROR_TYPE)
            .setTitleText("Delete permanently?")
            .setContentText("This will permanently remove ${row.patient.name} and cannot be undone.")
            .setCancelText("Cancel")
            .setConfirmText("Delete")
            .showCancelButton(true)

        dialog.setConfirmClickListener { dlg ->
            dlg.dismissWithAnimation()
            postDelete(row.id)
        }

        dialog.setCancelClickListener { dlg ->
            dlg.dismissWithAnimation()
        }

        styleDialogButtons(dialog, "#EF4444")
        dialog.show()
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

    private fun postRestore(patientId: Int) {
        Thread {
            try {
                val conn = (URL(restoreUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 10000
                    readTimeout = 10000
                    setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                }

                val data = "patient_id=${URLEncoder.encode(patientId.toString(), "UTF-8")}" +
                        "&faculty_id=${URLEncoder.encode(facultyId.toString(), "UTF-8")}"

                Log.d("ChartingsArchives", "Restore data: $data")

                BufferedWriter(OutputStreamWriter(conn.outputStream, "UTF-8")).use { it.write(data) }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream.bufferedReader().use { it.readText() }
                conn.disconnect()

                Log.d("ChartingsArchives", "Restore response: $body")

                val root = JSONObject(body)
                val success = root.optBoolean("success", false)
                val message = root.optString(
                    "message",
                    if (success) "Record restored successfully." else "Restore failed."
                )

                activity?.runOnUiThread {
                    if (!isAdded) return@runOnUiThread

                    if (success) {
                        showSimpleSuccess("Restored") {
                            loadArchivedPatients()
                        }
                    } else {
                        SweetAlertDialog(requireContext(), SweetAlertDialog.ERROR_TYPE)
                            .setTitleText("Restore failed")
                            .setContentText("$message (HTTP $code)")
                            .setConfirmClickListener { dlg ->
                                dlg.dismissWithAnimation()
                            }
                            .show()
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                Log.e("ChartingsArchives", "Restore exception: ${e.message}")
                showError(e.message ?: "Restore: unexpected error")
            }
        }.start()
    }

    private fun postDelete(patientId: Int) {
        Thread {
            try {
                val conn = (URL(deleteUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 10000
                    readTimeout = 10000
                    setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                }

                val data = "patient_id=${URLEncoder.encode(patientId.toString(), "UTF-8")}" +
                        "&faculty_id=${URLEncoder.encode(facultyId.toString(), "UTF-8")}"

                Log.d("ChartingsArchives", "Delete data: $data")

                BufferedWriter(OutputStreamWriter(conn.outputStream, "UTF-8")).use { it.write(data) }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream.bufferedReader().use { it.readText() }
                conn.disconnect()

                Log.d("ChartingsArchives", "Delete response: $body")

                val root = JSONObject(body)
                val success = root.optBoolean("success", false)
                val message = root.optString(
                    "message",
                    if (success) "Record deleted successfully." else "Delete failed."
                )

                activity?.runOnUiThread {
                    if (!isAdded) return@runOnUiThread

                    if (success) {
                        showSimpleSuccess("Deleted") {
                            loadArchivedPatients()
                        }
                    } else {
                        SweetAlertDialog(requireContext(), SweetAlertDialog.ERROR_TYPE)
                            .setTitleText("Delete failed")
                            .setContentText("$message (HTTP $code)")
                            .setConfirmClickListener { dlg ->
                                dlg.dismissWithAnimation()
                            }
                            .show()
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                Log.e("ChartingsArchives", "Delete exception: ${e.message}")
                showError(e.message ?: "Delete: unexpected error")
            }
        }.start()
    }
}