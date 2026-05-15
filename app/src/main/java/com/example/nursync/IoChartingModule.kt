// IoChartingModule.kt
@file:Suppress("SetTextI18n")

package com.example.nursync
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/* ============================================================
 * [0] NETWORK MODELS (API envelopes + payloads)
 * ============================================================ */

data class ApiResponse<T>(
    val status: String,
    val message: String,
    val data: T?,
)

// Replaces old IdPayload
data class CreateResult(
    val id: Int,
    val encounter_id: Int?,
    val patient_id: Int?,
)

/** Create body (matches PHP /api/v1/chartings/io.php POST) */
data class IOCreateRequest(
    val faculty_id: Int,
    val encounter_id: Int = 0,              // allow 0 to auto-create encounter (legacy)
    val started_at: String,
    val ended_at: String? = null,
    val intake_oral_ml: Int? = 0,
    val intake_iv_ml: Int? = 0,
    val intake_tube_ml: Int? = 0,
    val output_urine_ml: Int? = 0,
    val output_stool_ml: Int? = 0,
    val output_emesis_ml: Int? = 0,
    val output_drain_ml: Int? = 0,
    val remarks: String? = null,

    // kept in body too, but main source will be query params
    val patient_id: Int? = null,

    // Optional (auto-create; backend can ignore)
    val patient_last_name: String? = null,
    val patient_first_name: String? = null,
    val hospital_no: String? = null,
    val unit: String? = null,
    val encounter_started_at: String? = null,
    val encounter_remarks: String? = null,
)

/* ---------- NEW list models that match your current JSON ---------- */
/*
Sample JSON from GET:
{
  "status":"ok",
  "message":"IO entries loaded.",
  "items":[
    {
      "id":4,
      "patient_id":6,
      "faculty_id":7,
      "logged_at":"2025-02-02 14:02:00",
      "intake_ml":740,
      "output_ml":5,
      "intake_oral_ml":240,
      "intake_iv_ml":500,
      "intake_ng_ml":60,
      "output_urine_ml":300,
      "output_stool_ml":2,
      "output_emesis_ml":2,
      "output_drain_ml":2,
      "balance_ml":735,
      "remarks":"...",
      "created_at":"...",
      "updated_at":"..."
    }
  ],
  "summary":{
    "total_intake_ml":"740",
    "total_output_ml":"5",
    "total_balance_ml":"735"
  }
}
*/

data class IOListItem(
    val id: Int,
    val patient_id: Int,
    val faculty_id: Int,
    val logged_at: String?,
    val intake_ml: Int?,
    val output_ml: Int?,
    val intake_oral_ml: Int?,
    val intake_iv_ml: Int?,
    val intake_ng_ml: Int?,        // note: "ng" in JSON
    val output_urine_ml: Int?,
    val output_stool_ml: Int?,
    val output_emesis_ml: Int?,
    val output_drain_ml: Int?,
    val balance_ml: Int?,
    val remarks: String?,
    val created_at: String?,
    val updated_at: String?,
)

data class IOSummary(
    val total_intake_ml: String?,
    val total_output_ml: String?,
    val total_balance_ml: String?,
)

data class IOListResponse(
    val status: String,
    val message: String,
    val items: List<IOListItem> = emptyList(),
    val summary: IOSummary? = null,
)

/* ---------- Legacy record (kept only so IOAdapter compiles; not used by new list) ---------- */

data class IORecord(
    val id: Int,
    val faculty_id: Int,
    val patient_id: Int,
    val encounter_id: Int,
    val started_at: String?,
    val ended_at: String?,
    val intake_oral_ml: Int?,
    val intake_iv_ml: Int?,
    val intake_tube_ml: Int?,
    val output_urine_ml: Int?,
    val output_stool_ml: Int?,
    val output_emesis_ml: Int?,
    val output_drain_ml: Int?,
    val remarks: String?,
    val created_at: String?,
    val updated_at: String?,
    val patient_name: String? = null,
    val unit: String? = null
)

/* ============================================================
 * [1] API (Retrofit interface + singleton client)
 * ============================================================ */

interface IOApi {

    // 🔹 POST: send patient_id & faculty_id both as QUERY PARAMS and in JSON body
    @POST("v1/chartings/io.php")
    fun createIO(
        @Query("patient_id") patientId: Int,
        @Query("faculty_id") facultyId: Int,
        @Body body: IOCreateRequest,
    ): Call<ApiResponse<CreateResult>>

