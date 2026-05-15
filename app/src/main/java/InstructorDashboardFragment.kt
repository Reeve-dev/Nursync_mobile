package com.example.nursync.ci.dashboard

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.android.volley.DefaultRetryPolicy
import com.android.volley.Request
import com.android.volley.toolbox.StringRequest
import com.android.volley.toolbox.Volley
import com.example.nursync.AssessmentGuidesFragment
import com.example.nursync.CompetencyRequirementsFragment
import com.example.nursync.R
import com.example.nursync.SkillMasteryListFragment
import com.example.nursync.WardOrientationFragment
import com.google.android.material.card.MaterialCardView
import org.json.JSONObject
import kotlin.math.min

class InstructorDashboardFragment : Fragment(R.layout.fragment_ci_instructor_dashboard) {

    // Dashboard stats
    private lateinit var tvActiveChartingPatients: TextView
    private lateinit var tvActivePatients: TextView
    private lateinit var tvDischargedPatients: TextView

    // Module cards
    private lateinit var cardAssessmentGuides: MaterialCardView
    private lateinit var cardSkillMastery: MaterialCardView
    private lateinit var cardWardOrientation: MaterialCardView
    private lateinit var cardCompetency: MaterialCardView
    private lateinit var cardClinicalExperience: MaterialCardView
    private lateinit var cardNurseMode: MaterialCardView

    // SharedPreferences
    private lateinit var sharedPreferences: SharedPreferences
    private var currentUserId: Int = -1

    companion object {
        private const val PREF_NAME = "MyAppPref"
        private const val KEY_IS_LOGGED_IN = "isLoggedIn"
        private const val KEY_USER_ID = "userId"
        private const val KEY_USER_NAME = "userName"
        private const val KEY_FACULTY_ID = "facultyId"

        // FIXED API URLs - Using root /api/ folder for all
        private const val ASSESSMENT_GUIDES_COUNT_URL = "https://nursync.online/api/v1/assessments/CI_assessment_guides.php?action=list&faculty_id="
        private const val SKILL_MASTERY_COUNT_URL = "https://nursync.online/api/v1/skill_mastery_checklist/Skill_Mastery_Checklist.php?action=view&faculty_id="
        private const val COMPETENCY_REQUIREMENTS_COUNT_URL = "https://nursync.online/api/v1/comp_requirements/CompetenciesRequirements.php?action=list&type=item&faculty_id="
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Initialize SharedPreferences
        sharedPreferences = requireContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

        // Check if user is logged in
        if (!isLoggedIn()) {
            redirectToLogin()
            return
        }

        // Get current user info
        currentUserId = getCurrentUserId()
        val userName = getCurrentUserName()

        Log.d("InstructorDashboard", "👤 Instructor logged in:")
        Log.d("InstructorDashboard", "   ID: $currentUserId")
        Log.d("InstructorDashboard", "   Name: $userName")
        Log.d("InstructorDashboard", "   Faculty ID: ${getFacultyId()}")

        // Bind views
        tvActiveChartingPatients = view.findViewById(R.id.tvActiveChartingPatients)
        tvActivePatients = view.findViewById(R.id.tvActivePatients)
        tvDischargedPatients = view.findViewById(R.id.tvDischargedPatients)

        cardAssessmentGuides = view.findViewById(R.id.cardAssessmentGuides)
        cardSkillMastery = view.findViewById(R.id.cardSkillMastery)
        cardWardOrientation = view.findViewById(R.id.cardWardOrientation)
        cardCompetency = view.findViewById(R.id.cardCompetency)
        cardNurseMode = view.findViewById(R.id.cardNurseMode)
        // cardClinicalExperience = view.findViewById(R.id.cardClinicalExperience)

        // Setup placeholders
        setupStatsPlaceholders()

        // Test API URLs first (for debugging)
        testApiUrls()

        // Fetch dashboard stats
        fetchDashboardStats()

        // Setup click listeners
        setupClickListeners()
    }

    private fun isLoggedIn(): Boolean {
        return sharedPreferences.getBoolean(KEY_IS_LOGGED_IN, false)
    }

    private fun getCurrentUserId(): Int {
        return sharedPreferences.getInt(KEY_USER_ID, -1)
    }

    private fun getCurrentUserName(): String {
        return sharedPreferences.getString(KEY_USER_NAME, "") ?: ""
    }

