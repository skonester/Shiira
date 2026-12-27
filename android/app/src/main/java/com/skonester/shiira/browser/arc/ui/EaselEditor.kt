package com.skonester.shiira.browser.arc.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.ArrowOutward
import androidx.compose.material.icons.outlined.AutoFixNormal
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FitScreen
import androidx.compose.material.icons.outlined.FlipToFront
import androidx.compose.material.icons.outlined.FormatColorFill
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PanToolAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TextDecrease
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.TextIncrease
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.EASEL_BACKGROUND
import com.skonester.shiira.browser.arc.EASEL_COLORS
import com.skonester.shiira.browser.arc.EaselItem
import com.skonester.shiira.browser.arc.EaselType
import com.skonester.shiira.browser.arc.NoteDocument
import com.skonester.shiira.browser.arc.Notes
import com.skonester.shiira.browser.arc.fitEasel
import com.skonester.shiira.browser.arc.newArcId
import com.skonester.shiira.browser.arc.summary
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor
import com.skonester.shiira.browser.viewmodel.*
import java.io.File
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun EaselEditor(document: NoteDocument, viewModel: BrowserViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val notes = viewModel.notes
    val density = LocalDensity.current.density
    val history by notes.history.collectAsStateWithLifecycle()
    val items = document.easel.items
    val state = remember(document.id) {
        EaselState(
            startView = document.easel.view,
            items = { notes.current.value?.easel?.items.orEmpty() },
            onItems = { notes.changeItems(it) },
            onView = { view -> notes.update { it.copy(easel = it.easel.copy(view = view)) } }
        )
    }
    val painter = remember(document.id) { EaselPainter() }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    // Pictures are read once each, away from the main thread.
    val pictures = remember(document.id) { mutableStateMapOf<String, Bitmap>() }
    val pictureNames = remember(items) { items.mapNotNull { it.image }.distinct() }
    LaunchedEffect(document.id, pictureNames) {
        for (name in pictureNames.filterNot { it in pictures }) {
            val file = notes.picture(name) ?: continue
            withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(file.path) }.getOrNull() }?.let { pictures[name] = it }
        }
    }
    LaunchedEffect(items, state.selectedId) {
        if (state.selectedId != null && items.none { it.id == state.selectedId }) state.selectedId = null
    }

    var showMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val close = { notes.close() }
    BackHandler { if (state.selectedId != null) state.selectedId = null else close() }

    // In the middle of what is on screen, and no wider than most of it.
    fun place(added: Notes.AddedPicture) {
        val screenWidth = canvasSize.width / density
        val width = minOf(added.width.toFloat(), max(80f, screenWidth * 0.7f) / state.view.zoom)
        val height = width * added.height / added.width
        val centerX = (screenWidth / 2f - state.view.x) / state.view.zoom
        val centerY = (canvasSize.height / density / 2f - state.view.y) / state.view.zoom
        state.add(
            EaselItem(
                newArcId("e"), EaselType.IMAGE, centerX - width / 2f, centerY - height / 2f, width, height,
                image = added.name, sourceUrl = added.sourceUrl, sourceTitle = added.sourceTitle
            )
        )
    }
    val arrival by notes.arrival.collectAsStateWithLifecycle()
    LaunchedEffect(arrival, canvasSize) {
        val added = arrival?.takeIf { it.noteId == document.id && canvasSize.width > 0 } ?: return@LaunchedEffect
        notes.placed(added)
        place(added)
    }

    val cannotAdd = stringResource(R.string.arc_easel_picture_failed)
    val picturePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { source ->
        if (source == null) return@rememberLauncherForActivityResult
        scope.launch {
            val added = notes.addPicture(source)
            if (added == null || added.noteId != notes.current.value?.id) {
                viewModel.showSnackbar(cannotAdd)
                return@launch
            }
            place(added)
        }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { target ->
        val shown = notes.current.value?.easel?.items
        if (target != null && shown != null) viewModel.saveNoteFile(target) { EaselPainter.export(shown) { pictures[it] } }
    }

    Column(
        Modifier.fillMaxSize().background(expressiveCanvasColor()).windowInsetsPadding(WindowInsets.safeDrawing).testTag("arc_easel_editor")
    ) {
        NoteTopBar(title = document.title, onTitle = { title -> notes.update { it.copy(title = title) } }, onBack = close) {
            if (history.undo.isNotEmpty()) {
                SmallIconButton(Icons.AutoMirrored.Outlined.Undo, stringResource(R.string.undo), { notes.undo() }, "arc_easel_undo")
            }
            if (history.redo.isNotEmpty()) {
                SmallIconButton(Icons.AutoMirrored.Outlined.Redo, stringResource(R.string.arc_easel_redo), { notes.redo() }, "arc_easel_redo")
            }
            SmallIconButton(Icons.Outlined.MoreVert, stringResource(R.string.cd_more_options), { showMenu = true }, "arc_note_menu")
        }
        EaselCanvas(
            items = items,
            state = state,
            painter = painter,
            picture = { pictures[it] },
            onSize = { canvasSize = it },
            onUndo = { notes.undo() },
            onRedo = { notes.redo() },
            modifier = Modifier.weight(1f).fillMaxWidth()
        )
        EaselOptions(state, state.selected ?: items.firstOrNull { it.id == state.selectedId }, painter) { viewModel.openLinkFromNote(it) }
        EaselTools(state) {
            picturePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }

    state.textEntry?.let { entry ->
        EaselTextDialog(entry, onDismiss = { state.textEntry = null }) { text ->
            state.textEntry = null
            val existing = entry.item
            if (existing != null) {
                if (text.isBlank()) state.deleteSelected() else state.replaceSelected { painter.fitted(it.copy(text = text)) }
            } else if (text.isNotBlank()) {
                val isNote = entry.type == EaselType.NOTE
                state.add(
                    painter.fitted(
                        EaselItem(
                            newArcId("e"), entry.type, entry.x, entry.y,
                            width = if (isNote) 180f else 240f, height = if (isNote) 140f else 48f,
                            color = if (isNote && state.color == "cyan") "yellow" else state.color, text = text
                        )
                    )
                )
            }
        }
    }

    val shownTitle = noteTitle(document.summary())
    if (showMenu) {
        MenuSheet(title = shownTitle, onDismiss = { showMenu = false }) {
            MenuRow(Icons.Outlined.FitScreen, stringResource(R.string.arc_easel_fit), "arc_easel_fit") {
                showMenu = false
                state.view = fitEasel(items, canvasSize.width / density, canvasSize.height / density)
                state.endTransform()
            }
            if (items.isNotEmpty()) {
                MenuRow(Icons.Outlined.Share, stringResource(R.string.arc_easel_share), "arc_easel_share") {
                    showMenu = false
                    scope.launch { sharePicture(context, document.fileName, items) { pictures[it] } }
                }
                MenuRow(Icons.Outlined.FileDownload, stringResource(R.string.arc_easel_save), "arc_easel_save") {
                    showMenu = false
                    runCatching { filePicker.launch("${document.fileName}.png") }
                }
            }
            MenuRow(Icons.Outlined.DeleteOutline, stringResource(R.string.arc_easel_delete), "arc_note_delete", isDestructive = true) {
                showMenu = false
                confirmDelete = true
            }
        }
    }
    if (confirmDelete) {
        DeleteNoteDialog(shownTitle, onDismiss = { confirmDelete = false }) {
            confirmDelete = false
            notes.delete(document.id)
        }
    }
}

private suspend fun sharePicture(context: Context, name: String, items: List<EaselItem>, picture: (String) -> Bitmap?) {
    val shared = withContext(Dispatchers.IO) {
        runCatching {
            // Only the picture being shared is kept.
            val folder = File(context.cacheDir, "shared_notes").apply { deleteRecursively(); mkdirs() }
            val file = File(folder, "$name.png")
            file.writeBytes(EaselPainter.export(items, picture))
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()
    } ?: return
    val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, shared)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = android.content.ClipData.newRawUri(null, shared)
    runCatching { context.startActivity(Intent.createChooser(send, null)) }
}

@Composable
internal fun EaselCanvas(
    items: List<EaselItem>,
    state: EaselState,
    painter: EaselPainter,
    picture: (String) -> Bitmap?,
    onSize: (IntSize) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    modifier: Modifier
) {
    val focus = remember { FocusRequester() }
    val label = stringResource(R.string.arc_easel_canvas) + ", " + pluralStringResource(R.plurals.arc_easel_items, items.size, items.size)
    Box(modifier.clipToBounds().background(Color(EASEL_BACKGROUND)).onSizeChanged(onSize)) {
        Canvas(
            Modifier
                .fillMaxSize()
                .focusRequester(focus)
                .onKeyEvent { handleKey(it, state, onUndo, onRedo) }
                .focusable()
                .pointerInput(state) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        // Also puts the keyboard away if the title was being edited.
                        runCatching { focus.requestFocus() }
                        var isTransforming = false
                        state.begin(down.position / density)
                        while (true) {
                            val event = awaitPointerEvent()
                            val fingers = event.changes.count { it.pressed }
                            if (fingers > 1 && !isTransforming) {
                                isTransforming = true
                                state.cancel()
                            }
                            if (isTransforming) {
                                val center = event.calculateCentroid(useCurrent = false)
                                if (center.isSpecified) {
                                    state.transform(center / density, event.calculatePan() / density, event.calculateZoom())
                                }
                            } else {
                                event.changes.firstOrNull { it.id == down.id }?.let { change ->
                                    change.historical.forEach { state.move(it.position / density) }
                                    state.move(change.position / density)
                                }
                            }
                            event.changes.forEach { it.consume() }
                            if (fingers == 0) break
                        }
                        if (isTransforming) state.endTransform() else state.end()
                    }
                }
                .semantics { contentDescription = label }
                .testTag("arc_easel_canvas")
        ) {
            val draft = state.draft
            val view = state.view
            val native = drawContext.canvas.nativeCanvas
            val saved = native.save()
            native.scale(density, density)
            native.translate(view.x, view.y)
            native.scale(view.zoom, view.zoom)
            val shown = items.filterNot { it.id in state.erased }.map { if (it.id == draft?.id) draft else it }
            painter.draw(native, shown, picture)
            if (draft != null && shown.none { it.id == draft.id }) painter.draw(native, draft, picture)
            if (state.strokePoints > 0) {
                painter.drawStroke(native, state.strokePath, EASEL_COLORS.getValue(state.color), state.strokeWidth)
            }
            native.restoreToCount(saved)
            shown.firstOrNull { it.id == state.selectedId }?.let { drawSelection(it, state) }
        }
        if (items.isEmpty() && state.draft == null && state.strokePoints == 0) {
            Text(
                text = stringResource(R.string.arc_easel_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.6f),
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center).padding(40.dp)
            )
        }
    }
}

