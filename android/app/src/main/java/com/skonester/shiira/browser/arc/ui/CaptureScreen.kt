package com.skonester.shiira.browser.arc.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.CropFrame
import com.skonester.shiira.browser.arc.CropGrip
import com.skonester.shiira.browser.arc.NoteKind
import com.skonester.shiira.browser.arc.PageCapture
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor
import com.skonester.shiira.browser.viewmodel.*
import kotlin.math.min
import kotlin.math.roundToInt

/** The page's picture with a frame to crop it, and what can be done with it. */
@Composable
internal fun CaptureScreen(capture: PageCapture, viewModel: BrowserViewModel) {
    val context = LocalContext.current
    var isChoosingEasel by remember(capture) { mutableStateOf(false) }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { target ->
        if (target != null) viewModel.saveCapture(capture, target)
    }
    BackHandler { if (capture.frame.isWhole) viewModel.closeCapture() else capture.frame = CropFrame() }

    Column(
        Modifier
            .fillMaxSize()
            .background(expressiveCanvasColor())
            // The page underneath must not get these touches.
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown() } }
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("arc_capture")
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            SmallIconButton(Icons.Outlined.Close, stringResource(R.string.cd_close), { viewModel.closeCapture() }, "arc_capture_close")
            Text(
                stringResource(R.string.arc_capture_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
            )
            if (!capture.frame.isWhole) {
                SmallIconButton(Icons.Outlined.CropFree, stringResource(R.string.arc_capture_whole), { capture.frame = CropFrame() }, "arc_capture_whole")
            }
        }
        CropArea(capture, Modifier.weight(1f).fillMaxWidth())
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            val action = Modifier.weight(1f)
            CaptureAction(Icons.Outlined.ContentCopy, stringResource(R.string.arc_capture_copy), "arc_capture_copy", action) { viewModel.copyCapture(capture) }
            CaptureAction(Icons.Outlined.Share, stringResource(R.string.arc_note_share), "arc_capture_share", action) { viewModel.shareCapture(context, capture) }
            CaptureAction(Icons.Outlined.FileDownload, stringResource(R.string.save), "arc_capture_save", action) {
                runCatching { filePicker.launch("${capture.fileName}.png") }
            }
            CaptureAction(Icons.Outlined.Brush, stringResource(R.string.arc_capture_easel), "arc_capture_easel", action) { isChoosingEasel = true }
        }
    }

    if (isChoosingEasel) {
        LaunchedEffect(Unit) { viewModel.loadNotes() }
        val saved by viewModel.notes.list.collectAsStateWithLifecycle()
        MenuSheet(title = stringResource(R.string.arc_capture_easel_title), onDismiss = { isChoosingEasel = false }) {
            MenuRow(Icons.Outlined.Add, stringResource(R.string.arc_new_easel), "arc_capture_new_easel") {
                isChoosingEasel = false
                viewModel.addCaptureToEasel(capture, null)
            }
            saved.filter { it.kind == NoteKind.EASEL }.take(20).forEach { easel ->
                MenuRow(Icons.Outlined.Brush, noteTitle(easel), "arc_capture_easel_${easel.id}") {
                    isChoosingEasel = false
                    viewModel.addCaptureToEasel(capture, easel.id)
                }
            }
        }
    }
}

@Composable
private fun CaptureAction(icon: ImageVector, label: String, testTag: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(vertical = 10.dp, horizontal = 4.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Where the picture is drawn: as large as fits, in the middle, with room to reach its sides. */
private fun pictureArea(width: Float, height: Float, margin: Float, capture: PageCapture): Rect {
    val scale = min((width - margin * 2) / capture.image.width, (height - margin * 2) / capture.image.height).coerceAtLeast(0.01f)
    val size = Size(capture.image.width * scale, capture.image.height * scale)
    // On whole pixels, so that the picture and the shade over it meet without a gap.
    return Rect(
        ((width - size.width) / 2f).roundToInt().toFloat(), ((height - size.height) / 2f).roundToInt().toFloat(),
        ((width + size.width) / 2f).roundToInt().toFloat(), ((height + size.height) / 2f).roundToInt().toFloat()
    )
}

@Composable
private fun CropArea(capture: PageCapture, modifier: Modifier) {
    val picture = remember(capture) { capture.image.asImageBitmap() }
    val accent = MaterialTheme.colorScheme.primary
    val label = stringResource(R.string.arc_capture_picture_fmt, capture.title)
    Canvas(
        modifier
            .systemGestureExclusion()
            .semantics { contentDescription = label }
            .testTag("arc_capture_picture")
            .pointerInput(capture) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val area = pictureArea(size.width.toFloat(), size.height.toFloat(), 20.dp.toPx(), capture)
                    fun x(at: Offset) = (at.x - area.left) / area.width
                    fun y(at: Offset) = (at.y - area.top) / area.height
                    val reachX = 26.dp.toPx() / area.width
                    val reachY = 26.dp.toPx() / area.height
                    val minWidth = 24.dp.toPx() / area.width
                    val minHeight = 24.dp.toPx() / area.height
                    val from = down.position
                    val before = capture.frame
                    val grip: CropGrip? = before.gripAt(x(from), y(from), reachX, reachY)
                    drag(down.id) { change ->
                        change.consume()
                        val at = change.position
                        capture.frame = if (grip != null) {
                            before.dragged(grip, x(at) - x(from), y(at) - y(from), minWidth, minHeight)
                        } else {
                            CropFrame.between(x(from), y(from), x(at), y(at), minWidth, minHeight) ?: before
                        }
                    }
                }
            }
    ) {
        val area = pictureArea(size.width, size.height, 20.dp.toPx(), capture)
        drawImage(
            image = picture,
            dstOffset = IntOffset(area.left.roundToInt(), area.top.roundToInt()),
            dstSize = IntSize(area.width.roundToInt(), area.height.roundToInt())
        )
        val frame = capture.frame
        drawCropFrame(
            area,
            Rect(
                (area.left + frame.left * area.width).roundToInt().toFloat(), (area.top + frame.top * area.height).roundToInt().toFloat(),
                (area.left + frame.right * area.width).roundToInt().toFloat(), (area.top + frame.bottom * area.height).roundToInt().toFloat()
            ),
            accent
        )
    }
}

private fun DrawScope.drawCropFrame(area: Rect, frame: Rect, accent: Color) {
    val shade = Color.Black.copy(alpha = 0.6f)
    drawRect(shade, area.topLeft, Size(area.width, frame.top - area.top))
    drawRect(shade, Offset(area.left, frame.bottom), Size(area.width, area.bottom - frame.bottom))
    drawRect(shade, Offset(area.left, frame.top), Size(frame.left - area.left, frame.height))
    drawRect(shade, Offset(frame.right, frame.top), Size(area.right - frame.right, frame.height))
    drawRect(accent, frame.topLeft, frame.size, style = Stroke(1.5.dp.toPx()))
    val arm = min(18.dp.toPx(), min(frame.width, frame.height) / 2f)
    val thick = 4.dp.toPx()
    for ((corner, across, down) in listOf(
        Triple(frame.topLeft, 1f, 1f), Triple(frame.topRight, -1f, 1f), Triple(frame.bottomLeft, 1f, -1f), Triple(frame.bottomRight, -1f, -1f)
    )) {
        drawLine(accent, corner, corner + Offset(arm * across, 0f), thick, StrokeCap.Round)
        drawLine(accent, corner, corner + Offset(0f, arm * down), thick, StrokeCap.Round)
    }
}
