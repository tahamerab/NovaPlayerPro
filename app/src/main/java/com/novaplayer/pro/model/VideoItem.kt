package com.novaplayer.pro.model

import android.net.Uri

data class VideoItem(
    val id: Long,
    val title: String,
    val uri: Uri,
    val path: String,
    val folderId: String,
    val folderName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val dateAddedSec: Long,
    val width: Int,
    val height: Int,
    val mimeType: String
) {
    val resolutionLabel: String
        get() = when {
            height >= 2160 -> "4K"
            height >= 1440 -> "2K"
            height >= 1080 -> "1080p"
            height >= 720 -> "720p"
            height > 0 -> "${height}p"
            else -> ""
        }
}

data class VideoFolder(
    val id: String,
    val name: String,
    val videos: List<VideoItem>,
    val newCount: Int = 0
) {
    val videoCount: Int get() = videos.size
    val totalSizeBytes: Long get() = videos.sumOf { it.sizeBytes }
}

enum class SortField {
    TITLE, DATE, LENGTH, SIZE, RESOLUTION
}

enum class ViewMode {
    ALL_FOLDERS, FILES, FOLDERS
}

enum class LayoutStyle {
    GRID, LIST
}

enum class DecoderMode(val label: String) {
    HW("HW"),
    HW_PLUS("HW+"),
    SW("SW")
}

enum class AppThemeMode(val key: String) {
    ADAPTIVE("adaptive"),
    DARK("dark"),
    LIGHT("light"),
    AMOLED("amoled")
}
