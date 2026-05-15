package com.example.nursync.equipment

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.android.volley.Request
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.StringRequest
import com.android.volley.toolbox.Volley
import com.example.nursync.R
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import org.json.JSONObject
import java.net.URLEncoder

class EquipmentGuidesFragment : Fragment() {

    // ---- endpoints
    private val BASE_URL = "https://nursync.online/api/"
    private val API = "$BASE_URL/v1/equipments/equipment.php"
    private val LIST_URL = "$API?action=list"

    // ---- views

    private lateinit var swipe: SwipeRefreshLayout
    private lateinit var recycler: RecyclerView
    private lateinit var progress: ProgressBar
    private lateinit var tvEmpty: TextView
    private lateinit var etSearch: TextInputEditText
    private lateinit var btnClear: MaterialButton
    private lateinit var spnCategory: MaterialAutoCompleteTextView
    private lateinit var spnWard: MaterialAutoCompleteTextView

    // ---- list
    private val adapter = EquipmentAdapter()
    private var page = 1
    private var size = 20
    private var isLoading = false
    private var canLoadMore = true

    // ---- filters
    private var q = ""
    private var category = ""
    private var ward = ""

    private val debouncer = Debouncer()
    private val reqTag = "equip-req"

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_equipment_guides, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        swipe = view.findViewById(R.id.swipe)
        recycler = view.findViewById(R.id.recycler)
        progress = view.findViewById(R.id.progress)
        tvEmpty = view.findViewById(R.id.tvEmpty)
        etSearch = view.findViewById(R.id.etSearch)
        btnClear = view.findViewById(R.id.btnClear)
        spnCategory = view.findViewById(R.id.spnCategory)
        spnWard = view.findViewById(R.id.spnWard)


        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter

