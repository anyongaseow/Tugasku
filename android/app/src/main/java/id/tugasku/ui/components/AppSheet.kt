@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package id.tugasku.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import id.tugasku.R
import id.tugasku.ui.theme.Tokens

/**
 * The one pop-up shape for forms: title, scrolling body, and a footer that stays on screen with
 * Cancel and the confirming action side by side. Opens fully so nothing is half hidden.
 * While [keepOpen] is true (the form holds input) a downward drag cannot close it, so a stray
 * swipe never loses what was typed; Cancel, Back and the confirm action still close it.
 */
@Composable
fun AppSheet(
    title: String,
    onDismiss: () -> Unit,
    confirm: String? = null,
    confirmEnabled: Boolean = true,
    onConfirm: (() -> Unit)? = null,
    subtitle: String? = null,
    keepOpen: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberGuardedSheetState(keepOpen),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(Modifier.navigationBarsPadding().imePadding()) {
            Column(Modifier.padding(horizontal = Tokens.edge).padding(bottom = Tokens.gapM)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                subtitle?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                }
            }
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = Tokens.edge),
                verticalArrangement = Arrangement.spacedBy(Tokens.gapM),
                content = content,
            )
            if (confirm != null && onConfirm != null) {
                HorizontalDivider(Modifier.padding(top = Tokens.gapM), color = Tokens.cardBorder)
                Row(Modifier.fillMaxWidth().padding(Tokens.edge), horizontalArrangement = Arrangement.spacedBy(Tokens.gapM)) {
                    AppButton(stringResource(R.string.cancel), onClick = onDismiss, kind = ButtonKind.OUTLINED, modifier = Modifier.weight(1f))
                    AppButton(confirm, onClick = onConfirm, enabled = confirmEnabled, modifier = Modifier.weight(1f))
                }
            } else {
                androidx.compose.foundation.layout.Spacer(Modifier.padding(bottom = Tokens.edge))
            }
        }
    }
}

/** A labelled group inside a sheet: small muted heading, then its controls. */
@Composable
fun SheetSection(label: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Tokens.gapS)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

/** A fully expanded sheet state that refuses a drag-to-hide while [keepOpen] is true. */
@Composable
fun rememberGuardedSheetState(keepOpen: Boolean): SheetState {
    val guard by rememberUpdatedState(keepOpen)
    return rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { it != SheetValue.Hidden || !guard })
}
