package id.tugasku.ui.components

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.tugasku.ui.theme.LocalMotionEnabled
import kotlin.math.roundToInt
import kotlin.math.sqrt

class NavItem(val label: String, val icon: ImageVector, val selectedIcon: ImageVector, val badge: Int = 0)

private val BarHeight = 64.dp
/** How far the bubble's centre sits below the bar's top edge. */
private val Lift = 2.dp
private val Gap = 5.dp
private val Fillet = 18.dp
private val Corner = 30.dp
/** Keeps the outer labels clear of the bar's rounded ends. */
private val Inset = 6.dp

/**
 * A floating bar whose active item rises into a circle above the top edge. The bar is cut around
 * the circle with rounded shoulders, so the page background shows through as a ring.
 */
@Composable
fun FloatingNavBar(items: List<NavItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val bar = MaterialTheme.colorScheme.inverseSurface
    val onBar = MaterialTheme.colorScheme.inverseOnSurface
    val motion = LocalMotionEnabled.current
    val slot by animateFloatAsState(
        selected.coerceAtLeast(0).toFloat(),
        if (motion) spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow) else snap(),
        label = "slot",
    )
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
    ) {
        val slotWidth = (maxWidth - Inset * 2) / items.size
        val fontScale = LocalDensity.current.fontScale
        // The bubble scales with the tab width so narrow phones keep room for every label.
        val bubble = (slotWidth * 0.36f).coerceIn(20.dp, 28.dp)
        val overhang = bubble
        val showBubble = selected >= 0
        Box(Modifier.fillMaxWidth().height(BarHeight + overhang)) {
            Canvas(Modifier.fillMaxSize()) {
                val top = overhang.toPx()
                val shape = Path().apply {
                    addRoundRect(RoundRect(Rect(0f, top, size.width, size.height), CornerRadius(Corner.toPx())))
                }
                val cutout = if (showBubble) notch(Inset.toPx() + slotWidth.toPx() * (slot + 0.5f), top, Lift.toPx(), bubble.toPx(), Gap.toPx(), Fillet.toPx()) else null
                drawPath(if (cutout == null) shape else Path.combine(PathOperation.Difference, shape, cutout), bar)
            }
            Row(Modifier.fillMaxSize().padding(top = overhang, start = Inset, end = Inset)) {
                items.forEachIndexed { index, item ->
                    val active = index == selected
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .selectable(active, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { onSelect(index) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        if (!active) {
                            BadgedIcon(item.icon, item.badge, onBar.copy(alpha = 0.8f), bar)
                            Spacer(Modifier.height(4.dp))
                        }
                        Text(
                            item.label,
                            color = if (active) onBar else onBar.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                fontSize = (11f * minOf(fontScale, 1.15f) / fontScale).sp,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(bottom = 10.dp),
                        )
                    }
                }
            }
            if (showBubble) {
                val item = items[selected]
                Box(
                    Modifier
                        .offset { IntOffset((Inset + slotWidth * (slot + 0.5f) - bubble).roundToPx(), Lift.roundToPx()) }
                        .size(bubble * 2)
                        .clip(CircleShape)
                        .background(bar),
                    contentAlignment = Alignment.Center,
                ) {
                    BadgedIcon(item.selectedIcon, item.badge, onBar, bar)
                }
            }
        }
    }
}

@Composable
private fun BadgedIcon(icon: ImageVector, badge: Int, tint: Color, bar: Color) {
    Box {
        Icon(icon, null, Modifier.size(22.dp), tint = tint)
        if (badge > 0) {
            Text(
                if (badge > 99) "99+" else "$badge",
                color = bar,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset { IntOffset(8.dp.roundToPx(), (-6).dp.roundToPx()) }
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 4.dp),
            )
        }
    }
}

/**
 * The cut-out: a circle a little wider than the bubble, plus the two sliver corners where it meets
 * the top edge, removed so each shoulder rounds off with a fillet of radius [f].
 */
private fun notch(cx: Float, top: Float, lift: Float, bubble: Float, gap: Float, f: Float): Path {
    val cy = top + lift
    val r = bubble + gap
    val cut = Path().apply { addOval(Rect(Offset(cx, cy), r)) }
    val dy = top + f - cy
    val dx = sqrt(((r + f) * (r + f) - dy * dy).coerceAtLeast(0f))
    for (side in listOf(-1f, 1f)) {
        val fx = cx + side * dx
        // Bounded by the line through both centres, which passes through the tangent point.
        val corner = Path().apply {
            moveTo(fx, top - 1f)
            lineTo(cx, top - 1f)
            lineTo(cx, cy)
            lineTo(fx, top + f)
            close()
        }
        val fillet = Path().apply { addOval(Rect(Offset(fx, top + f), f)) }
        cut.op(cut, Path.combine(PathOperation.Difference, corner, fillet), PathOperation.Union)
    }
    return cut
}
