package com.novaplayer.pro.ui

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.novaplayer.pro.R
import com.novaplayer.pro.data.PlaybackPreferences
import com.novaplayer.pro.databinding.ActivitySettingsBinding
import com.novaplayer.pro.model.DecoderMode
import com.novaplayer.pro.util.ThemeHelper

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var prefs: PlaybackPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.applyTheme(this)
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = PlaybackPreferences(this)
        binding.toolbar.setNavigationOnClickListener { finish() }

        binding.switchVolumeBoost.isChecked = prefs.volumeBoostEnabled
        binding.switchVolumeBoost.setOnCheckedChangeListener { _, isChecked ->
            prefs.volumeBoostEnabled = isChecked
        }

        binding.switchHeadsetPause.isChecked = prefs.pauseOnHeadsetDisconnect
        binding.switchHeadsetPause.setOnCheckedChangeListener { _, isChecked ->
            prefs.pauseOnHeadsetDisconnect = isChecked
        }

        binding.switchBgPlay.isChecked = prefs.backgroundPlayEnabled
        binding.switchBgPlay.setOnCheckedChangeListener { _, isChecked ->
            prefs.backgroundPlayEnabled = isChecked
        }

        binding.rowDecoder.setOnClickListener {
            val modes = DecoderMode.entries
            val labels = modes.map { "${it.label} decoder" }.toTypedArray()
            val cur = modes.indexOf(prefs.decoderMode).coerceAtLeast(0)
            AlertDialog.Builder(this)
                .setTitle(R.string.select_decoder)
                .setSingleChoiceItems(labels, cur) { d, which ->
                    prefs.decoderMode = modes[which]
                    d.dismiss()
                }
                .show()
        }

        binding.rowSubtitleSize.setOnClickListener {
            val sizes = floatArrayOf(14f, 16f, 18f, 22f, 26f)
            val labels = arrayOf("Small (14sp)", "Medium (16sp)", "Default (18sp)", "Large (22sp)", "Extra Large (26sp)")
            AlertDialog.Builder(this)
                .setTitle(R.string.subtitle_size)
                .setItems(labels) { _, which ->
                    prefs.subtitleTextSizeSp = sizes[which]
                    Toast.makeText(this, "Subtitle size: ${labels[which]}", Toast.LENGTH_SHORT).show()
                }
                .show()
        }

        binding.rowLanguage.setOnClickListener {
            val labels = arrayOf("System Default", "العربية [ar]", "English [en]", "Français [fr]")
            val tags = arrayOf("", "ar", "en", "fr")
            AlertDialog.Builder(this)
                .setTitle(R.string.app_language)
                .setItems(labels) { _, which ->
                    val tag = tags[which]
                    val locales = if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList()
                    else LocaleListCompat.forLanguageTags(tag)
                    AppCompatDelegate.setApplicationLocales(locales)
                }
                .show()
        }

        binding.rowClearHistory.setOnClickListener {
            prefs.clearHistory()
            Toast.makeText(this, R.string.history_cleared, Toast.LENGTH_SHORT).show()
        }

        binding.rowResetSettings.setOnClickListener {
            prefs.resetAll()
            Toast.makeText(this, R.string.settings_reset, Toast.LENGTH_SHORT).show()
            recreate()
        }
    }
}
