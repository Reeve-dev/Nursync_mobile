package com.example.nursync

import android.animation.ObjectAnimator
import com.example.nursync.ci.CiMode
import com.example.nursync.ci.CiModeManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.MenuItem
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.ActionBarDrawerToggle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.core.view.GravityCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.fragment.app.Fragment
import cn.pedant.SweetAlert.SweetAlertDialog
import com.android.volley.DefaultRetryPolicy
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import com.example.nursync.chartings.ChartingsFragment
import com.example.nursync.ci.dashboard.CiDashboardFragment
import com.example.nursync.ci.dashboard.InstructorDashboardFragment
import com.example.nursync.drugs.DrugListFragment
import com.example.nursync.procedures.ProceduresListFragment
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.navigation.NavigationView
import com.google.android.material.snackbar.Snackbar

class MainActivity : AppCompatActivity() {

    private lateinit var drawerLayout: DrawerLayout
    private lateinit var navigationView: NavigationView
    private lateinit var bottomNav: BottomNavigationView
    private lateinit var toolbar: Toolbar
    private lateinit var fragmentContainer: FrameLayout
    private lateinit var toggle: ActionBarDrawerToggle
    private lateinit var notificationBell: ImageButton
    private lateinit var profileImage: ImageView
    private lateinit var requestQueue: RequestQueue

    private lateinit var ivModeIcon: ImageView
    private var modeIconAnimator: ObjectAnimator? = null
    private lateinit var modeLoadingOverlay: View
    private lateinit var tvLoadingMessage: TextView

    companion object {
        private const val BASE_URL = "https://nursync.online/api"
        private const val DEFAULT_AVATAR_URL = "https://nursync.online/api/uploads/profile_images/default.png"
        private const val VOLLEY_TAG = "MainActivityProfile"
        private const val TAG_AVATAR = "ToolbarAvatar"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // ============ CRITICAL: CHECK LOGIN STATUS ============
        if (!isUserLoggedIn()) {
            redirectToLogin()
            return
        }

        // DEBUG: See what's actually stored
        debugSharedPreferences()

        // Debug log for login data
        Log.d("MainActivity", "✓ User logged in: ${getCurrentUserName()}")
        Log.d("MainActivity", "✓ User ID: ${getCurrentUserId()}")
        Log.d("MainActivity", "✓ Faculty ID: ${getCurrentFacultyId()}")

        setContentView(R.layout.activity_main)

        // ★ Status bar color + icon appearance
        window.statusBarColor = ContextCompat.getColor(this, R.color.u18_green)
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = true

        // --- Init ---
        requestQueue = Volley.newRequestQueue(applicationContext)

        drawerLayout = findViewById(R.id.drawer_layout)
        navigationView = findViewById(R.id.nav_view)
        bottomNav = findViewById(R.id.bottom_nav)

        toolbar = findViewById(R.id.toolbar)
        setSupportActionBar(toolbar)

        // Prefer direct lookup from the activity tree
        profileImage = findViewById(R.id.profile_image)
        requireNotNull(profileImage) { "profile_image not found in activity_main" }
        profileImage.visibility = View.VISIBLE
        profileImage.alpha = 1f
        profileImage.isClickable = true
        profileImage.isFocusable = true
        profileImage.bringToFront()

        fragmentContainer = findViewById(R.id.fragment_container)
        modeLoadingOverlay = findViewById(R.id.mode_loading_overlay)
        tvLoadingMessage = findViewById(R.id.tvLoadingMessage)
        ivModeIcon = findViewById(R.id.ivModeIcon)

        notificationBell = findViewById(R.id.notification_bell)

        // Drawer header views
        val headerView = if (navigationView.headerCount > 0) navigationView.getHeaderView(0) else null
        val navHeaderImage = headerView?.findViewById<ImageView>(R.id.navHeaderImage)
        val navHeaderName = headerView?.findViewById<TextView>(R.id.navHeaderName)
        val navHeaderEmail = headerView?.findViewById<TextView>(R.id.navHeaderEmail)

        // Load profile/avatar
        loadUserProfile(navHeaderImage, navHeaderName, navHeaderEmail)

        // 🔹 Decide which mode we're in and load the right drawer menu
        val currentMode = CiModeManager.getMode(this)
        applyModeMenu(currentMode)

        toggle = ActionBarDrawerToggle(
            this, drawerLayout, toolbar,
            R.string.navigation_drawer_open, R.string.navigation_drawer_close
        )
        drawerLayout.addDrawerListener(toggle)
        toggle.syncState()

        setupTransparentBottomNav()

        if (savedInstanceState == null) {
            openDefaultFragmentForMode(currentMode)
        }

        navigationView.setNavigationItemSelectedListener { menuItem ->
            handleNavigationItemSelected(menuItem)
            true
        }

        notificationBell.setOnClickListener {
            Toast.makeText(this, "Notifications clicked", Toast.LENGTH_SHORT).show()
        }

        profileImage.setOnClickListener {
            replaceFragment(ProfileFragment())
            drawerLayout.closeDrawer(GravityCompat.START)
        }

        bottomNav.setOnItemSelectedListener { menuItem ->
            when (menuItem.itemId) {
                R.id.nav_profile -> replaceFragment(ProfileFragment())
            }
            true
        }
    }

