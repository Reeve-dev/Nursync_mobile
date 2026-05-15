package com.example.nursync

import android.content.Context
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.android.volley.Request
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import com.example.nursync.utils.TimeUtils
import com.google.android.material.card.MaterialCardView
import org.json.JSONException

class SNClinicalExperience : Fragment() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: ClinicalExperienceAdapter
    private lateinit var searchEditText: androidx.appcompat.widget.AppCompatEditText
    private lateinit var tvWard: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvClinicalTitle: TextView
    private lateinit var tvClinicalSubtitle: TextView

    private var clinicalExperiences = mutableListOf<ClinicalExperience>()
    private var filteredExperiences = mutableListOf<ClinicalExperience>()
    private var currentUserRole = ""
    private var currentUserId = 0
    private var currentFacultyId = 0

    companion object {
        private const val PREF = "MyAppPref"
        private const val TAG = "SNClinicalExperience"
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_sn_clinical_experience, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        getUserInfoFromPrefs()
        initViews(view)
        setupRecyclerView()
        fetchClinicalExperiences()
        setupSearch()
    }

    private fun getUserInfoFromPrefs() {
        val sharedPref = requireContext().getSharedPreferences(PREF, Context.MODE_PRIVATE)

        if (!sharedPref.getBoolean("is_logged_in", false)) {
            Log.d(TAG, "User not logged in")
            Toast.makeText(requireContext(), "Please login first", Toast.LENGTH_SHORT).show()
            requireActivity().finish()
            return
        }

        currentUserRole = sharedPref.getString("role", "")?.lowercase() ?: ""
        currentUserId = sharedPref.getInt("user_id", 0)

        if (currentUserRole == "faculty") {
            currentFacultyId = sharedPref.getInt("faculty_id", 0)
            if (currentFacultyId <= 0) {
                Log.w(TAG, "Faculty logged in but faculty_id is 0")
            }
        }

        Log.d(TAG, "User Info - Role: $currentUserRole, UserID: $currentUserId, FacultyID: $currentFacultyId")
    }

    private fun initViews(view: View) {
        recyclerView = view.findViewById(R.id.rvClinicalStories)
        searchEditText = view.findViewById(R.id.etSearch)
        tvWard = view.findViewById(R.id.tvWard)
        tvStatus = view.findViewById(R.id.tvStatus)
        tvClinicalTitle = view.findViewById(R.id.tvClinicalTitle)
        tvClinicalSubtitle = view.findViewById(R.id.tvClinicalSubtitle)

        when (currentUserRole) {
            "faculty" -> {
                tvClinicalTitle.text = "My Clinical Experiences"
                tvClinicalSubtitle.text = "Share your real clinical stories as guided lessons for student nurses."
            }
            "student", "student_nurse" -> {
                tvClinicalTitle.text = "Clinical Experiences"
                tvClinicalSubtitle.text = "Learn from real clinical stories shared by instructors."
            }
            else -> {
                tvClinicalTitle.text = "Clinical Experiences"
                tvClinicalSubtitle.text = "View clinical stories and lessons."
            }
        }

        val wardFilterCard = tvWard.parent as? MaterialCardView
        val statusFilterCard = tvStatus.parent as? MaterialCardView

        wardFilterCard?.setOnClickListener {
            showWardFilterDialog()
        }

        statusFilterCard?.setOnClickListener {
            showStatusFilterDialog()
        }
    }

    private fun setupRecyclerView() {
        adapter = ClinicalExperienceAdapter()
        recyclerView.layoutManager = LinearLayoutManager(requireContext())
        recyclerView.adapter = adapter
    }

    private fun fetchClinicalExperiences() {
        var url = "https://nursync.online/api/v1/ClinicalExperience/Clinical_Experience.php"

        if (currentUserRole == "faculty" && currentFacultyId > 0) {
            url += "?faculty_id=$currentFacultyId"
            Log.d(TAG, "Faculty fetching own experiences (faculty_id: $currentFacultyId)")
        } else {
            Log.d(TAG, "Student fetching all published experiences")
        }

        Log.d(TAG, "Fetching from URL: $url")

        val requestQueue = Volley.newRequestQueue(requireContext())
        val jsonObjectRequest = JsonObjectRequest(
            Request.Method.GET, url, null,
            { response ->
                try {
                    Log.d(TAG, "Raw response: ${response.toString()}")

                    if (response.getString("status") == "success") {
                        val data = response.getJSONArray("data")
                        clinicalExperiences.clear()

                        for (i in 0 until data.length()) {
                            try {
                                val experienceJson = data.getJSONObject(i)
                                val experience = ClinicalExperience.fromJson(experienceJson)
                                clinicalExperiences.add(experience)
                            } catch (e: Exception) {
                                Log.e(TAG, "Error parsing experience at index $i: ${e.message}")
                            }
                        }

                        if (currentUserRole in listOf("student", "student_nurse")) {
                            clinicalExperiences.forEach { experience ->
                                experience.isOwnedByCurrentUser = (experience.facultyId == currentFacultyId)
                            }
                        }

                        filteredExperiences.clear()
                        filteredExperiences.addAll(clinicalExperiences)
                        adapter.notifyDataSetChanged()

                        updateUI()

                        Log.d(TAG, "Loaded ${clinicalExperiences.size} experiences for $currentUserRole")

                    } else {
                        val errorMsg = response.optString("message", "Unknown error")
                        Log.e(TAG, "API error: $errorMsg")
                        showError("Failed to load experiences: $errorMsg")
                    }
                } catch (e: JSONException) {
                    Log.e(TAG, "JSON parsing error: ${e.message}")
                    Log.e(TAG, "Problematic response: ${response.toString()}")
                    showError("Data format error: ${e.message}")
                }
            },
            { error ->
                Log.e(TAG, "Volley error: ${error.message}")
                if (error.networkResponse != null) {
                    Log.e(TAG, "Error code: ${error.networkResponse.statusCode}")
                    Log.e(TAG, "Error data: ${String(error.networkResponse.data)}")
                }
                showError("Network error: ${error.message}")
            }
        )

        requestQueue.add(jsonObjectRequest)
    }

    private fun showError(message: String) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
        tvClinicalTitle.text = "Error Loading"
        tvClinicalSubtitle.text = message
    }

    private fun setupSearch() {
        searchEditText.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                performSearch()
                return@setOnEditorActionListener true
            }
            false
        }

        searchEditText.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                performSearch()
            }
        })
    }

    private fun performSearch() {
        val query = searchEditText.text?.toString()?.trim()?.lowercase() ?: ""

        filteredExperiences.clear()

        if (query.isEmpty()) {
            filteredExperiences.addAll(clinicalExperiences)
        } else {
            filteredExperiences.addAll(clinicalExperiences.filter { experience ->
                experience.title.lowercase().contains(query) ||
                        experience.ward?.lowercase()?.contains(query) == true ||
                        experience.summary?.lowercase()?.contains(query) == true ||
                        experience.keyTakeaways?.lowercase()?.contains(query) == true
            })
        }

        adapter.notifyDataSetChanged()
        updateUI()
    }

    private fun updateUI() {
        if (filteredExperiences.isEmpty()) {
            tvClinicalTitle.text = "No Clinical Experiences"
            tvClinicalSubtitle.text = if (searchEditText.text?.isNotEmpty() == true) {
                "No experiences found for '${searchEditText.text}'"
            } else {
                "No clinical experiences found matching your criteria."
            }
        } else {
            when (currentUserRole) {
                "faculty" -> {
                    tvClinicalTitle.text = "My Clinical Experiences"
                    tvClinicalSubtitle.text = "Turn your real clinical stories into guided lessons that student nurses can revisit anytime."
                }
                "student", "student_nurse" -> {
                    tvClinicalTitle.text = "Clinical Experiences"
                    tvClinicalSubtitle.text = "Learn from real clinical stories shared by instructors."
                }
                else -> {
                    tvClinicalTitle.text = "Clinical Experiences"
                    tvClinicalSubtitle.text = "View clinical stories and lessons."
                }
            }
        }
    }

    private fun showWardFilterDialog() {
        val wards = clinicalExperiences.mapNotNull { it.ward }.distinct()
        if (wards.isEmpty()) {
            Toast.makeText(requireContext(), "No wards available", Toast.LENGTH_SHORT).show()
            return
        }

        android.app.AlertDialog.Builder(requireContext())
            .setTitle("Filter by Ward")
            .setItems(wards.toTypedArray()) { dialog, which ->
                val selectedWard = wards[which]
                tvWard.text = selectedWard

                filteredExperiences.clear()
                filteredExperiences.addAll(clinicalExperiences.filter { it.ward == selectedWard })
                adapter.notifyDataSetChanged()
                updateUI()

                dialog.dismiss()
            }
            .setNeutralButton("Show All") { dialog, _ ->
                tvWard.text = "All wards"
                filteredExperiences.clear()
                filteredExperiences.addAll(clinicalExperiences)
                adapter.notifyDataSetChanged()
                updateUI()
                dialog.dismiss()
            }
            .show()
    }

    private fun showStatusFilterDialog() {
        val statuses = listOf("All status", "Published", "Draft", "Archive")
        android.app.AlertDialog.Builder(requireContext())
            .setTitle("Filter by Status")
            .setItems(statuses.toTypedArray()) { dialog, which ->
                val selectedStatus = when (which) {
                    0 -> null
                    1 -> "published"
                    2 -> "draft"
                    3 -> "archive"
                    else -> null
                }

                tvStatus.text = statuses[which]

                if (selectedStatus == null) {
                    filteredExperiences.clear()
                    filteredExperiences.addAll(clinicalExperiences)
                } else {
                    filteredExperiences.clear()
                    filteredExperiences.addAll(clinicalExperiences.filter {
                        it.status.lowercase() == selectedStatus
                    })
                }

                adapter.notifyDataSetChanged()
                updateUI()
                dialog.dismiss()
            }
            .show()
    }

    data class ClinicalExperience(
        val id: Int,
        val facultyId: Int,
        val title: String,
        val slug: String,
        val facultyName: String,
        val ward: String?,
        val summary: String?,
        val story: String,
        val keyTakeaways: String?,
        val status: String,
        val createdAt: String,
        val updatedAt: String,
        val attachments: List<Attachment> = emptyList(),
        var isOwnedByCurrentUser: Boolean = false
    ) {
        companion object {
            fun fromJson(json: org.json.JSONObject): ClinicalExperience {
                val attachments = mutableListOf<Attachment>()
                val attachmentsArray = json.optJSONArray("attachments")

                if (attachmentsArray != null) {
                    for (i in 0 until attachmentsArray.length()) {
                        try {
                            val attachmentJson = attachmentsArray.optJSONObject(i)
                            if (attachmentJson != null) {
                                // Check if this is a valid attachment (not null values)
                                val id = attachmentJson.optInt("id", -1)
                                if (id > 0) {
                                    val attachment = Attachment.fromJson(attachmentJson)
                                    attachments.add(attachment)
                                }
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Error parsing attachment at index $i: ${e.message}")
                        }
                    }
                }

                return ClinicalExperience(
                    id = json.getInt("id"),
                    facultyId = json.getInt("faculty_id"),
                    title = json.getString("title"),
                    facultyName = json.optString("faculty_name", "Unknown"),
                    slug = json.getString("slug"),
                    ward = json.optString("ward").takeIf { it != "null" && it.isNotBlank() },
                    summary = json.optString("summary").takeIf { it != "null" && it.isNotBlank() },
                    story = json.getString("story"),
                    keyTakeaways = json.optString("key_takeaways").takeIf { it != "null" && it.isNotBlank() },
                    status = json.getString("status"),
                    createdAt = json.getString("created_at"),
                    updatedAt = json.getString("updated_at"),
                    attachments = attachments
                )
            }
        }
    }

    data class Attachment(
        val id: Int,
        val fileType: String,
        val storagePath: String,
        val originalName: String,
        val mimeType: String,
        val fileSize: Int,
        val caption: String?,
        val isPrimary: Boolean,
        val sortOrder: Int,
        val fullUrl: String? = null
    ) {
        companion object {
            fun fromJson(json: org.json.JSONObject): Attachment {
                return Attachment(
                    id = json.optInt("id", -1),
                    fileType = json.optString("file_type", ""),
                    storagePath = json.optString("storage_path", ""),
                    originalName = json.optString("original_name", ""),
                    mimeType = json.optString("mime_type", ""),
                    fileSize = json.optInt("file_size", 0),
                    caption = json.optString("caption").takeIf { it != "null" && it.isNotBlank() },
                    isPrimary = json.optInt("is_primary", 0) == 1,
                    sortOrder = json.optInt("sort_order", 0),
                    fullUrl = json.optString("full_url").takeIf { it != "null" && it.isNotBlank() }
                )
            }
        }
    }

    inner class ClinicalExperienceAdapter : RecyclerView.Adapter<ClinicalExperienceAdapter.ViewHolder>() {

        inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            val tvTitle: TextView = itemView.findViewById(R.id.tvTitle)
            val tvStatus: TextView = itemView.findViewById(R.id.tvStatus)
            val tvSummary: TextView = itemView.findViewById(R.id.tvSummary)
            val tvCountry: TextView = itemView.findViewById(R.id.tvCountry)
            val tvMedia: TextView = itemView.findViewById(R.id.tvmedia)
            val tvStoryType: TextView = itemView.findViewById(R.id.tvStoryType)
            val tvUpdated: TextView = itemView.findViewById(R.id.tvUpdated)
            val tvKeyLessons: TextView = itemView.findViewById(R.id.tvKeyLessons)
            val tvMedias: TextView = itemView.findViewById(R.id.tvmedias)
            val btnView: com.google.android.material.button.MaterialButton = itemView.findViewById(R.id.btnView)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_sn_clinical_experience, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val experience = filteredExperiences[position]

            holder.tvTitle.text = experience.title
            holder.tvStatus.text = experience.status.replaceFirstChar { it.uppercase() }
            holder.tvSummary.text = experience.summary ?: "No summary available"
            holder.tvCountry.text = experience.ward ?: "N/A"

            holder.tvStoryType.text = when (currentUserRole) {
                "faculty" -> {
                    if (experience.facultyId == currentFacultyId) {
                        "Your clinical story"
                    } else {
                        "Shared clinical story"
                    }
                }
                else -> "Clinical instructor's story"
            }

            val formattedDate = formatDate(experience.updatedAt)
            holder.tvUpdated.text = "Updated ${TimeUtils.getTimeAgo(experience.updatedAt)}"
            val keyTakeawaysCount = experience.keyTakeaways?.split(",")?.size ?: 0
            if (keyTakeawaysCount > 0) {
                holder.tvKeyLessons.text = "key lessons"
                holder.tvKeyLessons.visibility = View.VISIBLE
            } else {
                holder.tvKeyLessons.visibility = View.GONE
            }




            val mediaCount = experience.attachments.size

            if (mediaCount > 0) {
                holder.tvMedia.text = "$mediaCount media"
                holder.tvMedia.visibility = View.VISIBLE
            } else {
                holder.tvMedia.visibility = View.GONE
            }

            if (mediaCount > 0) {
                holder.tvMedias.text = "$mediaCount media"
                holder.tvMedias.visibility = View.VISIBLE
            } else {
                holder.tvMedias.visibility = View.GONE
            }

            holder.btnView.setOnClickListener {
                openExperienceDetail(experience.id, experience.facultyId)
            }

            if (currentUserRole == "faculty" && experience.facultyId == currentFacultyId) {
                holder.btnView.text = "View & Edit"
            } else if (currentUserRole == "faculty") {
                holder.btnView.text = "View Only"
            } else {
                holder.btnView.text = "View"
            }
        }

        override fun getItemCount(): Int = filteredExperiences.size

        private fun formatDate(dateString: String): String {
            return TimeUtils.getTimeAgo(dateString)
        }
    }

    private fun openExperienceDetail(experienceId: Int, ownerFacultyId: Int) {
        // Navigate to detail fragment
        val detailFragment = SNClinicalExperienceDetail.newInstance(experienceId)

        requireActivity().supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container_sn, detailFragment) // Replace with your container ID
            .addToBackStack("clinical_experience_detail")
            .commit()
    }
}