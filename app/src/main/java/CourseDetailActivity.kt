package com.example.nursync

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator

class CourseDetailActivity : AppCompatActivity(R.layout.activity_course_detail) {

    companion object {
        private const val EXTRA_INITIAL_TAB_INDEX = "initial_tab_index"
        private const val EXTRA_INITIAL_TAB_TITLE = "initial_tab_title"

        fun createIntent(
            context: Context,
            initialTabIndex: Int = 0,
            initialTabTitle: String? = null
        ): Intent = Intent(context, CourseDetailActivity::class.java).apply {
            putExtra(EXTRA_INITIAL_TAB_INDEX, initialTabIndex)
            if (!initialTabTitle.isNullOrBlank()) putExtra(EXTRA_INITIAL_TAB_TITLE, initialTabTitle)
        }
    }

    private lateinit var topAppBar: MaterialToolbar
    private lateinit var tabs: TabLayout
    private lateinit var pager: ViewPager2
    private lateinit var adapter: CourseSectionsPagerAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Status bar
        window.statusBarColor = ContextCompat.getColor(this, R.color.status_bar_custom)
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = false

        // Toolbar
        topAppBar = findViewById(R.id.topAppBar)
        topAppBar.apply {
            title = "Nurse Calculators"
            subtitle = "Dosage • IV Rate • Dilution • I&O • BMI/BSA • Peds"
            setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }
        }

        // Tabs + Pager
        tabs = findViewById(R.id.tabs)
        pager = findViewById(R.id.pager)

        adapter = CourseSectionsPagerAdapter(this)
        pager.adapter = adapter
        pager.offscreenPageLimit = 1

        TabLayoutMediator(tabs, pager) { tab, pos ->
            tab.text = adapter.titleAt(pos)
        }.attach()

        // Initial tab (by title or index)
        val idxExtra = intent.getIntExtra(EXTRA_INITIAL_TAB_INDEX, 0)
        val titleExtra = intent.getStringExtra(EXTRA_INITIAL_TAB_TITLE)?.trim()?.lowercase()

        val idxByTitle = titleExtra?.let { adapter.indexOfTitle(it) }
        val initialIndex = (idxByTitle ?: idxExtra).coerceIn(0, adapter.itemCount - 1)

        if (savedInstanceState == null) {
            pager.setCurrentItem(initialIndex, false)
        }
    }
}
