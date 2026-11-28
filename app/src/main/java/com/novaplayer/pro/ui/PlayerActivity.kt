package com.novaplayer.pro.ui

import android.annotation.SuppressLint
import android.app.PictureInPictureParams
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Rational
import android.util.TypedValue
import android.view.PixelCopy
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import com.novaplayer.pro.R
import com.novaplayer.pro.data.PlaybackPreferences
import com.novaplayer.pro.databinding.ActivityPlayerBinding
import com.novaplayer.pro.model.DecoderMode
import com.novaplayer.pro.util.FormatUtils

@OptIn(UnstableApi::class)
class PlayerActivity : AppCompatActivity(), PlayerGestureHelper.GestureCallback {

    companion object {
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_PATH = "extra_path"
        const val EXTRA_SIZE = "extra_size"
        const val EXTRA_RESOLUTION = "extra_resolution"
        const val EXTRA_QUEUE_URIS = "extra_queue_uris"
        const val EXTRA_QUEUE_TITLES = "extra_queue_titles"
        const val EXTRA_QUEUE_INDEX = "extra_queue_index"
        private const val AUTO_HIDE_DELAY_MS = 4000L
    }

    private lateinit var binding: ActivityPlayerBinding
    private lateinit var prefs: PlaybackPreferences
    private lateinit var audioManager: AudioManager
    private lateinit var gestureHelper: PlayerGestureHelper

    private var player: ExoPlayer? = null
    private var trackSelector: DefaultTrackSelector? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var equalizer: Equalizer? = null

    private var queueUris: List<String> = emptyList()
    private var queueTitles: List<String> = emptyList()
    private var queueIndex: Int = 0

    private var videoUri: Uri? = null
    private var videoTitle: String = ""
    private var videoPath: String = ""
    private var videoSize: Long = 0L
    private var videoRes: String = ""
    private var externalSubtitleUri: Uri? = null

    private var controlsVisible = true
    private var quickStripExpanded = false
    private var isLocked = false
    private var isNightMode = false
    private var isMuted = false
    private var isLooping = false
    private var abPointA = -1L
    private var abPointB = -1L

    private var currentBrightness = 0.5f
    private var currentVolumePercent = 50f
    private var seekStartPos = -1L
    private var isUserDraggingSeekBar = false
    private var resizeModeIndex = 0
    private val resizeModes = intArrayOf(
        AspectRatioFrameLayout.RESIZE_MODE_FIT,
        AspectRatioFrameLayout.RESIZE_MODE_FILL,
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
        AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT
    )
    private val resizeLabels = arrayOf("FIT TO SCREEN", "STRETCH", "CROP", "100%")

