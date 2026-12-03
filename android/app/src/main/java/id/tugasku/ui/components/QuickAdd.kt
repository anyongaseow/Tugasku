@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package id.tugasku.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import id.tugasku.R
import id.tugasku.core.Dates
import id.tugasku.data.Repository
import id.tugasku.domain.parser.ParsedTask
import id.tugasku.domain.parser.QuickAddParser
import id.tugasku.domain.parser.Token
import id.tugasku.domain.parser.TokenType
import id.tugasku.ui.theme.LocalMotionEnabled
import id.tugasku.ui.theme.PriorityColors
import id.tugasku.ui.theme.Tokens
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime

const val MAX_TITLE = 500

/** Recognised words share the brand colour; only priority is tinted, by its severity. */
@Composable
fun tokenColor(type: TokenType, parsed: ParsedTask): Color = when (type) {
    TokenType.PRIORITY -> PriorityColors.of(parsed.priority ?: 4)
    else -> MaterialTheme.colorScheme.primary
}

private class TokenHighlight(private val tokens: List<Token>, private val colors: Map<TokenType, Color>) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val styled = buildAnnotatedString {
            append(text.text)
            for (t in tokens) {
                if (t.end <= text.length) {
                    addStyle(SpanStyle(color = colors.getValue(t.type), fontWeight = FontWeight.SemiBold), t.start, t.end)
                }
            }
        }
        return TransformedText(styled, OffsetMapping.Identity)
    }
}

/**
 * Validation for a quick-add line. Errors block saving; warnings let the save through but say
 * what will happen (a past date lands in Overdue, an unknown #project gets created).
 */
@Composable
fun quickAddStatus(parsed: ParsedTask, text: String, submitted: Boolean, projectMissing: Boolean): FieldStatus {
    val today = LocalDate.now()
    val start = parsed.startDate
    val time = parsed.startTime
    return when {
        text.length > MAX_TITLE -> FieldStatus.Error(stringResource(R.string.error_title_too_long, MAX_TITLE))
        submitted && parsed.title.isBlank() -> FieldStatus.Error(stringResource(R.string.error_title_empty))
        start != null && start < today -> FieldStatus.Warning(stringResource(R.string.warning_date_past))
        start == today && time != null && time < LocalTime.now() && parsed.rrule == null ->
            FieldStatus.Warning(stringResource(R.string.warning_time_past))
        projectMissing && parsed.project != null -> FieldStatus.Warning(stringResource(R.string.will_create_project, parsed.project))
        else -> FieldStatus.Normal
    }
}

@Composable
fun QuickAddField(
    text: String,
    onText: (String) -> Unit,
    parsed: ParsedTask,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    status: FieldStatus = FieldStatus.Normal,
    saved: Boolean = false,
    shake: Int = 0,
    focus: FocusRequester = remember { FocusRequester() },
) {
    val colors = TokenType.entries.associateWith { tokenColor(it, parsed) }
    val motion = LocalMotionEnabled.current
    val offset = remember { Animatable(0f) }
    LaunchedEffect(shake) {
        if (shake == 0 || !motion) return@LaunchedEffect
        for (x in listOf(10f, -8f, 6f, -4f, 0f)) offset.animateTo(x, tween(45))
    }
    AppTextField(
        value = text,
        // A hardware Enter key inserts a newline instead of firing the IME action, so treat it as submit.
        onValueChange = { value ->
            if ('\n' in value) {
                onText(value.replace("\n", ""))
                onSubmit()
            } else {
                onText(value)
            }
        },
        modifier = modifier.graphicsLayer { translationX = offset.value * density },
        placeholder = stringResource(R.string.quick_add_hint),
        status = status,
        singleLine = false,
        focusRequester = focus,
        visualTransformation = TokenHighlight(parsed.tokens, colors),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onSubmit() }),
        trailingIcon = { SendButton(enabled = text.isNotBlank() && status !is FieldStatus.Error, saved = saved, onClick = onSubmit) },
    )
}

/** Send morphs into a green tick for a moment after saving, then back. */
@Composable
private fun SendButton(enabled: Boolean, saved: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.88f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "sendPress")
    FilledIconButton(
        onClick = onClick,
        enabled = enabled || saved,
        interactionSource = interaction,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = if (saved) Tokens.status.success else MaterialTheme.colorScheme.primary,
            contentColor = if (saved) Tokens.status.onSuccess else MaterialTheme.colorScheme.onPrimary,
        ),
        modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        AnimatedContent(
            targetState = saved,
            transitionSpec = { (scaleIn(spring(Spring.DampingRatioMediumBouncy)) + fadeIn()) togetherWith (scaleOut() + fadeOut()) },
            label = "sendIcon",
        ) { ok ->
            if (ok) {
                Icon(Icons.Filled.Check, stringResource(R.string.task_saved), Modifier.size(Tokens.iconLabel))
            } else {
                Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.save), Modifier.size(Tokens.iconLabel))
            }
        }
    }
}

