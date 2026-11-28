package com.novaplayer.pro.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.EditText
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SearchView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import com.novaplayer.pro.R
import com.novaplayer.pro.data.MediaRepository
import com.novaplayer.pro.data.PlaybackPreferences
import com.novaplayer.pro.databinding.ActivityMainBinding
import com.novaplayer.pro.model.LayoutStyle
import com.novaplayer.pro.model.SortField
import com.novaplayer.pro.model.VideoFolder
import com.novaplayer.pro.model.VideoItem
import com.novaplayer.pro.model.ViewMode
import com.novaplayer.pro.util.FormatUtils
import com.novaplayer.pro.util.ThemeHelper
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var repository: MediaRepository
    private lateinit var prefs: PlaybackPreferences
    private lateinit var folderAdapter: FolderAdapter
    private lateinit var videoAdapter: VideoAdapter

    private var allVideos: List<VideoItem> = emptyList()
    private var folders: List<VideoFolder> = emptyList()
    private var selectedFolder: VideoFolder? = null
    private var activeCustomTitle: String? = null
    private var customVideos: List<VideoItem>? = null
    private var currentQuery: String = ""

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) refreshMedia()
        else {
            binding.tvEmptyState.visibility = View.VISIBLE
            binding.tvEmptyState.setText(R.string.permission_denied_message)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.applyTheme(this)
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        repository = MediaRepository(this)
        prefs = PlaybackPreferences(this)

        folderAdapter = FolderAdapter { folder -> openFolder(folder) }
        videoAdapter = VideoAdapter(
            scope = lifecycleScope,
            prefs = prefs,
            onVideoClick = { video, queue -> launchPlayer(video, queue) },
            onVideoMenuClick = { video, anchor -> showVideoOverflowMenu(video, anchor) }
        )

        setupQuickChips()
        binding.swipeRefresh.setOnRefreshListener { refreshMedia() }

        binding.fabResume.setOnClickListener {
            val lastUri = prefs.getLastVideoUri()
            val lastTitle = prefs.getLastVideoTitle() ?: getString(R.string.app_name)
            if (!lastUri.isNullOrBlank()) {
                val intent = Intent(this, PlayerActivity::class.java).apply {
                    data = Uri.parse(lastUri)
                    putExtra(PlayerActivity.EXTRA_TITLE, lastTitle)
                }
                startActivity(intent)
            } else {
                Toast.makeText(this, R.string.no_recent_video, Toast.LENGTH_SHORT).show()
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (selectedFolder != null || customVideos != null) {
                    showRootView()
                } else {
                    finish()
                }
            }
        })

        checkPermissionAndLoad()
    }

    override fun onResume() {
        super.onResume()
        binding.fabResume.backgroundTintList = ColorStateList.valueOf(prefs.accentColor)
        binding.fabResume.visibility =
            if (!prefs.getLastVideoUri().isNullOrBlank()) View.VISIBLE else View.GONE
        if (allVideos.isNotEmpty()) {
            videoAdapter.notifyDataSetChanged()
        }
    }

    private fun setupQuickChips() {
        binding.chipPrivacy.setOnClickListener { openPrivateFolder() }
        binding.chipPlaylists.setOnClickListener { showPlaylistsDialog() }
        binding.chipMediaManager.setOnClickListener {
            startActivity(Intent(this, MediaManagerActivity::class.java))
        }
        binding.chipStream.setOnClickListener { showNetworkStreamDialog() }
        binding.chipThemes.setOnClickListener {
            startActivity(Intent(this, ThemeActivity::class.java))
        }
    }

    private fun checkPermissionAndLoad() {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        if (ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED) {
            refreshMedia()
        } else {
            permissionLauncher.launch(perm)
        }
    }

    private fun refreshMedia() {
        binding.swipeRefresh.isRefreshing = true
        lifecycleScope.launch {
            allVideos = repository.loadVideos(
                sortField = prefs.sortField,
                descending = prefs.sortDescending,
                excludePrivate = prefs.getPrivateUris()
            )
            folders = repository.groupByFolder(allVideos, prefs.getPlayedUris())
            binding.swipeRefresh.isRefreshing = false
            renderCurrentScreen()
        }
    }

    private fun showRootView() {
        selectedFolder = null
        customVideos = null
        activeCustomTitle = null
        renderCurrentScreen()
    }

    private fun openFolder(folder: VideoFolder) {
        selectedFolder = folder
        customVideos = null
        activeCustomTitle = null
        renderCurrentScreen()
    }

    private fun renderCurrentScreen() {
        val isGrid = prefs.layoutStyle == LayoutStyle.GRID
        folderAdapter.layoutStyle = prefs.layoutStyle
        videoAdapter.layoutStyle = prefs.layoutStyle

        val query = currentQuery.trim().lowercase()

        when {
            customVideos != null -> {
                binding.quickChipsScroll.visibility = View.GONE
                supportActionBar?.title = activeCustomTitle ?: getString(R.string.app_name)
                supportActionBar?.setDisplayHomeAsUpEnabled(true)
                binding.recyclerView.layoutManager =
                    if (isGrid) GridLayoutManager(this, 2) else LinearLayoutManager(this)
                binding.recyclerView.adapter = videoAdapter
                val filtered = customVideos!!.filter { query.isEmpty() || it.title.lowercase().contains(query) }
                videoAdapter.submitList(filtered)
                binding.tvEmptyState.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
            }
            selectedFolder != null -> {
                binding.quickChipsScroll.visibility = View.GONE
                supportActionBar?.title = selectedFolder!!.name
                supportActionBar?.setDisplayHomeAsUpEnabled(true)
                binding.recyclerView.layoutManager =
                    if (isGrid) GridLayoutManager(this, 2) else LinearLayoutManager(this)
                binding.recyclerView.adapter = videoAdapter
                val filtered = selectedFolder!!.videos.filter { query.isEmpty() || it.title.lowercase().contains(query) }
                videoAdapter.submitList(filtered)
                binding.tvEmptyState.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
            }
            prefs.viewMode == ViewMode.FILES -> {
                binding.quickChipsScroll.visibility = View.VISIBLE
                supportActionBar?.title = getString(R.string.all_videos)
                supportActionBar?.setDisplayHomeAsUpEnabled(false)
                binding.recyclerView.layoutManager =
                    if (isGrid) GridLayoutManager(this, 2) else LinearLayoutManager(this)
                binding.recyclerView.adapter = videoAdapter
                val filtered = allVideos.filter { query.isEmpty() || it.title.lowercase().contains(query) }
                videoAdapter.submitList(filtered)
                binding.tvEmptyState.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
            }
            else -> {
                binding.quickChipsScroll.visibility = View.VISIBLE
                supportActionBar?.title = getString(R.string.folders)
                supportActionBar?.setDisplayHomeAsUpEnabled(false)
                binding.recyclerView.layoutManager =
                    if (isGrid) GridLayoutManager(this, 3) else LinearLayoutManager(this)
                binding.recyclerView.adapter = folderAdapter
                val filtered = folders.filter {
                    query.isEmpty() || it.name.lowercase().contains(query) ||
                        it.videos.any { v -> v.title.lowercase().contains(query) }
                }
                folderAdapter.submitList(filtered)
                binding.tvEmptyState.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
            }
        }
    }

    private fun launchPlayer(video: VideoItem, queue: List<VideoItem>) {
        val uris = ArrayList(queue.map { it.uri.toString() })
        val titles = ArrayList(queue.map { it.title })
        val idx = queue.indexOfFirst { it.id == video.id }.coerceAtLeast(0)
        val intent = Intent(this, PlayerActivity::class.java).apply {
            data = video.uri
            putExtra(PlayerActivity.EXTRA_TITLE, video.title)
            putExtra(PlayerActivity.EXTRA_PATH, video.path)
            putExtra(PlayerActivity.EXTRA_SIZE, video.sizeBytes)
            putExtra(PlayerActivity.EXTRA_RESOLUTION, "${video.width} x ${video.height}")
            putStringArrayListExtra(PlayerActivity.EXTRA_QUEUE_URIS, uris)
            putStringArrayListExtra(PlayerActivity.EXTRA_QUEUE_TITLES, titles)
            putExtra(PlayerActivity.EXTRA_QUEUE_INDEX, idx)
        }
        startActivity(intent)
    }

    private fun showVideoOverflowMenu(video: VideoItem, anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add(0, 1, 0, R.string.video_info)
            menu.add(0, 2, 1, R.string.add_to_playlist)
            menu.add(0, 3, 2, R.string.move_to_private)
            menu.add(0, 4, 3, R.string.share)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    1 -> showVideoInfoDialog(video)
                    2 -> showAddToPlaylistDialog(video)
                    3 -> {
                        val added = prefs.togglePrivateUri(video.uri.toString())
                        Toast.makeText(
                            this@MainActivity,
                            if (added) R.string.added_to_private else R.string.removed_from_private,
                            Toast.LENGTH_SHORT
                        ).show()
                        refreshMedia()
                    }
                    4 -> {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "video/*"
                            putExtra(Intent.EXTRA_STREAM, video.uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(Intent.createChooser(shareIntent, getString(R.string.share)))
                    }
                }
                true
            }
            show()
        }
    }

    private fun showVideoInfoDialog(video: VideoItem) {
        val info = listOf(
            "File: ${video.title}",
            "Location: ${video.path.ifBlank { video.folderName }}",
            "Size: ${FormatUtils.formatFileSize(video.sizeBytes)}",
            "Resolution: ${video.width} x ${video.height}",
            "Length: ${FormatUtils.formatDuration(video.durationMs)}",
            "Format: ${video.mimeType}"
        ).joinToString("\n")
        AlertDialog.Builder(this)
            .setTitle(R.string.video_info)
            .setMessage(info)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun openPrivateFolder() {
        val savedPin = prefs.privatePin
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = if (savedPin.isEmpty()) "Set 4-digit PIN" else "Enter PIN"
            setPadding(48, 32, 48, 32)
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.private_folder)
            .setView(input)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val entered = input.text.toString().trim()
                if (savedPin.isEmpty()) {
                    if (entered.length >= 4) {
                        prefs.privatePin = entered
                        loadPrivateVideos()
                    } else {
                        Toast.makeText(this, "PIN must be at least 4 digits", Toast.LENGTH_SHORT).show()
                    }
                } else if (entered == savedPin) {
                    loadPrivateVideos()
                } else {
                    Toast.makeText(this, "Incorrect PIN", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun loadPrivateVideos() {
        lifecycleScope.launch {
            val all = repository.loadVideos(prefs.sortField, prefs.sortDescending, emptySet())
            val priv = prefs.getPrivateUris()
            customVideos = all.filter { priv.contains(it.uri.toString()) }
            activeCustomTitle = getString(R.string.private_folder)
            renderCurrentScreen()
        }
    }

    private fun showPlaylistsDialog() {
        val names = prefs.getPlaylistNames().sorted().toMutableList()
        val items = (listOf("+ ${getString(R.string.create_playlist)}") + names).toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(R.string.video_playlists)
            .setItems(items) { _, which ->
                if (which == 0) {
                    val input = EditText(this).apply {
                        hint = getString(R.string.playlist_name)
                        setPadding(48, 32, 48, 32)
                    }
                    AlertDialog.Builder(this)
                        .setTitle(R.string.create_playlist)
                        .setView(input)
                        .setPositiveButton(android.R.string.ok) { _, _ ->
                            val n = input.text.toString().trim()
                            if (n.isNotEmpty()) prefs.createPlaylist(n)
                        }
                        .setNegativeButton(android.R.string.cancel, null)
                        .show()
                } else {
                    val plName = names[which - 1]
                    val uris = prefs.getPlaylistUris(plName)
                    customVideos = allVideos.filter { uris.contains(it.uri.toString()) }
                    activeCustomTitle = plName
                    renderCurrentScreen()
                }
            }
            .show()
    }

    private fun showAddToPlaylistDialog(video: VideoItem) {
        val names = prefs.getPlaylistNames().sorted()
        if (names.isEmpty()) {
            prefs.addToPlaylist("Favorites", video.uri.toString())
            Toast.makeText(this, "Added to Favorites", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.add_to_playlist)
            .setItems(names.toTypedArray()) { _, which ->
                prefs.addToPlaylist(names[which], video.uri.toString())
                Toast.makeText(this, "Added to ${names[which]}", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun showViewSortDialog() {
        val options = arrayOf(
            "Layout: Grid (MX Style)",
            "Layout: List",
            "View Mode: Folders",
            "View Mode: All Files",
            "Sort: Date (Newest)",
            "Sort: Title (A-Z)",
            "Sort: Length (Longest)",
            "Sort: Size (Largest)",
            "Sort: Resolution (Highest)",
            "Order: Toggle Oldest / Newest"
        )
        AlertDialog.Builder(this)
            .setTitle(R.string.view_and_sort)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> prefs.layoutStyle = LayoutStyle.GRID
                    1 -> prefs.layoutStyle = LayoutStyle.LIST
                    2 -> prefs.viewMode = ViewMode.ALL_FOLDERS
                    3 -> prefs.viewMode = ViewMode.FILES
                    4 -> { prefs.sortField = SortField.DATE; prefs.sortDescending = true }
                    5 -> { prefs.sortField = SortField.TITLE; prefs.sortDescending = false }
                    6 -> { prefs.sortField = SortField.LENGTH; prefs.sortDescending = true }
                    7 -> { prefs.sortField = SortField.SIZE; prefs.sortDescending = true }
                    8 -> { prefs.sortField = SortField.RESOLUTION; prefs.sortDescending = true }
                    9 -> prefs.sortDescending = !prefs.sortDescending
                }
                refreshMedia()
            }
            .show()
    }

    private fun showNetworkStreamDialog() {
        val input = EditText(this).apply {
            hint = "https://example.com/stream.m3u8"
            inputType = InputType.TYPE_TEXT_VARIATION_URI
            setPadding(48, 32, 48, 32)
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.network_stream)
            .setView(input)
            .setPositiveButton(R.string.play) { _, _ ->
                val url = input.text.toString().trim()
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    val intent = Intent(this, PlayerActivity::class.java).apply {
                        data = Uri.parse(url)
                        putExtra(PlayerActivity.EXTRA_TITLE, url.substringAfterLast("/").ifBlank { "Network Stream" })
                    }
                    startActivity(intent)
                } else {
                    Toast.makeText(this, R.string.invalid_url, Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        val searchView = menu.findItem(R.id.action_search).actionView as? SearchView
        searchView?.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean = false
            override fun onQueryTextChange(newText: String?): Boolean {
                currentQuery = newText.orEmpty()
                renderCurrentScreen()
                return true
            }
        })
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> { showRootView(); true }
            R.id.action_view_sort -> { showViewSortDialog(); true }
            R.id.action_tools -> {
                startActivity(Intent(this, ToolsActivity::class.java))
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }
}
