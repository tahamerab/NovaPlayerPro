package com.novaplayer.pro.ui

import android.os.Bundle
import android.view.View
import android.widget.GridLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.novaplayer.pro.data.PlaybackPreferences
import com.novaplayer.pro.databinding.ActivityThemeBinding
import com.novaplayer.pro.model.AppThemeMode
import com.novaplayer.pro.util.ThemeHelper

class ThemeActivity : AppCompatActivity() {

    private lateinit var binding: ActivityThemeBinding
    private lateinit var prefs: PlaybackPreferences

    private val classicColors = intArrayOf(
        0xFF2196F3.toInt(), 0xFF00ACC1.toInt(), 0xFF4CAF50.toInt(), 0xFFFF9800.toInt(),
        0xFFE91E63.toInt(), 0xFF9C27B0.toInt(), 0xFFF44336.toInt(), 0xFF3F51B5.toInt(),
        0xFF009688.toInt(), 0xFFFFC107.toInt(), 0xFF795548.toInt(), 0xFF607D8B.toInt()
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.applyTheme(this)
        super.onCreate(savedInstanceState)
        binding = ActivityThemeBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = PlaybackPreferences(this)
        binding.toolbar.setNavigationOnClickListener { finish() }

        binding.cardAdaptive.setOnClickListener { selectMode(AppThemeMode.ADAPTIVE) }
        binding.cardDark.setOnClickListener { selectMode(AppThemeMode.DARK) }
        binding.cardLight.setOnClickListener { selectMode(AppThemeMode.LIGHT) }
        binding.cardAmoled.setOnClickListener { selectMode(AppThemeMode.AMOLED) }

        val sizePx = (48 * resources.displayMetrics.density).toInt()
        val marginPx = (8 * resources.displayMetrics.density).toInt()
        classicColors.forEach { color ->
            val swatch = View(this).apply {
                setBackgroundColor(color)
                layoutParams = GridLayout.LayoutParams().apply {
                    width = sizePx
                    height = sizePx
                    setMargins(marginPx, marginPx, marginPx, marginPx)
                }
                setOnClickListener {
                    prefs.accentColor = color
                    Toast.makeText(this@ThemeActivity, "Accent color updated", Toast.LENGTH_SHORT).show()
                }
            }
            binding.gridColors.addView(swatch)
        }
    }

    private fun selectMode(mode: AppThemeMode) {
        prefs.themeMode = mode
        recreate()
    }
}
