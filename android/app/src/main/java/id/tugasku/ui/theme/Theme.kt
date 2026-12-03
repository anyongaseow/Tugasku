package id.tugasku.ui.theme

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.tugasku.data.AppSettings
import id.tugasku.data.ThemeMode

/**
 * The owner's palette: forest (#3B5249) carries actions and the active tab, green (#519872) marks
 * work in progress and success, sage (#A4B494, #BEC5AD) tints the page and containers, and plum
 * (#34252F) is the text. Red and amber stay reserved for overdue and needs-attention.
 */
private val Forest = Color(0xFF3B5249)
private val Green = Color(0xFF519872)
private val Sage = Color(0xFFA4B494)
private val SageLight = Color(0xFFBEC5AD)
private val Plum = Color(0xFF34252F)

internal val LightScheme = lightColorScheme(
    primary = Forest,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE5D3),
    onPrimaryContainer = Color(0xFF1F2D27),
    inversePrimary = Sage,
    secondary = Green,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE4EADB),
    onSecondaryContainer = Plum,
    tertiary = Green,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDCEDE2),
    onTertiaryContainer = Color(0xFF173826),
    background = Color(0xFFF4F6EF),
    onBackground = Plum,
    surface = Color(0xFFF4F6EF),
    onSurface = Plum,
    surfaceVariant = Color(0xFFE4EADB),
    onSurfaceVariant = Color(0xFF5E5560),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFEFF2E9),
    surfaceContainer = Color(0xFFE9EDE2),
    surfaceContainerHigh = Color(0xFFE3E8DB),
    surfaceContainerHighest = Color(0xFFDCE2D3),
    inverseSurface = Forest,
    inverseOnSurface = Color.White,
    outline = Color(0xFF7A8274),
    outlineVariant = Color(0xFFD5DCCB),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
)

internal val DarkScheme = darkColorScheme(
    primary = Sage,
    onPrimary = Color(0xFF1E2B24),
    primaryContainer = Forest,
    onPrimaryContainer = Color(0xFFDCE5CF),
    inversePrimary = Forest,
    secondary = Color(0xFF7CC29B),
    onSecondary = Color(0xFF0F2C1C),
    secondaryContainer = Color(0xFF2E3B33),
    onSecondaryContainer = Color(0xFFDCE5CF),
    tertiary = Color(0xFF7CC29B),
    onTertiary = Color(0xFF0F2C1C),
    tertiaryContainer = Color(0xFF24442F),
    onTertiaryContainer = Color(0xFFC6EBD3),
    background = Color(0xFF171416),
    onBackground = Color(0xFFEEF0E8),
    surface = Color(0xFF171416),
    onSurface = Color(0xFFEEF0E8),
    surfaceVariant = Color(0xFF3A3338),
    onSurfaceVariant = Color(0xFFC4C9B8),
    surfaceContainerLowest = Color(0xFF110F10),
    surfaceContainerLow = Color(0xFF1D191C),
    surfaceContainer = Color(0xFF221D21),
    surfaceContainerHigh = Color(0xFF2A2429),
    surfaceContainerHighest = Color(0xFF352E33),
    inverseSurface = SageLight,
    inverseOnSurface = Plum,
    outline = Color(0xFF8F9784),
    outlineVariant = Color(0xFF3F383D),
    error = Color(0xFFF2A49C),
    onError = Color(0xFF5F0B0B),
    errorContainer = Color(0xFF7A1D1D),
    onErrorContainer = Color(0xFFFDE2E1),
)

@Immutable
data class StatusColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val onDangerContainer: Color,
)

/** Success is a darker step of the palette green so small text on its 10% tint still reaches 4.5:1. */
private val LightStatus = StatusColors(
    success = Color(0xFF33704F), onSuccess = Color.White,
    successContainer = Color(0xFFDCEDE2), onSuccessContainer = Color(0xFF173826),
    warning = Color(0xFF8A5A00), onWarning = Color.White,
    warningContainer = Color(0xFFF6E7C8), onWarningContainer = Color(0xFF3D2800),
    danger = Color(0xFFB3261E), dangerContainer = Color(0xFFF9DEDC), onDangerContainer = Color(0xFF410E0B),
)

