package com.novaplayer.pro.ui

import android.content.Intent
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.novaplayer.pro.data.MediaRepository
import com.novaplayer.pro.data.PlaybackPreferences
import com.novaplayer.pro.databinding.ActivityMediaManagerBinding
import com.novaplayer.pro.model.LayoutStyle
import com.novaplayer.pro.model.SortField
import com.novaplayer.pro.model.VideoItem
import com.novaplayer.pro.util.FormatUtils
import com.novaplayer.pro.util.ThemeHelper
import kotlinx.coroutines.launch

class MediaManagerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMediaManagerBinding
    private lateinit var prefs: PlaybackPreferences
    private lateinit var repository: MediaRepository
    private lateinit var adapter: VideoAdapter
    private var allVideos: List<VideoItem> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.applyTheme(this)
        super.onCreate(savedInstanceState)
        binding = ActivityMediaManagerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toolbar.setNavigationOnClickListener { finish() }
        prefs = PlaybackPreferences(this)
        repository = MediaRepository(this)

        adapter = VideoAdapter(
            scope = lifecycleScope,
            prefs = prefs,
            onVideoClick = { video, _ ->
                val intent = Intent(this, PlayerActivity::class.java).apply {
                    data = video.uri
                    putExtra(PlayerActivity.EXTRA_TITLE, video.title)
                }
                startActivity(intent)
            },
            onVideoMenuClick = { _, _ -> }
        ).apply { layoutStyle = LayoutStyle.LIST }

        binding.recyclerManager.layoutManager = LinearLayoutManager(this)
        binding.recyclerManager.adapter = adapter

        updateStorageHeader()

        binding.btnRecentlyPlayed.setOnClickListener {
            val list = allVideos.filter { prefs.isPlayed(it.uri.toString()) }
                .sortedByDescending { prefs.getLastPlayedTime(it.uri.toString()) }
            adapter.submitList(list)
        }
        binding.btnLargeFiles.setOnClickListener {
            adapter.submitList(allVideos.sortedByDescending { it.sizeBytes })
        }
        binding.btnRecentlyAdded.setOnClickListener {
            adapter.submitList(allVideos.sortedByDescending { it.dateAddedSec })
        }
        binding.btnUnplayed.setOnClickListener {
            adapter.submitList(allVideos.filter { !prefs.isPlayed(it.uri.toString()) })
        }

        lifecycleScope.launch {
            allVideos = repository.loadVideos(SortField.DATE, true)
            val totalVideoBytes = allVideos.sumOf { it.sizeBytes }
            binding.tvVideoTotal.text = "Videos: ${FormatUtils.formatFileSize(totalVideoBytes)} (${allVideos.size})"
            adapter.submitList(allVideos.filter { !prefs.isPlayed(it.uri.toString()) })
        }
    }

    private fun updateStorageHeader() {
        val stat = StatFs(Environment.getDataDirectory().path)
        val total = stat.totalBytes
        val avail = stat.availableBytes
        val used = total - avail
        binding.tvStorageUsage.text = "Used ${FormatUtils.formatFileSize(used)} / ${FormatUtils.formatFileSize(total)}"
        binding.progressStorage.progress = if (total > 0) ((used * 100) / total).toInt() else 0
    }
}
