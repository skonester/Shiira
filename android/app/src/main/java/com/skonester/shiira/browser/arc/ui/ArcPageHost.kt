package com.skonester.shiira.browser.arc.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.ZapState
import com.skonester.shiira.browser.browser.gecko.ArcPageBridge
import com.skonester.shiira.browser.data.BrowserOverlay
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.viewmodel.*

/** Everything Arc-like that belongs to the page on screen: Peek, Little Shiira, page capture, Boosts and Zap. */
@Composable
internal fun ArcPageHost(viewModel: BrowserViewModel, settings: BrowserSettings, activeTab: BrowserTab, overlay: BrowserOverlay) {
    DisposableEffect(viewModel) {
        val host = PageHost(viewModel)
        ArcPageBridge.host = host
        onDispose { if (ArcPageBridge.host === host) ArcPageBridge.host = null }
    }

    val zap by viewModel.zap.collectAsStateWithLifecycle()
    zap?.let { current ->
        val isShowing = current.tabId == activeTab.id && overlay == BrowserOverlay.None
        LaunchedEffect(isShowing) { if (!isShowing) viewModel.stopZap() }
        if (isShowing) {
            BackHandler { viewModel.stopZap() }
            ZapBar(
                state = current,
                onHide = { viewModel.hideMarked() },
                onWiden = { viewModel.widenZap() },
                onNarrow = { viewModel.narrowZap() },
                onUndo = { viewModel.undoZap() },
                onDone = { viewModel.stopZap() }
            )
        }
    }

    PeekHost(viewModel = viewModel, settings = settings)

    val capture by viewModel.capture.collectAsStateWithLifecycle()
    capture?.let { CaptureScreen(it, viewModel) }

    val boostSite by viewModel.boostEditor.collectAsStateWithLifecycle()
    boostSite?.let { origin ->
        val boosts by viewModel.boosts.collectAsStateWithLifecycle()
        BoostSheet(
            origin = origin,
            boost = boosts[origin],
            canZap = viewModel.boostSiteOf(activeTab) == origin,
            onSave = { viewModel.saveBoost(origin, it) },
            onZap = { viewModel.startZap() },
            onDismiss = { viewModel.closeBoostEditor() }
        )
    }
}

/** Sits at the bottom of the page while Zap is on. */
@Composable
internal fun ZapBar(
    state: ZapState,
    onHide: () -> Unit,
    onWiden: () -> Unit,
    onNarrow: () -> Unit,
    onUndo: () -> Unit,
    onDone: () -> Unit
) {
    val mark = state.mark?.takeIf { it.marked }
    Box(
        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = 12.dp,
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().testTag("arc_zap_bar")
        ) {
            Column(Modifier.padding(start = 18.dp, end = 10.dp, top = 12.dp, bottom = 8.dp)) {
                Text(
                    text = when {
                        mark != null && mark.label.isNotBlank() -> stringResource(R.string.arc_zap_marked_fmt, mark.label)
                        mark != null -> stringResource(R.string.arc_zap_marked)
                        state.hidden.isNotEmpty() ->
                            pluralStringResource(R.plurals.arc_zap_hidden, state.hidden.size, state.hidden.size)
                        else -> stringResource(R.string.arc_zap_hint)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (mark?.canWiden == true) {
                        SmallIconButton(Icons.Outlined.UnfoldMore, stringResource(R.string.arc_zap_wider), onWiden, "arc_zap_wider")
                    }
                    if (mark?.canNarrow == true) {
                        SmallIconButton(Icons.Outlined.UnfoldLess, stringResource(R.string.arc_zap_narrower), onNarrow, "arc_zap_narrower")
                    }
                    if (state.hidden.isNotEmpty()) {
                        SmallIconButton(Icons.AutoMirrored.Outlined.Undo, stringResource(R.string.arc_zap_undo), onUndo, "arc_zap_undo")
                    }
                    Box(Modifier.weight(1f))
                    TextButton(onClick = onDone, modifier = Modifier.testTag("arc_zap_done")) {
                        Text(stringResource(R.string.arc_zap_done))
                    }
                    Button(onClick = onHide, enabled = mark != null, modifier = Modifier.testTag("arc_zap_hide")) {
                        Text(stringResource(R.string.arc_zap_hide))
                    }
                }
            }
        }
    }
}