private fun DrawScope.drawSelection(item: EaselItem, state: EaselState) {
    val view = state.view
    fun screen(x: Float, y: Float) = Offset((x * view.zoom + view.x) * density, (y * view.zoom + view.y) * density)
    val margin = 4.dp.toPx()
    val from = screen(item.left, item.top) - Offset(margin, margin)
    val to = screen(item.right, item.bottom) + Offset(margin, margin)
    drawRect(
        Color.White, from, Size(to.x - from.x, to.y - from.y),
        style = Stroke(1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
    )
    val corner = screen(item.x + item.width, item.y + item.height)
    drawCircle(Color.White, 8.dp.toPx(), corner)
    drawCircle(Color(EASEL_BACKGROUND), 5.dp.toPx(), corner)
}

private fun handleKey(event: KeyEvent, state: EaselState, onUndo: () -> Unit, onRedo: () -> Unit): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    when {
        event.isCtrlPressed && event.key == Key.Z -> if (event.isShiftPressed) onRedo() else onUndo()
        event.isCtrlPressed && event.key == Key.Y -> onRedo()
        state.selectedId != null && (event.key == Key.Delete || event.key == Key.Backspace) -> state.deleteSelected()
        else -> return false
    }
    return true
}

@Composable
private fun EaselTools(state: EaselState, onPicture: () -> Unit) {
    val tools = listOf(
        Triple(EaselTool.SELECT, Icons.Outlined.PanToolAlt, R.string.arc_easel_select),
        Triple(EaselTool.PEN, Icons.Outlined.Gesture, R.string.arc_easel_pen),
        Triple(EaselTool.ERASER, Icons.Outlined.AutoFixNormal, R.string.arc_easel_eraser),
        Triple(EaselTool.TEXT, Icons.Outlined.TextFields, R.string.arc_easel_text),
        Triple(EaselTool.NOTE, Icons.AutoMirrored.Outlined.StickyNote2, R.string.arc_easel_note),
        Triple(EaselTool.RECT, Icons.Outlined.CropSquare, R.string.arc_easel_rect),
        Triple(EaselTool.ELLIPSE, Icons.Outlined.Circle, R.string.arc_easel_ellipse),
        Triple(EaselTool.ARROW, Icons.Outlined.ArrowOutward, R.string.arc_easel_arrow)
    )
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        tools.forEach { (tool, icon, label) ->
            ToolButton(icon, stringResource(label), "arc_easel_${tool.name.lowercase()}", state.tool == tool) {
                state.tool = tool
                if (tool != EaselTool.SELECT) state.selectedId = null
            }
        }
        ToolButton(Icons.Outlined.AddPhotoAlternate, stringResource(R.string.arc_easel_picture), "arc_easel_picture", onClick = onPicture)
    }
}

