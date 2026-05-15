package com.example.nursync.calculators

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.*
import androidx.fragment.app.Fragment
import com.example.nursync.R
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.round

class CalcPedsFragment : Fragment(R.layout.fragment_calc_peds) {

    private lateinit var etTarget: EditText
    private lateinit var etWeight: EditText
    private lateinit var etMaxDose: EditText
    private lateinit var etConc: EditText
    private lateinit var etTabStrength: EditText

    private lateinit var tvDose: TextView
    private lateinit var tvVolume: TextView
    private lateinit var tvTabs: TextView
    private lateinit var btnCopy: Button
    private lateinit var btnReset: Button

    private val watcher = object : TextWatcher {
        override fun afterTextChanged(s: Editable?) = compute()
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        etTarget      = view.findViewById(R.id.etTargetMgPerKg)
        etWeight      = view.findViewById(R.id.etWeightKg)
        etMaxDose     = view.findViewById(R.id.etMaxSingleDose)
        etConc        = view.findViewById(R.id.etConcMgPerMl)
        etTabStrength = view.findViewById(R.id.etTabStrengthMg)

        tvDose   = view.findViewById(R.id.tvDose)
        tvVolume = view.findViewById(R.id.tvVolume)
        tvTabs   = view.findViewById(R.id.tvTabs)

        btnCopy  = view.findViewById(R.id.btnCopy)
        btnReset = view.findViewById(R.id.btnReset)

        listOf(etTarget, etWeight, etMaxDose, etConc, etTabStrength).forEach {
            it.addTextChangedListener(watcher)
        }

        btnCopy.setOnClickListener {
            copyToClipboard(requireContext(), buildSummary())
            Toast.makeText(requireContext(), "Results copied", Toast.LENGTH_SHORT).show()
        }
        btnReset.setOnClickListener { resetAll() }

        compute()
    }

    private fun compute() {
        val mgPerKg = etTarget.text.toString().toDoubleOrNull()
        val kg      = etWeight.text.toString().toDoubleOrNull()
        val maxMg   = etMaxDose.text.toString().toDoubleOrNull()?.takeIf { it > 0.0 }
        val conc    = etConc.text.toString().toDoubleOrNull()?.takeIf { it > 0.0 }       // mg/mL
        val tabMg   = etTabStrength.text.toString().toDoubleOrNull()?.takeIf { it > 0.0 } // mg/tab

        // Require target & weight for dose calculation
        if (mgPerKg == null || mgPerKg <= 0.0 || kg == null || kg <= 0.0) {
            tvDose.text   = "Dose — mg"
            tvVolume.text = "Volume — mL"
            tvTabs.text   = "Tablets — tabs"
            return
        }

        // Base dose
        var dose = mgPerKg * kg

        // Apply cap if provided
        if (maxMg != null) dose = min(dose, maxMg)

        tvDose.text = "Dose — ${fmt1(dose)} mg"

        // Volume from concentration
        if (conc != null) {
            val ml = dose / conc
            tvVolume.text = "Volume — ${fmt2(ml)} mL"
        } else {
            tvVolume.text = "Volume — mL"
        }

        // Tablets from strength
        if (tabMg != null) {
            val tabs = dose / tabMg
            tvTabs.text = "Tablets — ${fmtTabs(tabs)}"
        } else {
            tvTabs.text = "Tablets — tabs"
        }
    }

    private fun buildSummary(): String {
        val doseText = tvDose.text.toString()
        val volText  = tvVolume.text.toString()
        val tabText  = tvTabs.text.toString()
        return listOf(doseText, volText, tabText).joinToString(" • ")
    }

    private fun resetAll() {
        listOf(etTarget, etWeight, etMaxDose, etConc, etTabStrength).forEach { it.setText("") }
        compute()
    }

    /* ===== formatting helpers ===== */

    private fun fmt1(v: Double): String {
        val r = round(v * 10.0) / 10.0
        return if (abs(r) < 0.05) "0.0" else String.format("%.1f", r)
    }

    private fun fmt2(v: Double): String {
        val r = round(v * 100.0) / 100.0
        return if (abs(r) < 0.005) "0.00" else String.format("%.2f", r)
    }

    private fun fmtTabs(v: Double): String {
        val nearInt = abs(v - v.toInt()) < 0.05
        return if (nearInt) v.toInt().toString() else String.format("%.2f", v)
    }

    private fun copyToClipboard(ctx: Context, txt: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("peds-dose", txt))
    }
}
