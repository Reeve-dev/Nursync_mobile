package com.example.nursync

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.android.volley.DefaultRetryPolicy
import com.android.volley.Request
import com.android.volley.VolleyError
import com.android.volley.toolbox.JsonObjectRequest
import com.google.android.flexbox.FlexboxLayout
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.gson.Gson
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale

class CiEmergencyProtocolDetailFragment : Fragment() {

    // --- Views ---
    private lateinit var btnEditDetail: MaterialButton
    private lateinit var btnArchiveDetail: MaterialButton
    private lateinit var btnWatchVideo: MaterialButton

    private lateinit var tvTitle: TextView
    private lateinit var tvSummary: TextView
    private lateinit var tvCategoryChip: TextView
    private lateinit var tvWardChip: TextView
    private lateinit var tvSeverityChip: TextView
    private lateinit var tvStatusChip: TextView
    private lateinit var tvViews: TextView
    private lateinit var tvUpdated: TextView
    private lateinit var tvCreated: TextView
    private lateinit var tvOverview: TextView

    private lateinit var cardTags: MaterialCardView
    private lateinit var layoutTags: FlexboxLayout
    private lateinit var layoutSteps: LinearLayout

    // State - Consistent with EmergencyProtocolEditFragment
    private var facultyDbId: Int = -1   // Numeric database ID from login.php
    private var protocolId: Int = -1
    private var authToken: String = ""

    companion object {
        private const val ARG_PROTOCOL_ID = "protocol_id"
        private const val API_URL = "https://nursync.online/api/v1/emergency/emergency_protocol_ci.php"

        // Use same keys as sn_login.kt
        private const val PREF_NAME = "MyAppPref"
        private const val KEY_AUTH_TOKEN = "authToken"

        fun newInstance(protocolId: Int): CiEmergencyProtocolDetailFragment {
            val f = CiEmergencyProtocolDetailFragment()
            f.arguments = Bundle().apply {
                putInt(ARG_PROTOCOL_ID, protocolId)
            }
            return f
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        protocolId = arguments?.getInt(ARG_PROTOCOL_ID, -1) ?: -1
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.emergency_protocol_detail, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Get user data using same method as EmergencyProtocolEditFragment
        facultyDbId = getCurrentFacultyId(requireContext())
        authToken = requireContext()
            .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_AUTH_TOKEN, "") ?: ""

        if (facultyDbId == -1) {
            Toast.makeText(
                requireContext(),
                "Error: No user session found. Please log in again.",
                Toast.LENGTH_LONG
            ).show()
            parentFragmentManager.popBackStack()
            return
        }

        if (protocolId <= 0) {
            Toast.makeText(requireContext(), "Missing protocol id.", Toast.LENGTH_LONG).show()
            parentFragmentManager.popBackStack()
            return
        }

        Log.d("EP_DETAIL", "=== DEBUG INFO ===")
        Log.d("EP_DETAIL", "Protocol ID: $protocolId")
        Log.d("EP_DETAIL", "Faculty DB ID: $facultyDbId")
        Log.d("EP_DETAIL", "Auth Token: ${if (authToken.isNotEmpty()) "Present" else "Missing"}")
        Log.d("EP_DETAIL", "==================")

        bindViews(view)
        setupClickListeners()
        loadDetail()
    }

    /* ------------------------------------------------------ */
    /*  SAFE HELPER FUNCTION - SAME AS EmergencyProtocolsFragment */
    /* ------------------------------------------------------ */

    private fun getCurrentFacultyId(context: Context): Int {
        val prefs = context.getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)

