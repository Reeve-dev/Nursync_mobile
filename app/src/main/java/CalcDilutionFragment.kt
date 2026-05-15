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

class CalcDilutionFragment : Fragment(R.layout.fragment_calc_dilution) {

    private lateinit var etDose: EditText
    private lateinit var etVolume: EditText
    private lateinit var etConc: EditText
    private lateinit var tvResult: TextView
    private lateinit var btnCopy: Button

    private val watcher = object : TextWatcher {
        override fun afterTextChanged(s: Editable?) = compute()
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        etDose   = view.findViewById(R.id.etDose)
        etVolume = view.findViewById(R.id.etVolume)
        etConc   = view.findViewById(R.id.etConcentration)
        tvResult = view.findViewById(R.id.tvResult)
        btnCopy  = view.findViewById(R.id.btnCopy)

        listOf(etDose, etVolume, etConc).forEach { it.addTextChangedListener(watcher) }

        btnCopy.setOnClickListener {
            val text = tvResult.text?.toString().orEmpty()
            if (text.isBlank() || text.endsWith("—")) {
                Toast.makeText(requireContext(), "No result to copy", Toast.LENGTH_SHORT).show()
            } else {
                copyToClipboard(requireContext(), text)
                Toast.makeText(requireContext(), "Result copied", Toast.LENGTH_SHORT).show()
            }
        }

        compute()
    }

    private fun compute() {
        val dose = etDose.text.toString().toDoubleOrNull()
        val vol  = etVolume.text.toString().toDoubleOrNull()
        val conc = etConc.text.toString().toDoubleOrNull()

        val filled = listOfNotNull(
            dose?.takeIf { it > 0.0 },
            vol?.takeIf { it > 0.0 },
            conc?.takeIf { it > 0.0 }
        ).size

        // Need exactly two valid inputs to solve for the third
        if (filled < 2) {
            tvResult.text = "Result — Fill two fields; leave the unknown blank."
            return
        }

        // Solve the missing one
        val resultText = when {
            dose == null || dose <= 0.0 -> {
                // Dose = Conc × Vol
                if (vol != null && vol > 0.0 && conc != null && conc > 0.0) {
                    "Result — Dose = ${fmt2(conc * vol)} mg"
                } else "Result — invalid inputs."
            }
            vol == null || vol <= 0.0 -> {
                // Volume = Dose / Conc
                if (dose > 0.0 && conc != null && conc > 0.0) {
                    "Result — Volume = ${fmt2(dose / conc)} mL"
                } else "Result — invalid inputs."
            }
            conc == null || conc <= 0.0 -> {
                // Concentration = Dose / Volume
                if (dose > 0.0 && vol > 0.0) {
                    "Result — Concentration = ${fmt2(dose / vol)} mg/mL"
                } else "Result — invalid inputs."
            }
            else -> {
                // All three provided: check consistency (Dose ≈ Conc×Vol)
                val expectedDose = conc * vol
                val ok = approxEqual(dose, expectedDose, relTol = 0.02) // 2% tolerance
                if (ok) "Result — Values are consistent."
                else "Result — Inconsistent: Dose ${fmt2(dose)} mg vs Conc×Vol ${fmt2(expectedDose)} mg"
            }
        }

        tvResult.text = resultText
    }

    /* ===== helpers ===== */

    private fun fmt2(v: Double): String {
        val r = round(v * 100.0) / 100.0
        return if (abs(r) < 0.005) "0.00" else String.format("%.2f", r)
    }

    private fun approxEqual(a: Double, b: Double, relTol: Double = 0.01): Boolean {
        val denom = maxOf(1.0, abs(a), abs(b))
        return abs(a - b) / denom <= relTol
    }

    private fun copyToClipboard(ctx: Context, text: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("dilution", text))
    }
}
