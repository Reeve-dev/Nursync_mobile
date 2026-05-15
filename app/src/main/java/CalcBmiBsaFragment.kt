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
import kotlin.math.sqrt

class CalcBmiBsaFragment : Fragment(R.layout.fragment_calc_bmi_bsa) {

    private lateinit var etKg: EditText
    private lateinit var etCm: EditText
    private lateinit var tvBMI: TextView
    private lateinit var tvBMICat: TextView
    private lateinit var tvBSA: TextView
    private lateinit var btnCopy: Button
    private lateinit var btnReset: Button

    private val watcher = object : TextWatcher {
        override fun afterTextChanged(s: Editable?) = compute()
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        etKg    = view.findViewById(R.id.etWeightKg)
        etCm    = view.findViewById(R.id.etHeightCm)
        tvBMI   = view.findViewById(R.id.tvBMI)
        tvBMICat= view.findViewById(R.id.tvBMICategory)
        tvBSA   = view.findViewById(R.id.tvBSA)
        btnCopy = view.findViewById(R.id.btnCopy)
        btnReset= view.findViewById(R.id.btnReset)

        etKg.addTextChangedListener(watcher)
        etCm.addTextChangedListener(watcher)

        btnCopy.setOnClickListener {
            val text = buildSummary()
            copyToClipboard(requireContext(), text)
            Toast.makeText(requireContext(), "Results copied", Toast.LENGTH_SHORT).show()
        }
        btnReset.setOnClickListener { resetAll() }

        compute()
    }

    private fun compute() {
        val kg = etKg.text.toString().toDoubleOrNull()
        val cm = etCm.text.toString().toDoubleOrNull()

        if (kg == null || kg <= 0.0 || cm == null || cm <= 0.0) {
            tvBMI.text    = "BMI —"
            tvBMICat.text = "Category —"
            tvBSA.text    = "BSA —"
            return
        }

        val m = cm / 100.0
        val bmi = kg / (m * m)
        val bsa = sqrt((cm * kg) / 3600.0)  // Mosteller

        tvBMI.text    = "BMI — ${fmt1(bmi)} kg/m²"
        tvBMICat.text = "Category — ${bmiCategory(bmi)}"
        tvBSA.text    = "BSA — ${fmt2(bsa)} m²"
    }

    private fun bmiCategory(bmi: Double): String = when {
        bmi < 18.5     -> "Underweight"
        bmi < 25.0     -> "Normal"
        bmi < 30.0     -> "Overweight"
        bmi < 35.0     -> "Obesity (Class I)"
        bmi < 40.0     -> "Obesity (Class II)"
        else           -> "Obesity (Class III)"
    }

    private fun buildSummary(): String {
        val kg = etKg.text.toString().toDoubleOrNull() ?: return "BMI —, BSA —"
        val cm = etCm.text.toString().toDoubleOrNull() ?: return "BMI —, BSA —"
        val m = cm / 100.0
        val bmi = kg / (m * m)
        val bsa = sqrt((cm * kg) / 3600.0)
        return "BMI ${fmt1(bmi)} (${bmiCategory(bmi)}), BSA ${fmt2(bsa)} m²"
    }

    private fun resetAll() {
        etKg.setText("")
        etCm.setText("")
        compute()
    }

    /* ===== formatting helpers ===== */

    private fun fmt1(v: Double): String {
        val r = round(v * 10.0) / 10.0
        return if (abs(r) < 0.05) "0.0" else String.format("%.1f", r)
    }

    private fun fmt2(v: Double): String = String.format("%.2f", v)

    private fun copyToClipboard(ctx: Context, txt: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("bmi-bsa", txt))
    }
}
