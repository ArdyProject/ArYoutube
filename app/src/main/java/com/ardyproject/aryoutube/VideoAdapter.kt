package com.ardyproject.aryoutube

import android.graphics.BitmapFactory
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.ardyproject.aryoutube.databinding.ItemVideoBinding
import java.net.URL
import java.util.concurrent.Executors

class VideoAdapter(
    private val onClick: (PipedClient.VideoItem) -> Unit
) : RecyclerView.Adapter<VideoAdapter.VH>() {

    private val items = mutableListOf<PipedClient.VideoItem>()
    private val executor = Executors.newFixedThreadPool(4)

    fun submit(list: List<PipedClient.VideoItem>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemVideoBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class VH(private val b: ItemVideoBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: PipedClient.VideoItem) {
            b.tvTitle.text = item.title
            val views = PipedClient.formatViews(item.views)
            val date = item.uploadedDate
            b.tvMeta.text = listOf(item.uploader, views, date).filter { it.isNotBlank() }.joinToString(" • ")
            b.tvDuration.text = PipedClient.formatDuration(item.duration)
            b.tvDuration.visibility =
                if (item.duration > 0) android.view.View.VISIBLE else android.view.View.GONE

            b.ivThumb.setImageDrawable(null)
            b.ivThumb.tag = item.videoId
            val thumbUrl = item.thumbnailUrl
            if (thumbUrl.isNotBlank()) {
                executor.execute {
                    try {
                        val bmp = URL(thumbUrl).openStream().use { BitmapFactory.decodeStream(it) }
                        b.ivThumb.post {
                            if (b.ivThumb.tag == item.videoId && bmp != null) {
                                b.ivThumb.setImageBitmap(bmp)
                            }
                        }
                    } catch (_: Exception) {
                    }
                }
            }

            b.root.setOnClickListener { onClick(item) }
        }
    }
}
