package id.tugasku.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import id.tugasku.ui.theme.LocalMotionEnabled
import id.tugasku.ui.theme.Tokens

enum class ButtonKind { PRIMARY, TONAL, OUTLINED, TEXT, DANGER }

/**
 * One button for the whole app. Default/hover/pressed/disabled come from Material's state layer
 * plus a press scale; [loading] swaps the icon for a spinner and blocks repeat taps.
 */
@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.PRIMARY,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val motion = LocalMotionEnabled.current
    val scale by animateFloatAsState(
        if (pressed && motion) 0.96f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh),
        label = "press",
    )
    val lift by animateDpAsState(if (hovered && enabled) 2.dp else 0.dp, label = "hover")
    val status = Tokens.status
    val active = enabled && !loading
    val content: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            when {
                loading -> CircularProgressIndicator(
                    modifier = Modifier.size(Tokens.iconLabel),
                    strokeWidth = 2.dp,
                    color = androidx.compose.material3.LocalContentColor.current,
                )
                icon != null -> Icon(icon, null, Modifier.size(Tokens.iconLabel))
            }
            if (loading || icon != null) Spacer(Modifier.width(8.dp))
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
    val padding = PaddingValues(horizontal = if (icon != null || loading) 16.dp else 20.dp, vertical = 10.dp)
    val mod = modifier.graphicsLayer { scaleX = scale; scaleY = scale }
    when (kind) {
        ButtonKind.PRIMARY -> Button(
            onClick, mod, active, interactionSource = interaction, contentPadding = padding,
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, hoveredElevation = lift, pressedElevation = 0.dp),
        ) { content() }
        ButtonKind.DANGER -> Button(
            onClick, mod, active, interactionSource = interaction, contentPadding = padding,
            colors = ButtonDefaults.buttonColors(containerColor = status.danger, contentColor = Color.White),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, hoveredElevation = lift, pressedElevation = 0.dp),
        ) { content() }
        ButtonKind.TONAL -> FilledTonalButton(onClick, mod, active, interactionSource = interaction, contentPadding = padding) { content() }
        ButtonKind.OUTLINED -> OutlinedButton(onClick, mod, active, interactionSource = interaction, contentPadding = padding) { content() }
        ButtonKind.TEXT -> TextButton(onClick, mod, active, interactionSource = interaction, contentPadding = padding) { content() }
    }
}

/** Field status drives border colour, the leading icon of the supporting text, and its colour. */
sealed interface FieldStatus {
    data object Normal : FieldStatus
    data class Error(val message: String) : FieldStatus
    data class Warning(val message: String) : FieldStatus
    data class Hint(val message: String) : FieldStatus
}

@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    status: FieldStatus = FieldStatus.Normal,
    singleLine: Boolean = true,
    minLines: Int = 1,
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: @Composable (() -> Unit)? = null,
) {
    val s = Tokens.status
    val warning = status is FieldStatus.Warning
    val border by animateColorAsState(
        when (status) {
            is FieldStatus.Error -> s.danger
            is FieldStatus.Warning -> s.warning
            else -> MaterialTheme.colorScheme.outline
        },
        label = "border",
    )
    val colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = if (warning) s.warning else MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = border,
        focusedLabelColor = if (warning) s.warning else MaterialTheme.colorScheme.primary,
        errorBorderColor = s.danger,
        errorLabelColor = s.danger,
        errorSupportingTextColor = s.danger,
        errorCursorColor = s.danger,
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    )
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth().let { if (focusRequester != null) it.focusRequester(focusRequester) else it },
        label = label?.let { { Text(it) } },
        placeholder = placeholder?.let { { Text(it, color = Tokens.placeholder) } },
        isError = status is FieldStatus.Error,
        singleLine = singleLine,
        minLines = minLines,
        enabled = enabled,
        colors = colors,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        trailingIcon = trailingIcon,
        textStyle = MaterialTheme.typography.bodyLarge,
        supportingText = when (status) {
            FieldStatus.Normal -> null
            else -> ({ StatusLine(status) })
        },
    )
}

