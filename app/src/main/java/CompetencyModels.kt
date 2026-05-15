package com.example.nursync

import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView


class CompetencyExplanationsAdapter(
    private val items: MutableList<CompetencyExplanationItem>
) : RecyclerView.Adapter<CompetencyExplanationsAdapter.VH>() {

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        val etTitle: EditText = view.findViewById(R.id.tvExplanationTitle)
        val etContent: EditText = view.findViewById(R.id.tvExplanationContent)
        val btnRemove: ImageButton = view.findViewById(R.id.btnRemoveExplanation)

        private var titleWatcher: TextWatcher? = null
        private var contentWatcher: TextWatcher? = null

        fun bind(position: Int) {
            val item = items[position]

            // Remove previous watchers
            titleWatcher?.let { etTitle.removeTextChangedListener(it) }
            contentWatcher?.let { etContent.removeTextChangedListener(it) }

            etTitle.setText(item.title)
            etContent.setText(item.content)

            // Add new watchers
            titleWatcher = object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) { item.title = s.toString() }
            }
            etTitle.addTextChangedListener(titleWatcher)

            contentWatcher = object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) { item.content = s.toString() }
            }
            etContent.addTextChangedListener(contentWatcher)

            btnRemove.setOnClickListener {
                val pos = adapterPosition
                if (pos != RecyclerView.NO_POSITION) {
                    items.removeAt(pos)
                    notifyItemRemoved(pos)
                    notifyItemRangeChanged(pos, items.size)
                }
            }
        }
    }


    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_competency_explanation, parent, false)
        return VH(view)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(position)
    }

    override fun getItemCount(): Int = items.size
}
