package com.novaplayer.pro.ui

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.novaplayer.pro.databinding.ActivityToolsBinding
import com.novaplayer.pro.util.ThemeHelper

class ToolsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityToolsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.applyTheme(this)
        super.onCreate(savedInstanceState)
        binding = ActivityToolsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.cardMediaManager.setOnClickListener {
            startActivity(Intent(this, MediaManagerActivity::class.java))
        }
        binding.rowTheme.setOnClickListener {
            startActivity(Intent(this, ThemeActivity::class.java))
        }
        binding.rowSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
    }
}
