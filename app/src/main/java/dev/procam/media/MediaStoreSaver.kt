package dev.procam.media

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Writes into DCIM/RealCam so photos and videos show up in Samsung Gallery immediately. */
object MediaStoreSaver {
    /** Phones that used the app as RealCam go on with their album; new ones get DCIM/RawEye ([init]). */
    const val OLD_FOLDER = "DCIM/RealCam"
    const val NEW_FOLDER = "DCIM/RawEye"
    @Volatile var FOLDER = NEW_FOLDER
        private set
    fun init(ctx: Context) {
        val sp = ctx.getSharedPreferences("procam", Context.MODE_PRIVATE)
        FOLDER = sp.getString("save.album", null) ?: (if (sp.all.isNotEmpty()) OLD_FOLDER else NEW_FOLDER).also { sp.edit().putString("save.album", it).apply() }
    }

    fun baseName(): String =
        "PC_" + SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())

    fun newImage(ctx: Context, name: String, mime: String): Uri? {
        val v = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, FOLDER)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
            put(MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis())
        }
        return ctx.contentResolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v)
    }

    fun newVideo(ctx: Context, name: String): Uri? {
        val v = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, FOLDER)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
            put(MediaStore.Video.Media.DATE_TAKEN, System.currentTimeMillis())
        }
        return ctx.contentResolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v)
    }

    fun publish(ctx: Context, uri: Uri) {
        val v = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        ctx.contentResolver.update(uri, v, null, null)
        FolderSink.afterPublish(ctx, uri)
    }

    fun discard(ctx: Context, uri: Uri) {
        try { ctx.contentResolver.delete(uri, null, null) } catch (_: Throwable) {}
    }
}