/** Colours and sizes for the tool in use, or for the selected item. */
@Composable
private fun EaselOptions(state: EaselState, selected: EaselItem?, painter: EaselPainter, onOpenPage: (String) -> Unit) {
    val canColor = if (selected != null) selected.type != EaselType.IMAGE else state.tool != EaselTool.SELECT && state.tool != EaselTool.ERASER
    if (selected == null && !canColor) return
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selected != null) {
            selected.sourceUrl?.let { address ->
                ToolButton(Icons.AutoMirrored.Outlined.OpenInNew, stringResource(R.string.arc_easel_open_page), "arc_easel_open_page") { onOpenPage(address) }
            }
            if (selected.type.hasText) {
                ToolButton(Icons.Outlined.Edit, stringResource(R.string.arc_easel_edit_text), "arc_easel_edit_text") {
                    state.textEntry = EaselTextEntry(selected.type, selected.x, selected.y, selected)
                }
                ToolButton(Icons.Outlined.TextDecrease, stringResource(R.string.arc_easel_text_smaller), "arc_easel_text_smaller") {
                    state.replaceSelected { painter.fitted(it.copy(textSize = (it.textSize / 1.25f).coerceAtLeast(8f))) }
                }
                ToolButton(Icons.Outlined.TextIncrease, stringResource(R.string.arc_easel_text_larger), "arc_easel_text_larger") {
                    state.replaceSelected { painter.fitted(it.copy(textSize = (it.textSize * 1.25f).coerceAtMost(160f))) }
                }
            }
            ToolButton(Icons.Outlined.DeleteOutline, stringResource(R.string.arc_easel_remove), "arc_easel_remove") { state.deleteSelected() }
            ToolButton(Icons.Outlined.ContentCopy, stringResource(R.string.arc_easel_duplicate), "arc_easel_duplicate") { state.duplicateSelected() }
            ToolButton(Icons.Outlined.FlipToFront, stringResource(R.string.arc_easel_front), "arc_easel_front") { state.bringToFront() }
            if (selected.type == EaselType.RECT || selected.type == EaselType.ELLIPSE) {
                ToolButton(Icons.Outlined.FormatColorFill, stringResource(R.string.arc_easel_fill), "arc_easel_fill", selected.filled) {
                    state.replaceSelected { it.copy(filled = !it.filled) }
                }
            }
        }
        if (canColor) {
            val hasStroke = if (selected != null) !selected.type.hasText && !selected.filled else state.tool != EaselTool.TEXT && state.tool != EaselTool.NOTE
            if (hasStroke) {
                val width = selected?.strokeWidth ?: state.strokeWidth
                listOf(3f to R.string.arc_easel_thin, 6f to R.string.arc_easel_medium, 12f to R.string.arc_easel_thick).forEach { (size, label) ->
                    // Files from the desktop use thinner lines, which count as thin here.
                    val isOn = if (size == 3f) width < 4.5f else if (size == 6f) width in 4.5f..9f else width > 9f
                    Dot(MaterialTheme.colorScheme.onSurface, 6 + size.toInt(), stringResource(label), isOn, "arc_easel_width_${size.toInt()}") {
                        if (selected != null) state.replaceSelected { it.copy(strokeWidth = size) } else state.strokeWidth = size
                    }
                }
            }
            val names = colorNames()
            EASEL_COLORS.forEach { (name, value) ->
                Dot(Color(value), 24, names.getValue(name), (selected?.color ?: state.color) == name, "arc_easel_color_$name") {
                    state.color = name
                    if (selected != null) state.replaceSelected { it.copy(color = name) }
                }
            }
        }
    }
}

@Composable
private fun colorNames(): Map<String, String> = mapOf(
    "cyan" to stringResource(R.string.arc_color_cyan),
    "pink" to stringResource(R.string.arc_color_pink),
    "yellow" to stringResource(R.string.arc_color_yellow),
    "green" to stringResource(R.string.arc_color_green),
    "white" to stringResource(R.string.arc_color_white),
    "purple" to stringResource(R.string.arc_color_purple)
)

@Composable
private fun Dot(color: Color, size: Int, description: String, isOn: Boolean, testTag: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = description; selected = isOn }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        if (isOn) Box(Modifier.size(36.dp).border(2.dp, MaterialTheme.colorScheme.primary, CircleShape))
        Box(Modifier.size(size.dp).clip(CircleShape).background(color))
    }
}

@Composable
private fun EaselTextDialog(entry: EaselTextEntry, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(entry.item?.text.orEmpty()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (entry.type == EaselType.NOTE) R.string.arc_easel_note else R.string.arc_easel_text)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(20_000) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp, max = 240.dp).focusRequester(focus).testTag("arc_easel_text_input")
            )
        },
        confirmButton = {
            Button(onClick = { onSave(text.trimEnd()) }, modifier = Modifier.testTag("arc_easel_text_save")) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
