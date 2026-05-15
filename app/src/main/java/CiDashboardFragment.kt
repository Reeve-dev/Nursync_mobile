package com.example.nursync.ci.dashboard

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.android.volley.DefaultRetryPolicy
import com.android.volley.Request
import com.android.volley.toolbox.StringRequest
import com.android.volley.toolbox.Volley
import com.example.nursync.MainActivity
import com.example.nursync.R
import com.example.nursync.chartings.ChartingsFragment
import com.example.nursync.drugs.DrugListFragment
import com.google.android.material.card.MaterialCardView
import com.example.nursync.procedures.ProceduresListFragment
import org.json.JSONObject
import kotlin.math.min


class CiDashboardFragment : Fragment(R.layout.fragment_ci_dashboard) {

    // Top stats

    // ...
    private lateinit var btnInstructorMode: LinearLayout
    private lateinit var tvInstructorModeLabel: TextView
    private lateinit var iconInstructorMode: android.widget.ImageView
// ...

    private lateinit var tvActiveChartingPatients: TextView
    private lateinit var tvActivePatients: TextView
    private lateinit var tvDischargedPatients: TextView

    // Quick actions
    private lateinit var btnOpenChartings: LinearLayout
    private lateinit var btnOpenProcedureGuides: LinearLayout
    private lateinit var btnOpenDrugGuides: LinearLayout
    private lateinit var btnEmergencyProtocol: LinearLayout

    // Core clinical module cards
    private lateinit var cardPatientTask: MaterialCardView
    private lateinit var cardProcedureGuides: MaterialCardView
    private lateinit var cardDrugEmergency: MaterialCardView

    // 🔹 Badges
    private lateinit var badgePatientTask: TextView
    private lateinit var badgeProcedureGuides: TextView

    // API base URLs
    private val DASHBOARD_STATS_BASE_URL =
        "https://nursync.online/api/v1/procedures/procedures.php?action=patient_stats"

    private val PROCEDURES_COUNT_BASE_URL =
        "https://nursync.online/api/v1/procedures/procedures.php?action=list&per_page=1"

    private val CHARTING_PATIENTS_BASE_URL =
        "https://nursync.online/api/v1/chartings/chartings_patients_list.php"

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        bindViews(view)
        setupStatsPlaceholders()

        // 🔹 Show current mode in the dashboard UI
        val currentMode = CiModePrefs.getMode(requireContext())
        applyCiModeUi(currentMode)

        setupQuickActions()
        setupModuleCards()

