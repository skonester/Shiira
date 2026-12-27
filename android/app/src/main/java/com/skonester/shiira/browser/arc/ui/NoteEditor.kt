package com.skonester.shiira.browser.arc.ui

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AddLink
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.LineKind
import com.skonester.shiira.browser.arc.NoteDocument
import com.skonester.shiira.browser.arc.cycleHeading
import com.skonester.shiira.browser.arc.editNote
import com.skonester.shiira.browser.arc.hostOf
import com.skonester.shiira.browser.arc.insertInNote
import com.skonester.shiira.browser.arc.linkInNoteAt
import com.skonester.shiira.browser.arc.markdown
import com.skonester.shiira.browser.arc.noteLineAt
import com.skonester.shiira.browser.arc.setLineKind
import com.skonester.shiira.browser.arc.summary
import com.skonester.shiira.browser.arc.toggleBold
import com.skonester.shiira.browser.arc.toggleDone
import com.skonester.shiira.browser.arc.toggleItalic
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor
import com.skonester.shiira.browser.viewmodel.*

@Composable
internal fun NoteEditor(document: NoteDocument, viewModel: BrowserViewModel) {
    val context = LocalContext.current
    // The field owns the text while it is open; the view model saves what it is given.
    var savedStart by rememberSaveable(document.id) { mutableIntStateOf(document.body.length) }
    var value by remember(document.id) {
        val at = savedStart.coerceIn(0, document.body.length)
        mutableStateOf(TextFieldValue(document.body, TextRange(at)))
    }
    fun change(next: TextFieldValue) {
        value = next
        savedStart = next.selection.min
        viewModel.notes.update { if (it.id == document.id) it.copy(body = next.text) else it }
    }
    val close = { viewModel.notes.close() }
    BackHandler { close() }

    var showMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { target ->
        val note = viewModel.notes.current.value
        if (target != null && note != null) viewModel.saveNoteFile(target) { note.markdown().toByteArray() }
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(document.id) { if (document.isBlank) runCatching { focus.requestFocus() } }

    Column(
        Modifier
            .fillMaxSize()
            .background(expressiveCanvasColor())
            .windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets.ime))
            .testTag("arc_note_editor")
    ) {
        NoteTopBar(
            title = document.title,
            onTitle = { title -> viewModel.notes.update { it.copy(title = title) } },
            onBack = close
        ) {
            SmallIconButton(Icons.Outlined.MoreVert, stringResource(R.string.cd_more_options), { showMenu = true }, "arc_note_menu")
        }
        NoteBody(value, ::change, focus, Modifier.weight(1f))
        linkInNoteAt(value.text, value.selection.start)?.takeIf { value.selection.collapsed }?.let { url ->
            AssistChip(
                onClick = { viewModel.openLinkFromNote(url) },
                label = { Text(stringResource(R.string.arc_note_open_link_fmt, hostOf(url))) },
                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.padding(horizontal = 14.dp).testTag("arc_note_open_link")
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        NoteToolbar(value, ::change, pageLink = viewModel.pageLinkForNote())
    }

    if (showMenu) {
        MenuSheet(title = noteTitle(document.summary()), onDismiss = { showMenu = false }) {
            MenuRow(Icons.Outlined.Share, stringResource(R.string.arc_note_share), "arc_note_share") {
                showMenu = false
                shareText(context, document.summary().heading, document.markdown())
            }
            MenuRow(Icons.Outlined.FileDownload, stringResource(R.string.arc_note_save_file), "arc_note_save_file") {
                showMenu = false
                runCatching { filePicker.launch("${document.fileName}.md") }
            }
            MenuRow(Icons.Outlined.DeleteOutline, stringResource(R.string.arc_note_delete), "arc_note_delete", isDestructive = true) {
                showMenu = false
                confirmDelete = true
            }
        }
    }
    if (confirmDelete) {
        DeleteNoteDialog(noteTitle(document.summary()), onDismiss = { confirmDelete = false }) {
            confirmDelete = false
            viewModel.notes.delete(document.id)
        }
    }
}

private fun shareText(context: Context, title: String, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text.take(100_000)).putExtra(Intent.EXTRA_SUBJECT, title)
    runCatching { context.startActivity(Intent.createChooser(send, null)) }
}

