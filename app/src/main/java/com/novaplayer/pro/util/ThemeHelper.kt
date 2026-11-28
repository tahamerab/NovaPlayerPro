package com.novaplayer.pro.util

import android.app.Activity
import androidx.appcompat.app.AppCompatDelegate
import com.novaplayer.pro.R
import com.novaplayer.pro.data.PlaybackPreferences
import com.novaplayer.pro.model.AppThemeMode

object ThemeHelper {
    fun applyTheme(activity: Activity) {
        val prefs = PlaybackPreferences(activity)
        when (prefs.themeMode) {
            AppThemeMode.ADAPTIVE -> {
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
                activity.setTheme(R.style.Theme_NovaPlayerPro)
            }
            AppThemeMode.DARK -> {
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
                activity.setTheme(R.style.Theme_NovaPlayerPro)
            }
            AppThemeMode.LIGHT -> {
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
                activity.setTheme(R.style.Theme_NovaPlayerPro_Light)
            }
            AppThemeMode.AMOLED -> {
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
                activity.setTheme(R.style.Theme_NovaPlayerPro_Amoled)
            }
        }
    }
}