    // ✅ list by patient + faculty (matches working URL in browser)
    @GET("v1/chartings/io.php")
    fun listByPatient(
        @Query("action") action: String = "list",
        @Query("patient_id") patientId: Int,
        @Query("faculty_id") facultyId: Int,
    ): Call<IOListResponse>
}

object IOService {
    // IMPORTANT: trailing slash + correct case with your server path
    private const val BASE_URL = "https://nursync.online/api/"

    val api: IOApi by lazy {
        val log = HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BODY }
        val http = OkHttpClient.Builder()
            .addInterceptor(log)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()

        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(http)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(IOApi::class.java)
    }
}

/* ============================================================
 * [2] SIMPLE LEGACY ADAPTER (kept in case you still use it somewhere)
 * ============================================================ */

class IOAdapter(
    private val items: MutableList<IORecord> = mutableListOf(),
) : RecyclerView.Adapter<IOAdapter.VH>() {

    fun submit(newItems: List<IORecord>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        private val title: TextView = view.findViewById(android.R.id.text1)
        private val sub: TextView = view.findViewById(android.R.id.text2)

        fun bind(it: IORecord) {
            val start = it.started_at ?: "—"
            val end = it.ended_at ?: "—"
            title.text = "Shift: $start → $end"

            val intake =
                (it.intake_oral_ml ?: 0) + (it.intake_iv_ml ?: 0) + (it.intake_tube_ml ?: 0)
            val output = (it.output_urine_ml ?: 0) + (it.output_stool_ml ?: 0) +
                    (it.output_emesis_ml ?: 0) + (it.output_drain_ml ?: 0)
            val net = intake - output
            val note = it.remarks?.takeIf { s -> s.isNotBlank() } ?: "No remarks"
            sub.text = "Intake $intake mL • Output $output mL • Net $net mL\n$note"
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LinearLayout(parent.context).apply {
            orientation = LinearLayout.VERTICAL
            val t1 = TextView(context).apply {
                id = android.R.id.text1
                setTextAppearance(android.R.style.TextAppearance_Medium)
            }
            val t2 = TextView(context).apply {
                id = android.R.id.text2
                setTextAppearance(android.R.style.TextAppearance_Small)
            }
            setPadding(24, 20, 24, 20)
            addView(t1, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            addView(t2, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(items[position])
    override fun getItemCount(): Int = items.size
}

/* ============================================================
 * [3] FRAGMENT: New Entry (fragment_io_new.xml)
 * ============================================================ */

class IoNewFragment : Fragment() {

    companion object {
        const val ARG_FACULTY_ID = "EXTRA_FACULTY_ID"
        const val ARG_ENCOUNTER_ID = "EXTRA_ENCOUNTER_ID"
        const val ARG_PATIENT_ID = "EXTRA_PATIENT_ID"

        fun newInstance(facultyId: Int, encounterId: Int, patientId: Int = 0) =
            IoNewFragment().apply {
                arguments = Bundle().apply {
                    putInt(ARG_FACULTY_ID, facultyId)
                    putInt(ARG_ENCOUNTER_ID, encounterId)
                    putInt(ARG_PATIENT_ID, patientId)
                }
            }
    }

    private var facultyId: Int = 0
    private var encounterId: Int = 0
    private var patientId: Int = 0

    // Logged at + remarks
    private lateinit var etLoggedAt: TextInputEditText
    private lateinit var etRemarks: TextInputEditText

    // Intake
    private lateinit var etIntakeOral: TextInputEditText
    private lateinit var etIntakeIV: TextInputEditText
    private lateinit var etIntakeTube: TextInputEditText
    private lateinit var etIntakeTotal: TextInputEditText

    // Output
    private lateinit var etOutputUrine: TextInputEditText
    private lateinit var etOutputStool: TextInputEditText
    private lateinit var etOutputEmesis: TextInputEditText
    private lateinit var etOutputDrain: TextInputEditText
    private lateinit var etOutputTotal: TextInputEditText

    // Net
    private lateinit var etNetBalance: TextInputEditText

    // Calculator summary
    private lateinit var tvCalcTotalIntake: TextView
    private lateinit var tvCalcTotalOutput: TextView
    private lateinit var tvCalcNetBalance: TextView
    private lateinit var btnUseTotals: Button
    private lateinit var btnAppendNote: Button

    // Buttons
    private lateinit var btnSave: Button
    private lateinit var btnCancel: Button
    private lateinit var progress: ProgressBar

    // Optional (for future encounter auto-create)
    private var etLastName: TextInputEditText? = null
    private var etFirstName: TextInputEditText? = null
    private var etHospitalNo: TextInputEditText? = null
    private var etUnit: TextInputEditText? = null
    private var etEncounterNotes: TextInputEditText? = null

    private var loggedAtMs: Long? = null

    private val serverFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    private val humanFmt = SimpleDateFormat("MM/dd/yyyy hh:mm a", Locale.getDefault())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        arguments?.let { a ->
            facultyId = a.getInt(ARG_FACULTY_ID, 0)
            encounterId = a.getInt(ARG_ENCOUNTER_ID, 0)
            patientId = a.getInt(ARG_PATIENT_ID, 0)
        }

        val prefs = requireContext().getSharedPreferences("MyAppPref", 0)
        if (facultyId == 0) facultyId = prefs.getInt("user_id", 0)
        if (encounterId == 0) encounterId = prefs.getInt("current_encounter_id", 0)
        if (patientId == 0) patientId = prefs.getInt("current_patient_id", 0)
    }

    private fun safeBack() {
        if (!isAdded) return
        view?.post { if (isAdded) parentFragmentManager.popBackStack() }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val root = inflater.inflate(R.layout.fragment_io_new, container, false)

        // Bind core views
        etLoggedAt = root.findViewById(R.id.etLoggedAt)
        etRemarks = root.findViewById(R.id.etRemarks)

        etIntakeOral = root.findViewById(R.id.etIntakeOral)
        etIntakeIV = root.findViewById(R.id.etIntakeIv)
        etIntakeTube = root.findViewById(R.id.etIntakeNg)
        etIntakeTotal = root.findViewById(R.id.etIntakeTotal)

        etOutputUrine = root.findViewById(R.id.etOutputUrine)
        etOutputStool = root.findViewById(R.id.etOutputStool)
        etOutputEmesis = root.findViewById(R.id.etOutputEmesis)
        etOutputDrain = root.findViewById(R.id.etOutputDrain)
        etOutputTotal = root.findViewById(R.id.etOutputTotal)

        etNetBalance = root.findViewById(R.id.etNetBalance)

        tvCalcTotalIntake = root.findViewById(R.id.tvCalcTotalIntake)
        tvCalcTotalOutput = root.findViewById(R.id.tvCalcTotalOutput)
        tvCalcNetBalance = root.findViewById(R.id.tvCalcNetBalance)
        btnUseTotals = root.findViewById(R.id.btnUseTotals)
        btnAppendNote = root.findViewById(R.id.btnAppendNote)

        btnSave = root.findViewById(R.id.btnSave)
        btnCancel = root.findViewById(R.id.btnCancel)

        // Close button in header (if present)
        root.findViewById<View?>(R.id.btnClose)?.setOnClickListener { safeBack() }

        // Progress overlay
        progress = ProgressBar(requireContext()).apply { isIndeterminate = true }
        (root as ViewGroup).addView(progress)
        progress.isVisible = false

        // numeric inputs
        listOf(
            etIntakeOral, etIntakeIV, etIntakeTube,
            etOutputUrine, etOutputStool, etOutputEmesis, etOutputDrain,
            etIntakeTotal, etOutputTotal, etNetBalance
        ).forEach { it.inputType = InputType.TYPE_CLASS_NUMBER }

        // Logged at date/time picker
        etLoggedAt.setOnClickListener {
            pickDateTime { ms ->
                loggedAtMs = ms
                etLoggedAt.setText(humanFmt.format(Date(ms)))
            }
        }

        // Watchers to update calculator
        val watcher = object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = updateCalculator()
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        }

        listOf(
            etIntakeOral, etIntakeIV, etIntakeTube,
            etOutputUrine, etOutputStool, etOutputEmesis, etOutputDrain
        ).forEach { it.addTextChangedListener(watcher) }

        btnUseTotals.setOnClickListener { applyCalculatorToFields() }
        btnAppendNote.setOnClickListener { appendCalculatorNote() }

        btnSave.setOnClickListener { submit() }
        btnCancel.setOnClickListener { safeBack() }

        // initial calculator state
        updateCalculator()

        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        if (facultyId == 0) {
            Snackbar.make(view, "Please login first.", Snackbar.LENGTH_LONG).show()
        }
    }

    private fun pickDateTime(onPicked: (Long) -> Unit) {
        val datePicker = MaterialDatePicker.Builder.datePicker()
            .setTitleText("Select date")
            .build()

        datePicker.addOnPositiveButtonClickListener { dateMs ->
            val cal = Calendar.getInstance().apply { timeInMillis = dateMs }
            val timePicker = MaterialTimePicker.Builder()
                .setTimeFormat(TimeFormat.CLOCK_12H)
                .setTitleText("Select time")
                .setHour(8).setMinute(0)
                .build()
            timePicker.addOnPositiveButtonClickListener {
                cal.set(Calendar.HOUR_OF_DAY, timePicker.hour)
                cal.set(Calendar.MINUTE, timePicker.minute)
                cal.set(Calendar.SECOND, 0)
                onPicked(cal.timeInMillis)
            }
            timePicker.show(childFragmentManager, "io_time")
        }
        datePicker.show(childFragmentManager, "io_date")
    }

    private fun parseInt(et: TextInputEditText?): Int =
        et?.text?.toString()?.trim()?.toIntOrNull() ?: 0

    private fun fmt(ms: Long?): String? = ms?.let { serverFmt.format(Date(it)) }

    /** Recomputes totals + net based on per-source fields and updates the calculator card. */
    private fun updateCalculator() {
        val oral = parseInt(etIntakeOral)
        val iv = parseInt(etIntakeIV)
        val tube = parseInt(etIntakeTube)
        val intakeTotal = oral + iv + tube

        val urine = parseInt(etOutputUrine)
        val stool = parseInt(etOutputStool)
        val emesis = parseInt(etOutputEmesis)
        val drain = parseInt(etOutputDrain)
        val outputTotal = urine + stool + emesis + drain

        val net = intakeTotal - outputTotal

        tvCalcTotalIntake.text = "Total Intake (mL): ${intakeTotal} mL"
        tvCalcTotalOutput.text = "Total Output (mL): ${outputTotal} mL"

        val balanceText = when {
            net > 0 -> "Net Balance (mL): $net mL — Positive"
            net < 0 -> "Net Balance (mL): $net mL — Negative"
            else -> "Net Balance (mL): 0 mL — Balanced"
        }
        tvCalcNetBalance.text = balanceText
    }

    /** Copies calculator totals into the Total Intake, Total Output, and Net Balance fields. */
    private fun applyCalculatorToFields() {
        val oral = parseInt(etIntakeOral)
        val iv = parseInt(etIntakeIV)
        val tube = parseInt(etIntakeTube)
        val intakeTotal = oral + iv + tube

        val urine = parseInt(etOutputUrine)
        val stool = parseInt(etOutputStool)
        val emesis = parseInt(etOutputEmesis)
        val drain = parseInt(etOutputDrain)
        val outputTotal = urine + stool + emesis + drain

        val net = intakeTotal - outputTotal

        etIntakeTotal.setText(intakeTotal.toString())
        etOutputTotal.setText(outputTotal.toString())
        etNetBalance.setText(net.toString())
    }

    /** Appends a human-readable note about the totals into the Remarks box. */
    private fun appendCalculatorNote() {
        val oral = parseInt(etIntakeOral)
        val iv = parseInt(etIntakeIV)
        val tube = parseInt(etIntakeTube)
        val intakeTotal = oral + iv + tube

        val urine = parseInt(etOutputUrine)
        val stool = parseInt(etOutputStool)
        val emesis = parseInt(etOutputEmesis)
        val drain = parseInt(etOutputDrain)
        val outputTotal = urine + stool + emesis + drain

        val net = intakeTotal - outputTotal
        val balanceDesc = when {
            net > 0 -> "positive fluid balance"
            net < 0 -> "negative fluid balance"
            else -> "balanced"
        }

        val note =
            "I&O summary: Intake $intakeTotal mL, Output $outputTotal mL, Net $net mL ($balanceDesc)."

        val current = etRemarks.text?.toString()?.trim().orEmpty()
        val newText = if (current.isEmpty()) note else "$current\n$note"
        etRemarks.setText(newText)
    }

    private fun submit() {
        if (facultyId == 0) {
            snack("Missing faculty id")
            return
        }
        if (patientId == 0) {
            snack("Missing patient id")
            return
        }

        val loggedAt = fmt(loggedAtMs) ?: run {
            snack("Please set Logged At")
            return
        }

        // Optional extras (for future auto-create encounter support)
        val lastName = etLastName?.text?.toString()?.trim().takeUnless { it.isNullOrEmpty() }
        val firstName = etFirstName?.text?.toString()?.trim().takeUnless { it.isNullOrEmpty() }
        val hospitalNo = etHospitalNo?.text?.toString()?.trim().takeUnless { it.isNullOrEmpty() }
        val unitStr = etUnit?.text?.toString()?.trim().takeUnless { it.isNullOrEmpty() }
        val encNotes = etEncounterNotes?.text?.toString()?.trim().takeUnless { it.isNullOrEmpty() }

        val creatingNewEncounter = !lastName.isNullOrBlank() ||
                !firstName.isNullOrBlank() ||
                !hospitalNo.isNullOrBlank() ||
                !unitStr.isNullOrBlank()

        val effectiveEncounterId = if (creatingNewEncounter) 0 else encounterId

        // Read per-source values once using parseInt()
        val oral = parseInt(etIntakeOral)
        val iv = parseInt(etIntakeIV)
        val tube = parseInt(etIntakeTube)
        val urine = parseInt(etOutputUrine)
        val stool = parseInt(etOutputStool)
        val emesis = parseInt(etOutputEmesis)
        val drain = parseInt(etOutputDrain)

        val request = IOCreateRequest(
            faculty_id = facultyId,
            encounter_id = effectiveEncounterId,
            started_at = loggedAt,
            ended_at = null,                  // single "Logged At" for now

            intake_oral_ml = oral,
            intake_iv_ml = iv,
            intake_tube_ml = tube,
            output_urine_ml = urine,
            output_stool_ml = stool,
            output_emesis_ml = emesis,
            output_drain_ml = drain,
            remarks = etRemarks.text?.toString()?.trim().takeUnless { it.isNullOrEmpty() },

            // also in body; main check is via query
            patient_id = patientId.takeIf { it > 0 },

            // optional auto-create info (backend can ignore for now)
            patient_last_name = lastName,
            patient_first_name = firstName,
            hospital_no = hospitalNo,
            unit = unitStr,
            encounter_started_at = null,
            encounter_remarks = encNotes
        )

        setBusy(true)
        IOService.api.createIO(
            patientId = patientId,
            facultyId = facultyId,
            body = request
        ).enqueue(object : Callback<ApiResponse<CreateResult>> {
            override fun onResponse(
                call: Call<ApiResponse<CreateResult>>,
                res: Response<ApiResponse<CreateResult>>,
            ) {
                setBusy(false)
                if (!res.isSuccessful) {
                    snack("HTTP ${res.code()} ${res.message()}")
                    return
                }
                val payload = res.body()
                if (payload?.status == "success") {
                    val newEnc = payload.data?.encounter_id ?: 0
                    if (newEnc > 0) {
                        encounterId = newEnc
                        requireContext().getSharedPreferences("MyAppPref", 0)
                            .edit()
                            .putInt("current_encounter_id", newEnc)
                            .apply()
                    }

                    val dlg = MaterialAlertDialogBuilder(requireContext())
                        .setTitle("✅ Entry Saved")
                        .setMessage("Your Intake & Output entry has been successfully recorded.")
                        .setPositiveButton("OK") { d, _ ->
                            d.dismiss()
                            safeBack()
                        }
                        .create()
                    dlg.show()
                    dlg.getButton(android.app.AlertDialog.BUTTON_POSITIVE)
                        ?.setTextColor(0xFF009B56.toInt())
                } else {
                    snack(payload?.message ?: "Failed to save")
                }
            }

            override fun onFailure(call: Call<ApiResponse<CreateResult>>, t: Throwable) {
                setBusy(false)
                snack("Network error: ${t.localizedMessage}")
            }
        })
    }

    private fun setBusy(b: Boolean) {
        progress.isVisible = b
        btnSave.isEnabled = !b
        btnCancel.isEnabled = !b
    }

    private fun snack(msg: String) =
        Snackbar.make(requireView(), msg, Snackbar.LENGTH_LONG).show()
}

/* ============================================================
 * [4] FRAGMENT: Index / List (fragment_io_list + item_io_card)
 * ============================================================ */


class IoListFragment : Fragment() {

    companion object {
        const val ARG_FACULTY_ID = "EXTRA_FACULTY_ID"
        const val ARG_PATIENT_ID = "EXTRA_PATIENT_ID"
        const val ARG_STATUS = "EXTRA_STATUS"
        const val ARG_PATIENT_NAME = "EXTRA_PATIENT_NAME"
        const val ARG_UNIT_LABEL = "EXTRA_UNIT_LABEL"
        const val ARG_ADMITTING_DX = "EXTRA_ADMITTING_DX"
        const val ARG_CONTACT = "EXTRA_CONTACT"


        fun newInstance(
            facultyId: Int? = null,
            patientId: Int,
            patientName: String? = null,
            unitLabel: String? = null,
            admittingDx: String? = null,
            status: String? = null,
            contact: String? = null,
        ) = IoListFragment().apply {
            arguments = Bundle().apply {
                facultyId?.let { putInt(ARG_FACULTY_ID, it) }
                putInt(ARG_PATIENT_ID, patientId)
                if (!patientName.isNullOrBlank()) putString(ARG_PATIENT_NAME, patientName)
                if (!unitLabel.isNullOrBlank()) putString(ARG_UNIT_LABEL, unitLabel)
                if (!admittingDx.isNullOrBlank()) putString(ARG_ADMITTING_DX, admittingDx)
                if (!contact.isNullOrBlank()) putString(ARG_CONTACT, contact)
                if (!status.isNullOrBlank()) putString(ARG_STATUS, status)
            }
        }
    }

    private var facultyId: Int = 0
    private var patientId: Int = 0

    private var patientName: String? = null
    private var contact: String? = null
    private var unitLabel: String? = null
    private var admittingDx: String? = null
    private var status: String? = null

    private lateinit var recycler: RecyclerView
    private lateinit var progress: ProgressBar
    private lateinit var swipe: SwipeRefreshLayout
    private lateinit var tvEmpty: TextView

    // Header views
    private lateinit var tvHeaderPatientName: TextView
    private lateinit var tvAvatar: TextView
    private lateinit var tvHeaderUnit: TextView
    private lateinit var tvHeaderDiagnosis: TextView
    private lateinit var tvHeaderContact: TextView
    private lateinit var tvHeaderStatus: TextView
    private val adapter = IOIndexAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let { a ->
            facultyId = a.getInt(ARG_FACULTY_ID, 0)
            patientId = a.getInt(ARG_PATIENT_ID, 0)
            patientName = a.getString(ARG_PATIENT_NAME)
            unitLabel = a.getString(ARG_UNIT_LABEL)
            admittingDx = a.getString(ARG_ADMITTING_DX)
            contact = a.getString(ARG_CONTACT)
            status      = a.getString(ARG_STATUS)
        }
        val prefs = requireContext().getSharedPreferences("MyAppPref", 0)
        if (facultyId == 0) facultyId = prefs.getInt("user_id", 0)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val root = inflater.inflate(R.layout.fragment_io_list, container, false)

        recycler = root.findViewById(R.id.recyclerIo)
        progress = root.findViewById(R.id.progressBar)
        swipe = root.findViewById(R.id.swipe)
        tvEmpty = root.findViewById(R.id.tvEmpty)

        // Header bindings
        tvHeaderPatientName = root.findViewById(R.id.tvHeaderPatientName)
        tvAvatar = root.findViewById(R.id.tvAvatar)
        tvHeaderUnit = root.findViewById(R.id.tvHeaderUnit)
        tvHeaderDiagnosis = root.findViewById(R.id.tvHeaderDiagnosis)
        tvHeaderContact = root.findViewById(R.id.tvHeaderContact)
        tvHeaderStatus = root.findViewById(R.id.tvHeaderStatus)

        // Contact
        val effectiveStatus = status?.takeIf { it.isNotBlank() } ?: "Active"
        tvHeaderStatus.text = effectiveStatus

        styleStatusHeader(tvHeaderStatus, effectiveStatus)   // 👈 bind
        tvHeaderContact.text = contact?.takeIf { it.isNotBlank() } ?: "—"

        // Patient name + avatar
        tvHeaderPatientName.text = patientName ?: "—"
        tvAvatar.text = (patientName?.firstOrNull()?.uppercase() ?: "P")

        // Unit / ward label
        tvHeaderUnit.text = unitLabel ?: "—"

        // Diagnosis (Admitting Dx)
        tvHeaderDiagnosis.text =
            if (admittingDx.isNullOrBlank()) "Admitting Diagnosis: Not specified"
            else " $admittingDx"


        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter
        recycler.addItemDecoration(
            DividerItemDecoration(requireContext(), DividerItemDecoration.VERTICAL)
        )

        swipe.setOnRefreshListener { load() }

        return root
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    private fun load() {
        val prefs = requireContext().getSharedPreferences("MyAppPref", 0)
        if (facultyId == 0) facultyId = prefs.getInt("user_id", 0)

        if (facultyId == 0 || patientId == 0) {
            showEmpty("Missing faculty or patient id.")
            return
        }

        setBusy(true)
        IOService.api.listByPatient(
            patientId = patientId,
            facultyId = facultyId
        ).enqueue(object : Callback<IOListResponse> {
            override fun onResponse(
                call: Call<IOListResponse>,
                res: Response<IOListResponse>
            ) {
                setBusy(false)
                val body = res.body()
                val ok = res.isSuccessful && (body?.status == "ok" || body?.status == "success")

                if (!ok || body == null) {
                    showEmpty(body?.message ?: "Failed to load")
                    return
                }

                bindList(body)
            }

            override fun onFailure(call: Call<IOListResponse>, t: Throwable) {
                setBusy(false)
                showEmpty("Network error: ${t.localizedMessage}")
            }
        })
    }

    private fun bindList(data: IOListResponse) {
        val ui = data.items.map { rec ->
            IOIndexItem(
                loggedAtLabel = rec.logged_at ?: "—",
                intakeOral = rec.intake_oral_ml ?: 0,
                intakeIv = rec.intake_iv_ml ?: 0,
                intakeNg = rec.intake_ng_ml ?: 0,
                outputUrine = rec.output_urine_ml ?: 0,
                outputStool = rec.output_stool_ml ?: 0,
                outputEmesis = rec.output_emesis_ml ?: 0,
                outputDrain = rec.output_drain_ml ?: 0,
                remarks = rec.remarks
            )
        }

        if (ui.isEmpty()) {
            showEmpty("No I&O entries yet.")
        } else {
            tvEmpty.isVisible = false
            recycler.isVisible = true
            adapter.submit(ui)
            setBusy(false)
        }
    }

    private fun setBusy(b: Boolean) {
        progress.isVisible = b && !swipe.isRefreshing
        if (!b) swipe.isRefreshing = false
    }

    private fun showEmpty(msg: String) {
        adapter.submit(emptyList())
        recycler.isVisible = false
        tvEmpty.text = msg
        tvEmpty.isVisible = true
        setBusy(false)
    }

    /* ---------- UI models + adapter (uses item_io_card.xml) ---------- */

    private data class IOIndexItem(
        val loggedAtLabel: String,
        val intakeOral: Int,
        val intakeIv: Int,
        val intakeNg: Int,
        val outputUrine: Int,
        val outputStool: Int,
        val outputEmesis: Int,
        val outputDrain: Int,
        val remarks: String?
    ) {
        val totalIntake: Int get() = intakeOral + intakeIv + intakeNg
        val totalOutput: Int get() = outputUrine + outputStool + outputEmesis + outputDrain
        val balance: Int get() = totalIntake - totalOutput

        fun summaryLine(): String =
            "Intake ${totalIntake} mL · Output ${totalOutput} mL · Balance ${balance} mL"

        fun noteLine(): String =
            "I&O summary: Intake ${totalIntake} mL, Output ${totalOutput} mL, Net ${balance} mL."
    }
    // Pill background with rounded corners + stroke
    private fun makeStatusBg(bgHex: String, strokeHex: String): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 999f     // fully pill-shaped
            setColor(Color.parseColor(bgHex))
            setStroke(2, Color.parseColor(strokeHex))
        }
    }

    private fun styleStatusHeader(tv: TextView, status: String) {
        tv.setPadding(28, 12, 28, 12)
        tv.textSize = 12f
        tv.typeface = Typeface.DEFAULT_BOLD

        when (status.lowercase()) {
            "active" -> {
                tv.text = "Active"
                tv.setTextColor(Color.parseColor("#1D7A3A"))
                tv.background = makeStatusBg("#E6F8EC", "#34C759")
            }

            "discharged" -> {
                tv.text = "Discharged"
                tv.setTextColor(Color.parseColor("#075985"))
                tv.background = makeStatusBg("#E0F2FE", "#38BDF8")
            }

            else -> {
                tv.text = "Archived"
                tv.setTextColor(Color.parseColor("#D46321"))
                tv.background = makeStatusBg("#FFF6EC", "#F3B07B")
            }
        }
    }


    private inner class IOIndexAdapter :
        RecyclerView.Adapter<IOIndexAdapter.VH>() {

        private val items = mutableListOf<IOIndexItem>()
        private val expandedPositions = mutableSetOf<Int>()

        fun submit(list: List<IOIndexItem>) {
            items.clear()
            items.addAll(list)
            expandedPositions.clear()
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_io_card, parent, false)
            return VH(v)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            holder.bind(items[position], position)
        }

        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            private val root: View = v.findViewById(R.id.rootCard)
            private val ivChevron: ImageView = v.findViewById(R.id.ivChevron)

            private val tvHeaderDateTime: TextView = v.findViewById(R.id.tvHeaderDateTime)
            private val tvHeaderSummary: TextView = v.findViewById(R.id.tvHeaderSummary)
            private val tvHeaderNote: TextView = v.findViewById(R.id.tvHeaderNote)

            private val tvOral: TextView = v.findViewById(R.id.tvOral)
            private val tvNg: TextView = v.findViewById(R.id.tvNg)
            private val tvStool: TextView = v.findViewById(R.id.tvStool)
            private val tvDrain: TextView = v.findViewById(R.id.tvDrain)
            private val tvIv: TextView = v.findViewById(R.id.tvIv)
            private val tvUrine: TextView = v.findViewById(R.id.tvUrine)
            private val tvEmesis: TextView = v.findViewById(R.id.tvEmesis)

            private val tvRemarks: TextView = v.findViewById(R.id.tvRemarks)
            private val tvLoggedAt: TextView = v.findViewById(R.id.tvLoggedAt)
            private val tvFooterBalance: TextView = v.findViewById(R.id.tvFooterBalance)

            private val layoutDetails: View = v.findViewById(R.id.layoutDetails)

            fun bind(item: IOIndexItem, position: Int) {
                // header
                tvHeaderDateTime.text = item.loggedAtLabel
                tvHeaderSummary.text = item.summaryLine()
                tvHeaderNote.text = item.noteLine()

                // details: per-source values
                tvOral.text = "${item.intakeOral} mL"
                tvNg.text = "${item.intakeNg} mL"
                tvStool.text = "${item.outputStool} mL"
                tvDrain.text = "${item.outputDrain} mL"
                tvIv.text = "${item.intakeIv} mL"
                tvUrine.text = "${item.outputUrine} mL"
                tvEmesis.text = "${item.outputEmesis} mL"

                // remarks / footer
                tvRemarks.text = item.remarks?.takeIf { it.isNotBlank() }
                    ?: "No additional remarks."
                tvLoggedAt.text = "Logged at ${item.loggedAtLabel}"
                tvFooterBalance.text = "Net fluid balance: ${item.balance} mL"

                // color for net balance
                val balColor = when {
                    item.balance > 0 -> 0xFF059669.toInt() // positive
                    item.balance < 0 -> 0xFFDC2626.toInt() // negative
                    else -> 0xFF6B7280.toInt()            // zero
                }
                tvFooterBalance.setTextColor(balColor)

                // expanded / collapsed state
                val expanded = expandedPositions.contains(position)
                layoutDetails.visibility = if (expanded) View.VISIBLE else View.GONE
                ivChevron.rotation = if (expanded) 180f else 0f

                // toggle on card tap
                root.setOnClickListener {
                    if (expanded) expandedPositions.remove(position)
                    else expandedPositions.add(position)
                    notifyItemChanged(position)
                }
            }
        }
    }
}

/* ============================================================
 * [5] ROUTING (for reference in CiChartingsLibraryFragment.go(route)):
 *      "io/new"   -> IoNewFragment.newInstance(facultyId, encounterId, patientId)
 *      "io/index" -> IoListFragment.newInstance(facultyId, patientId, name, unit, admittingDx)
 * ============================================================ */
