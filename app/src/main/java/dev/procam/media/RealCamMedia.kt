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
        val sel = "(${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? OR ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?) AND ${MediaStore.MediaColumns.IS_PENDING} = 0 AND " +
            "(${MediaStore.Files.FileColumns.MEDIA_TYPE} = ${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE} OR " +
            "${MediaStore.Files.FileColumns.MEDIA_TYPE} = ${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO})"
        try {
            ctx.contentResolver.query(files, cols, sel, arrayOf("${MediaStoreSaver.NEW_FOLDER}%", "${MediaStoreSaver.OLD_FOLDER}%"), "${MediaStore.MediaColumns.DATE_ADDED} DESC")?.use { c ->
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

    /** Exactly [uris] (lock-screen camera), newest last-taken first; ones that no longer exist are left out. */
    fun items(ctx: Context, uris: List<Uri>): List<Item> = uris.reversed().mapNotNull { u -> item(ctx, u) }

    private fun item(ctx: Context, uri: Uri): Item? = try {
        val doc = android.provider.DocumentsContract.isDocumentUri(ctx, uri)   // moved to the user's save folder
        val video = ctx.contentResolver.getType(uri)?.startsWith("video/") == true
        val cols = if (doc) arrayOf(android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME, android.provider.DocumentsContract.Document.COLUMN_LAST_MODIFIED)
        else arrayOf(MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.DATE_TAKEN, MediaStore.MediaColumns.WIDTH, MediaStore.MediaColumns.HEIGHT)
        ctx.contentResolver.query(uri, cols, null, null, null)?.use { c ->
            if (c.moveToFirst()) Item(uri, video, c.getString(0) ?: "", c.getLong(1), if (doc) 0 else c.getInt(2), if (doc) 0 else c.getInt(3)) else null
        }
    } catch (_: Throwable) { null }

    fun latest(ctx: Context): Item? = list(ctx, 1).firstOrNull()
}