@Composable
private fun NoteBody(value: TextFieldValue, onChange: (TextFieldValue) -> Unit, focus: FocusRequester, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val transformation = remember(colors.onSurface, colors.primary) { NoteTransformation(colors.onSurface.copy(alpha = 0.45f), colors.primary) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val latest by rememberUpdatedState(value)
    val latestChange by rememberUpdatedState(onChange)
    val boxSize = with(LocalDensity.current) { 18.dp.toPx() }
    val touchRoom = with(LocalDensity.current) { 14.dp.toPx() }
    val hint = stringResource(R.string.arc_note_hint)
    val appStyle = MaterialTheme.typography.bodyLarge
    val textStyle = remember(appStyle, colors.onSurface) {
        // The app's fonts name one file for every weight, so bold would look regular. With only the
        // regular weight to choose from, Android makes a bold of its own.
        val regular = (appStyle.fontFamily as? FontListFontFamily)?.fonts?.firstOrNull { it.weight == FontWeight.Normal }
        appStyle.copy(
            color = colors.onSurface, fontSize = 17.sp, lineHeight = 27.sp,
            fontFamily = regular?.let { FontFamily(it) } ?: appStyle.fontFamily
        )
    }

    BoxWithConstraints(modifier) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            BasicTextField(
                value = value,
                onValueChange = { onChange(editNote(value, it)) },
                visualTransformation = transformation,
                onTextLayout = { layout = it },
                textStyle = textStyle,
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp)
                    .focusRequester(focus)
                    // A tap on a checkbox ticks it instead of moving the cursor there.
                    .pointerInput(transformation) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            val shown = layout ?: return@awaitEachGesture
                            val box = transformation.checkboxes.firstOrNull { box ->
                                checkboxBounds(shown, box, boxSize)?.inflate(touchRoom)?.contains(down.position) == true
                            } ?: return@awaitEachGesture
                            down.consume()
                            if (waitForUpOrCancellation(PointerEventPass.Initial)?.also { it.consume() } != null) {
                                ShiiraFeedback.selection()
                                latestChange(toggleDone(latest, box.line.start))
                            }
                        }
                    }
                    .drawBehind {
                        val shown = layout ?: return@drawBehind
                        transformation.checkboxes.forEach { box ->
                            checkboxBounds(shown, box, boxSize)?.let { bounds ->
                                drawCheckbox(bounds, box.line.kind == LineKind.DONE, colors.primary, colors.onPrimary, colors.onSurfaceVariant)
                            }
                        }
                    }
                    .semantics { contentDescription = hint }
                    .testTag("arc_note_body"),
                decorationBox = { field ->
                    Box {
                        if (value.text.isEmpty()) {
                            Text(hint, style = textStyle, color = colors.onSurfaceVariant)
                        }
                        field()
                    }
                }
            )
            // The empty part below the text also belongs to the note.
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = this@BoxWithConstraints.maxHeight / 2)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        onChange(value.copy(selection = TextRange(value.text.length)))
                        runCatching { focus.requestFocus() }
                    }
            )
        }
    }
}

/** Null while the text on screen is not yet the one the checkboxes were found in. */
private fun checkboxBounds(layout: TextLayoutResult, box: NoteCheckbox, size: Float): Rect? {
    val shown = layout.layoutInput.text
    if (!shown.startsWith(NoteTransformation.CHECKBOX_ROOM, box.shownAt)) return null
    val room = layout.getBoundingBox(box.shownAt)
    val line = layout.getLineForOffset(box.shownAt)
    // Level with the letters, which sit lower than the middle of the line.
    val middle = layout.getLineBaseline(line) - size * 0.36f
    return Rect(Offset(room.left + 1f, middle - size / 2f), Size(size, size))
}

private fun DrawScope.drawCheckbox(bounds: Rect, isDone: Boolean, fill: Color, tick: Color, outline: Color) {
    val corner = CornerRadius(bounds.width * 0.28f)
    if (!isDone) {
        drawRoundRect(outline, bounds.topLeft, bounds.size, corner, style = Stroke(1.6.dp.toPx()))
        return
    }
    drawRoundRect(fill, bounds.topLeft, bounds.size, corner)
    val path = Path().apply {
        moveTo(bounds.left + bounds.width * 0.26f, bounds.top + bounds.height * 0.53f)
        lineTo(bounds.left + bounds.width * 0.43f, bounds.top + bounds.height * 0.70f)
        lineTo(bounds.left + bounds.width * 0.75f, bounds.top + bounds.height * 0.33f)
    }
    drawPath(path, tick, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

@Composable
private fun NoteToolbar(value: TextFieldValue, onChange: (TextFieldValue) -> Unit, pageLink: String?) {
    val kind = noteLineAt(value.text, value.selection.min).kind
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ToolButton(Icons.Outlined.Checklist, stringResource(R.string.arc_note_checklist), "arc_tool_checklist", kind.isTask) {
            onChange(setLineKind(value, LineKind.TODO))
        }
        if (kind.isTask) {
            val isDone = kind == LineKind.DONE
            ToolButton(
                if (isDone) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                stringResource(if (isDone) R.string.arc_note_untick else R.string.arc_note_tick), "arc_tool_tick"
            ) { onChange(toggleDone(value, value.selection.min)) }
        }
        ToolButton(Icons.AutoMirrored.Outlined.FormatListBulleted, stringResource(R.string.arc_note_bullets), "arc_tool_bullets", kind == LineKind.BULLET) {
            onChange(setLineKind(value, LineKind.BULLET))
        }
        ToolButton(Icons.Outlined.FormatListNumbered, stringResource(R.string.arc_note_numbers), "arc_tool_numbers", kind == LineKind.NUMBER) {
            onChange(setLineKind(value, LineKind.NUMBER))
        }
        ToolButton(Icons.Outlined.FormatSize, stringResource(R.string.arc_note_heading), "arc_tool_heading", kind.isHeading) {
            onChange(cycleHeading(value))
        }
        ToolButton(Icons.Outlined.FormatBold, stringResource(R.string.arc_note_bold), "arc_tool_bold") { onChange(toggleBold(value)) }
        ToolButton(Icons.Outlined.FormatItalic, stringResource(R.string.arc_note_italic), "arc_tool_italic") { onChange(toggleItalic(value)) }
        if (pageLink != null) {
            ToolButton(Icons.Outlined.AddLink, stringResource(R.string.arc_note_page_link), "arc_tool_link") {
                onChange(insertInNote(value, pageLink))
            }
        }
    }
}

/** A button in the bar below a note or easel, lit while it applies. */
@Composable
internal fun ToolButton(icon: ImageVector, description: String, testTag: String, isOn: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(if (isOn) colors.primary.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(role = Role.Button) {
                ShiiraFeedback.selection()
                onClick()
            }
            .semantics { contentDescription = description }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = if (isOn) colors.primary else colors.onSurfaceVariant, modifier = Modifier.size(22.dp))
    }
}
