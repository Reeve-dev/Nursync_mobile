package com.example.nursync

import android.text.method.LinkMovementMethod
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.text.HtmlCompat
import androidx.recyclerview.widget.RecyclerView

class AnnouncementAdapter(
    private val items: List<Announcement>
) : RecyclerView.Adapter<AnnouncementAdapter.VH>() {

    inner class VH(v: View) : RecyclerView.ViewHolder(v) {
        val tvTitle: TextView  = v.findViewById(R.id.tvTitle)
        val tvBody: TextView   = v.findViewById(R.id.tvBody)
        val tvMeta: TextView   = v.findViewById(R.id.tvMeta)
        val tvCourse: TextView = v.findViewById(R.id.tvCourse)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.row_announcement, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(h: VH, pos: Int) {
        val ann = items[pos]

        h.tvTitle.text = ann.title.ifBlank { "(Untitled)" }

        // Render HTML safely (backwards compatible)
        val bodyText = if (ann.body.isNotBlank())
            HtmlCompat.fromHtml(ann.body, HtmlCompat.FROM_HTML_MODE_LEGACY)
        else
            "(No content)"
        h.tvBody.text = bodyText
        h.tvBody.movementMethod = LinkMovementMethod.getInstance() // enable links

        h.tvMeta.text = ann.createdAt.ifBlank { "—" }

        // Optional course line (only when available)
        if (ann.courseCode.isNotBlank() || ann.section.isNotBlank()) {
            h.tvCourse.visibility = View.VISIBLE
            h.tvCourse.text = listOfNotNull(
                ann.courseCode.takeIf { it.isNotBlank() },
                ann.section.takeIf { it.isNotBlank() }
            ).joinToString(" • ")
        } else {
            h.tvCourse.visibility = View.GONE
        }
    }

    override fun getItemCount(): Int = items.size
}
