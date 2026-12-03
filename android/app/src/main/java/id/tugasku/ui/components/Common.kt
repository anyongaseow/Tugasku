package id.tugasku.ui.components

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

val LocalSnackbar = staticCompositionLocalOf<SnackbarHostState> { error("No snackbar host") }

/** Shows a message with an Undo action; [onUndo] runs only if the user taps it. */
suspend fun SnackbarHostState.undoable(message: String, undoLabel: String, onUndo: suspend () -> Unit) {
    val result = feedback(message, FeedbackKind.SUCCESS, undoLabel)
    if (result == SnackbarResult.ActionPerformed) onUndo()
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = color,
        modifier = modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
/**
 * Icon pops in with a spring, the text rises after it. [celebrate] is for "you finished everything":
 * the icon turns green and wiggles once.
 */
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier, celebrate: Boolean = false) {
    val motion = id.tugasku.ui.theme.LocalMotionEnabled.current
    val pop = remember { androidx.compose.animation.core.Animatable(if (motion) 0.4f else 1f) }
    val wiggle = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (!motion) return@LaunchedEffect
        pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 300f))
        if (celebrate) for (deg in listOf(-14f, 12f, -8f, 5f, 0f)) wiggle.animateTo(deg, androidx.compose.animation.core.tween(90))
    }
    Column(
        modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            icon, null,
            Modifier.size(56.dp).graphicsLayer {
                scaleX = pop.value; scaleY = pop.value; alpha = pop.value.coerceIn(0f, 1f); rotationZ = wiggle.value
            },
            tint = if (celebrate) id.tugasku.ui.theme.Tokens.status.success else MaterialTheme.colorScheme.outline,
        )
        Spacer(Modifier.height(16.dp))
        Column(Modifier.revealOnScroll(2), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

/**
 * A short list reorderable by long-press drag. [onMove] receives the reordered list and the
 * index the item landed on, so the caller rewrites only that row's sort key.
 */
@Composable
fun <T> ReorderableColumn(
    items: List<T>,
    key: (T) -> Any,
    onMove: (List<T>, Int) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (item: T, dragging: Boolean) -> Unit,
) {
    var dragKey by remember { mutableStateOf<Any?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    var order by remember(items) { mutableStateOf(items) }
    val heights = remember { mutableStateMapOf<Any, Int>() }
    Column(modifier) {
        for (item in order) {
            val k = key(item)
            val dragging = dragKey == k
            Box(
                Modifier
                    .onGloballyPositioned { heights[k] = it.size.height }
                    .zIndex(if (dragging) 1f else 0f)
                    .graphicsLayer {
                        translationY = if (dragging) offset else 0f
                        shadowElevation = if (dragging) 8f else 0f
                    }
                    .pointerInput(k) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { dragKey = k; offset = 0f },
                            onDragEnd = {
                                val idx = order.indexOfFirst { key(it) == k }
                                if (order != items) onMove(order, idx)
                                dragKey = null
                                offset = 0f
                            },
                            onDragCancel = { dragKey = null; offset = 0f; order = items },
                            onDrag = { change, amount ->
                                change.consume()
                                offset += amount.y
                                val idx = order.indexOfFirst { key(it) == k }
                                val h = heights[k] ?: 0
                                if (h > 0 && offset > h * 0.6f && idx < order.lastIndex) {
                                    val neighbour = heights[key(order[idx + 1])] ?: h
                                    order = order.toMutableList().apply { add(idx + 1, removeAt(idx)) }
                                    offset -= neighbour
                                } else if (h > 0 && offset < -h * 0.6f && idx > 0) {
                                    val neighbour = heights[key(order[idx - 1])] ?: h
                                    order = order.toMutableList().apply { add(idx - 1, removeAt(idx)) }
                                    offset += neighbour
                                }
                            },
                        )
                    },
            ) { content(item, dragging) }
        }
    }
}

/** Minimal Markdown for task notes: headings, bold, italic, code, bullets, checkboxes and links. */
@Composable
fun MarkdownText(source: String, modifier: Modifier = Modifier) {
    val linkColor = MaterialTheme.colorScheme.primary
    val text = remember(source, linkColor) {
        buildAnnotatedString {
            source.lines().forEachIndexed { i, raw ->
                if (i > 0) append("\n")
                var line = raw
                val trimmed = line.trimStart()
                val heading = Regex("^(#{1,3})\\s+").find(line)
                when {
                    heading != null -> {
                        pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                        inline(line.substring(heading.value.length), linkColor)
                        pop()
                        return@forEachIndexed
                    }
                    trimmed.startsWith("- [ ] ") -> { append("☐ "); line = trimmed.substring(6) }
                    trimmed.lowercase().startsWith("- [x] ") -> { append("☑ "); line = trimmed.substring(6) }
                    trimmed.startsWith("- ") || trimmed.startsWith("* ") -> { append("• "); line = trimmed.substring(2) }
                }
                inline(line, linkColor)
            }
        }
    }
    Text(text, modifier = modifier, style = MaterialTheme.typography.bodyMedium)
}

private val INLINE = Regex("\\*\\*(.+?)\\*\\*|\\*(.+?)\\*|_(.+?)_|`(.+?)`|\\[(.+?)]\\((https?://[^)]+)\\)|(https?://\\S+)")

private fun AnnotatedString.Builder.inline(line: String, linkColor: Color) {
    var last = 0
    for (m in INLINE.findAll(line)) {
        append(line.substring(last, m.range.first))
        val g = m.groupValues
        when {
            g[1].isNotEmpty() -> { pushStyle(SpanStyle(fontWeight = FontWeight.Bold)); append(g[1]); pop() }
            g[2].isNotEmpty() -> { pushStyle(SpanStyle(fontStyle = FontStyle.Italic)); append(g[2]); pop() }
            g[3].isNotEmpty() -> { pushStyle(SpanStyle(fontStyle = FontStyle.Italic)); append(g[3]); pop() }
            g[4].isNotEmpty() -> { pushStyle(SpanStyle(fontFamily = FontFamily.Monospace)); append(g[4]); pop() }
            g[5].isNotEmpty() -> link(g[5], g[6], linkColor)
            g[7].isNotEmpty() -> link(g[7], g[7], linkColor)
        }
        last = m.range.last + 1
    }
    append(line.substring(last))
}

private fun AnnotatedString.Builder.link(label: String, url: String, color: Color) {
    pushLink(LinkAnnotation.Url(url, TextLinkStyles(SpanStyle(color = color, textDecoration = TextDecoration.Underline))))
    append(label)
    pop()
}
