package com.example.nursync.calculators

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.AdapterView
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.example.nursync.R
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import kotlin.math.abs
import kotlin.math.round

class CalcDosageFragment : Fragment(R.layout.fragment_calc_dosage) {

    // Inputs
    private lateinit var etOrdered: EditText
    private lateinit var etStockStrength: EditText
    private lateinit var etVolPerStock: EditText
    private lateinit var etWeightKg: EditText
    private lateinit var etTargetMgPerKg: EditText

    // Unit dropdowns (Material exposed dropdown)
    private lateinit var ddOrderedUnit: MaterialAutoCompleteTextView
    private lateinit var ddStockUnit: MaterialAutoCompleteTextView

    // Outputs
    private lateinit var tvLiquid: TextView
    private lateinit var tvTabs: TextView
    private lateinit var btnCopy: Button

    private val watcher = object : TextWatcher {
        override fun afterTextChanged(s: Editable?) = compute()
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        // Required views
        etOrdered       = view.findViewById(R.id.etOrdered)
        etStockStrength = view.findViewById(R.id.etStockStrength)
        etVolPerStock   = view.findViewById(R.id.etVolumePerStock)
        etWeightKg      = view.findViewById(R.id.etWeightKg)
        etTargetMgPerKg = view.findViewById(R.id.etTargetMgPerKg)
        tvLiquid        = view.findViewById(R.id.tvResultLiquid)
        tvTabs          = view.findViewById(R.id.tvResultTabs)
        btnCopy         = view.findViewById(R.id.btnCopyNote)

        // Dropdowns
        ddOrderedUnit = view.findViewById(R.id.ddOrderedUnit)
        ddStockUnit   = view.findViewById(R.id.ddStockUnit)

        // Text watchers for numeric fields
        listOf(etOrdered, etStockStrength, etVolPerStock, etWeightKg, etTargetMgPerKg)
            .forEach { it.addTextChangedListener(watcher) }

        // Recalculate when unit dropdown selection changes
        val recompute = AdapterView.OnItemClickListener { _, _, _, _ -> compute() }
        ddOrderedUnit.setOnItemClickListener(recompute)
        ddStockUnit.setOnItemClickListener(recompute)

        // Sensible defaults
        if (ddOrderedUnit.text.isNullOrBlank()) ddOrderedUnit.setText("mg", false)
        if (ddStockUnit.text.isNullOrBlank())   ddStockUnit.setText("mg", false)
        if (etVolPerStock.text.isNullOrBlank()) etVolPerStock.setText("1")

        btnCopy.setOnClickListener {
            val note = buildNote()
            copyToClipboard(requireContext(), note)
            Toast.makeText(requireContext(), "Results copied", Toast.LENGTH_SHORT).show()
        }

        compute()
    }

    private fun compute() {
        // Ordered (mg)
        val orderedField = etOrdered.text.toString().toDoubleOrNull()
        val orderedUnit  = selectedOrderedUnit()
        val orderedMgFromField = orderedField?.takeIf { it > 0.0 }?.let { toMg(it, orderedUnit) }

        // Optional path: kg × (mg/kg)
        val weightKg = etWeightKg.text.toString().toDoubleOrNull()
        val targetMgPerKg = etTargetMgPerKg.text.toString().toDoubleOrNull()
        val orderedMgFromOptional =
            if (orderedMgFromField == null && weightKg != null && weightKg > 0 && targetMgPerKg != null && targetMgPerKg > 0)
                weightKg * targetMgPerKg
            else null

        val orderedMg = orderedMgFromField ?: orderedMgFromOptional

        // Stock (mg per tab or mg per mL)
        val stockVal  = etStockStrength.text.toString().toDoubleOrNull()
        val stockUnit = selectedStockUnit()
        val stockMg   = stockVal?.takeIf { it > 0.0 }?.let { toMg(it, stockUnit) }

        // Volume per stock (mL) for liquids (keep 1 for tablets)
        val volPerStock = etVolPerStock.text.toString().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

        if (orderedMg == null || stockMg == null || stockMg <= 0.0) {
            tvLiquid.text = "Result — Liquid draw: — mL"
            tvTabs.text   = "Result — Tablets: — tabs"
            return
        }

        val tabs = orderedMg / stockMg
        val liquidMl = if (volPerStock > 0) (orderedMg / stockMg) * volPerStock else null

        tvTabs.text   = "Result — Tablets: ${formatTabs(tabs)}"
        tvLiquid.text = liquidMl?.let { "Result — Liquid draw: ${formatMl(it)} mL" }
            ?: "Result — Liquid draw: — mL (set Volume per stock)"
    }

