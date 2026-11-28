package com.novaplayer.pro.ui

import android.graphics.Bitmap
import android.util.LruCache
import android.util.Size
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.novaplayer.pro.R
import com.novaplayer.pro.data.PlaybackPreferences
import com.novaplayer.pro.model.LayoutStyle
import com.novaplayer.pro.model.VideoItem
import com.novaplayer.pro.util.FormatUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class VideoAdapter(
    private val scope: CoroutineScope,
    private val prefs: PlaybackPreferences,
    private val onVideoClick: (VideoItem, List<VideoItem>) -> Unit,
    private val onVideoMenuClick: (VideoItem, View) -> Unit
) : RecyclerView.Adapter<VideoAdapter.VideoViewHolder>() {

    private var videos: List<VideoItem> = emptyList()
    var layoutStyle: LayoutStyle = LayoutStyle.GRID
    private val thumbCache = LruCache<Long, Bitmap>(80)

    fun submitList(list: List<VideoItem>) {
        videos = list
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int =
        if (layoutStyle == LayoutStyle.GRID) 0 else 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VideoViewHolder {
        val layoutRes = if (viewType == 0) R.layout.item_video_grid else R.layout.item_video
        val view = LayoutInflater.from(parent.context).inflate(layoutRes, parent, false)
        return VideoViewHolder(view)
    }

    override fun onBindViewHolder(holder: VideoViewHolder, position: Int) {
        holder.bind(videos[position])
    }

    override fun getItemCount(): Int = videos.size

    inner class VideoViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val ivThumb: ImageView = itemView.findViewById(R.id.ivThumbnail)
        private val tvTitle: TextView = itemView.findViewById(R.id.tvVideoTitle)
        private val tvDuration: TextView = itemView.findViewById(R.id.tvDuration)
        private val tvMeta: TextView? = itemView.findViewById(R.id.tvVideoMeta)
        private val progressResume: ProgressBar = itemView.findViewById(R.id.progressResume)
        private val btnMore: ImageButton? = itemView.findViewById(R.id.btnVideoMore)

        fun bind(video: VideoItem) {
            tvTitle.text = video.title
            tvDuration.text = FormatUtils.formatDuration(video.durationMs)
            val sizeStr = FormatUtils.formatFileSize(video.sizeBytes)
            val resStr = video.resolutionLabel
            tvMeta?.text = if (resStr.isNotEmpty()) "$resStr • $sizeStr" else sizeStr

            val savedPos = prefs.getPosition(video.uri.toString())
            if (savedPos > 0L && video.durationMs > 0L) {
                progressResume.visibility = View.VISIBLE
                progressResume.progress = ((savedPos * 100) / video.durationMs).toInt()
            } else {
                progressResume.visibility = View.GONE
            }

            ivThumb.tag = video.id
            val cached = thumbCache.get(video.id)
            if (cached != null) {
                ivThumb.setImageBitmap(cached)
            } else {
                ivThumb.setImageResource(R.drawable.ic_video_placeholder)
                scope.launch(Dispatchers.IO) {
                    val bmp = try {
                        itemView.context.contentResolver.loadThumbnail(video.uri, Size(360, 200), null)
                    } catch (_: Exception) {
                        null
                    }
                    if (bmp != null) {
                        thumbCache.put(video.id, bmp)
                        withContext(Dispatchers.Main) {
                            if (ivThumb.tag == video.id) {
                                ivThumb.setImageBitmap(bmp)
                            }
                        }
                    }
                }
            }

            itemView.setOnClickListener { onVideoClick(video, videos) }
            btnMore?.setOnClickListener { onVideoMenuClick(video, it) }
        }
    }
}
