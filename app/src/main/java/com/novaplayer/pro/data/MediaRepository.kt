package com.novaplayer.pro.data

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import com.novaplayer.pro.model.SortField
import com.novaplayer.pro.model.VideoFolder
import com.novaplayer.pro.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MediaRepository(private val context: Context) {

    suspend fun loadVideos(
        sortField: SortField = SortField.DATE,
        descending: Boolean = true,
        excludePrivate: Set<String> = emptySet()
    ): List<VideoItem> = withContext(Dispatchers.IO) {
        val videos = mutableListOf<VideoItem>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.BUCKET_ID,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.MIME_TYPE
        )

        context.contentResolver.query(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            null
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
            val bucketIdCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_ID)
            val bucketNameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
            val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
            val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
            val mimeCol = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                if (excludePrivate.contains(uri.toString())) continue

                videos.add(
                    VideoItem(
                        id = id,
                        title = cursor.getString(nameCol) ?: "Video_$id",
                        uri = uri,
                        path = if (dataCol >= 0) cursor.getString(dataCol) ?: "" else "",
                        folderId = cursor.getString(bucketIdCol) ?: "0",
                        folderName = cursor.getString(bucketNameCol) ?: "Internal Storage",
                        durationMs = cursor.getLong(durationCol),
                        sizeBytes = cursor.getLong(sizeCol),
                        dateAddedSec = cursor.getLong(dateCol),
                        width = cursor.getInt(widthCol),
                        height = cursor.getInt(heightCol),
                        mimeType = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "video/*" else "video/*"
                    )
                )
            }
        }

        val comparator: Comparator<VideoItem> = when (sortField) {
            SortField.TITLE -> compareBy { it.title.lowercase() }
            SortField.DATE -> compareBy { it.dateAddedSec }
            SortField.LENGTH -> compareBy { it.durationMs }
            SortField.SIZE -> compareBy { it.sizeBytes }
            SortField.RESOLUTION -> compareBy { it.width * it.height }
        }
        if (descending) videos.sortedWith(comparator.reversed()) else videos.sortedWith(comparator)
    }

    fun groupByFolder(videos: List<VideoItem>, playedUris: Set<String>): List<VideoFolder> {
        val sevenDaysAgoSec = (System.currentTimeMillis() / 1000L) - 7L * 24 * 3600
        return videos.groupBy { it.folderId }
            .map { (id, items) ->
                val newItems = items.count { it.dateAddedSec >= sevenDaysAgoSec && !playedUris.contains(it.uri.toString()) }
                VideoFolder(
                    id = id,
                    name = items.first().folderName,
                    videos = items,
                    newCount = newItems
                )
            }
            .sortedBy { it.name.lowercase() }
    }
}
