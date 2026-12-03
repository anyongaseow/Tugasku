package id.tugasku.ui.components

import android.content.ActivityNotFoundException
import android.graphics.BitmapFactory
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.tugasku.R
import id.tugasku.TugaskuApp
import id.tugasku.core.Dates
import id.tugasku.data.db.AttachmentEntity
import id.tugasku.data.db.AttachmentRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class AttachmentLauncher(val pickFiles: () -> Unit, val pickPhotos: () -> Unit, val takePhoto: () -> Unit)

/** Picks or shoots files and stores them under [projectId] / [taskId]; a task attachment inherits the task's project tag. */
@Composable
fun rememberAttachmentLauncher(projectId: String?, taskId: String?): AttachmentLauncher {
    val context = LocalContext.current
    val graph = TugaskuApp.graph(context)
    val snackbar = LocalSnackbar.current
    val target by rememberUpdatedState(projectId to taskId)
    val failed = stringResource(R.string.attachment_failed)
    val saved = stringResource(R.string.attachment_saved)
    var photo by remember { mutableStateOf<File?>(null) }

    fun import(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val (pid, tid) = target
        graph.launch {
            val ok = uris.count { uri -> runCatching { graph.attachments.import(uri, pid, tid) }.isSuccess }
            if (ok == uris.size) snackbar.success(saved) else snackbar.error(failed)
        }
    }

    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { import(it) }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { import(it) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val file = photo ?: return@rememberLauncherForActivityResult
        photo = null
        val (pid, tid) = target
        graph.launch {
            if (!taken) {
                file.delete()
            } else if (graph.attachments.adoptPhoto(file, pid, tid) != null) {
                snackbar.success(saved)
            }
        }
    }
    return remember {
        AttachmentLauncher(
            pickFiles = { files.launch(arrayOf("*/*")) },
            pickPhotos = { photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
            takePhoto = {
                val (file, uri) = graph.attachments.newPhotoTarget()
                photo = file
                runCatching { camera.launch(uri) }.onFailure {
                    file.delete()
                    photo = null
                }
            },
        )
    }
}

@Composable
fun AttachButton(launcher: AttachmentLauncher, modifier: Modifier = Modifier, kind: ButtonKind = ButtonKind.TONAL) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        AppButton(stringResource(R.string.attach), onClick = { open = true }, kind = kind, icon = Icons.Outlined.AttachFile)
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.attach_file)) },
                leadingIcon = { Icon(Icons.Outlined.Description, null) },
                onClick = { open = false; launcher.pickFiles() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.attach_gallery)) },
                leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, null) },
                onClick = { open = false; launcher.pickPhotos() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.attach_camera)) },
                leadingIcon = { Icon(Icons.Outlined.PhotoCamera, null) },
                onClick = { open = false; launcher.takePhoto() },
            )
        }
    }
}

/** Plain column, not lazy, so it can sit inside screens that already scroll. */
@Composable
fun AttachmentList(rows: List<AttachmentRow>, showProject: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val graph = TugaskuApp.graph(context)
    val snackbar = LocalSnackbar.current
    val noApp = stringResource(R.string.attachment_no_app)
    var deleting by remember { mutableStateOf<AttachmentEntity?>(null) }
    Column(modifier) {
        rows.forEach { row ->
            AttachmentItem(
                row,
                showProject,
                onOpen = {
                    try {
                        context.startActivity(graph.attachments.viewIntent(row.attachment))
                    } catch (_: ActivityNotFoundException) {
                        graph.scope.launch { snackbar.error(noApp) }
                    }
                },
                onDelete = { deleting = row.attachment },
            )
        }
    }
    deleting?.let { a ->
        ConfirmDialog(
            stringResource(R.string.delete_attachment_title, a.name),
            stringResource(R.string.delete_attachment_text),
            stringResource(R.string.delete),
            onConfirm = { deleting = null; graph.launch { graph.attachments.delete(a.id) } },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun AttachmentItem(row: AttachmentRow, showProject: Boolean, onOpen: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    val a = row.attachment
    val details = listOfNotNull(
        if (showProject) row.projectName?.let { "#$it" } ?: stringResource(R.string.no_project_tag) else null,
        row.taskTitle,
        Formatter.formatShortFileSize(context, a.sizeBytes),
        Dates.dateTime(a.meta.createdAt),
    ).joinToString(" · ")
    ListItem(
        leadingContent = { AttachmentThumb(a) },
        headlineContent = { Text(a.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(details, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        trailingContent = { IconButton(onClick = onDelete) { Icon(Icons.Filled.Close, stringResource(R.string.delete)) } },
        modifier = Modifier.clickable(onClick = onOpen),
    )
}

@Composable
private fun AttachmentThumb(a: AttachmentEntity) {
    val graph = TugaskuApp.graph(LocalContext.current)
    val bitmap by produceState<ImageBitmap?>(null, a.id) {
        if (a.isImage) value = withContext(Dispatchers.IO) { decodeThumb(graph.attachments.file(a), 144) }
    }
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(bmp, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(iconFor(a.mimeType), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun iconFor(mime: String): ImageVector = when {
    mime.startsWith("image/") || mime.startsWith("video/") -> Icons.Outlined.Image
    mime == "application/pdf" -> Icons.Outlined.PictureAsPdf
    "sheet" in mime || "excel" in mime || mime == "text/csv" -> Icons.Outlined.TableChart
    mime.startsWith("text/") || "word" in mime || "document" in mime || "presentation" in mime -> Icons.Outlined.Description
    else -> Icons.Outlined.InsertDriveFile
}

private fun decodeThumb(file: File, maxPx: Int): ImageBitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= maxPx && bounds.outHeight / (sample * 2) >= maxPx) sample *= 2
    BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
}.getOrNull()
