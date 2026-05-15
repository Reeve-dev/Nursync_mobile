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

class CalcIOFragment : Fragment(R.layout.fragment_calc_io) {

    private lateinit var etHours: EditText

    private lateinit var inOral: EditText
    private lateinit var inIV: EditText
    private lateinit var inTube: EditText

    private lateinit var outUrine: EditText
    private lateinit var outStool: EditText
    private lateinit var outEmesis: EditText
    private lateinit var outDrains: EditText

    private lateinit var tvTotalIn: TextView
    private lateinit var tvTotalOut: TextView
    private lateinit var tvNet: TextView
    private lateinit var tvRates: TextView

    private lateinit var btnCopy: Button
    private lateinit var btnReset: Button

    private val watcher = object : TextWatcher {
        override fun afterTextChanged(s: Editable?) = compute()
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        etHours   = view.findViewById(R.id.etHours)

        inOral    = view.findViewById(R.id.inOral)
        inIV      = view.findViewById(R.id.inIV)
        inTube    = view.findViewById(R.id.inTube)

        outUrine  = view.findViewById(R.id.outUrine)
        outStool  = view.findViewById(R.id.outStool)
        outEmesis = view.findViewById(R.id.outEmesis)
        outDrains = view.findViewById(R.id.outDrains)

        tvTotalIn  = view.findViewById(R.id.tvTotalIn)
        tvTotalOut = view.findViewById(R.id.tvTotalOut)
        tvNet      = view.findViewById(R.id.tvNet)
        tvRates    = view.findViewById(R.id.tvRates)

        btnCopy = view.findViewById(R.id.btnCopy)
        btnReset = view.findViewById(R.id.btnReset)

        listOf(
            etHours,
            inOral, inIV, inTube,
            outUrine, outStool, outEmesis, outDrains
        ).forEach { it.addTextChangedListener(watcher) }

        btnCopy.setOnClickListener {
            val text = buildSummary()
            copyToClipboard(requireContext(), text)
            Toast.makeText(requireContext(), "Summary copied", Toast.LENGTH_SHORT).show()
        }

        btnReset.setOnClickListener { resetAll() }

        compute()
    }

    private fun compute() {
        val hours = etHours.text.toString().toDoubleOrNull()?.takeIf { it > 0.0 }

        val tin = sum(
            inOral.text.toString(),
            inIV.text.toString(),
            inTube.text.toString()
        )
        val tout = sum(
            outUrine.text.toString(),
            outStool.text.toString(),
            outEmesis.text.toString(),
            outDrains.text.toString()
        )
        val net = tin - tout

        tvTotalIn.text  = "Total Intake: ${fmt0(tin)} mL"
        tvTotalOut.text = "Total Output: ${fmt0(tout)} mL"
        tvNet.text      = "Net Balance: ${fmtSign0(net)} mL"

        if (hours != null) {
            val rin  = tin / hours
            val rout = tout / hours
            val rnet = net / hours
            tvRates.text = "Rates (mL/hr): Intake ${fmt1(rin)}, Output ${fmt1(rout)}, Net ${fmtSign1(rnet)}"
        } else {
            tvRates.text = "Rates (mL/hr): Intake —, Output —, Net —"
        }
    }

    private fun sum(vararg parts: String): Double =
        parts.sumOf { it.toDoubleOrNull() ?: 0.0 }

    private fun buildSummary(): String {
        val hours = etHours.text.toString().toDoubleOrNull()
        val tin = sum(inOral.text.toString(), inIV.text.toString(), inTube.text.toString())
        val tout = sum(outUrine.text.toString(), outStool.text.toString(),
            outEmesis.text.toString(), outDrains.text.toString())
        val net = tin - tout

        val base = "Intake ${fmt0(tin)} mL; Output ${fmt0(tout)} mL; Net ${fmtSign0(net)} mL"
        return if (hours != null && hours > 0.0) {
            val rin  = tin / hours
            val rout = tout / hours
            val rnet = net / hours
            "$base — Rates: In ${fmt1(rin)} mL/hr, Out ${fmt1(rout)} mL/hr, Net ${fmtSign1(rnet)} mL/hr"
        } else base
    }

    private fun resetAll() {
        listOf(
            etHours, inOral, inIV, inTube,
            outUrine, outStool, outEmesis, outDrains
        ).forEach { it.setText("") }
        compute()
    }

    /* ===== formatting helpers ===== */

    private fun fmt0(v: Double): String = String.format("%.0f", round(v))
    private fun fmt1(v: Double): String {
        val r = round(v * 10.0) / 10.0
        return if (abs(r) < 0.05) "0.0" else String.format("%.1f", r)
    }
    private fun fmtSign0(v: Double): String =
        (if (v > 0) "+" else if (v < 0) "−" else "") + fmt0(kotlin.math.abs(v))
    private fun fmtSign1(v: Double): String =
        (if (v > 0) "+" else if (v < 0) "−" else "") + fmt1(kotlin.math.abs(v))

    private fun copyToClipboard(ctx: Context, txt: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("io-summary", txt))
    }
}