    private val handler = Handler(Looper.getMainLooper())
    private val hideControlsRunnable = Runnable { setControlsVisible(false) }
    private val hideHudRunnable = Runnable { binding.gestureHud.visibility = View.GONE }
    private val sleepTimerRunnable = Runnable {
        player?.pause()
        showHud("Sleep Timer: Paused")
    }
    private val progressUpdater = object : Runnable {
        override fun run() {
            updateProgressUi()
            // A-B Repeat loop check
            val exo = player
            if (exo != null && abPointA >= 0L && abPointB > abPointA && exo.currentPosition >= abPointB) {
                exo.seekTo(abPointA)
            }
            handler.postDelayed(this, 400L)
        }
    }

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && prefs.pauseOnHeadsetDisconnect) {
                player?.pause()
            }
        }
    }

    private val subtitlePicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            externalSubtitleUri = uri
            reloadPlayerPreservingState()
            Toast.makeText(this, R.string.subtitle_loaded, Toast.LENGTH_SHORT).show()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPlayerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        prefs = PlaybackPreferences(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        gestureHelper = PlayerGestureHelper(this, this)

        queueUris = intent?.getStringArrayListExtra(EXTRA_QUEUE_URIS) ?: emptyList()
        queueTitles = intent?.getStringArrayListExtra(EXTRA_QUEUE_TITLES) ?: emptyList()
        queueIndex = intent?.getIntExtra(EXTRA_QUEUE_INDEX, 0) ?: 0

        videoUri = intent?.data ?: queueUris.getOrNull(queueIndex)?.let { Uri.parse(it) }
        videoTitle = intent?.getStringExtra(EXTRA_TITLE)
            ?: queueTitles.getOrNull(queueIndex)
            ?: videoUri?.lastPathSegment
            ?: getString(R.string.app_name)
        videoPath = intent?.getStringExtra(EXTRA_PATH) ?: ""
        videoSize = intent?.getLongExtra(EXTRA_SIZE, 0L) ?: 0L
        videoRes = intent?.getStringExtra(EXTRA_RESOLUTION) ?: ""

        if (videoUri == null) {
            finish()
            return
        }

        prefs.saveLastVideoTitle(videoTitle)
        binding.tvTitle.text = videoTitle
        binding.playerView.subtitleView?.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, prefs.subtitleTextSizeSp)

        initAudioAndBrightness()
        setupButtons()

        binding.touchOverlay.setOnTouchListener { v, event ->
            if (isLocked) {
                if (event.action == android.view.MotionEvent.ACTION_UP) {
                    binding.btnUnlock.visibility = View.VISIBLE
                    handler.postDelayed({ binding.btnUnlock.visibility = View.GONE }, 2500L)
                }
                true
            } else {
                gestureHelper.onTouchEvent(event, v.width, v.height)
            }
        }

        enterImmersiveMode()
    }

    private fun initAudioAndBrightness() {
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        currentVolumePercent = (curVol.toFloat() / maxVol) * 100f
        val lp = window.attributes
        currentBrightness = if (lp.screenBrightness >= 0f) lp.screenBrightness else 0.5f
    }

    private fun setupButtons() {
        binding.btnBack.setOnClickListener { finish() }
        binding.btnDecoder.setOnClickListener { showDecoderDialog() }
        binding.btnAudio.setOnClickListener { showTrackDialog(C.TRACK_TYPE_AUDIO) }
        binding.btnSubtitle.setOnClickListener { showSubtitleMenu() }
        binding.btnMore.setOnClickListener { showPlayerMoreMenu() }

        // Quick-Action Strip buttons (MX Pro style)
        binding.btnSpeed.text = "${prefs.playbackSpeed}X"
        binding.btnSpeed.setOnClickListener { showSpeedDialog() }
        binding.btnScreenshot.setOnClickListener { captureScreenshot() }
        binding.btnBgPlay.setOnClickListener {
            prefs.backgroundPlayEnabled = !prefs.backgroundPlayEnabled
            showHud(if (prefs.backgroundPlayEnabled) "Background Play: ON" else "Background Play: OFF")
        }
        binding.btnLoop.setOnClickListener {
            isLooping = !isLooping
            player?.repeatMode = if (isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            showHud(if (isLooping) "Loop: ON" else "Loop: OFF")
        }
        binding.btnExpandStrip.setOnClickListener {
            quickStripExpanded = !quickStripExpanded
            binding.extraQuickTools.visibility = if (quickStripExpanded) View.VISIBLE else View.GONE
            scheduleAutoHide()
        }
        binding.btnNightMode.setOnClickListener {
            isNightMode = !isNightMode
            binding.nightOverlay.visibility = if (isNightMode) View.VISIBLE else View.GONE
            showHud(if (isNightMode) "Night Mode: ON" else "Night Mode: OFF")
        }
        binding.btnMute.setOnClickListener {
            isMuted = !isMuted
            player?.volume = if (isMuted) 0f else 1f
            showHud(if (isMuted) "Muted" else "Unmuted")
        }
        binding.btnEqualizer.setOnClickListener { showEqualizerDialog() }
        binding.btnAbRepeat.setOnClickListener { handleAbRepeatClick() }
        binding.btnSleepTimer.setOnClickListener { showSleepTimerDialog() }
        binding.btnPip.setOnClickListener { enterPipIfSupported() }

        // Bottom Bar controls
        binding.btnLock.setOnClickListener {
            isLocked = true
            setControlsVisible(false)
            binding.btnUnlock.visibility = View.VISIBLE
            handler.postDelayed({ binding.btnUnlock.visibility = View.GONE }, 2500L)
        }
        binding.btnUnlock.setOnClickListener {
            isLocked = false
            binding.btnUnlock.visibility = View.GONE
            setControlsVisible(true)
        }
        binding.btnPrev.setOnClickListener { playQueueOffset(-1) }
        binding.btnNext.setOnClickListener { playQueueOffset(1) }
        binding.btnPlayPause.setOnClickListener {
            player?.let {
                if (it.isPlaying) it.pause() else it.play()
                updatePlayPauseIcon()
                scheduleAutoHide()
            }
        }
        binding.btnRotate.setOnClickListener { toggleOrientation() }
        binding.btnAspect.setOnClickListener {
            resizeModeIndex = (resizeModeIndex + 1) % resizeModes.size
            binding.playerView.resizeMode = resizeModes[resizeModeIndex]
            showHud(resizeLabels[resizeModeIndex])
            scheduleAutoHide()
        }

        binding.seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) binding.tvPosition.text = FormatUtils.formatDuration(progress.toLong())
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {
                isUserDraggingSeekBar = true
                handler.removeCallbacks(hideControlsRunnable)
            }
            override fun onStopTrackingTouch(sb: SeekBar?) {
                isUserDraggingSeekBar = false
                player?.seekTo(sb?.progress?.toLong() ?: 0L)
                scheduleAutoHide()
            }
        })

        binding.btnDecoder.text = prefs.decoderMode.label
    }

    private fun playQueueOffset(offset: Int) {
        if (queueUris.isEmpty()) {
            seekRelative(offset * 10_000L)
            return
        }
        val nextIdx = queueIndex + offset
        if (nextIdx in queueUris.indices) {
            saveCurrentPosition()
            queueIndex = nextIdx
            videoUri = Uri.parse(queueUris[queueIndex])
            videoTitle = queueTitles.getOrNull(queueIndex) ?: videoUri?.lastPathSegment ?: "Video"
            externalSubtitleUri = null
            abPointA = -1L; abPointB = -1L
            binding.tvTitle.text = videoTitle
            prefs.saveLastVideoTitle(videoTitle)
            reloadPlayerPreservingState()
        } else {
            Toast.makeText(this, "End of folder", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showDecoderDialog() {
        val modes = DecoderMode.entries
        val labels = modes.map { "${it.label} decoder" }.toTypedArray()
        val cur = modes.indexOf(prefs.decoderMode).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle(R.string.select_decoder)
            .setSingleChoiceItems(labels, cur) { d, which ->
                prefs.decoderMode = modes[which]
                binding.btnDecoder.text = prefs.decoderMode.label
                reloadPlayerPreservingState()
                showHud("${prefs.decoderMode.label} decoder")
                d.dismiss()
            }
            .show()
    }

    private fun handleAbRepeatClick() {
        val pos = player?.currentPosition ?: return
        when {
            abPointA < 0L -> {
                abPointA = pos
                showHud("A-B: Point A set (${FormatUtils.formatDuration(pos)})")
            }
            abPointB < 0L -> {
                if (pos > abPointA + 1000L) {
                    abPointB = pos
                    showHud("A-B Loop: ${FormatUtils.formatDuration(abPointA)} → ${FormatUtils.formatDuration(abPointB)}")
                } else {
                    Toast.makeText(this, "Point B must be after Point A", Toast.LENGTH_SHORT).show()
                }
            }
            else -> {
                abPointA = -1L; abPointB = -1L
                showHud("A-B Repeat: OFF")
            }
        }
    }

    private fun showSleepTimerDialog() {
        val labels = arrayOf("Off", "15 minutes", "30 minutes", "45 minutes", "60 minutes")
        val mins = intArrayOf(0, 15, 30, 45, 60)
        AlertDialog.Builder(this)
            .setTitle(R.string.sleep_timer)
            .setItems(labels) { _, which ->
                handler.removeCallbacks(sleepTimerRunnable)
                val m = mins[which]
                if (m > 0) {
                    handler.postDelayed(sleepTimerRunnable, m * 60_000L)
                    showHud("Sleep Timer: ${m}m")
                } else {
                    showHud("Sleep Timer: OFF")
                }
            }
            .show()
    }

    private fun showEqualizerDialog() {
        val eq = equalizer
        if (eq == null) {
            Toast.makeText(this, "Equalizer unavailable for current audio", Toast.LENGTH_SHORT).show()
            return
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 24)
        }
        val minLevel = eq.bandLevelRange[0]
        val maxLevel = eq.bandLevelRange[1]
        for (band in 0 until eq.numberOfBands) {
            val b = band.toShort()
            val freqHz = eq.getCenterFreq(b) / 1000
            val label = TextView(this).apply { text = "${freqHz} Hz" }
            val sb = SeekBar(this).apply {
                max = maxLevel - minLevel
                progress = eq.getBandLevel(b) - minLevel
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                        if (fromUser) {
                            eq.enabled = true
                            eq.setBandLevel(b, (p + minLevel).toShort())
                        }
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                })
            }
            container.addView(label)
            container.addView(sb)
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.equalizer)
            .setView(container)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun captureScreenshot() {
        val surfaceView = binding.playerView.videoSurfaceView
        if (surfaceView is android.view.SurfaceView && surfaceView.width > 0 && surfaceView.height > 0) {
            val bmp = Bitmap.createBitmap(surfaceView.width, surfaceView.height, Bitmap.Config.ARGB_8888)
            PixelCopy.request(surfaceView, bmp, { result ->
                if (result == PixelCopy.SUCCESS) {
                    saveBitmapToGallery(bmp)
                } else {
                    Toast.makeText(this, "Screenshot failed", Toast.LENGTH_SHORT).show()
                }
            }, handler)
        } else {
            Toast.makeText(this, "Screenshot unavailable", Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveBitmapToGallery(bmp: Bitmap) {
        try {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "NovaPlayer_${System.currentTimeMillis()}.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/NovaPlayer")
                }
            }
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                contentResolver.openOutputStream(uri)?.use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                showHud("Screenshot Saved")
            }
        } catch (_: Exception) {
            Toast.makeText(this, "Could not save screenshot", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showPlayerMoreMenu() {
        val items = arrayOf(
            getString(R.string.video_info),
            getString(R.string.equalizer),
            getString(R.string.sleep_timer),
            getString(R.string.settings)
        )
        AlertDialog.Builder(this)
            .setTitle(R.string.more)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> {
                        val dur = FormatUtils.formatDuration(player?.duration ?: 0L)
                        val msg = listOf(
                            "File: $videoTitle",
                            "Location: ${videoPath.ifBlank { videoUri.toString() }}",
                            "Size: ${if (videoSize > 0) FormatUtils.formatFileSize(videoSize) else "N/A"}",
                            "Resolution: ${videoRes.ifBlank { "Auto" }}",
                            "Length: $dur",
                            "Decoder: ${prefs.decoderMode.label}"
                        ).joinToString("\n")
                        AlertDialog.Builder(this)
                            .setTitle(R.string.video_info)
                            .setMessage(msg)
                            .setPositiveButton(android.R.string.ok, null)
                            .show()
                    }
                    1 -> showEqualizerDialog()
                    2 -> showSleepTimerDialog()
                    3 -> startActivity(Intent(this, SettingsActivity::class.java))
                }
            }
            .show()
    }

    private fun initializePlayer() {
        val uri = videoUri ?: return
        val selector = DefaultTrackSelector(this)
        trackSelector = selector

        val renderersFactory = DefaultRenderersFactory(this).apply {
            setExtensionRendererMode(
                when (prefs.decoderMode) {
                    DecoderMode.SW -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
                    DecoderMode.HW_PLUS -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
                    DecoderMode.HW -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
                }
            )
            setEnableDecoderFallback(true)
        }

        val exo = ExoPlayer.Builder(this, renderersFactory)
            .setTrackSelector(selector)
            .build()

        val mediaItemBuilder = MediaItem.Builder().setUri(uri)
        externalSubtitleUri?.let { subUri ->
            val mime = when {
                subUri.toString().endsWith(".vtt", true) -> MimeTypes.TEXT_VTT
                subUri.toString().endsWith(".ass", true) || subUri.toString().endsWith(".ssa", true) -> MimeTypes.TEXT_SSA
                else -> MimeTypes.APPLICATION_SUBRIP
            }
            val subConfig = MediaItem.SubtitleConfiguration.Builder(subUri)
                .setMimeType(mime)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            mediaItemBuilder.setSubtitleConfigurations(listOf(subConfig))
        }

        exo.setMediaItem(mediaItemBuilder.build())
        exo.playbackParameters = PlaybackParameters(prefs.playbackSpeed)
        exo.repeatMode = if (isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { updatePlayPauseIcon() }
            override fun onAudioSessionIdChanged(audioSessionId: Int) { setupAudioEffects(audioSessionId) }
        })

        val savedPos = prefs.getPosition(uri.toString())
        if (savedPos > 0L) exo.seekTo(savedPos)
        exo.prepare()
        exo.playWhenReady = true

        binding.playerView.player = exo
        player = exo
        updatePlayPauseIcon()
        handler.post(progressUpdater)
        scheduleAutoHide()
    }

    private fun setupAudioEffects(audioSessionId: Int) {
        try {
            loudnessEnhancer?.release()
            loudnessEnhancer = LoudnessEnhancer(audioSessionId).apply {
                enabled = prefs.volumeBoostEnabled && currentVolumePercent > 100f
                if (enabled) setTargetGain(((currentVolumePercent - 100f) * 15f).toInt())
            }
        } catch (_: Exception) {
            loudnessEnhancer = null
        }
        try {
            equalizer?.release()
            equalizer = Equalizer(0, audioSessionId)
        } catch (_: Exception) {
            equalizer = null
        }
    }

    private fun reloadPlayerPreservingState() {
        saveCurrentPosition()
        releasePlayer()
        initializePlayer()
    }

    private fun saveCurrentPosition() {
        val uri = videoUri ?: return
        val exo = player ?: return
        prefs.savePosition(uri.toString(), exo.currentPosition, exo.duration)
    }

    private fun releasePlayer() {
        handler.removeCallbacks(progressUpdater)
        loudnessEnhancer?.release(); loudnessEnhancer = null
        equalizer?.release(); equalizer = null
        player?.release(); player = null
    }

    override fun onStart() {
        super.onStart()
        registerReceiver(noisyReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        if (player == null) initializePlayer()
    }

    override fun onStop() {
        super.onStop()
        try { unregisterReceiver(noisyReceiver) } catch (_: Exception) {}
        saveCurrentPosition()
        if (!prefs.backgroundPlayEnabled && !isInPictureInPictureMode) {
            releasePlayer()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        releasePlayer()
    }

    private fun updateProgressUi() {
        val exo = player ?: return
        val duration = exo.duration.coerceAtLeast(0L)
        val position = exo.currentPosition.coerceAtLeast(0L)
        binding.tvDuration.text = FormatUtils.formatDuration(duration)
        if (!isUserDraggingSeekBar) {
            binding.tvPosition.text = FormatUtils.formatDuration(position)
            binding.seekBar.max = duration.toInt()
            binding.seekBar.progress = position.toInt()
        }
    }

    private fun updatePlayPauseIcon() {
        binding.btnPlayPause.setImageResource(
            if (player?.isPlaying == true) R.drawable.ic_pause else R.drawable.ic_play
        )
    }

    private fun seekRelative(deltaMs: Long) {
        val exo = player ?: return
        val target = (exo.currentPosition + deltaMs).coerceIn(0L, exo.duration.coerceAtLeast(0L))
        exo.seekTo(target)
        val arrow = if (deltaMs >= 0) ">>" else "<<"
        showHud("$arrow ${kotlin.math.abs(deltaMs / 1000)}s")
        scheduleAutoHide()
    }

    private fun showSpeedDialog() {
        val speeds = floatArrayOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f, 4.0f)
        val labels = speeds.map { "${it}x" }.toTypedArray()
        val cur = speeds.indexOfFirst { it == prefs.playbackSpeed }.coerceAtLeast(3)
        AlertDialog.Builder(this)
            .setTitle(R.string.playback_speed)
            .setSingleChoiceItems(labels, cur) { d, which ->
                prefs.playbackSpeed = speeds[which]
                player?.playbackParameters = PlaybackParameters(speeds[which])
                binding.btnSpeed.text = "${speeds[which]}X"
                showHud("${speeds[which]}x")
                d.dismiss()
            }
            .show()
    }

    private fun showSubtitleMenu() {
        val items = arrayOf(
            getString(R.string.select_embedded_subtitle),
            getString(R.string.open_external_subtitle)
        )
        AlertDialog.Builder(this)
            .setTitle(R.string.subtitles)
            .setItems(items) { _, which ->
                if (which == 0) showTrackDialog(C.TRACK_TYPE_TEXT)
                else subtitlePicker.launch(arrayOf("*/*"))
            }
            .show()
    }

    private fun showTrackDialog(trackType: Int) {
        val exo = player ?: return
        val selector = trackSelector ?: return
        val groups = exo.currentTracks.groups.filter { it.type == trackType }
        val labels = mutableListOf<String>()
        val actions = mutableListOf<() -> Unit>()

        if (trackType == C.TRACK_TYPE_TEXT) {
            labels.add(getString(R.string.disable_subtitles))
            actions.add {
                selector.parameters = selector.buildUponParameters()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
            }
        }
        groups.forEachIndexed { gIdx, group ->
            for (tIdx in 0 until group.length) {
                val format = group.getTrackFormat(tIdx)
                val lang = format.language ?: "Track ${gIdx + 1}"
                labels.add(format.label?.let { "$it ($lang)" } ?: lang)
                actions.add {
                    selector.parameters = selector.buildUponParameters()
                        .setTrackTypeDisabled(trackType, false)
                        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, tIdx))
                        .build()
                }
            }
        }
        if (labels.isEmpty()) {
            Toast.makeText(this, R.string.no_tracks_available, Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle(if (trackType == C.TRACK_TYPE_AUDIO) R.string.audio_tracks else R.string.subtitles)
            .setItems(labels.toTypedArray()) { _, which -> actions[which].invoke() }
            .show()
    }

    private fun toggleOrientation() {
        requestedOrientation = if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    private fun enterPipIfSupported() {
        setControlsVisible(false)
        val params = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()
        enterPictureInPictureMode(params)
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (isInPictureInPictureMode) setControlsVisible(false)
    }

    private fun setControlsVisible(visible: Boolean) {
        controlsVisible = visible
        val vis = if (visible) View.VISIBLE else View.GONE
        binding.topBar.visibility = vis
        binding.quickStripScroll.visibility = vis
        binding.bottomBar.visibility = vis
        if (visible) scheduleAutoHide() else handler.removeCallbacks(hideControlsRunnable)
    }

    private fun scheduleAutoHide() {
        handler.removeCallbacks(hideControlsRunnable)
        handler.postDelayed(hideControlsRunnable, AUTO_HIDE_DELAY_MS)
    }

    private fun showHud(text: String) {
        binding.gestureHud.text = text
        binding.gestureHud.visibility = View.VISIBLE
        handler.removeCallbacks(hideHudRunnable)
        handler.postDelayed(hideHudRunnable, 1300L)
    }

    private fun enterImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, binding.root).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onSingleTap() = setControlsVisible(!controlsVisible)
    override fun onDoubleTapLeft() = seekRelative(-10_000L)
    override fun onDoubleTapRight() = seekRelative(10_000L)

    override fun onBrightnessSlide(deltaFraction: Float) {
        currentBrightness = (currentBrightness + deltaFraction).coerceIn(0.01f, 1.0f)
        val lp = window.attributes
        lp.screenBrightness = currentBrightness
        window.attributes = lp
        showHud("☀ ${(currentBrightness * 100).toInt()}%")
    }

    override fun onVolumeSlide(deltaFraction: Float) {
        val maxPercent = if (prefs.volumeBoostEnabled) 200f else 100f
        currentVolumePercent = (currentVolumePercent + deltaFraction * 120f).coerceIn(0f, maxPercent)
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val targetVol = ((currentVolumePercent.coerceAtMost(100f) / 100f) * maxVol).toInt().coerceIn(0, maxVol)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
        loudnessEnhancer?.let { enhancer ->
            if (prefs.volumeBoostEnabled && currentVolumePercent > 100f) {
                enhancer.enabled = true
                enhancer.setTargetGain(((currentVolumePercent - 100f) * 15f).toInt())
            } else {
                enhancer.enabled = false
            }
        }
        val tag = if (currentVolumePercent > 100f) " Boost" else ""
        showHud("🔊 ${currentVolumePercent.toInt()}%$tag")
    }

    override fun onHorizontalSeek(deltaMs: Long, isFinal: Boolean) {
        val exo = player ?: return
        if (seekStartPos < 0L) seekStartPos = exo.currentPosition
        val target = (seekStartPos + deltaMs).coerceIn(0L, exo.duration.coerceAtLeast(0L))
        val sign = if (deltaMs >= 0) "+" else "-"
        showHud("${FormatUtils.formatDuration(target)}\n[$sign${FormatUtils.formatDuration(kotlin.math.abs(deltaMs))}]")
        if (isFinal) {
            exo.seekTo(target)
            seekStartPos = -1L
        }
    }

    override fun onPinchZoom(scaleFactor: Float) {
        if (scaleFactor > 1.05f && binding.playerView.resizeMode != AspectRatioFrameLayout.RESIZE_MODE_ZOOM) {
            binding.playerView.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            showHud("CROP")
        } else if (scaleFactor < 0.95f && binding.playerView.resizeMode != AspectRatioFrameLayout.RESIZE_MODE_FIT) {
            binding.playerView.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            showHud("FIT TO SCREEN")
        }
    }

    override fun onGestureEnd() { seekStartPos = -1L }
}