@Composable
private fun StatusLine(status: FieldStatus) {
    val s = Tokens.status
    val (icon, color, text) = when (status) {
        is FieldStatus.Error -> Triple(Icons.Filled.Error, s.danger, status.message)
        is FieldStatus.Warning -> Triple(Icons.Filled.Warning, s.warning, status.message)
        is FieldStatus.Hint -> Triple(Icons.Filled.Info, MaterialTheme.colorScheme.onSurfaceVariant, status.message)
        FieldStatus.Normal -> return
    }
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(Tokens.iconMeta).padding(top = 0.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, color = color, style = MaterialTheme.typography.bodySmall)
    }
}

/** Inline banner for statuses that belong to a section, not a single field. */
@Composable
fun StatusBanner(status: FieldStatus, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = status != FieldStatus.Normal,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier,
    ) {
        if (status != FieldStatus.Normal) StatusLine(status)
    }
}

@Composable
fun LoadingState(label: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp)
        Spacer(Modifier.height(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

enum class FeedbackKind { SUCCESS, ERROR, WARNING, INFO }

class FeedbackVisuals(
    override val message: String,
    val kind: FeedbackKind,
    override val actionLabel: String? = null,
    override val duration: SnackbarDuration = SnackbarDuration.Short,
) : SnackbarVisuals {
    override val withDismissAction: Boolean = false
}

suspend fun SnackbarHostState.feedback(message: String, kind: FeedbackKind, action: String? = null): SnackbarResult {
    currentSnackbarData?.dismiss()
    return showSnackbar(FeedbackVisuals(message, kind, action))
}

suspend fun SnackbarHostState.success(message: String) = feedback(message, FeedbackKind.SUCCESS)
suspend fun SnackbarHostState.error(message: String) = feedback(message, FeedbackKind.ERROR)

/** Snackbar whose icon and colour say what kind of outcome it reports. */
@Composable
fun FeedbackSnackbar(data: SnackbarData) {
    val visuals = data.visuals as? FeedbackVisuals
    val dark = MaterialTheme.colorScheme.inverseSurface
    // The snackbar sits on the inverse surface, so status tints are picked for that background.
    val onDark = dark.luminance() < 0.5f
    val (icon, tint) = when (visuals?.kind) {
        FeedbackKind.SUCCESS -> Icons.Filled.CheckCircle to if (onDark) Color(0xFF7BE0A5) else Color(0xFF1E8E4E)
        FeedbackKind.ERROR -> Icons.Filled.Error to if (onDark) Color(0xFFFF9E97) else Color(0xFFC62828)
        FeedbackKind.WARNING -> Icons.Filled.Warning to if (onDark) Color(0xFFFFC768) else Color(0xFFB26B00)
        else -> Icons.Filled.Info to MaterialTheme.colorScheme.inversePrimary
    }
    val appear = remember { Animatable(0.85f) }
    val motion = LocalMotionEnabled.current
    LaunchedEffect(data) { if (motion) appear.animateTo(1f, spring(Spring.DampingRatioMediumBouncy)) else appear.snapTo(1f) }
    Snackbar(
        modifier = Modifier.padding(12.dp).graphicsLayer { scaleX = appear.value; scaleY = appear.value },
        containerColor = dark,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        actionContentColor = MaterialTheme.colorScheme.inversePrimary,
        action = data.visuals.actionLabel?.let { label ->
            { TextButton(onClick = { data.performAction() }) { Text(label, color = MaterialTheme.colorScheme.inversePrimary) } }
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(Tokens.iconLabel))
            Spacer(Modifier.width(10.dp))
            Text(data.visuals.message, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Haptic ticks for confirmations; CONFIRM/REJECT exist from Android 11, older phones get a plain tick. */
class Haptics(private val view: android.view.View) {
    fun confirm() = view.performHapticFeedback(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY,
    )

    fun reject() = view.performHapticFeedback(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS,
    )

    fun tick() = view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
}

@Composable
fun rememberHaptics(): Haptics {
    val view = LocalView.current
    return remember(view) { Haptics(view) }
}

/**
 * Items rise and fade in the first time they scroll into view; [index] staggers the first screenful.
 * With system animations off the item simply appears.
 */
@Composable
fun Modifier.revealOnScroll(index: Int = 0): Modifier {
    val motion = LocalMotionEnabled.current
    if (!motion) return this
    val offset = with(LocalDensity.current) { 18.dp.toPx() }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(durationMillis = 320, delayMillis = (index.coerceAtMost(8)) * 35))
    }
    return graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * offset
    }
}