    private fun getFacultyId(): String {
        return sharedPreferences.getString(KEY_FACULTY_ID, "") ?: ""
    }

    private fun redirectToLogin() {
        Log.e("InstructorDashboard", "User not logged in")
        Toast.makeText(requireContext(), "Please log in first", Toast.LENGTH_SHORT).show()
        requireActivity().onBackPressed()
    }

    private fun setupStatsPlaceholders() {
        tvActiveChartingPatients.text = "–"
        tvActivePatients.text = "–"
        tvDischargedPatients.text = "–"
    }

    /* ---------------- Test API URLs (Debugging) ---------------- */

    private fun testApiUrls() {
        if (currentUserId <= 0) return

        val testUrls = listOf(
            "Assessment Guides" to "$ASSESSMENT_GUIDES_COUNT_URL$currentUserId",
            "Skill Mastery" to "$SKILL_MASTERY_COUNT_URL$currentUserId",
            "Competency Requirements" to "$COMPETENCY_REQUIREMENTS_COUNT_URL$currentUserId"
        )

        Log.d("ApiTest", "🧪 Testing API URLs for user ID: $currentUserId")

        testUrls.forEach { (name, url) ->
            Log.d("ApiTest", "   $name: $url")

            val request = StringRequest(Request.Method.GET, url,
                { response ->
                    try {
                        Log.d("ApiTest", "✅ $name SUCCESS (first 200 chars):")
                        Log.d("ApiTest", "   ${response.substring(0, min(200, response.length))}")

                        // Try to parse JSON to see structure
                        val json = JSONObject(response)
                        val keys = json.keys().asSequence().toList()
                        Log.d("ApiTest", "   JSON keys: ${keys.joinToString(", ")}")
                    } catch (e: Exception) {
                        Log.d("ApiTest", "✅ $name SUCCESS (raw): $response")
                    }
                },
                { error ->
                    val statusCode = error.networkResponse?.statusCode ?: 0
                    Log.e("ApiTest", "❌ $name ERROR $statusCode: ${error.message}")

                    if (error.networkResponse != null && error.networkResponse.data != null) {
                        val errorBody = String(error.networkResponse.data, Charsets.UTF_8)
                        Log.e("ApiTest", "   Error response: $errorBody")
                    }
                }
            )

            request.retryPolicy = DefaultRetryPolicy(5000, 0, 1.0f)
            Volley.newRequestQueue(requireContext()).add(request)
        }
    }

    /* ---------------- Dashboard Stats Fetching ---------------- */

    private fun fetchDashboardStats() {
        if (currentUserId <= 0) {
            Log.e("Dashboard", "Invalid user ID: $currentUserId")
            return
        }

        Log.d("Dashboard", "📊 Fetching stats for user ID: $currentUserId")

        // Fetch assessment guides count (for tvActiveChartingPatients)
        fetchAssessmentGuidesCount()

        // Fetch skill mastery count (for tvActivePatients)
        fetchSkillMasteryCount()

        // Fetch competency requirements count (for tvDischargedPatients)
        fetchCompetencyRequirementsCount()
    }

    private fun fetchAssessmentGuidesCount() {
        val url = "$ASSESSMENT_GUIDES_COUNT_URL$currentUserId"
        Log.d("Dashboard", "📥 Fetching assessment guides: $url")

        val request = StringRequest(
            Request.Method.GET, url,
            { response ->
                try {
                    val obj = JSONObject(response)
                    if (obj.optBoolean("ok", false)) {
                        val guides = obj.optJSONArray("guides")
                        val count = guides?.length() ?: 0

                        Log.d("Dashboard", "✅ Assessment guides count: $count")

                        requireActivity().runOnUiThread {
                            tvActiveChartingPatients.text = count.toString()
                        }
                    } else {
                        val error = obj.optString("error", "Unknown error")
                        Log.e("Dashboard", "❌ Assessment guides API error: $error")
                        requireActivity().runOnUiThread {
                            tvActiveChartingPatients.text = "0"
                        }
                    }
                } catch (e: Exception) {
                    Log.e("Dashboard", "❌ Error parsing assessment guides: ${e.message}")
                    requireActivity().runOnUiThread {
                        tvActiveChartingPatients.text = "0"
                    }
                }
            },
            { error ->
                val statusCode = error.networkResponse?.statusCode ?: 0
                Log.e("Dashboard", "❌ Network error fetching assessment guides ($statusCode): ${error.message}")
                requireActivity().runOnUiThread {
                    tvActiveChartingPatients.text = "0"
                }
            }
        )

        request.retryPolicy = DefaultRetryPolicy(10000, 1, 1.0f)
        Volley.newRequestQueue(requireContext()).add(request)
    }