        setupDropdowns()
        setupListeners()
        fetchList(false)
    }

    private fun setupDropdowns() {
        // Use your string-array resources
        val catAdapter = ArrayAdapter.createFromResource(
            requireContext(),
            R.array.equipment_categories,
            android.R.layout.simple_list_item_1
        )
        val wardAdapter = ArrayAdapter.createFromResource(
            requireContext(),
            R.array.ward_list,
            android.R.layout.simple_list_item_1
        )

        spnCategory.setAdapter(catAdapter)
        spnWard.setAdapter(wardAdapter)

        // ✅ Fix: use adapter.getItem(pos) instead of localCats[pos]
        spnCategory.setOnItemClickListener { parent, _, pos, _ ->
            val selected = parent.getItemAtPosition(pos)?.toString()?.trim() ?: ""
            category = if (selected.equals("All categories", ignoreCase = true)) "" else selected
            page = 1
            canLoadMore = true
            fetchList(append = false)
        }

        spnWard.setOnItemClickListener { parent, _, pos, _ ->
            val selected = parent.getItemAtPosition(pos)?.toString()?.trim() ?: ""
            ward = if (selected.equals("All wards", ignoreCase = true)) "" else selected
            page = 1
            canLoadMore = true
            fetchList(append = false)
        }
    }


    private fun setupListeners() {
        swipe.setOnRefreshListener {
            page = 1; canLoadMore = true
            fetchList(false)
        }

        recycler.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                if (dy <= 0 || isLoading || !canLoadMore) return
                val lm = rv.layoutManager as LinearLayoutManager
                val lastVisible = lm.findLastVisibleItemPosition()
                if (lastVisible >= adapter.itemCount - 1) {
                    page++
                    fetchList(true)
                }
            }
        })

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                debouncer.run(350) {
                    q = s?.toString()?.trim() ?: ""
                    page = 1; canLoadMore = true
                    fetchList(false)
                }
            }
        })

        btnClear.setOnClickListener {
            etSearch.setText("")
            spnCategory.setText("", false)
            spnWard.setText("", false)
            q = ""; category = ""; ward = ""
            page = 1; canLoadMore = true
            fetchList(false)
        }
    }

    private fun fetchList(append: Boolean) {
        if (isLoading) return
        isLoading = true
        if (!append && !swipe.isRefreshing) progress.isVisible = true

        val url = buildString {
            append(LIST_URL)
            append("&page=").append(page)
            append("&size=").append(size)
            if (q.isNotEmpty()) append("&q=").append(URLEncoder.encode(q, "UTF-8"))
            if (category.isNotEmpty()) append("&category=").append(URLEncoder.encode(category, "UTF-8"))
            if (ward.isNotEmpty()) append("&ward=").append(URLEncoder.encode(ward, "UTF-8"))
        }

        val req = StringRequest(Request.Method.GET, url, { res ->
            isLoading = false
            progress.isGone = true
            swipe.isRefreshing = false

            val json = JSONObject(res)
            val data = json.optJSONArray("data")
            val meta = json.optJSONObject("meta")
            val totalPages = meta?.optInt("pages") ?: 1
            canLoadMore = page < totalPages

            val list = ArrayList<Equipment>()
            if (data != null) {
                for (i in 0 until data.length()) {
                    val o = data.getJSONObject(i)
                    list.add(
                        Equipment(
                            id = o.optInt("id"),
                            itemName = o.optString("item_name"),
                            category = o.optString("category"),
                            wardScope = o.optString("ward_scope"),
                            variants = o.optString("variants_or_examples"),
                            typicalUse = o.optString("typical_uses"),
                            tags = o.optString("related_procedures_or_tasks"),
                            notes = o.optString("notes")
                        )
                    )
                }
            }

            if (append) {
                val merged = adapter.currentList.toMutableList().apply { addAll(list) }
                adapter.submitList(merged)
            } else {
                adapter.submitList(list)
            }

            tvEmpty.isVisible = adapter.itemCount == 0
            if (adapter.itemCount == 0) tvEmpty.text = "No equipment found"

        }, { err ->
            isLoading = false
            progress.isGone = true
            swipe.isRefreshing = false
            if (!append) adapter.submitList(emptyList())
            tvEmpty.isVisible = true
            tvEmpty.text = "Failed to load data.\n${err.localizedMessage ?: "Network error"}"
        }).apply { tag = reqTag }

        LocalVolley.get(requireContext()).add(req)
    }

    override fun onDestroyView() {
        LocalVolley.get(requireContext()).cancelAll(reqTag)
        recycler.adapter = null
        debouncer.clear()
        super.onDestroyView()
    }

    // ==== Equipment model ====
    data class Equipment(
        val id: Int,
        val itemName: String,
        val category: String?,
        val wardScope: String?,
        val variants: String?,
        val typicalUse: String?,
        val tags: String?,
        val notes: String?
    )

    // ==== Adapter ====
    private class EquipmentAdapter :
        ListAdapter<Equipment, EquipmentAdapter.VH>(DIFF) {

        companion object {
            private val DIFF = object : DiffUtil.ItemCallback<Equipment>() {
                override fun areItemsTheSame(old: Equipment, new: Equipment) = old.id == new.id
                override fun areContentsTheSame(old: Equipment, new: Equipment) = old == new
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_equipment_guide, parent, false)
            return VH(v)
        }

        override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(getItem(position))

        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            private val tvTitle: TextView = v.findViewById(R.id.tvTitle)
            private val tvMeta: TextView = v.findViewById(R.id.tvMeta)
            private val tvVariants: TextView = v.findViewById(R.id.tvVariants)
            private val tvUse: TextView = v.findViewById(R.id.tvUse)
            private val chips: com.google.android.material.chip.ChipGroup =
                v.findViewById(R.id.chips)
            private val tvNotes: TextView = v.findViewById(R.id.tvNotes)

            fun bind(it: Equipment) {
                tvTitle.text = it.itemName
                val cat = it.category?.takeIf { s -> s.isNotBlank() } ?: "—"
                val ward = it.wardScope?.takeIf { s -> s.isNotBlank() } ?: "—"
                tvMeta.text = "$cat • $ward"

                tvVariants.isVisible = !it.variants.isNullOrBlank()
                tvVariants.text = if (!it.variants.isNullOrBlank()) "Variants: ${it.variants}" else ""

                tvUse.isVisible = !it.typicalUse.isNullOrBlank()
                tvUse.text = it.typicalUse

                chips.removeAllViews()
                val tags = (it.tags ?: "").split(',', ';').map { s -> s.trim() }.filter { s -> s.isNotEmpty() }.take(3)
                for (t in tags) {
                    val chip = com.google.android.material.chip.Chip(chips.context).apply {
                        text = t
                        isCheckable = false
                        isClickable = false
                        isFocusable = false
                    }
                    chips.addView(chip)
                }

                tvNotes.isVisible = !it.notes.isNullOrBlank()
                tvNotes.text = it.notes
            }
        }
    }

    // ==== Debouncer ====
    private class Debouncer {
        private val handler = android.os.Handler(android.os.Looper.getMainLooper())
        private var runnable: Runnable? = null

        fun run(delay: Long, block: () -> Unit) {
            runnable?.let { handler.removeCallbacks(it) }
            runnable = Runnable { block() }
            handler.postDelayed(runnable!!, delay)
        }

        fun clear() {
            runnable?.let { handler.removeCallbacks(it) }
            runnable = null
        }
    }

    // ==== Volley Singleton ====
    private object LocalVolley {
        @Volatile private var queue: com.android.volley.RequestQueue? = null

        fun get(ctx: android.content.Context): com.android.volley.RequestQueue {
            return queue ?: synchronized(this) {
                queue ?: Volley.newRequestQueue(ctx.applicationContext).also { queue = it }
            }
        }

        fun add(req: com.android.volley.Request<*>) {
            queue?.add(req) ?: req
        }

        fun cancelAll(tag: String) {
            queue?.cancelAll(tag)
        }
    }
}