private val DarkStatus = StatusColors(
    success = Color(0xFF8FD1A8), onSuccess = Color(0xFF00391B),
    successContainer = Color(0xFF1F4430), onSuccessContainer = Color(0xFFC6EBD3),
    warning = Color(0xFFE8B85C), onWarning = Color(0xFF412800),
    warningContainer = Color(0xFF5C3B00), onWarningContainer = Color(0xFFFFE2B0),
    danger = Color(0xFFF2A49C), dangerContainer = Color(0xFF7A1D1D), onDangerContainer = Color(0xFFFDE2E1),
)

val LocalStatusColors = staticCompositionLocalOf { LightStatus }

/** False when the user turned animations off in system settings; motion then jumps to its end state. */
val LocalMotionEnabled = staticCompositionLocalOf { true }

object Tokens {
    val status: StatusColors
        @Composable get() = LocalStatusColors.current

    /** Icon sizes match the line height of the text they sit beside. */
    val iconLabel: Dp = 20.dp
    val iconBody: Dp = 22.dp
    val iconMeta: Dp = 16.dp

    /** Spacing scale: inside a card, between cards, between sections. */
    val gapS: Dp = 8.dp
    val gapM: Dp = 12.dp
    val gapL: Dp = 24.dp
    val edge: Dp = 16.dp

    /** Raised cards sit on the tinted page background: white in light mode, one step up in dark mode. */
    val card: Color
        @Composable get() = if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) MaterialTheme.colorScheme.surfaceContainerLowest else MaterialTheme.colorScheme.surfaceContainerHigh

    val cardBorder: Color
        @Composable get() = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)

    /** Hint text, a step fainter than secondary text; the alphas are the lowest that keep 4.5:1. */
    val placeholder: Color
        @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) 0.85f else 0.7f)
}

/** Priority uses severity colours, not decoration: P1 urgent, P2 attention, P3 normal, P4 none. */
object PriorityColors {
    @Composable
    fun of(priority: Int, scheme: ColorScheme = MaterialTheme.colorScheme): Color = when (priority) {
        1 -> LocalStatusColors.current.danger
        2 -> LocalStatusColors.current.warning
        3 -> scheme.primary
        else -> scheme.outline
    }
}

private fun TextStyle.tight(size: TextUnit, line: TextUnit, tracking: Float, weight: FontWeight? = null) =
    copy(fontSize = size, lineHeight = line, letterSpacing = tracking.em, fontWeight = weight ?: fontWeight)

/**
 * Four clear levels: screen title (headlineSmall), section title (titleMedium), item title
 * (titleSmall / bodyLarge), and supporting text (bodySmall / labels) in the muted colour.
 */
private fun tightTypography(): Typography {
    val base = Typography()
    return Typography(
        displaySmall = base.displaySmall.tight(34.sp, 40.sp, -0.02f, FontWeight.SemiBold),
        headlineMedium = base.headlineMedium.tight(28.sp, 34.sp, -0.02f, FontWeight.SemiBold),
        headlineSmall = base.headlineSmall.tight(24.sp, 30.sp, -0.015f, FontWeight.SemiBold),
        titleLarge = base.titleLarge.tight(20.sp, 26.sp, -0.012f, FontWeight.SemiBold),
        titleMedium = base.titleMedium.tight(17.sp, 22.sp, -0.006f, FontWeight.SemiBold),
        titleSmall = base.titleSmall.tight(15.sp, 20.sp, -0.003f, FontWeight.SemiBold),
        bodyLarge = base.bodyLarge.tight(16.sp, 22.sp, -0.006f),
        bodyMedium = base.bodyMedium.tight(14.sp, 20.sp, -0.003f),
        bodySmall = base.bodySmall.tight(13.sp, 18.sp, 0f),
        labelLarge = base.labelLarge.tight(14.sp, 20.sp, -0.003f, FontWeight.SemiBold),
        labelMedium = base.labelMedium.tight(12.sp, 16.sp, 0f, FontWeight.Medium),
        labelSmall = base.labelSmall.tight(11.sp, 16.sp, 0.005f, FontWeight.Medium),
    )
}

@Composable
fun TugaskuTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val dark = when (settings.theme) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val motion = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
    CompositionLocalProvider(
        LocalStatusColors provides if (dark) DarkStatus else LightStatus,
        LocalMotionEnabled provides motion,
    ) {
        MaterialTheme(
            colorScheme = if (dark) DarkScheme else LightScheme,
            typography = remember { tightTypography() },
            content = content,
        )
    }
}
