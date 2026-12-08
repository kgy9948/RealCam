package dev.procam.media

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore

/**
 * Photos and videos in DCIM/RealCam, newest first. RealCam can read the ones it saved itself without any media
 * permission (files from an earlier install of the app may not be listed).
 */
object RealCamMedia {
    data class Item(val uri: Uri, val video: Boolean, val name: String, val taken: Long, val width: Int, val height: Int)

    fun list(ctx: Context, limit: Int = 400): List<Item> {
        val out = ArrayList<Item>()
        val files = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val cols = arrayOf(
            MediaStore.MediaColumns._ID, MediaStore.Files.FileColumns.MEDIA_TYPE, MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_TAKEN, MediaStore.MediaColumns.DATE_ADDED, MediaStore.MediaColumns.WIDTH, MediaStore.MediaColumns.HEIGHT,
        )
        val sel = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.MediaColumns.IS_PENDING} = 0 AND " +
            "(${MediaStore.Files.FileColumns.MEDIA_TYPE} = ${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE} OR " +
            "${MediaStore.Files.FileColumns.MEDIA_TYPE} = ${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO})"
        try {
            ctx.contentResolver.query(files, cols, sel, arrayOf("DCIM/RealCam%"), "${MediaStore.MediaColumns.DATE_ADDED} DESC")?.use { c ->
                while (c.moveToNext() && out.size < limit) {
                    val id = c.getLong(0)
                    val video = c.getInt(1) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                    val base = if (video) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL) else MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
                    val taken = c.getLong(3).takeIf { it > 0 } ?: (c.getLong(4) * 1000L)
                    out += Item(ContentUris.withAppendedId(base, id), video, c.getString(2) ?: "", taken, c.getInt(5), c.getInt(6))
                }
            }
        } catch (_: Throwable) {}
        return out.sortedByDescending { it.taken }
    }

    fun latest(ctx: Context): Item? = list(ctx, 1).firstOrNull()
}
