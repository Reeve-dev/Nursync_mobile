package com.example.nursync

import android.os.Bundle
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.viewpager2.adapter.FragmentStateAdapter
// ===== calculator fragments (adjust package if needed) =====
import com.example.nursync.calculators.CalcDosageFragment
import com.example.nursync.calculators.CalcIVRateFragment
import com.example.nursync.calculators.CalcDilutionFragment
import com.example.nursync.calculators.CalcIOFragment
import com.example.nursync.calculators.CalcBmiBsaFragment
import com.example.nursync.calculators.CalcPedsFragment

class CourseSectionsPagerAdapter(
    private val activity: FragmentActivity,
    private val offeringId: Int = 0,   // kept for signature compatibility (unused)
    private val studentId: Int = 0     // kept for signature compatibility (unused)
) : FragmentStateAdapter(activity) {

    companion object {
        // Tab indices (for readability)
        const val TAB_DOSAGE     = 0
        const val TAB_IV_RATE    = 1
        const val TAB_DILUTION   = 2
        const val TAB_IO         = 3
        const val TAB_BMI_BSA    = 4
        const val TAB_PEDS       = 5

        // Display titles in order
        val TITLES: List<String> = listOf(
            "Medication Dosage",
            "IV Flow & Infusion Rate",
            "Drug Dilution / Concentration",
            "Intake & Output (I&O)",
            "BMI & BSA",
            "Pediatric Dose (mg/kg)"
        )
    }

    /** Shared refresh bus (unchanged) */
    private val refreshBus by lazy {
        ViewModelProvider(activity).get(RefreshCoordinator::class.java)
    }

    fun titleAt(position: Int): String = TITLES.getOrElse(position) { "Tab ${position + 1}" }

    /** Case-insensitive lookup (lets the Activity jump to a tab by name) */
    fun indexOfTitle(wantLowerOrExact: String): Int =
        TITLES.indexOfFirst { it.equals(wantLowerOrExact, ignoreCase = true) }

    override fun getItemCount(): Int = TITLES.size

    override fun createFragment(position: Int): Fragment {
        val fragment: Fragment = when (position) {
            TAB_DOSAGE   -> CalcDosageFragment()
            TAB_IV_RATE  -> CalcIVRateFragment()
            TAB_DILUTION -> CalcDilutionFragment()
            TAB_IO       -> CalcIOFragment()
            TAB_BMI_BSA  -> CalcBmiBsaFragment()
            TAB_PEDS     -> CalcPedsFragment()
            else         -> CalcDosageFragment()
        }

        // Optional: pass a common arg (page index) to all fragments
        fragment.arguments = (fragment.arguments ?: Bundle()).apply {
            putInt("page_index", position)
            // If you later want to share context, you can also pass offeringId/studentId here.
            // putInt("offering_id", offeringId)
            // putInt("student_id", studentId)
        }
        return fragment
    }

    // Stable IDs (preserve page state even if host recreates)
    override fun getItemId(position: Int): Long {
        return (TITLES.getOrNull(position)?.hashCode() ?: position).toLong() xor offeringId.toLong()
    }
    override fun containsItem(itemId: Long): Boolean {
        return TITLES.indices.any { getItemId(it) == itemId }
    }

    /* ===== PUBLIC REFRESH APIS ===== */
    fun refreshPage(index: Int) { refreshBus.triggerPage(index) }
    fun refreshAll() { refreshBus.triggerAll() }
}
