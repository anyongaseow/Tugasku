package id.tugasku.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import id.tugasku.core.Ids
import id.tugasku.data.db.AttachmentEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Copies picked files into private storage, so an attachment survives the source being deleted. */
class AttachmentStore(private val context: Context, private val repository: Repository) {
    private val authority = "${context.packageName}.files"

    private fun dir() = File(context.filesDir, DIR).apply { mkdirs() }

    fun file(attachment: AttachmentEntity) = File(context.filesDir, attachment.path)

    suspend fun import(uri: Uri, projectId: String?, taskId: String?): AttachmentEntity = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var name: String? = null
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) name = c.getString(0)
        }
        val mime = resolver.getType(uri)
            ?: name?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it.substringAfterLast('.', "").lowercase()) }
            ?: "application/octet-stream"
        val id = Ids.uuid7()
        val target = File(dir(), id + extension(name, mime))
        resolver.openInputStream(uri)!!.use { input -> target.outputStream().use { input.copyTo(it) } }
        register(id, target, name ?: target.name, mime, projectId, taskId)
    }

    /** A file for the camera app to write into; pass it to [adoptPhoto] once the shot succeeds. */
    fun newPhotoTarget(): Pair<File, Uri> {
        val file = File(dir(), Ids.uuid7() + ".jpg")
        return file to FileProvider.getUriForFile(context, authority, file)
    }

    suspend fun adoptPhoto(file: File, projectId: String?, taskId: String?): AttachmentEntity? = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() == 0L) {
            file.delete()
            return@withContext null
        }
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm.ss"))
        register(file.nameWithoutExtension, file, "Foto $stamp.jpg", "image/jpeg", projectId, taskId)
    }

    private suspend fun register(id: String, file: File, name: String, mime: String, projectId: String?, taskId: String?): AttachmentEntity {
        val attachment = AttachmentEntity(
            id = id,
            projectId = if (taskId != null) null else projectId,
            taskId = taskId,
            name = name,
            mimeType = mime,
            sizeBytes = file.length(),
            path = "$DIR/${file.name}",
            meta = repository.newMeta(),
        )
        repository.addAttachment(attachment)
        return attachment
    }

    fun viewIntent(attachment: AttachmentEntity): Intent {
        val uri = FileProvider.getUriForFile(context, authority, file(attachment))
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, attachment.mimeType)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    suspend fun delete(id: String) {
        val removed = repository.removeAttachment(id) ?: return
        withContext(Dispatchers.IO) { file(removed).delete() }
    }

    private fun extension(name: String?, mime: String): String {
        val fromName = name?.substringAfterLast('.', "")?.takeIf { it.isNotEmpty() && it.length <= 8 && it.all(Char::isLetterOrDigit) }
        val ext = fromName ?: MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
        return ext?.let { ".${it.lowercase()}" } ?: ""
    }

    companion object {
        const val DIR = "attachments"
    }
}