    private fun fetchSkillMasteryCount() {
        val url = "$SKILL_MASTERY_COUNT_URL$currentUserId"
        Log.d("Dashboard", "📥 Fetching skill mastery: $url")

        val request = StringRequest(
            Request.Method.GET, url,
            { response ->
                try {
                    val obj = JSONObject(response)
                    if (obj.optBoolean("ok", false)) {
                        val list = obj.optJSONArray("list")
                        val count = list?.length() ?: 0

                        Log.d("Dashboard", "✅ Skill mastery count: $count")

                        requireActivity().runOnUiThread {
                            tvActivePatients.text = count.toString()
                        }
                    } else {
                        val error = obj.optString("error", "Unknown error")
                        Log.e("Dashboard", "❌ Skill mastery API error: $error")
                        requireActivity().runOnUiThread {
                            tvActivePatients.text = "0"
                        }
                    }
                } catch (e: Exception) {
                    Log.e("Dashboard", "❌ Error parsing skill mastery: ${e.message}")
                    // Try alternative response format
                    try {
                        val obj = JSONObject(response)
                        val items = obj.optJSONArray("items") ?: obj.optJSONArray("data")
                        val count = items?.length() ?: 0

                        requireActivity().runOnUiThread {
                            tvActivePatients.text = count.toString()
                        }
                        Log.d("Dashboard", "✅ Skill mastery count (alt format): $count")
                    } catch (e2: Exception) {
                        requireActivity().runOnUiThread {
                            tvActivePatients.text = "0"
                        }
                    }
                }
            },
            { error ->
                val statusCode = error.networkResponse?.statusCode ?: 0
                Log.e("Dashboard", "❌ Network error fetching skill mastery ($statusCode): ${error.message}")

                // If 404, try alternative URL
                if (statusCode == 404) {
                    Log.d("Dashboard", "⚠️ Trying alternative URL for skill mastery...")
                    tryAlternativeSkillMasteryUrl()
                } else {
                    requireActivity().runOnUiThread {
                        tvActivePatients.text = "0"
                    }
                }
            }
        )

        request.retryPolicy = DefaultRetryPolicy(10000, 1, 1.0f)
        Volley.newRequestQueue(requireContext()).add(request)
    }

    private fun tryAlternativeSkillMasteryUrl() {
        // Try v1 folder
        val altUrl = "https://nursync.online/api/v1/skill_mastery_checklist/Skill_Mastery_Checklist.php?action=view&faculty_id=$currentUserId"
        Log.d("Dashboard", "🔄 Trying alternative: $altUrl")

        val request = StringRequest(Request.Method.GET, altUrl,
            { response ->
                try {
                    val obj = JSONObject(response)
                    if (obj.optBoolean("ok", false)) {
                        val list = obj.optJSONArray("list")
                        val count = list?.length() ?: 0

                        requireActivity().runOnUiThread {
                            tvActivePatients.text = count.toString()
                        }
                        Log.d("Dashboard", "✅ Skill mastery count (v1 folder): $count")
                    }
                } catch (e: Exception) {
                    requireActivity().runOnUiThread {
                        tvActivePatients.text = "0"
                    }
                }
            },
            { error ->
                requireActivity().runOnUiThread {
                    tvActivePatients.text = "0"
                }
            }
        )

        Volley.newRequestQueue(requireContext()).add(request)
    }

