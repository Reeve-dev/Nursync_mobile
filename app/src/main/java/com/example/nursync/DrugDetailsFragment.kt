package com.example.nursync.drugs

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.text.HtmlCompat
import androidx.fragment.app.Fragment
import com.android.volley.DefaultRetryPolicy
import com.android.volley.Request
import com.android.volley.toolbox.StringRequest
import com.example.nursync.R
import org.json.JSONObject

class DrugDetailsFragment : Fragment() {

    companion object {
        private const val ARG_ID = "id"

        fun newInstance(id: Int) = DrugDetailsFragment().apply {
            arguments = Bundle().apply { putInt(ARG_ID, id) }
        }
    }

    private val BASE_URL = "https://nursync.online/api/"
    private var drugId: Int = 0

    // Views
    private lateinit var progress: ProgressBar
    private lateinit var content: View
    private lateinit var tvBrand: TextView
    private lateinit var tvGeneric: TextView
    private lateinit var tvStrength: TextView
    private lateinit var tvForm: TextView
    private lateinit var tvCategory: TextView
    private lateinit var tvReg: TextView
    private lateinit var tvClassification: TextView
    private lateinit var tvManufacturer: TextView
    private lateinit var tvImporter: TextView
    private lateinit var tvDistributor: TextView
    private lateinit var tvTrader: TextView
    private lateinit var tvCountry: TextView
    private lateinit var tvApplicationType: TextView
    private lateinit var tvIssuedAt: TextView
    private lateinit var tvExpiresAt: TextView
    private lateinit var tvPackaging: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        drugId = arguments?.getInt(ARG_ID) ?: 0
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_drugs_viewdetails, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Bind
        progress = view.findViewById(R.id.progress)
        content = view.findViewById(R.id.content)

        tvBrand = view.findViewById(R.id.tvBrand)
        tvGeneric = view.findViewById(R.id.tvGeneric)

        tvStrength = view.findViewById(R.id.tvStrength)
        tvForm = view.findViewById(R.id.tvForm)
        tvCategory = view.findViewById(R.id.tvCategory)
        tvReg = view.findViewById(R.id.tvRegNo)
        tvClassification = view.findViewById(R.id.tvClassification)
        tvPackaging = view.findViewById(R.id.tvPackaging)

        tvManufacturer = view.findViewById(R.id.tvManufacturer)
        tvImporter = view.findViewById(R.id.tvImporter)
        tvDistributor = view.findViewById(R.id.tvDistributor)
        tvTrader = view.findViewById(R.id.tvTrader)
        tvCountry = view.findViewById(R.id.tvCountry)
        tvApplicationType = view.findViewById(R.id.tvApplicationType)
        tvIssuedAt = view.findViewById(R.id.tvIssuedAt)
        tvExpiresAt = view.findViewById(R.id.tvExpiresAt)

        // Back
        view.findViewById<View>(R.id.btnBack)?.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        fetchDetails()
    }

    private fun fetchDetails() {
        if (drugId <= 0) {
            toast("Invalid drug id")
            return
        }
        showLoading(true)

        val url = "$BASE_URL/v1/drugs/index.php?action=show&id=$drugId"
        val req = StringRequest(
            Request.Method.GET, url,
            { resp ->
                try {
                    val json = JSONObject(resp)
                    if (!json.optBoolean("ok")) {
                        toast(json.optString("error", "Not found"))
                        showLoading(false)
                        return@StringRequest
                    }
                    val o = json.getJSONObject("data")

                    tvBrand.setOrDash(o.optString("brand_name"))
                    tvGeneric.setOrDash(o.optString("substance_name"))

                    tvStrength.setOrDash(o.optString("dosage_strength"))
                    tvForm.setOrDash(o.optString("dosage_form_name"))
                    tvCategory.setOrDash(o.optString("pharmacologic_category_name"))
                    tvReg.setOrDash(o.optString("registration_number"))
                    tvClassification.setOrDash(o.optString("classification"))

                    tvManufacturer.setOrDash(o.optString("manufacturer_name"))
                    tvImporter.setOrDash(o.optString("importer_name"))
                    tvDistributor.setOrDash(o.optString("distributor_name"))
                    tvTrader.setOrDash(o.optString("trader_name"))
                    tvCountry.setOrDash(o.optString("country_of_origin"))
                    tvApplicationType.setOrDash(o.optString("application_type"))
                    tvIssuedAt.setOrDash(o.optString("issued_at"))
                    tvExpiresAt.setOrDash(o.optString("expires_at"))

                    // decode HTML entities for rich packaging text
                    tvPackaging.setHtmlOrDash(o.optString("packaging"))
                } catch (e: Exception) {
                    toast("Invalid response: ${e.message}")
                } finally {
                    showLoading(false)
                }
            },
            { err ->
                showLoading(false)
                toast("Network error: ${err.message ?: "please try again"}")
            }
        ).apply {
            retryPolicy = DefaultRetryPolicy(15000, 1, 1.0f)
            setShouldCache(false)
        }

        // Use shared singleton from your app (defined in another file)
        VolleySingleton.getInstance(requireContext()).addToRequestQueue(req)
    }

    private fun showLoading(show: Boolean) {
        progress.visibility = if (show) View.VISIBLE else View.GONE
        content.visibility = if (show) View.GONE else View.VISIBLE
    }

    private fun toast(msg: String) =
        Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
}

/* ---------- small TextView helpers ---------- */

private fun TextView.setOrDash(s: String?) {
    text = if (s.isNullOrBlank()) "—" else s
}

private fun TextView.setHtmlOrDash(s: String?) {
    text = if (s.isNullOrBlank()) {
        "—"
    } else {
        HtmlCompat.fromHtml(s, HtmlCompat.FROM_HTML_MODE_LEGACY).trim()
    }
}