        fetchDashboardStats()
        fetchProceduresCount()
        fetchActiveChartingPatientsCount()
    }

    private fun applyCiModeUi(mode: CiMode) {
        when (mode) {
            CiMode.INSTRUCTOR -> {
                tvInstructorModeLabel.text = "Instructor mode (full access)"
                // Optional: green-ish tint
                iconInstructorMode.setColorFilter(
                    android.graphics.Color.parseColor("#16A34A")
                )
            }
            CiMode.NURSE -> {
                tvInstructorModeLabel.text = "Nurse mode (bedside view)"
                // Optional: blue-ish tint
                iconInstructorMode.setColorFilter(
                    android.graphics.Color.parseColor("#2563EB")
                )
            }
        }
    }

    private fun bindViews(view: View) {
        // Stats
        tvActiveChartingPatients = view.findViewById(R.id.tvActiveChartingPatients)
        tvActivePatients = view.findViewById(R.id.tvActivePatients)
        tvDischargedPatients = view.findViewById(R.id.tvDischargedPatients)

        // Quick actions
        btnOpenChartings = view.findViewById(R.id.btnOpenChartings)
        btnOpenProcedureGuides = view.findViewById(R.id.btnOpenProcedureGuides)
        btnOpenDrugGuides = view.findViewById(R.id.btnOpenDrugGuides)
        btnEmergencyProtocol = view.findViewById(R.id.btnEmergencyProtocol)
        btnInstructorMode = view.findViewById(R.id.btnInstructorMode)
        tvInstructorModeLabel = view.findViewById(R.id.tvInstructorModeLabel)
        iconInstructorMode = view.findViewById(R.id.iconInstructorMode)

        // Cards
        cardPatientTask = view.findViewById(R.id.cardPatientTask)
        cardProcedureGuides = view.findViewById(R.id.cardProcedureGuides)
        cardDrugEmergency = view.findViewById(R.id.cardDrugEmergency)

        // 🔹 Badges
        badgePatientTask = view.findViewById(R.id.badgePatientTask)
        badgeProcedureGuides = view.findViewById(R.id.badgeProcedureGuides)
    }


    /* ---------------- Stats placeholders ---------------- */

    private fun setupStatsPlaceholders() {
        tvActiveChartingPatients.text = "–"
        tvActivePatients.text = "–"
        tvDischargedPatients.text = "–"

        badgePatientTask.text = "…"
        badgeProcedureGuides.text = "…"
    }

    /* ---------------- Dashboard stats (top 3) ---------------- */

    private fun fetchDashboardStats() {
        val ctx = requireContext()
        val queue = Volley.newRequestQueue(ctx)

        // Get the CORRECT ID (database userId, not employee facultyId)
        val userId = getFacultyIdOrNull()

        // Debug logging
        Log.d("DashboardDebug", "📊 ================================")
        Log.d("DashboardDebug", "📊 fetchDashboardStats() called")
        Log.d("DashboardDebug", "📊 Base URL: $DASHBOARD_STATS_BASE_URL")
        Log.d("DashboardDebug", "📊 User ID from SharedPrefs: $userId")

        // Build URL with faculty_id parameter
        val url = if (userId != null) {
            // IMPORTANT: Use userId (database ID), NOT facultyId (employee ID)
            val urlWithParam = "$DASHBOARD_STATS_BASE_URL&faculty_id=$userId"
            Log.d("DashboardDebug", "📊 URL with parameter: $urlWithParam")
            urlWithParam
        } else {
            Log.d("DashboardDebug", "⚠️ No user ID found, using base URL")
            DASHBOARD_STATS_BASE_URL
        }

        Log.d("DashboardDebug", "📤 Sending GET request to: $url")

        val request = StringRequest(
            Request.Method.GET,
            url,
            { response ->
                try {
                    Log.d("DashboardDebug", "✅ Received API response")
                    Log.d("DashboardDebug", "✅ Raw response (first 500 chars): ${response.substring(0, min(500, response.length))}")

                    val obj = JSONObject(response)
                    val success = obj.optBoolean("ok", false)

                    if (success) {
                        val activeCharting = obj.optInt("active_charting", 0)
                        val activePatients = obj.optInt("active_patients", 0)
                        val dischargedPatients = obj.optInt("discharged_patients", 0)

                        Log.d("DashboardDebug", "📈 Parsed Stats:")
                        Log.d("DashboardDebug", "📈   Active Charting: $activeCharting")
                        Log.d("DashboardDebug", "📈   Active Patients: $activePatients")
                        Log.d("DashboardDebug", "📈   Discharged Patients: $dischargedPatients")

                        // Update UI on main thread
                        requireActivity().runOnUiThread {
                            tvActiveChartingPatients.text = activeCharting.toString()
                            tvActivePatients.text = activePatients.toString()
                            tvDischargedPatients.text = dischargedPatients.toString()
                        }
                    } else {
                        val errorMsg = obj.optString("error", obj.optString("message", "Unknown error"))
                        Log.e("DashboardDebug", "❌ API returned error: $errorMsg")
                        Toast.makeText(ctx, "Error: $errorMsg", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    Log.e("DashboardDebug", "❌ JSON parsing error: ${e.message}")
                    e.printStackTrace()
                    Toast.makeText(ctx, "Failed to parse stats", Toast.LENGTH_SHORT).show()
                }
            },
            { error ->
                Log.e("DashboardDebug", "❌ Volley error: ${error.message}")
                Log.e("DashboardDebug", "❌ Network error details:", error)

                // More detailed error handling
                if (error.networkResponse != null) {
                    Log.e("DashboardDebug", "❌ Status code: ${error.networkResponse.statusCode}")
                    Log.e("DashboardDebug", "❌ Response data: ${String(error.networkResponse.data, Charsets.UTF_8)}")
                }

                Toast.makeText(ctx, "Unable to load dashboard stats", Toast.LENGTH_SHORT).show()
            }
        )

        // Set retry policy
        request.retryPolicy = DefaultRetryPolicy(
            10000, // 10 seconds timeout
            1, // max retries
            DefaultRetryPolicy.DEFAULT_BACKOFF_MULT
        )

        // Add to request queue
        queue.add(request)

        Log.d("DashboardDebug", "📤 Request added to queue")
    }

    /* ---------------- Procedures count -> badgeProcedureGuides ---------------- */

    private fun fetchProceduresCount() {
        val ctx = requireContext()
        val queue = Volley.newRequestQueue(ctx)

        // DON'T send faculty_id for this call - get ALL records
        val url = PROCEDURES_COUNT_BASE_URL  // No faculty_id parameter!

        Log.d("DashboardDebug", "📊 Procedures Count - Showing ALL records")
        Log.d("DashboardDebug", "🌐 URL: $url")

        val request = StringRequest(
            Request.Method.GET,
            url,
            { response ->
                try {
                    val obj = JSONObject(response)
                    if (!obj.optBoolean("ok", false)) return@StringRequest

                    val total = obj.optInt("total", 0)
                    val label = if (total == 1) "1 procedure" else "$total procedures"

                    // Update the badge
                    requireActivity().runOnUiThread {
                        badgeProcedureGuides.text = label
                    }

                    Log.d("DashboardDebug", "✅ Total procedures (all users): $total")

                } catch (e: Exception) {
                    e.printStackTrace()
                }
            },
            { error ->
                error.printStackTrace()
            }
        )

        request.retryPolicy = DefaultRetryPolicy(8000, 1, DefaultRetryPolicy.DEFAULT_BACKOFF_MULT)
        queue.add(request)
    }

    /* ---------------- ACTIVE charting patients -> badgePatientTask ---------------- */

    private fun fetchActiveChartingPatientsCount() {
        val ctx = requireContext()
        val queue = Volley.newRequestQueue(ctx)

        val facultyId = getFacultyIdOrNull()
        val url = if (facultyId != null) {
            "$CHARTING_PATIENTS_BASE_URL?status=active&faculty_id=$facultyId&per_page=1"
        } else {
            "$CHARTING_PATIENTS_BASE_URL?status=active&per_page=1"
        }

        val request = StringRequest(
            Request.Method.GET,
            url,
            { response ->
                try {
                    val obj = JSONObject(response)
                    if (!obj.optBoolean("success", false)) return@StringRequest

                    val meta = obj.getJSONObject("meta")
                    val total = meta.optInt("total", 0)
                    val label = if (total == 1) "1 patient" else "$total patients"
                    badgePatientTask.text = label
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            },
            { error ->
                error.printStackTrace()
            }
        )

        request.retryPolicy = DefaultRetryPolicy(8000, 1, DefaultRetryPolicy.DEFAULT_BACKOFF_MULT)
        queue.add(request)
    }

    /* ---------------- SharedPreferences helper ---------------- */

    // In CiDashboardFragment.kt - Update getFacultyIdOrNull()

    // Replace your entire getFacultyIdOrNull() function with this:

    private fun getFacultyIdOrNull(): Int? {
        val prefs = requireContext().getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)

        // CHANGE THIS: Use userId (63) NOT facultyId (252008)
        val userId = prefs.getInt("userId", -1)

        Log.d("DashboardDebug", "🔵 Using DATABASE userId: $userId (NOT employee ID)")

        return if (userId > 0) userId else null
    }

    /* ---------------- Quick actions ---------------- */

    private fun setupQuickActions() {
        btnOpenChartings.setOnClickListener {
            replaceFragment(ChartingsFragment())
        }

        btnOpenProcedureGuides.setOnClickListener {
            replaceFragment(ProceduresListFragment())
        }

        btnOpenDrugGuides.setOnClickListener {
            replaceFragment(DrugListFragment())
        }

        btnEmergencyProtocol.setOnClickListener {
            replaceFragment(Fragment())
        }

        // 🔹 Toggle Instructor / Nurse mode here
        btnInstructorMode.setOnClickListener {
            (activity as? MainActivity)?.switchMode()
        }
    }


    /* ---------------- Module cards ---------------- */

    private fun setupModuleCards() {
        cardPatientTask.setOnClickListener {
            replaceFragment(ChartingsFragment())
        }

        cardProcedureGuides.setOnClickListener {
            replaceFragment(ProceduresListFragment())
        }

        cardDrugEmergency.setOnClickListener {
            replaceFragment(Fragment())
        }
    }

    /* ---------------- Navigation helper ---------------- */

    private fun replaceFragment(fragment: Fragment) {
        parentFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .addToBackStack(null)
            .commit()
    }
}

// Simple CI mode enum
enum class CiMode {
    INSTRUCTOR,
    NURSE
}

// SharedPreferences helper for CI mode
object CiModePrefs {
    private const val PREF_NAME = "nursync_ci_mode"
    private const val KEY_MODE = "mode"

    fun getMode(context: Context): CiMode {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val value = prefs.getString(KEY_MODE, CiMode.INSTRUCTOR.name)
        return try {
            CiMode.valueOf(value ?: CiMode.INSTRUCTOR.name)
        } catch (_: Exception) {
            CiMode.INSTRUCTOR
        }
    }

    fun setMode(context: Context, mode: CiMode) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_MODE, mode.name).apply()
    }

    fun toggleMode(context: Context): CiMode {
        val current = getMode(context)
        val next = if (current == CiMode.INSTRUCTOR) CiMode.NURSE else CiMode.INSTRUCTOR
        setMode(context, next)
        return next
    }
}