/** Chips summarise what the parser understood; tapping one tells it to treat those words as title text. */
@Composable
fun ParsedChips(parsed: ParsedTask, onIgnore: (Token) -> Unit) {
    AnimatedVisibility(parsed.tokens.isNotEmpty(), enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
            for (t in parsed.tokens) {
                key(t.start, t.type) {
                    InputChip(
                        selected = false,
                        onClick = { onIgnore(t) },
                        label = { Text(describe(t, parsed), style = MaterialTheme.typography.labelLarge) },
                        trailingIcon = { Icon(Icons.Filled.Close, stringResource(R.string.cd_ignore_token), Modifier.size(Tokens.iconMeta)) },
                        modifier = Modifier.revealOnScroll(),
                    )
                }
            }
        }
    }
}

@Composable
private fun describe(t: Token, parsed: ParsedTask): String = when (t.type) {
    TokenType.DATE -> parsed.startDate?.let { dateLabel(it) } ?: t.text
    TokenType.TIME -> buildString {
        parsed.startTime?.let { append(Dates.formatTime(it)) }
        parsed.durationMinutes?.let { append(" · ").append(it).append(" min") }
    }.ifEmpty { t.text }
    TokenType.RECURRENCE -> stringResource(R.string.repeat_prefix, t.text.trim())
    TokenType.PROJECT -> "#" + (parsed.project ?: t.text)
    TokenType.LABEL -> t.text.trim()
    TokenType.PRIORITY -> t.text.uppercase()
    TokenType.SOMEDAY -> stringResource(R.string.someday)
}

/** Shared quick-add state used by the in-app sheet and the widget activity. */
class QuickAddState {
    var text by mutableStateOf("")
    var ignored by mutableStateOf(setOf<String>())
    var submitted by mutableStateOf(false)
    var shake by mutableIntStateOf(0)
    var lastSaved by mutableStateOf("")
    var savedTick by mutableIntStateOf(0)

    fun parse(today: LocalDate = LocalDate.now()): ParsedTask = QuickAddParser.parse(text, today, ignored = ignored)

    fun ignore(token: Token) {
        ignored = ignored + token.text.trim()
    }

    fun reset() {
        text = ""
        ignored = emptySet()
        submitted = false
    }
}

/**
 * Quick-add body: the field with its status line, the parsed chips, and a "Saved: ..." line that
 * fades in after each save so the user can keep adding without wondering whether it worked.
 */
@Composable
fun QuickAddContent(
    state: QuickAddState,
    projectExists: suspend (String) -> Boolean,
    showInboxHint: Boolean,
    onSave: (ParsedTask) -> Unit,
    focus: FocusRequester = remember { FocusRequester() },
) {
    val parsed = state.parse()
    val haptics = rememberHaptics()
    val projectMissing by produceState(false, parsed.project) {
        value = parsed.project?.let { !projectExists(it) } ?: false
    }
    val status = quickAddStatus(parsed, state.text, state.submitted, projectMissing)
    var saved by remember { mutableStateOf(false) }
    LaunchedEffect(state.savedTick) {
        if (state.savedTick == 0) return@LaunchedEffect
        saved = true
        delay(1400)
        saved = false
    }
    LaunchedEffect(Unit) { focus.requestFocus() }

    QuickAddField(
        text = state.text,
        onText = { state.text = it; state.submitted = false },
        parsed = parsed,
        status = status,
        saved = saved,
        shake = state.shake,
        focus = focus,
        onSubmit = {
            state.submitted = true
            if (parsed.title.isBlank() || state.text.length > MAX_TITLE) {
                state.shake++
                haptics.reject()
            } else {
                onSave(parsed)
                haptics.confirm()
                state.lastSaved = parsed.title
                state.savedTick++
                state.reset()
            }
        },
    )
    ParsedChips(parsed, state::ignore)
    AnimatedVisibility(saved, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            Icon(Icons.Filled.CheckCircle, null, tint = Tokens.status.success, modifier = Modifier.size(Tokens.iconMeta))
            Spacer(Modifier.width(6.dp))
            Text(
                stringResource(R.string.saved_named, state.lastSaved),
                style = MaterialTheme.typography.bodySmall,
                color = Tokens.status.success,
                maxLines = 1,
            )
        }
    }
    Text(
        stringResource(R.string.quick_add_examples),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp),
    )
    if (showInboxHint && parsed.project == null && parsed.startDate == null && !parsed.someday) {
        Text(
            stringResource(R.string.goes_to_inbox),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun QuickAddSheet(
    repository: Repository,
    defaultProjectId: String?,
    onDismiss: () -> Unit,
    onSubmit: (ParsedTask) -> Unit,
) {
    val state = remember { QuickAddState() }
    // Once text is typed a stray drag cannot close the sheet; the close button and Back still do.
    val sheet = rememberGuardedSheetState(state.text.isNotBlank())
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp).navigationBarsPadding().imePadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.new_task), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, stringResource(R.string.cancel)) }
            }
            Spacer(Modifier.height(8.dp))
            QuickAddContent(
                state = state,
                projectExists = repository::projectExists,
                showInboxHint = defaultProjectId == null,
                onSave = onSubmit,
            )
        }
    }
}
