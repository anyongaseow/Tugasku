package id.tugasku.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.tugasku.data.db.MemberEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Active members by id, provided once at the app root so any row can show a PIC's face. */
val LocalMembers = compositionLocalOf { emptyMap<String, MemberEntity>() }

@Composable
fun Avatar(name: String, color: Color, photo: String?, size: Dp = 32.dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val image by produceState<ImageBitmap?>(null, photo) {
        value = photo?.let { path ->
            withContext(Dispatchers.IO) { BitmapFactory.decodeFile(File(context.filesDir, path).path)?.asImageBitmap() }
        }
    }
    val ring = Modifier.size(size).clip(CircleShape).border(1.dp, MaterialTheme.colorScheme.surface, CircleShape)
    val bitmap = image
    if (bitmap != null) {
        Image(bitmap, name, modifier.then(ring), contentScale = ContentScale.Crop)
    } else {
        Box(modifier.then(ring).background(color), contentAlignment = Alignment.Center) {
            Text(
                name.trim().take(1).uppercase().ifEmpty { "?" },
                color = Color.White,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = (size.value * 0.42f).sp),
            )
        }
    }
}

@Composable
fun MemberAvatar(member: MemberEntity?, size: Dp = 32.dp, modifier: Modifier = Modifier) {
    if (member == null) {
        Avatar("?", MaterialTheme.colorScheme.outline, null, size, modifier)
    } else {
        Avatar(member.name, Color(member.color), member.photo, size, modifier)
    }
}