        // Safe method that handles any data type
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
                Log.e("EP_DETAIL", "Error getting $key: ${e.message}")
                default
            }
        }

        Log.d("EP_DETAIL", "=== Getting faculty ID ===")

        // First priority: userId (database ID - e.g., 63)
        val userId = safeGetInt("userId", -1)
        if (userId > 0) {
            Log.d("EP_DETAIL", "✓ Using userId: $userId")
            return userId
        }

        val user_id = safeGetInt("user_id", -1)
        if (user_id > 0) {
            Log.d("EP_DETAIL", "✓ Using user_id: $user_id")
            return user_id
        }

        val keyUserId = safeGetInt("KEY_USER_ID", -1)
        if (keyUserId > 0) {
            Log.d("EP_DETAIL", "✓ Using KEY_USER_ID: $keyUserId")
            return keyUserId
        }

        // Second priority: faculty_id
        val faculty_id = safeGetInt("faculty_id", -1)
        if (faculty_id > 0) {
            Log.d("EP_DETAIL", "✓ Using faculty_id: $faculty_id")
            return faculty_id
        }

        // Last resort: facultyId (employee number - e.g., "252008")
        val facultyId = safeGetInt("facultyId", -1)
        if (facultyId > 0) {
            Log.d("EP_DETAIL", "✓ Using facultyId (employee number): $facultyId")
            return facultyId
        }

        Log.e("EP_DETAIL", "✗ No valid faculty ID found")
        return -1
    }

    /* ------------------------------------------------------ */
    /*  Bind views and setup listeners                        */
    /* ------------------------------------------------------ */

    private fun bindViews(root: View) {
        btnEditDetail = root.findViewById(R.id.btnEditDetail)
        btnArchiveDetail = root.findViewById(R.id.btnArchiveDetail)
        btnWatchVideo = root.findViewById(R.id.btnWatchVideo)

        tvTitle = root.findViewById(R.id.tvEpTitle)
        tvSummary = root.findViewById(R.id.tvEpSummary)
        tvCategoryChip = root.findViewById(R.id.tvEpCategoryChip)
        tvWardChip = root.findViewById(R.id.tvEpWardChip)
        tvSeverityChip = root.findViewById(R.id.tvEpSeverityChip)
        tvStatusChip = root.findViewById(R.id.tvEpStatusChip)
        tvViews = root.findViewById(R.id.tvEpViews)
        tvUpdated = root.findViewById(R.id.tvEpUpdated)
        tvCreated = root.findViewById(R.id.tvCreated)
        tvOverview = root.findViewById(R.id.tvEpOverview)

        cardTags = root.findViewById(R.id.cardEpTags)
        layoutTags = root.findViewById(R.id.layoutEpTags)
        layoutSteps = root.findViewById(R.id.layoutEpSteps)

        // Hide video button by default
        btnWatchVideo.visibility = View.GONE
    }

    private fun setupClickListeners() {
        btnEditDetail.setOnClickListener {
            openEditScreen()
        }

        btnArchiveDetail.setOnClickListener {
            confirmArchive()
        }
    }

    /* ------------------------------------------------------ */
    /*  Load protocol detail                                  */
    /* ------------------------------------------------------ */

    private fun buildDetailUrl(): String {
        val builder = Uri.parse(API_URL).buildUpon()
        builder.appendQueryParameter("action", "detail")
        builder.appendQueryParameter("id", protocolId.toString())
        builder.appendQueryParameter("faculty_id", facultyDbId.toString()) // Use numeric ID
        return builder.build().toString()
    }

    private fun loadDetail() {
        val url = buildDetailUrl()
        Log.d("EP_DETAIL_URL", "Loading from URL: $url")

        val req = object : JsonObjectRequest(
            Request.Method.GET,
            url,
            null,
            { res -> handleDetailResponse(res) },
            { err -> handleError(err) }
        ) {
            override fun getHeaders(): Map<String, String> {
                val headers = HashMap<String, String>()
                headers["Content-Type"] = "application/json"
                headers["Accept"] = "application/json"
                if (authToken.isNotEmpty()) {
                    headers["Authorization"] = "Bearer $authToken"
                }
                return headers
            }
        }.apply {
            retryPolicy = DefaultRetryPolicy(10000, 1, 1f)
            setShouldCache(false)
        }

        RequestQueueSingleton.getInstance(requireContext()).addToRequestQueue(req)
    }

    private fun handleDetailResponse(res: JSONObject) {
        Log.d("EP_DETAIL", "Response: ${res.toString().take(500)}...")

        val ok = when {
            res.has("ok") -> res.optBoolean("ok", false)
            res.optString("status").equals("success", true) -> true
            else -> false
        }

        if (!ok) {
            val errorMsg = res.optString("error", res.optString("message", "Failed to load protocol"))
            Toast.makeText(requireContext(), errorMsg, Toast.LENGTH_LONG).show()
            return
        }

        // Get protocol data (handle both formats)
        val protocol: JSONObject = when {
            res.has("protocol") -> res.getJSONObject("protocol")
            res.has("data") && res.getJSONObject("data").has("protocol") ->
                res.getJSONObject("data").getJSONObject("protocol")
            else -> res
        }

        val tagsArr: JSONArray = when {
            res.has("tags") -> res.getJSONArray("tags")
            protocol.has("tags_array") -> protocol.getJSONArray("tags_array")
            else -> JSONArray()
        }

        val stepsArr: JSONArray = when {
            res.has("steps") -> res.getJSONArray("steps")
            else -> JSONArray()
        }

        // Display protocol data
        displayProtocol(protocol, tagsArr, stepsArr)
    }

    private fun displayProtocol(protocol: JSONObject, tagsArr: JSONArray, stepsArr: JSONArray) {
        tvTitle.text = protocol.optString("title")
        tvSummary.text = protocol.optString("summary")

        tvCategoryChip.text = protocol.optString("category")
        tvWardChip.text = protocol.optString("ward")
        tvSeverityChip.text = protocol.optString("severity")

        val status = protocol.optString("status")
        styleStatusChip(tvStatusChip, status)

        tvViews.text = "${protocol.optInt("view_count")} views"

        val createdRaw = protocol.optString("created_at")
        val updatedRaw = protocol.optString("updated_at")

        tvCreated.text = "Created: ${formatDateTime(createdRaw)}"
        tvUpdated.text = "Updated ${formatRelativeOrDate(updatedRaw)}"

        // Overview / description
        val overview = protocol.optString("description")
        tvOverview.text = overview.ifBlank { "No overview description provided." }

        // Video URL
        val videoUrl = protocol.optString("video_url").trim()
        if (videoUrl.isNotEmpty()) {
            btnWatchVideo.visibility = View.VISIBLE
            btnWatchVideo.setOnClickListener {
                openVideoUrl(videoUrl)
            }
        } else {
            btnWatchVideo.visibility = View.GONE
        }

        bindTags(tagsArr)
        bindSteps(stepsArr)
    }

    private fun openVideoUrl(url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(
                requireContext(),
                "Unable to open video.",
                Toast.LENGTH_LONG
            ).show()
            Log.e("EP_VIDEO", "Failed to open video URL: $url", e)
        }
    }

    private fun styleStatusChip(tv: TextView, rawStatus: String?) {
        val ctx = tv.context
        val normalized = rawStatus?.trim()?.lowercase(Locale.ROOT) ?: ""

        when (normalized) {
            "published" -> {
                tv.text = "Published"
                tv.setTextColor(0xFF15803D.toInt())
                tv.background = ContextCompat.getDrawable(ctx, R.drawable.bg_icon_green)
            }
            "draft" -> {
                tv.text = "Draft"
                tv.setTextColor(0xFF4B5563.toInt())
                tv.background = ContextCompat.getDrawable(ctx, R.drawable.bg_icon_soft)
            }
            "archived" -> {
                tv.text = "Archived"
                tv.setTextColor(0xFF4B5563.toInt())
                tv.background = ContextCompat.getDrawable(ctx, R.drawable.bg_icon_soft)
            }
            else -> {
                tv.text = rawStatus ?: "Unknown"
                tv.setTextColor(0xFF4B5563.toInt())
                tv.background = ContextCompat.getDrawable(ctx, R.drawable.bg_icon_soft)
            }
        }
    }

    /* ------------------------------------------------------ */
    /*  Tags and Steps binding                                */
    /* ------------------------------------------------------ */

    private fun bindTags(tagsArr: JSONArray) {
        layoutTags.removeAllViews()

        if (tagsArr.length() == 0) {
            cardTags.visibility = View.GONE
            return
        }
        cardTags.visibility = View.VISIBLE

        for (i in 0 until tagsArr.length()) {
            val tagObj = tagsArr.optJSONObject(i) ?: continue
            val name = tagObj.optString("name")

            val chip = TextView(requireContext()).apply {
                text = name
                textSize = 11f
                setPadding(dp(8), dp(4), dp(8), dp(4))
                setTextColor(0xFF0F172A.toInt())
                background = resources.getDrawable(R.drawable.bg_ep_chip_neutral, null)
            }

            val lp = com.google.android.flexbox.FlexboxLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 0, dp(8), dp(8))
            }
            layoutTags.addView(chip, lp)
        }
    }

    private fun bindSteps(stepsArr: JSONArray) {
        layoutSteps.removeAllViews()

        if (stepsArr.length() == 0) {
            val tv = TextView(requireContext()).apply {
                text = "No step-by-step algorithm has been added yet."
                textSize = 13f
                setTextColor(0xFF6B7280.toInt())
            }
            layoutSteps.addView(tv)
            return
        }

        val inflater = LayoutInflater.from(requireContext())

        for (i in 0 until stepsArr.length()) {
            val stepObj = stepsArr.optJSONObject(i) ?: continue

            val stepNo = stepObj.optInt("step_no", i + 1)
            val title = stepObj.optString("title")
            val description = stepObj.optString("description")
            val expected = stepObj.optString("expected_action")

            val row = inflater.inflate(
                R.layout.item_ep_step,
                layoutSteps,
                false
            ) as LinearLayout

            val tvNumber = row.findViewById<TextView>(R.id.tvStepNumber)
            val tvTitle = row.findViewById<TextView>(R.id.tvStepTitle)
            val tvDesc = row.findViewById<TextView>(R.id.tvStepDescription)
            val tvExpected = row.findViewById<TextView>(R.id.tvStepExpected)

            tvNumber.text = stepNo.toString()
            tvTitle.text = if (title.isNotBlank()) title else "Step $stepNo"
            tvDesc.text = description

            if (expected.isNotBlank()) {
                tvExpected.text = "Expected action: $expected"
                tvExpected.visibility = View.VISIBLE
            } else {
                tvExpected.visibility = View.GONE
            }

            layoutSteps.addView(row)
        }
    }

    /* ------------------------------------------------------ */
    /*  Edit and Archive functions                            */
    /* ------------------------------------------------------ */

    private fun openEditScreen() {
        val frag = EmergencyProtocolEditFragment.newInstance(protocolId)
        parentFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, frag)
            .addToBackStack(null)
            .commit()
    }

    private fun confirmArchive() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Archive protocol?")
            .setMessage("This will move this protocol to Archived. You can still view it under the Archived status filter.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Archive") { _, _ ->
                doArchiveRequest()
            }
            .show()
    }

    private fun doArchiveRequest() {
        val ctx = requireContext()
        val url = "$API_URL?action=archive&id=$protocolId&faculty_id=$facultyDbId"

        val body = JSONObject().apply {
            put("id", protocolId)
            put("faculty_id", facultyDbId)
        }

        val req = object : JsonObjectRequest(
            Request.Method.POST,
            url,
            body,
            { res ->
                val ok = when {
                    res.has("ok") -> res.optBoolean("ok", false)
                    res.optString("status").equals("success", true) -> true
                    else -> false
                }

                if (ok) {
                    Toast.makeText(ctx, "Protocol archived.", Toast.LENGTH_SHORT).show()
                    parentFragmentManager.popBackStack()
                } else {
                    val msg = res.optString("error", res.optString("message", "Failed to archive"))
                    Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                    Log.e("EP_DETAIL_ARCHIVE", "Archive failed: $res")
                }
            },
            { err ->
                handleError(err)
            }
        ) {
            override fun getHeaders(): Map<String, String> {
                val headers = HashMap<String, String>()
                headers["Content-Type"] = "application/json"
                headers["Accept"] = "application/json"
                if (authToken.isNotEmpty()) {
                    headers["Authorization"] = "Bearer $authToken"
                }
                return headers
            }

            override fun getBodyContentType(): String {
                return "application/json; charset=utf-8"
            }
        }.apply {
            retryPolicy = DefaultRetryPolicy(10000, 1, 1f)
            setShouldCache(false)
        }

        RequestQueueSingleton.getInstance(ctx).addToRequestQueue(req)
    }

    /* ------------------------------------------------------ */
    /*  Error handling and helpers                            */
    /* ------------------------------------------------------ */

    private fun handleError(err: VolleyError) {
        Log.e("EP_DETAIL_ERROR", "Volley error: ${err.message}", err)

        val errorBody = if (err.networkResponse?.data != null) {
            String(err.networkResponse.data, Charsets.UTF_8)
        } else {
            "No error details"
        }

        Log.e("EP_DETAIL_ERROR", "Error body: $errorBody")

        when (err.networkResponse?.statusCode) {
            404 -> {
                Toast.makeText(
                    requireContext(),
                    "Protocol not found or you don't have permission to view it.",
                    Toast.LENGTH_LONG
                ).show()
                parentFragmentManager.popBackStack()
            }
            401 -> {
                Toast.makeText(
                    requireContext(),
                    "Session expired. Please login again.",
                    Toast.LENGTH_LONG
                ).show()
            }
            403 -> {
                Toast.makeText(
                    requireContext(),
                    "You don't have permission to view this protocol.",
                    Toast.LENGTH_LONG
                ).show()
            }
            else -> {
                Toast.makeText(
                    requireContext(),
                    "Error: ${err.message ?: "Unknown error"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun dp(value: Int): Int {
        val density = resources.displayMetrics.density
        return (value * density).toInt()
    }

    private fun formatDateTime(raw: String?): String {
        if (raw.isNullOrBlank()) return "Unknown"
        return try {
            val src = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
            val dst = SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.US)
            dst.format(src.parse(raw)!!)
        } catch (e: Exception) {
            raw
        }
    }

    private fun formatRelativeOrDate(raw: String?): String {
        return formatDateTime(raw)
    }
}