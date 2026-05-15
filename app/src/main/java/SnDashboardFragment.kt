package com.example.nursync

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.example.nursync.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class SnDashboardFragment : Fragment() {

    // UI Components
    private lateinit var tvActivePatients: TextView
    private lateinit var tvDischargedPatients: TextView

    // Coroutine scope
    private val coroutineScope = CoroutineScope(Dispatchers.Main + Job())

    // API URLs (You'll need to replace these with your actual URLs)
    private val skillChecklistUrl = "http://nursync.online/api/v1/skill_mastery_checklist/skill_checklist.php?status=published"
    private val emergencyProtocolsUrl = "http://nursync.online/api/v1/emergency/emergency_protocols.php?status=published"

    // OkHttp Client
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.sn_dashboard, container, false)

        // Initialize TextViews
        tvActivePatients = view.findViewById(R.id.tvActivePatients)
        tvDischargedPatients = view.findViewById(R.id.tvDischargedPatients)

        // Set default values
        tvActivePatients.text = "0"
        tvDischargedPatients.text = "0"

        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Load data when fragment is ready
        loadSkillChecklistCount()
        loadEmergencyProtocolsCount()
    }

    private fun loadSkillChecklistCount() {
        coroutineScope.launch(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url(skillChecklistUrl)
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("Unexpected code $response")

                    val responseBody = response.body?.string()
                    if (responseBody != null) {
                        val jsonResponse = JSONObject(responseBody)

                        // Parse response based on your API structure
                        val success = jsonResponse.optBoolean("success", false)
                        if (success) {
                            val data = jsonResponse.optJSONArray("data")
                            val count = data?.length() ?: 0

                            // Update UI on main thread
                            launch(Dispatchers.Main) {
                                tvActivePatients.text = count.toString()
                            }
                        } else {
                            val message = jsonResponse.optString("message", "Unknown error")
                            Log.e("Dashboard", "Skill Checklist API error: $message")
                            showErrorOnUI("Error loading active patients")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("Dashboard", "Error fetching skill checklist: ${e.message}")
                launch(Dispatchers.Main) {
                    showErrorOnUI("Network error for active patients")
                }
            }
        }
    }

    private fun loadEmergencyProtocolsCount() {
        coroutineScope.launch(Dispatchers.IO) {
            try {
                // For counting, we fetch one record to get the structure
                // You might want to modify your API to return count directly
                val request = Request.Builder()
                    .url(emergencyProtocolsUrl)
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("Unexpected code $response")

                    val responseBody = response.body?.string()
                    if (responseBody != null) {
                        val jsonResponse = JSONObject(responseBody)

                        // Parse response based on your API structure
                        val status = jsonResponse.optString("status", "error")
                        if (status == "success") {
                            val data = jsonResponse.optJSONArray("data")
                            val count = data?.length() ?: 0

                            // Update UI on main thread
                            launch(Dispatchers.Main) {
                                tvDischargedPatients.text = count.toString()
                            }
                        } else {
                            val message = jsonResponse.optString("message", "Unknown error")
                            Log.e("Dashboard", "Emergency Protocols API error: $message")
                            showErrorOnUI("Error loading discharged patients")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("Dashboard", "Error fetching emergency protocols: ${e.message}")
                launch(Dispatchers.Main) {
                    showErrorOnUI("Network error for discharged patients")
                }
            }
        }
    }

    private fun showErrorOnUI(message: String) {
        // You could show a toast or update text view with error
        // For now, just log it
        Log.e("Dashboard", "UI Error: $message")
    }

    override fun onDestroyView() {
        super.onDestroyView()
        // Cancel any ongoing coroutines
        coroutineScope.coroutineContext.cancel()
    }

    // Data models for API responses (optional, for better structure)
    data class SkillChecklistResponse(
        val success: Boolean,
        val message: String,
        val data: List<SkillChecklist> = emptyList()
    )

    data class SkillChecklist(
        val id: Int,
        val title: String,
        val category: String,
        val skill_area: String,
        val status: String,
        val steps_count: Int,
        val equipment_count: Int
    )

    data class EmergencyProtocolsResponse(
        val status: String,
        val message: String,
        val data: List<EmergencyProtocol> = emptyList()
    )

    data class EmergencyProtocol(
        val id: Int,
        val title: String,
        val category: String,
        val severity: String,
        val ward: String,
        val status: String,
        val view_count: Int
    )
}