    /** Clipboard note. */
    private fun buildNote(): String {
        val orderedField = etOrdered.text.toString().toDoubleOrNull()
        val orderedUnit  = selectedOrderedUnit()
        val stockVal     = etStockStrength.text.toString().toDoubleOrNull()
        val stockUnit    = selectedStockUnit()
        val volPerStock  = etVolPerStock.text.toString().toDoubleOrNull()
        val weightKg     = etWeightKg.text.toString().toDoubleOrNull()
        val target       = etTargetMgPerKg.text.toString().toDoubleOrNull()

        val orderedMg = orderedField?.takeIf { it > 0.0 }?.let { toMg(it, orderedUnit) }
            ?: weightKg?.let { w -> target?.let { t -> w * t } }

        val stockMg = stockVal?.takeIf { it > 0.0 }?.let { toMg(it, stockUnit) }

        val tabs = if (orderedMg != null && stockMg != null && stockMg > 0) orderedMg / stockMg else null
        val liquid = tabs?.let { t -> volPerStock?.takeIf { it > 0 }?.let { v -> t * v } }

        return buildString {
            append("Dosage note:\n")
            if (orderedField != null && orderedField > 0) {
                append("• Ordered: ${formatPlain(orderedField)} $orderedUnit\n")
            } else if (weightKg != null && target != null) {
                append("• Ordered: computed from ${formatPlain(weightKg)} kg × ${formatPlain(target)} mg/kg\n")
            } else {
                append("• Ordered: —\n")
            }
            append("• Stock: ${stockVal?.let { formatPlain(it) } ?: "—"} $stockUnit")
            if (volPerStock != null && volPerStock > 0) append(" in ${formatPlain(volPerStock)} mL")
            append('\n')
            append("• Result: ")
            append(tabs?.let { "${formatTabs(it)} tabs" } ?: "— tabs")
            if (liquid != null) append(" | ${formatMl(liquid)} mL")
        }.trim()
    }

    /* ===== Helpers ===== */

    private fun selectedOrderedUnit(): String =
        ddOrderedUnit.text?.toString()?.ifBlank { null } ?: "mg"

    private fun selectedStockUnit(): String =
        ddStockUnit.text?.toString()?.ifBlank { null } ?: "mg"

    private fun toMg(value: Double, unit: String): Double = when (unit.lowercase()) {
        "mcg" -> value / 1000.0
        "mg"  -> value
        "g"   -> value * 1000.0
        else  -> value
    }

    private fun formatMl(v: Double): String {
        val rounded = round(v * 100.0) / 100.0
        return if (abs(rounded) < 0.005) "0.00" else String.format("%.2f", rounded)
    }

    private fun formatTabs(v: Double): String {
        val nearInt = abs(v - v.toInt()) < 0.005
        return if (nearInt) v.toInt().toString() else String.format("%.2f", v)
    }

    private fun formatPlain(v: Double): String {
        val nearInt = abs(v - v.toInt()) < 0.005
        return if (nearInt) v.toInt().toString() else String.format("%.2f", v)
    }

    private fun copyToClipboard(ctx: Context, text: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("dosage", text))
    }
}
