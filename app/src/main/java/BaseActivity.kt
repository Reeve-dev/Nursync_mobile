package com.example.nursync

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsControllerCompat

open class BaseActivity : AppCompatActivity() {

    /**
     * Apply status bar + nav bar color and icon appearance.
     * @param colorRes Resource ID of the color to apply.
     * @param lightIcons true = dark icons (for light bar), false = white icons (for dark bar).
     */
    protected fun applySystemBars(colorRes: Int, lightIcons: Boolean) {
        window.statusBarColor = ContextCompat.getColor(this, colorRes)
        WindowInsetsControllerCompat(window, window.decorView)
            .isAppearanceLightStatusBars = lightIcons

        // Optional: also color the navigation bar
        // window.navigationBarColor = ContextCompat.getColor(this, colorRes)
    }

    override fun onResume() {
        super.onResume()
        // Apply default look when activity becomes visible
        applySystemBars(R.color.status_bar_custom, false) // false = white icons
    }
}
