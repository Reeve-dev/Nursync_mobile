package com.example.nursync.calculators

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.example.nursync.R
import kotlin.math.abs
import kotlin.math.round

class CalcIVRateFragment : Fragment(R.layout.fragment_calc_ivrate) {

    private lateinit var etTotalVolume: EditText
    private lateinit var etHours: EditText
    private lateinit var etMinutes: EditText
    private lateinit var etDropFactor: EditText
    private lateinit var tvPumpRate: TextView
    private lateinit var tvGravityRate: TextView
    private lateinit var btnCopy: Button

    private val watcher = object : TextWatcher {
        override fun afterTextChanged(s: Editable?) = compute()
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        etTotalVolume = view.findViewById(R.id.etTotalVolume)
        etHours       = view.findViewById(R.id.etHours)
        etMinutes     = view.findViewById(R.id.etMinutes)
        etDropFactor  = view.findViewById(R.id.etDropFactor)
        tvPumpRate    = view.findViewById(R.id.tvPumpRate)
        tvGravityRate = view.findViewById(R.id.tvGravityRate)
        btnCopy       = view.findViewById(R.id.btnCopy)

        listOf(etTotalVolume, etHours, etMinutes, etDropFactor).forEach {
            it.addTextChangedListener(watcher)
        }

        btnCopy.setOnClickListener {
            val note = buildNote()
            if (note.isBlank()) {
                Toast.makeText(requireContext(), "Enter values to calculate first", Toast.LENGTH_SHORT).show()
            } else {
                val cm = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("iv-drip", note))
                Toast.makeText(requireContext(), "Note copied", Toast.LENGTH_SHORT).show()
            }
        }

        compute()
    }

    private fun compute() {
        val vol = etTotalVolume.text.toString().toDoubleOrNull() ?: 0.0
        val hours = etHours.text.toString().toDoubleOrNull()
        val minutesOverride = etMinutes.text.toString().toDoubleOrNull()
        val dropFactor = etDropFactor.text.toString().toDoubleOrNull()

        // ---- Pump rate (mL/hr) ----
        val pump = if (hours != null && hours > 0.0 && vol > 0.0) vol / hours else null
        tvPumpRate.text = pump?.let { "Pump rate — mL/hr: ${fmt1(it)}" } ?: "Pump rate — mL/hr: —"

        // ---- Gravity rate (gtt/min) ----
        val totalMinutes = when {
            minutesOverride != null && minutesOverride > 0.0 -> minutesOverride
            hours != null && hours > 0.0 -> hours * 60.0
            else -> null
        }

        val gravity = if (dropFactor != null && dropFactor > 0.0 && vol > 0.0 && totalMinutes != null && totalMinutes > 0.0) {
            (vol * dropFactor) / totalMinutes
        } else null

        tvGravityRate.text = gravity?.let { "Gravity — gtt/min: ${fmt1(it)}" } ?: "Gravity — gtt/min: —"
    }

    private fun buildNote(): String {
        val vol = etTotalVolume.text.toString().toDoubleOrNull() ?: return ""
        val hours = etHours.text.toString().toDoubleOrNull()
        val minutesOverride = etMinutes.text.toString().toDoubleOrNull()
        val dropFactor = etDropFactor.text.toString().toDoubleOrNull()

        val totalMinutes = when {
            minutesOverride != null && minutesOverride > 0.0 -> minutesOverride
            hours != null && hours > 0.0 -> hours * 60.0
            else -> null
        }

        val pump = if (hours != null && hours > 0.0 && vol > 0.0) vol / hours else null
        val gravity = if (dropFactor != null && dropFactor > 0.0 && vol > 0.0 && totalMinutes != null && totalMinutes > 0.0) {
            (vol * dropFactor) / totalMinutes
        } else null

        // Need at least one computed value to make a useful note
        if (pump == null && gravity == null) return ""

        val timeText = buildString {
            if (hours != null && hours > 0.0) {
                append("${fmt1(hours)} h")
                if (minutesOverride != null && minutesOverride > 0.0) append(" (${fmt1(minutesOverride)} min)")
            } else if (minutesOverride != null && minutesOverride > 0.0) {
                append("${fmt1(minutesOverride)} min")
            }
        }

        return buildString {
            append("IV rate note:\n")
            append("• Volume: ${fmt1(vol)} mL")
            if (timeText.isNotEmpty()) append(" over $timeText")
            append('\n')
            pump?.let { append("• Pump: ${fmt1(it)} mL/hr\n") }
            if (dropFactor != null && dropFactor > 0.0) {
                gravity?.let { append("• Gravity: ${fmt1(it)} gtt/min @ ${fmt1(dropFactor)} gtt/mL\n") }
            } else {
                gravity?.let { append("• Gravity: ${fmt1(it)} gtt/min\n") }
            }
        }.trim()
    }

    private fun fmt1(value: Double): String {
        // Round to 0.1, clamp tiny values to 0.0
        val r = round(value * 10.0) / 10.0
        return if (abs(r) < 0.05) "0.0" else String.format("%.1f", r)
    }
}
