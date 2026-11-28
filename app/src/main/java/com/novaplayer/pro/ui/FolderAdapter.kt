package com.novaplayer.pro.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.novaplayer.pro.R
import com.novaplayer.pro.model.LayoutStyle
import com.novaplayer.pro.model.VideoFolder

class FolderAdapter(
    private val onFolderClick: (VideoFolder) -> Unit
) : RecyclerView.Adapter<FolderAdapter.FolderViewHolder>() {

    private var folders: List<VideoFolder> = emptyList()
    var layoutStyle: LayoutStyle = LayoutStyle.GRID

    fun submitList(list: List<VideoFolder>) {
        folders = list
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int =
        if (layoutStyle == LayoutStyle.GRID) 0 else 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): FolderViewHolder {
        val layoutRes = if (viewType == 0) R.layout.item_folder_grid else R.layout.item_folder
        val view = LayoutInflater.from(parent.context).inflate(layoutRes, parent, false)
        return FolderViewHolder(view)
    }

    override fun onBindViewHolder(holder: FolderViewHolder, position: Int) {
        holder.bind(folders[position])
    }

    override fun getItemCount(): Int = folders.size

    inner class FolderViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvName: TextView = itemView.findViewById(R.id.tvFolderName)
        private val tvMeta: TextView = itemView.findViewById(R.id.tvFolderMeta)
        private val tvBadge: TextView? = itemView.findViewById(R.id.tvNewBadge)

        fun bind(folder: VideoFolder) {
            tvName.text = folder.name
            tvMeta.text = itemView.context.getString(R.string.videos_count, folder.videoCount)
            if (tvBadge != null) {
                if (folder.newCount > 0) {
                    tvBadge.visibility = View.VISIBLE
                    tvBadge.text = folder.newCount.toString()
                } else {
                    tvBadge.visibility = View.GONE
                }
            }
            itemView.setOnClickListener { onFolderClick(folder) }
        }
    }
}