    private fun fetchCompetencyRequirementsCount() {
        val url = "$COMPETENCY_REQUIREMENTS_COUNT_URL$currentUserId"
        Log.d("Dashboard", "📥 Fetching competency requirements: $url")

        val request = StringRequest(
            Request.Method.GET, url,
            { response ->
                try {
                    val obj = JSONObject(response)
                    // Try different success indicators
                    if (obj.optBoolean("ok", false) || obj.optBoolean("success", false)) {
                        // Try different response formats
                        val items = obj.optJSONArray("items") ?:
                        obj.optJSONArray("data") ?:
                        obj.optJSONArray("list")
                        val count = items?.length() ?: 0

                        Log.d("Dashboard", "✅ Competency requirements count: $count")

                        requireActivity().runOnUiThread {
                            tvDischargedPatients.text = count.toString()
                        }
                    } else {
                        val error = obj.optString("error", obj.optString("message", "Unknown error"))
                        Log.e("Dashboard", "❌ Competency API error: $error")
                        requireActivity().runOnUiThread {
                            tvDischargedPatients.text = "0"
                        }
                    }
                } catch (e: Exception) {
                    Log.e("Dashboard", "❌ Error parsing competency: ${e.message}")
                    // Try to parse as simple array
                    try {
                        val items = JSONObject(response).optJSONArray("items")
                        val count = items?.length() ?: 0

                        requireActivity().runOnUiThread {
                            tvDischargedPatients.text = count.toString()
                        }
                        Log.d("Dashboard", "✅ Competency count (simple format): $count")
                    } catch (e2: Exception) {
                        requireActivity().runOnUiThread {
                            tvDischargedPatients.text = "0"
                        }
                    }
                }
            },
            { error ->
                val statusCode = error.networkResponse?.statusCode ?: 0
                Log.e("Dashboard", "❌ Network error fetching competency ($statusCode): ${error.message}")

                // If 404, try alternative URL
                if (statusCode == 404) {
                    Log.d("Dashboard", "⚠️ Trying alternative URL for competency...")
                    tryAlternativeCompetencyUrl()
                } else {
                    requireActivity().runOnUiThread {
                        tvDischargedPatients.text = "0"
                    }
                }
            }
        )

        request.retryPolicy = DefaultRetryPolicy(10000, 1, 1.0f)
        Volley.newRequestQueue(requireContext()).add(request)
    }

    private fun tryAlternativeCompetencyUrl() {
        // Try v1 folder
        val altUrl = "https://nursync.online/api/v1/comp_requirements/CompetenciesRequirements.php?action=list&type=item&faculty_id=$currentUserId"
        Log.d("Dashboard", "🔄 Trying alternative: $altUrl")

        val request = StringRequest(Request.Method.GET, altUrl,
            { response ->
                try {
                    val obj = JSONObject(response)
                    if (obj.optBoolean("ok", false) || obj.optBoolean("success", false)) {
                        val items = obj.optJSONArray("items") ?: obj.optJSONArray("data")
                        val count = items?.length() ?: 0

                        requireActivity().runOnUiThread {
                            tvDischargedPatients.text = count.toString()
                        }
                        Log.d("Dashboard", "✅ Competency count (v1 folder): $count")
                    }
                } catch (e: Exception) {
                    requireActivity().runOnUiThread {
                        tvDischargedPatients.text = "0"
                    }
                }
            },
            { error ->
                requireActivity().runOnUiThread {
                    tvDischargedPatients.text = "0"
                }
            }
        )

        Volley.newRequestQueue(requireContext()).add(request)
    }

    /* ---------------- Click Listeners ---------------- */

    private fun setupClickListeners() {
        cardAssessmentGuides.setOnClickListener {
            openFragmentWithUserFilter(AssessmentGuidesFragment::class.java)
        }

        cardSkillMastery.setOnClickListener {
            openFragmentWithUserFilter(SkillMasteryListFragment::class.java)
        }

        cardWardOrientation.setOnClickListener {
            openFragmentWithUserFilter(WardOrientationFragment::class.java)
        }

        cardCompetency.setOnClickListener {
            openFragmentWithUserFilter(CompetencyRequirementsFragment::class.java)
        }

        /*
        cardClinicalExperience.setOnClickListener {
            openFragmentWithUserFilter(MyClinicalExperienceFragment::class.java)
        }
        */

        cardNurseMode.setOnClickListener {
            (activity as? com.example.nursync.MainActivity)?.switchMode()
        }
    }

    private fun openFragmentWithUserFilter(fragmentClass: Class<out Fragment>) {
        try {
            val fragment = fragmentClass.newInstance()

            // Pass user ID as argument
            val args = Bundle().apply {
                putInt("user_id", currentUserId)
                putString("faculty_id", getFacultyId())
            }
            fragment.arguments = args

            replaceFragment(fragment)
        } catch (e: Exception) {
            e.printStackTrace()
            // Fallback to regular fragment without user ID
            replaceFragment(fragmentClass.newInstance())
        }
    }

    private fun replaceFragment(fragment: Fragment) {
        parentFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .addToBackStack(null)
            .commit()
    }
}