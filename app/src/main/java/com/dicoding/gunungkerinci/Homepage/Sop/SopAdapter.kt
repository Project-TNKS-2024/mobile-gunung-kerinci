
package com.dicoding.gunungkerinci.Homepage.Sop

import android.app.Activity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.dicoding.gunungkerinci.R

class SopAdapter(
    private val items: List<SopItem>,
    private val listener: SOPListener
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_TITLE = 1
        private const val TYPE_SUBTITLE = 2
        private const val TYPE_TEXT = 3
    }

    interface SOPListener {
        fun onDownloadClicked()
    }

    override fun getItemViewType(position: Int): Int {
        return when (items[position]) {
            is SopItem.Header -> TYPE_HEADER
            is SopItem.Title -> TYPE_TITLE
            is SopItem.Subtitle -> TYPE_SUBTITLE
            is SopItem.Text -> TYPE_TEXT
        }
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): RecyclerView.ViewHolder {
        val view = LayoutInflater.from(parent.context)

        return when (viewType) {
            TYPE_HEADER -> HeaderViewHolder(
                view.inflate(R.layout.item_sop_header, parent, false)
            )
            TYPE_TITLE -> TitleViewHolder(
                view.inflate(R.layout.item_sop_title, parent, false)
            )
            TYPE_SUBTITLE -> SubtitleViewHolder(
                view.inflate(R.layout.item_sop_subtitle, parent, false)
            )
            TYPE_TEXT -> TextViewHolder(
                view.inflate(R.layout.item_sop_text, parent, false)
            )
            else -> throw IllegalArgumentException("Invalid view type")
        }
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(
        holder: RecyclerView.ViewHolder,
        position: Int
    ) {
        when (val item = items[position]) {
            is SopItem.Header ->
                (holder as HeaderViewHolder).bind(listener)

            is SopItem.Title ->
                (holder as TitleViewHolder).bind(item)

            is SopItem.Subtitle ->
                (holder as SubtitleViewHolder).bind(item)

            is SopItem.Text ->
                (holder as TextViewHolder).bind(item)
        }
    }

    class HeaderViewHolder(itemView: View) :
        RecyclerView.ViewHolder(itemView) {

        fun bind(listener: SOPListener) {
            val backBtn =
                itemView.findViewById<ImageButton>(R.id.buttonBack)

            val imageDownload =
                itemView.findViewById<ImageView>(R.id.image)

            val textPDF =
                itemView.findViewById<TextView>(R.id.textPDF)

            val cardDownload =
                itemView.findViewById<View>(R.id.cardUnduh)

            val openPopup = View.OnClickListener {
                listener.onDownloadClicked()
            }

            imageDownload.setOnClickListener(openPopup)
            textPDF.setOnClickListener(openPopup)
            cardDownload.setOnClickListener(openPopup)

            backBtn.setOnClickListener {
                (itemView.context as? Activity)?.finish()
            }
        }
    }

    class TitleViewHolder(itemView: View) :
        RecyclerView.ViewHolder(itemView) {

        fun bind(item: SopItem.Title) {
            itemView.findViewById<TextView>(R.id.tvTitle).text =
                item.text
        }
    }

    class SubtitleViewHolder(itemView: View) :
        RecyclerView.ViewHolder(itemView) {

        fun bind(item: SopItem.Subtitle) {
            itemView.findViewById<TextView>(R.id.tvSubtitle).text =
                item.text
        }
    }

    class TextViewHolder(itemView: View) :
        RecyclerView.ViewHolder(itemView) {

        fun bind(item: SopItem.Text) {
            itemView.findViewById<TextView>(R.id.tvText).text =
                item.text
        }
    }
}