    // ============ SAFE HELPER FUNCTIONS FOR LOGIN DATA ============

    private fun getCurrentUserId(): Int {
        val prefs = getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)

        // SAFE method that handles any data type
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
                Log.e("MainActivity", "Error getting $key: ${e.message}")
                default
            }
        }

        // Try all possible user ID keys
        return when {
            safeGetInt("user_id", -1) > 0 -> safeGetInt("user_id", -1)
            safeGetInt("userId", -1) > 0 -> safeGetInt("userId", -1)
            safeGetInt("KEY_USER_ID", -1) > 0 -> safeGetInt("KEY_USER_ID", -1)
            else -> -1
        }
    }

    private fun getCurrentFacultyId(): Int {
        val prefs = getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)

        // SAFE method that handles any data type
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
                Log.e("MainActivity", "Error getting $key: ${e.message}")
                default
            }
        }

        // Try faculty_id first
        val facultyId = safeGetInt("faculty_id", -1)
        if (facultyId > 0) return facultyId

        // Try facultyId
        val facultyId2 = safeGetInt("facultyId", -1)
        if (facultyId2 > 0) return facultyId2

        // Try KEY_FACULTY_ID
        val facultyId3 = safeGetInt("KEY_FACULTY_ID", -1)
        if (facultyId3 > 0) return facultyId3

        // Fallback to user_id
        return getCurrentUserId()
    }

    private fun getCurrentUserName(): String {
        val prefs = getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)

        // Safe string getter
        fun safeGetString(key: String, default: String = ""): String {
            return try {
                prefs.getString(key, default) ?: default
            } catch (e: Exception) {
                Log.e("MainActivity", "Error getting string $key: ${e.message}")
                default
            }
        }

        return when {
            safeGetString("userName").isNotBlank() -> safeGetString("userName")
            safeGetString("user_name").isNotBlank() -> safeGetString("user_name")
            safeGetString("KEY_USER_NAME").isNotBlank() -> safeGetString("KEY_USER_NAME")
            else -> "Unknown User"
        }
    }

    private fun getCurrentUserEmail(): String {
        val prefs = getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)

        fun safeGetString(key: String, default: String = ""): String {
            return try {
                prefs.getString(key, default) ?: default
            } catch (e: Exception) {
                Log.e("MainActivity", "Error getting string $key: ${e.message}")
                default
            }
        }

        return when {
            safeGetString("userEmail").isNotBlank() -> safeGetString("userEmail")
            safeGetString("user_email").isNotBlank() -> safeGetString("user_email")
            safeGetString("KEY_USER_EMAIL").isNotBlank() -> safeGetString("KEY_USER_EMAIL")
            else -> "No email"
        }
    }

    private fun isUserLoggedIn(): Boolean {
        val prefs = getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)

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
                Log.e("MainActivity", "Error getting boolean $key: ${e.message}")
                default
            }
        }

        // Check all possible login keys
        return safeGetBoolean("isLoggedIn") ||
                safeGetBoolean("is_logged_in") ||
                safeGetBoolean("KEY_IS_LOGGED_IN")
    }

    private fun debugSharedPreferences() {
        val prefs = getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)
        Log.d("MainActivity", "=== SHARED PREFERENCES DUMP ===")

        prefs.all.entries.sortedBy { it.key }.forEach { (key, value) ->
            // SAFE way to get class name - handle null values
            val className = when (value) {
                null -> "null"
                is String -> "String"
                is Int -> "Int"
                is Boolean -> "Boolean"
                is Long -> "Long"
                is Float -> "Float"
                is Set<*> -> "Set<String>"
                else -> value::class.java.simpleName
            }
            Log.d("MainActivity", "$key = $value ($className)")
        }

        Log.d("MainActivity", "=== END DUMP ===")
    }

    private fun redirectToLogin() {
        val intent = Intent(this, sn_login::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }

    private fun loadUserProfile(
        navHeaderImage: ImageView? = null,
        navHeaderName: TextView? = null,
        navHeaderEmail: TextView? = null
    ) {
        val userId = getCurrentUserId()
        if (userId > 0) {
            loadProfileAndImages(userId, navHeaderImage, navHeaderName, navHeaderEmail, profileImage)
        } else {
            // Try faculty_id as fallback
            val facultyId = getCurrentFacultyId()
            if (facultyId > 0) {
                loadProfileAndImages(facultyId, navHeaderImage, navHeaderName, navHeaderEmail, profileImage)
            } else {
                // No valid ID, show placeholder
                navHeaderName?.text = "Unknown User"
                navHeaderEmail?.text = "Please login"
                loadIntoToolbarAvatar(profileImage, DEFAULT_AVATAR_URL)
            }
        }
    }

    private fun handleNavigationItemSelected(menuItem: MenuItem) {
        when (menuItem.itemId) {
            R.id.nav_dashboard -> replaceFragment(CiDashboardFragment())
            R.id.nav_PatientTask -> replaceFragment(ChartingsFragment())
            R.id.nav_Nursingreferences -> replaceFragment(CINursingReferencesFragment())
            R.id.nav_emergencyprotocols -> replaceFragment(EmergencyProtocolsFragment())
            R.id.nav_procedureguide -> replaceFragment(ProceduresListFragment())
            R.id.nav_profile -> replaceFragment(ProfileFragment())
            R.id.nav_drugguide -> replaceFragment(DrugListFragment())

            R.id.nav_switch_mode -> switchMode()

            // Instructor mode items
            R.id.nav_instructor_dashboard -> replaceFragment(InstructorDashboardFragment())
            R.id.nav_AssessmentGuides -> replaceFragment(AssessmentGuidesFragment())
            R.id.nav_SkillChecklists -> replaceFragment(SkillMasteryListFragment())
            R.id.nav_WardsOrientation -> replaceFragment(WardOrientationFragment())
            R.id.nav_CompetencyRequirements -> replaceFragment(CompetencyRequirementsFragment())
            R.id.nav_ClinicalExperience -> replaceFragment(ClinicalExperienceFragment())

            R.id.nav_logout -> handleLogout()
        }

        drawerLayout.closeDrawer(GravityCompat.START)
    }

    private fun handleLogout() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Logout")
            .setMessage("Are you sure you want to logout?")
            .setPositiveButton("Yes") { dialog, _ ->
                clearAllLoginData()
                showLogoutSnackbar()
                dialog.dismiss()
            }
            .setNegativeButton("No") { dialog, _ -> dialog.dismiss() }
            .show()
    }

    private fun clearAllLoginData() {
        val sp = getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)
        with(sp.edit()) {
            // Clear ALL possible login keys
            remove("isLoggedIn")
            remove("is_logged_in")
            remove("KEY_IS_LOGGED_IN")
            remove("user_id")
            remove("userId")
            remove("KEY_USER_ID")
            remove("faculty_id")
            remove("facultyId")
            remove("KEY_FACULTY_ID")
            remove("userName")
            remove("user_name")
            remove("KEY_USER_NAME")
            remove("userEmail")
            remove("user_email")
            remove("KEY_USER_EMAIL")
            remove("authToken")
            remove("auth_token")
            remove("role")
            apply()
        }
    }

    private fun showLogoutSnackbar() {
        Snackbar.make(
            findViewById(android.R.id.content),
            "You have been logged out",
            Snackbar.LENGTH_SHORT
        ).addCallback(object : Snackbar.Callback() {
            override fun onDismissed(transientBottomBar: Snackbar?, event: Int) {
                redirectToLogin()
            }
        }).show()
    }

    // Make this public so CiDashboardFragment can call it
    fun switchMode() {
        val current = CiModeManager.getMode(this)
        val next = if (current == CiMode.NURSE) CiMode.INSTRUCTOR else CiMode.NURSE

        val message = if (next == CiMode.INSTRUCTOR) {
            "Switching to Instructor mode..."
        } else {
            "Switching to Nurse mode..."
        }

        showModeLoading(message)

        // Persist new mode
        val newMode = CiModeManager.toggleMode(this)

        // Wait ~2 seconds, then switch + fade out overlay
        Handler(Looper.getMainLooper()).postDelayed({
            applyModeMenu(newMode)
            openDefaultFragmentForMode(newMode)
            hideModeLoadingWithFade()
        }, 2000L)  // 2 seconds
    }

    /** Kept for compatibility with other code. */
    fun loadNavHeader(
        userId: Int,
        navHeaderImage: ImageView,
        navHeaderName: TextView,
        navHeaderEmail: TextView,
        toolbarProfileImage: ImageView
    ) {
        loadProfileAndImages(userId, navHeaderImage, navHeaderName, navHeaderEmail, toolbarProfileImage)
    }

    private fun showModeLoading(message: String) {
        tvLoadingMessage.text = message

        // Start from transparent
        modeLoadingOverlay.alpha = 0f
        modeLoadingOverlay.visibility = View.VISIBLE

        // Fade in overlay
        modeLoadingOverlay.animate()
            .alpha(1f)
            .setDuration(250L)
            .setListener(null)
            .start()

        // Start rotating the icon
        modeIconAnimator?.cancel()
        modeIconAnimator = ObjectAnimator.ofFloat(ivModeIcon, View.ROTATION, 0f, 360f).apply {
            duration = 800L        // one full spin in 0.8s
            interpolator = LinearInterpolator()
            repeatCount = ObjectAnimator.INFINITE
            start()
        }
    }

    private fun hideModeLoadingWithFade() {
        // Fade out overlay, then hide & stop rotation
        modeLoadingOverlay.animate()
            .alpha(0f)
            .setDuration(250L)
            .withEndAction {
                modeLoadingOverlay.visibility = View.GONE
                modeIconAnimator?.cancel()
                ivModeIcon.rotation = 0f
            }
            .start()
    }

    private fun hideModeLoading() {
        modeLoadingOverlay.visibility = View.GONE
    }

    private fun loadProfileAndImages(
        userId: Int,
        navHeaderImage: ImageView?,
        navHeaderName: TextView?,
        navHeaderEmail: TextView?,
        toolbarProfileImage: ImageView
    ) {
        // CI side → always faculty
        val roleParam = "faculty"

        val url = "$BASE_URL/get_profile.php?user_id=$userId&role=$roleParam"
        val token = getSharedPreferences("MyAppPref", Context.MODE_PRIVATE)
            .getString("auth_token", null)

        android.util.Log.d(TAG_AVATAR, "GET: $url")

        val request = object : JsonObjectRequest(
            Request.Method.GET, url, /* body */ null,
            { response ->
                val statusOk = response.optString("status").equals("success", true)
                if (!statusOk) {
                    val msg = response.optString("message", "Failed to load profile.")
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                    loadIntoToolbarAvatar(toolbarProfileImage, DEFAULT_AVATAR_URL)
                } else {
                    val data = response.optJSONObject("data")
                    if (data == null) {
                        loadIntoToolbarAvatar(toolbarProfileImage, DEFAULT_AVATAR_URL)
                    } else {
                        val fullName = data.optString("full_name", "")
                        val email = data.optString("email", "")
                        val rawPath = data.optString("profile_image", "")

                        // API already returns absolute URL; absoluteUrl() will passthrough or normalize
                        val absUrl = absoluteUrl(rawPath)
                        val finalUrl = addCacheBuster(absUrl)

                        android.util.Log.d(TAG_AVATAR, "Final avatar URL: $finalUrl")

                        // Drawer header (optional)
                        navHeaderName?.text = fullName.ifBlank { "Unnamed User" }
                        navHeaderEmail?.text = email.ifBlank { "No email" }
                        navHeaderImage?.let { loadIntoImageView(it, finalUrl) }

                        // Toolbar avatar
                        loadIntoToolbarAvatar(toolbarProfileImage, finalUrl)
                    }
                }
            },
            { error ->
                // Optional: log status + body to see the exact PHP message
                val status = error.networkResponse?.statusCode
                val body = error.networkResponse?.data?.let { String(it) }
                android.util.Log.e(TAG_AVATAR, "Volley error $status, body=$body", error)

                SweetAlertDialog(this, SweetAlertDialog.ERROR_TYPE)
                    .setTitleText("Error")
                    .setContentText("Network error: ${error.message ?: "Unknown"}")
                    .show()
                loadIntoToolbarAvatar(toolbarProfileImage, DEFAULT_AVATAR_URL)
            }
        ) {
            override fun getHeaders(): MutableMap<String, String> {
                val h = mutableMapOf("Accept" to "application/json")
                if (!token.isNullOrBlank()) h["Authorization"] = "Bearer $token"
                return h
            }
        }.apply {
            tag = VOLLEY_TAG
            retryPolicy = DefaultRetryPolicy(10_000, 1, 1.0f)
        }

        requestQueue.add(request)
    }

    /** Convert relative/empty to absolute; pass through absolute http(s). */
    private fun absoluteUrl(path: String?): String {
        if (path.isNullOrBlank()) return "https://nursync.online/uploads/profile_images/default.png"
        return when {
            path.startsWith("http") -> path
            path.startsWith("uploads/") -> "https://nursync.online/$path"
            path.startsWith("/uploads/") -> "https://nursync.online${path}"
            else -> "https://nursync.online/uploads/profile_images/$path"
        }
    }

    /** Append a simple cache buster. */
    private fun addCacheBuster(url: String): String {
        if (url.isBlank()) return ""
        val join = if (url.contains("?")) "&" else "?"
        return url + join + "t=" + System.currentTimeMillis()
    }

    /** Plain image loader for non-toolbar views. */
    private fun loadIntoImageView(target: ImageView, url: String) {
        target.visibility = View.VISIBLE
        target.alpha = 1f

        Glide.with(target) // bind to the view lifecycle
            .load(url.ifBlank { null })
            .placeholder(R.drawable.ic_placeholder)
            .fallback(R.drawable.ic_placeholder) // when url == null/blank
            .error(R.drawable.ic_placeholder)
            .circleCrop()
            .into(target)
    }

    /** Loader with logging + auto-fallback to DEFAULT_AVATAR_URL. */
    private fun loadIntoToolbarAvatar(target: ImageView, url: String) {
        target.visibility = View.VISIBLE
        target.alpha = 1f
        target.bringToFront()

        android.util.Log.d(TAG_AVATAR, "Glide loading URL: $url")

        val primary = Glide.with(target)
            .load(url.ifBlank { null })
            .placeholder(R.drawable.ic_placeholder)
            .fallback(R.drawable.ic_placeholder)
            .dontAnimate()
            .circleCrop()

        val request = primary.error(
            Glide.with(target)
                .load(DEFAULT_AVATAR_URL)
                .placeholder(R.drawable.ic_placeholder)
                .error(R.drawable.ic_placeholder)
                .dontAnimate()
                .circleCrop()
        ).listener(object : RequestListener<Drawable> {
            override fun onLoadFailed(
                e: GlideException?, model: Any?, t: Target<Drawable>?, isFirstResource: Boolean
            ): Boolean {
                android.util.Log.e(TAG_AVATAR, "Avatar load failed for $url", e)
                return false
            }

            override fun onResourceReady(
                resource: Drawable?, model: Any?, t: Target<Drawable>?, ds: DataSource?, isFirstResource: Boolean
            ): Boolean {
                android.util.Log.d(TAG_AVATAR, "Avatar loaded via $ds")
                return false
            }
        })

        request.into(target)
    }

    override fun onResume() {
        super.onResume()

        // Check if still logged in
        if (!isUserLoggedIn()) {
            redirectToLogin()
            return
        }

        // Refresh profile
        val headerView = if (navigationView.headerCount > 0) navigationView.getHeaderView(0) else null
        val navHeaderImage = headerView?.findViewById<ImageView>(R.id.navHeaderImage)
        val navHeaderName = headerView?.findViewById<TextView>(R.id.navHeaderName)
        val navHeaderEmail = headerView?.findViewById<TextView>(R.id.navHeaderEmail)

        loadUserProfile(navHeaderImage, navHeaderName, navHeaderEmail)
    }

    /** Clear + inflate the appropriate drawer menu for the current mode */
    private fun applyModeMenu(mode: CiMode) {
        navigationView.menu.clear()
        when (mode) {
            CiMode.NURSE -> navigationView.inflateMenu(R.menu.drawer_menu)        // Nurse menu
            CiMode.INSTRUCTOR -> navigationView.inflateMenu(R.menu.instructor_menu) // Instructor menu
        }
    }

    /** Decide which dashboard to show as the "home" for that mode */
    private fun openDefaultFragmentForMode(mode: CiMode) {
        when (mode) {
            CiMode.NURSE -> {
                replaceFragment(CiDashboardFragment())
                navigationView.setCheckedItem(R.id.nav_dashboard)
            }
            CiMode.INSTRUCTOR -> {
                replaceFragment(InstructorDashboardFragment())
                navigationView.setCheckedItem(R.id.nav_dashboard)
            }
        }
    }

    private fun setupTransparentBottomNav() {
        bottomNav.apply {
            background = null
            elevation = 0f
            setBackgroundResource(android.R.color.transparent)
            itemRippleColor = null
        }
    }

    private fun replaceFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .setReorderingAllowed(true)
            .disallowAddToBackStack()
            .commit()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return if (toggle.onOptionsItemSelected(item)) true
        else super.onOptionsItemSelected(item)
    }

    override fun onBackPressed() {
        if (drawerLayout.isDrawerOpen(GravityCompat.START)) {
            drawerLayout.closeDrawer(GravityCompat.START)
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        requestQueue.cancelAll(VOLLEY_TAG)
    }
}