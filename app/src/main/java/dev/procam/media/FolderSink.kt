package dev.procam.media


import dev.procam.tx
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import java.util.concurrent.Executors

/** Where finished photos / videos end up. */
enum class SaveTarget(val label: String) {
    PHONE(tx("휴대폰")),
    BOTH(tx("휴대폰 + 폴더")),
    FOLDER(tx("선택한 폴더만")),
}

/**
 * Copies every finished file (photo, merged photo, DNG, video, QuickTake) into a folder the user picked with the
 * system folder picker: a USB stick, an SD card, or a cloud app that offers folders there. The file is always written
 * to DCIM/RealCam first (EXIF, GPS and mirroring are done on that copy), then copied on a background thread; in
 * "folder only" mode the phone copy is deleted once the copy has the same size. If the copy fails the phone copy stays.
 */
object FolderSink {
    @Volatile var target: SaveTarget = SaveTarget.PHONE
    @Volatile var tree: Uri? = null
    /** (phone uri, folder uri or null, error message or null), on the copy thread. */
    @Volatile var listener: ((Uri, Uri?, String?) -> Unit)? = null

    private val exec = Executors.newSingleThreadExecutor { r -> Thread(r, "RealCam-Copy").apply { priority = Thread.NORM_PRIORITY - 1 } }

    val active: Boolean get() = target != SaveTarget.PHONE && tree != null

    fun afterPublish(ctx: Context, uri: Uri) {
        val t = tree ?: return
        val mode = target
        if (mode == SaveTarget.PHONE) return
        val app = ctx.applicationContext
        exec.execute {
            val cr = app.contentResolver
            try {
                var name = "RealCam_${System.currentTimeMillis()}"
                var mime = "application/octet-stream"
                var size = -1L
                cr.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.MIME_TYPE, MediaStore.MediaColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        c.getString(0)?.let { name = it }
                        c.getString(1)?.let { mime = it }
                        size = c.getLong(2)
                    }
                }
                val dir = DocumentsContract.buildDocumentUriUsingTree(t, DocumentsContract.getTreeDocumentId(t))
                val dst = DocumentsContract.createDocument(cr, dir, mime, name) ?: throw IllegalStateException(tx("폴더에 파일을 만들 수 없음"))
                var copied = 0L
                cr.openInputStream(uri)!!.use { i -> cr.openOutputStream(dst)!!.use { o -> copied = i.copyTo(o, 1 shl 20) } }
                if (size > 0 && copied != size) throw IllegalStateException(tx("복사 크기 불일치"))
                if (mode == SaveTarget.FOLDER) MediaStoreSaver.discard(app, uri)
                listener?.invoke(uri, dst, null)
            } catch (t: Throwable) {
                listener?.invoke(uri, null, t.message ?: t.javaClass.simpleName)
            }
        }
    }

    /** Display name of a picked folder ("USB 드라이브 › DCIM"), for the settings page. */
    fun describe(ctx: Context, tree: Uri): String = try {
        val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        ctx.contentResolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: tree.lastPathSegment.orEmpty()
    } catch (_: Throwable) { tree.lastPathSegment.orEmpty() }
}
