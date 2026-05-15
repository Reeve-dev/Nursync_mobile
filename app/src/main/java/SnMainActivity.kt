package com.example.nursync

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.MenuItem
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.ActionBarDrawerToggle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.fragment.app.Fragment
import com.android.volley.Request
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import com.bumptech.glide.Glide
import com.example.nursync.drugs.SnDrugListFragment
import com.example.nursync.student.assessment.SNassessmentGuidesFragment
import com.example.nursync.student.competency.SNcompetencyOrientationListFragment
import com.example.nursync.student.skills.SnSkillMasteryListFragment
import com.example.nursync.student.wardorientation.SnWardOrientationFragment
import com.google.android.material.navigation.NavigationView
import android.util.Log

class SnMainActivity : AppCompatActivity(), NavigationView.OnNavigationItemSelectedListener {

    private lateinit var drawerLayout: DrawerLayout
    private lateinit var navView: NavigationView
    private lateinit var toolbar: Toolbar
    private lateinit var drawerToggle: ActionBarDrawerToggle
    private lateinit var profileImage: ImageView

    // Add these variables to cache header views
    private lateinit var headerName: TextView
    private lateinit var headerEmail: TextView
    private lateinit var headerImage: ImageView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sn_main)

        // Check if user is logged in (using the new SnRealLoginActivity session management)
        if (!SnRealLoginActivity.isLoggedIn(this)) {
            redirectToLogin()
            return
        }

        initializeViews()
        setupToolbarAndDrawer()

        // First: Load user data from SharedPreferences (immediate display)
        loadUserDataFromPrefs()

        // Then: Load fresh data from API
        loadSnNavHeader()
        loadSnProfileImage()

        // Toolbar avatar → open Profile fragment
        profileImage.setOnClickListener {
            navView.setCheckedItem(R.id.nav_SN_profile)
            replaceFragment(ProfileSNFragment())
        }

        // Default fragment
        if (savedInstanceState == null) {
            navView.setCheckedItem(R.id.nav_sn_dashboard)
            replaceFragment(SnDashboardFragment())
        }
    }

    private fun initializeViews() {
        drawerLayout  = findViewById(R.id.drawer_layout_sn)
        navView       = findViewById(R.id.nav_view_sn)
        toolbar       = findViewById(R.id.toolbar_sn)
        profileImage  = findViewById(R.id.profile_image_sn)

        // Initialize header views
        val header = navView.getHeaderView(0)
        headerImage  = header.findViewById(R.id.navHeaderImage)
        headerName   = header.findViewById(R.id.navHeaderName)
        headerEmail  = header.findViewById(R.id.navHeaderEmail)

        navView.setNavigationItemSelectedListener(this)
    }

    private fun setupToolbarAndDrawer() {
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setHomeButtonEnabled(true)
        supportActionBar?.title = getString(R.string.SN_return_demo)

        drawerToggle = ActionBarDrawerToggle(
            this,
            drawerLayout,
            toolbar,
            R.string.navigation_drawer_open,
            R.string.navigation_drawer_close
        )
        drawerLayout.addDrawerListener(drawerToggle)
        drawerToggle.syncState()
    }

    private fun redirectToLogin() {
        val intent = Intent(this, sn_login::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        startActivity(intent)
        finish()
    }

    /**
     * NEW: Load user data from SharedPreferences immediately
     * This shows user info while API call is in progress
     */
    private fun loadUserDataFromPrefs() {
        val sharedPref = getSharedPreferences(SnRealLoginActivity.PREF, Context.MODE_PRIVATE)

        val userName = sharedPref.getString(SnRealLoginActivity.KEY_USER_NAME, "")
        val userEmail = sharedPref.getString(SnRealLoginActivity.KEY_USER_EMAIL, "")

        // Set basic info immediately from login data
        if (!userName.isNullOrEmpty()) {
            headerName.text = userName
        }

        if (!userEmail.isNullOrEmpty()) {
            headerEmail.text = userEmail
        }
    }

    /** Load tiny toolbar avatar */
    fun loadSnProfileImage() {
        val sp = getSharedPreferences(SnRealLoginActivity.PREF, Context.MODE_PRIVATE)

        // Try to get user_id as String first (from SnRealLoginActivity)
        val userIdStr = sp.getString(SnRealLoginActivity.KEY_USER_ID, "")
        val savedRole = sp.getString("role", "") ?: ""

        if (userIdStr.isNullOrEmpty()) {
            // Try alternative: get as Int (from old code)
            val altUserId = sp.getInt("user_id", -1)
            if (altUserId <= 0) return
            loadProfileImageWithId(altUserId.toString(), savedRole)
        } else {
            loadProfileImageWithId(userIdStr, savedRole)
        }
    }

    private fun loadProfileImageWithId(userId: String, savedRole: String) {
        if (userId.isEmpty()) return

        // Normalize to what PHP expects
        val roleParam = if (savedRole == "faculty") "faculty" else "student"

        val baseUrl = "https://nursync.online/api/"
        val url     = "${baseUrl}get_profile.php?user_id=$userId&role=$roleParam"

        val req = JsonObjectRequest(
            Request.Method.GET, url, null,
            { res ->
                if (!res.optString("status").equals("success", true)) return@JsonObjectRequest
                val data = res.optJSONObject("data") ?: return@JsonObjectRequest
                val img  = data.optString("profile_image", "").trim()

                if (img.isNotBlank()) {
                    val finalUrl =
                        if (img.startsWith("http", true)) img
                        else baseUrl + img.trimStart('/')

                    Glide.with(this)
                        .load(finalUrl)
                        .circleCrop()
                        .placeholder(R.drawable.ic_placeholder)
                        .into(profileImage)
                }
            },
            { error ->
                // Optional: Log error
                // Log.e("ProfileImage", "Error loading profile image: ${error.message}")
            }
        )

        Volley.newRequestQueue(this).add(req)
    }

    /** Load drawer header user info */
    fun loadSnNavHeader() {
        val sp = getSharedPreferences(SnRealLoginActivity.PREF, Context.MODE_PRIVATE)

        // Try to get user_id as String first (from SnRealLoginActivity)
        val userIdStr = sp.getString(SnRealLoginActivity.KEY_USER_ID, "")
        val savedRole = sp.getString("role", "") ?: ""

        if (userIdStr.isNullOrEmpty()) {
            // Try alternative: get as Int (from old code)
            val altUserId = sp.getInt("user_id", -1)
            if (altUserId <= 0) return
            loadNavHeaderWithId(altUserId.toString(), savedRole)
        } else {
            loadNavHeaderWithId(userIdStr, savedRole)
        }
    }

    private fun loadNavHeaderWithId(userId: String, savedRole: String) {
        if (userId.isEmpty()) return

        val roleParam = if (savedRole == "faculty") "faculty" else "student"

        val baseUrl = "https://nursync.online/api/"
        val url     = "${baseUrl}get_profile.php?user_id=$userId&role=$roleParam"

        val req = JsonObjectRequest(
            Request.Method.GET, url, null,
            { res ->
                if (!res.optString("status").equals("success", true)) {
                    // Show error in header for debugging
                    headerName.text = "API Error"
                    headerEmail.text = "Check connection"
                    return@JsonObjectRequest
                }

                val data = res.optJSONObject("data") ?: return@JsonObjectRequest

                val username =
                    data.optString("username").takeIf { it.isNotBlank() }
                        ?: data.optString("full_name").takeIf { it.isNotBlank() }
                        ?: data.optString("name").takeIf { it.isNotBlank() }
                        ?: "Student User"

                headerName.text  = username
                headerEmail.text = data.optString("email", "No email")

                val img = data.optString("profile_image", "").trim()
                if (img.isNotBlank()) {
                    val finalUrl = if (img.startsWith("http", true)) img else baseUrl + img.trimStart('/')
                    Glide.with(this)
                        .load(finalUrl)
                        .circleCrop()
                        .placeholder(R.drawable.ic_placeholder)
                        .into(headerImage)
                }
            },
            { error ->
                // Network error - keep the prefs data we already displayed
                Toast.makeText(this, "Network error loading profile", Toast.LENGTH_SHORT).show()
            }
        )

        Volley.newRequestQueue(this).add(req)
    }

    // ============================================
    // 🔹 Clean replaceFragment helper (no title)
    // ============================================
    private fun replaceFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container_sn, fragment)
            .commit()
    }

    // ============================================
    // Drawer Menu
    // ============================================
    override fun onNavigationItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.nav_return_demo -> replaceFragment(SnReturnDemoFragment())
            R.id.nav_sn_dashboard -> replaceFragment(SnDashboardFragment())
            R.id.nav_references -> replaceFragment(SnNursingReferencesFragment())
            R.id.nav_SN_profile -> replaceFragment(ProfileFragment())
            R.id.nav_EmegencyProtocols -> replaceFragment(SnEmergencyProtocolsFragment())
            R.id.nav_drugguide -> replaceFragment(SnDrugListFragment())
            R.id.nav_AssessmentGuides -> replaceFragment(SNassessmentGuidesFragment())
            R.id.nav_SkillChecklist -> replaceFragment(SnSkillMasteryListFragment())
            R.id.nav_WardsOrientation -> replaceFragment(SnWardOrientationFragment())
            R.id.nav_CompetencyRequirements -> replaceFragment(SNcompetencyOrientationListFragment())
            R.id.nav_ClinicalExperienceSN -> replaceFragment(SNClinicalExperience())

            R.id.nav_SN_logout -> {
                handleLogout()
            }
        }

        drawerLayout.closeDrawer(GravityCompat.START)
        return true
    }

    private fun handleLogout() {
        // Show confirmation dialog
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Logout")
            .setMessage("Are you sure you want to logout?")
            .setPositiveButton("Yes") { dialog, _ ->
                dialog.dismiss()
                // Call the static logout method from SnRealLoginActivity
                SnRealLoginActivity.logout(this)
            }
            .setNegativeButton("No") { dialog, _ ->
                dialog.dismiss()
            }
            .show()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (drawerToggle.onOptionsItemSelected(item)) return true
        return super.onOptionsItemSelected(item)
    }

    override fun onBackPressed() {
        if (drawerLayout.isDrawerOpen(GravityCompat.START)) {
            drawerLayout.closeDrawer(GravityCompat.START)
        } else {
            super.onBackPressed()
        }
    }

    override fun onResume() {
        super.onResume()
        // Optional: Refresh user data when activity resumes
        if (SnRealLoginActivity.isLoggedIn(this)) {
            loadSnNavHeader()
            loadSnProfileImage()
        }
    }


}