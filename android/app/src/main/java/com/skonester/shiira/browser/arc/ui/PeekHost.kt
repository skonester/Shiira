package com.skonester.shiira.browser.arc.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Splitscreen
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.PeekPage
import com.skonester.shiira.browser.arc.SidebarMenu
import com.skonester.shiira.browser.arc.hostOf
import com.skonester.shiira.browser.browser.gecko.GeckoContextMenuBridge
import com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.ui.PageErrorOverlay
import com.skonester.shiira.browser.ui.components.GeckoFullscreenExitPill
import com.skonester.shiira.browser.ui.gecko.GeckoViewContainer
import com.skonester.shiira.browser.viewmodel.*
import kotlin.math.roundToInt

private fun Context.activity(): Activity? =
    generateSequence(this) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()

/** Shows a peeked link, or Little Shiira, in a panel over the browser. */
@Composable
internal fun PeekHost(viewModel: BrowserViewModel, settings: BrowserSettings) {
    val page by viewModel.peek.collectAsStateWithLifecycle()
    val current = page ?: return
    key(current.tab.id) { PeekPanel(current, viewModel, settings) }
}

@Composable
private fun PeekPanel(page: PeekPage, viewModel: BrowserViewModel, settings: BrowserSettings) {
    val context = LocalContext.current
    // Made here, so the header and the page show the same session.
    val session = remember(page.isEmpty) {
        if (page.isEmpty) null else GeckoSessionRegistry.getOrCreate(context, page.tab, settings)
    }
    val url = session?.url?.collectAsState()?.value.orEmpty().ifBlank { if (page.isEmpty) "" else page.tab.url }
    val title = session?.title?.collectAsState()?.value.orEmpty()
    val loading = session?.isLoading?.collectAsState()?.value ?: false
    val progress = session?.progress?.collectAsState()?.value ?: 0
    val fullscreenTabId by GeckoContextMenuBridge.fullscreenTabId.collectAsState()
    val isFullscreen = fullscreenTabId == page.tab.id
    val pageError by viewModel.pageError.collectAsStateWithLifecycle()

    val close = {
        val activity = if (page.fromOtherApp) context.activity() else null
        viewModel.closePeek()
        // Back to the app the link came from.
        activity?.moveTaskToBack(true)
        Unit
    }
    BackHandler { if (page.isEmpty || !GeckoSessionRegistry.goBack(page.tab.id)) close() }

    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(190)) }
    var drag by remember { mutableFloatStateOf(0f) }
    val closeDistance = with(LocalDensity.current) { 110.dp.toPx() }
    val closeLabel = stringResource(R.string.arc_close_peek)
    val paneName = stringResource(if (page.kind == PeekPage.Kind.LITTLE) R.string.arc_little else R.string.arc_peek)

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = appear.value }
            .background(if (isFullscreen) Color.Black else Color.Black.copy(alpha = 0.55f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = close
            )
            .semantics { contentDescription = closeLabel }
            .testTag("arc_peek_scrim")
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (isFullscreen) Modifier
                else Modifier.windowInsetsPadding(WindowInsets.safeDrawing).imePadding().padding(horizontal = 10.dp, vertical = 12.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = if (isFullscreen) RectangleShape else RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 18.dp,
            modifier = Modifier
                .then(if (isFullscreen) Modifier else Modifier.widthIn(max = 760.dp))
                .fillMaxSize()
                .offset { IntOffset(0, drag.roundToInt()) }
                .graphicsLayer {
                    alpha = appear.value
                    translationY = (1f - appear.value) * 90f
                }
                .semantics { paneTitle = paneName }
                .testTag("arc_peek")
        ) {
            Column(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
                if (!isFullscreen) {
                    Box(
                        Modifier.draggable(
                            orientation = Orientation.Vertical,
                            state = rememberDraggableState { delta -> drag = (drag + delta).coerceAtLeast(0f) },
                            onDragStopped = { velocity -> if (drag > closeDistance || velocity > 1_600f) close() else drag = 0f }
                        )
                    ) {
                        PeekHeader(
                            page = page,
                            url = url,
                            title = title,
                            canPickSpace = !page.tab.isIncognito && viewModel.arcState.collectAsState().value.spaces.size > 1,
                            onSubmit = { viewModel.submitInLittle(it) },
                            onKeep = { viewModel.keepPeek() },
                            onSplit = if (page.kind == PeekPage.Kind.PEEK) {
                                { viewModel.keepPeekInSplit() }
                            } else null,
                            onPickSpace = { viewModel.showArcMenu(SidebarMenu.PickSpace(peek = true)) },
                            onClose = close
                        )
                    }
                    Box(Modifier.fillMaxWidth().height(2.dp)) {
                        if (loading) {
                            LinearProgressIndicator(
                                progress = { progress.coerceIn(5, 100) / 100f },
                                modifier = Modifier.fillMaxWidth().height(2.dp)
                            )
                        }
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (page.isEmpty) {
                        EmptyLittle()
                    } else {
                        key(viewGeneration()) {
                            GeckoViewContainer(activeTab = page.tab, settings = settings, useTextureView = true)
                        }
                    }
                    val error = pageError
                    if (error != null && error.tabId == page.tab.id) {
                        PageErrorOverlay(
                            error = error,
                            onRetry = {
                                viewModel.dismissPageError()
                                GeckoSessionRegistry.reload(error.tabId, fallbackUrl = error.url.ifBlank { page.tab.url })
                            },
                            onClose = close
                        )
                    }
                    if (!page.isEmpty) PageDim(viewModel)
                    if (isFullscreen) {
                        GeckoFullscreenExitPill(
                            onExit = { GeckoContextMenuBridge.exitFullscreen() },
                            modifier = Modifier.align(Alignment.TopEnd)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Changes each time the app comes back to the screen. The system takes a texture view's surface
 * away in the background, so the page needs a new view to draw in.
 */
@Composable
private fun viewGeneration(): Int {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var generation by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycle) {
        var wasStopped = false
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) wasStopped = true
            if (event == Lifecycle.Event.ON_RESUME && wasStopped) {
                wasStopped = false
                generation++
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return generation
}

@Composable
private fun PeekHeader(
    page: PeekPage,
    url: String,
    title: String,
    canPickSpace: Boolean,
    onSubmit: (String) -> Unit,
    onKeep: () -> Unit,
    onSplit: (() -> Unit)?,
    onPickSpace: () -> Unit,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SmallIconButton(Icons.Outlined.Close, stringResource(R.string.arc_close_peek), onClose, "arc_peek_close")
        if (page.kind == PeekPage.Kind.LITTLE) {
            LittleAddress(url = url, focusAtStart = page.isEmpty, onSubmit = onSubmit, modifier = Modifier.weight(1f).padding(horizontal = 4.dp))
        } else {
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text(
                    text = title.ifBlank { hostOf(url) },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = hostOf(url),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!page.isEmpty) {
            if (onSplit != null) SmallIconButton(Icons.Outlined.Splitscreen, stringResource(R.string.arc_split_open), onSplit, "arc_peek_split")
            SmallIconButton(Icons.Outlined.OpenInFull, stringResource(R.string.arc_peek_keep), onKeep, "arc_peek_keep")
            if (canPickSpace) {
                SmallIconButton(Icons.Outlined.ExpandMore, stringResource(R.string.arc_peek_keep_in_space), onPickSpace, "arc_peek_space")
            }
        }
    }
}

/** Little Shiira's address field: shows the site, and the full address while editing. */
@Composable
private fun LittleAddress(url: String, focusAtStart: Boolean, onSubmit: (String) -> Unit, modifier: Modifier) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var editing by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(TextFieldValue("")) }
    var focusedAt by remember { mutableLongStateOf(0L) }
    val wholeAddress = TextFieldValue(url, TextRange(0, url.length))
    LaunchedEffect(url, editing) { if (!editing) text = TextFieldValue(hostOf(url)) }
    LaunchedEffect(Unit) { if (focusAtStart) runCatching { focus.requestFocus() } }
    val hint = stringResource(R.string.arc_little_hint)
    BasicTextField(
        value = text,
        onValueChange = {
            // The tap that gives focus also places a cursor. The whole address stays selected instead.
            val isThatTap = SystemClock.uptimeMillis() - focusedAt < 500L && (it.text == hostOf(url) || it.text == url)
            text = if (isThatTap) wholeAddress else it
        },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onGo = {
            val typed = text.text
            focusManager.clearFocus()
            onSubmit(typed)
        }),
        modifier = modifier
            .focusRequester(focus)
            .onFocusChanged {
                if (it.isFocused && !editing) {
                    text = wholeAddress
                    focusedAt = SystemClock.uptimeMillis()
                }
                editing = it.isFocused
            }
            .semantics { contentDescription = hint }
            .testTag("arc_little_address"),
        decorationBox = { field ->
            Box(
                modifier = Modifier
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (text.text.isEmpty()) {
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                field()
            }
        }
    )
}

@Composable
private fun EmptyLittle() {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(stringResource(R.string.arc_little), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Text(
            text = stringResource(R.string.arc_little_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
