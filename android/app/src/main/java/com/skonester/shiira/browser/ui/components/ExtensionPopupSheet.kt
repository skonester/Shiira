package com.skonester.shiira.browser.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.skonester.shiira.browser.browser.gecko.ExtensionActionController
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import org.mozilla.geckoview.GeckoView

/**
 * Touch-isolating host for popup [GeckoView] inside Compose [ModalBottomSheet]:
 * requests `disallowInterceptTouchEvent(true)` while touching the web panel so vertical scrolling
 * inside extension panels is never hijacked by the bottom sheet's dismiss-drag detector.
 */
private class ExtensionPopupHostFrame(
    context: Context,
    coverColor: Int
) : FrameLayout(context) {
    val geckoView: GeckoView = GeckoView(context).apply {
        layoutParams = LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        // TextureView composites cleanly inside Compose ModalBottomSheet Dialog windows
        // without SurfaceView hole-punching or blank-surface Z-order glitches.
        setViewBackend(GeckoView.BACKEND_TEXTURE_VIEW)
        coverUntilFirstPaint(coverColor)
        isFocusable = true
        isFocusableInTouchMode = true
    }

    init {
        addView(geckoView)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
            }
        }
        return super.dispatchTouchEvent(ev)
    }
}

/**
 * Interactive Modal Bottom Sheet that hosts a live Mozilla GeckoView WebExtension popup
 * (`browser_action` / `page_action` — e.g. uBlock Origin's power toggle, blocked counters,
 * Element Zapper, Element Picker, Dark Reader controls, or Bitwarden vault).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtensionPopupSheet(
    popup: ExtensionActionController.ActiveExtensionPopup,
    iconBitmap: Bitmap?,
    onOpenOptionsPage: (url: String, title: String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val imageBitmap = remember(iconBitmap) { iconBitmap?.asImageBitmap() }
    val surfaceContainerLow = MaterialTheme.colorScheme.surfaceContainerLow
    val coverColorInt = surfaceContainerLow.toArgb()

    DisposableEffect(popup.session) {
        if (popup.session.isOpen) {
            runCatching { popup.session.setActive(true) }
        }
        onDispose {
            if (popup.session.isOpen) {
                runCatching { popup.session.setActive(false) }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        containerColor = surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val targetSheetHeight = (maxHeight * 0.78f).coerceIn(320.dp, 640.dp)
                .coerceAtMost(maxHeight * 0.90f)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(targetSheetHeight)
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(ShiiraPastelPalette.Purple.container),
                        contentAlignment = Alignment.Center
                    ) {
                        if (imageBitmap != null) {
                            Image(
                                bitmap = imageBitmap,
                                contentDescription = popup.extensionName,
                                modifier = Modifier.size(22.dp)
                            )
                        } else {
                            Text(
                                text = popup.extensionName.take(1).uppercase(),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = ShiiraPastelPalette.Purple.onContainer
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = popup.extensionName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Extension Panel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (!popup.optionsPageUrl.isNullOrBlank()) {
                            IconButton(
                                onClick = {
                                    ShiiraFeedback.click()
                                    val targetUrl = popup.optionsPageUrl
                                    onDismiss()
                                    onOpenOptionsPage(targetUrl, popup.extensionName)
                                },
                                modifier = Modifier.testTag("extension_popup_open_dashboard_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Tune,
                                    contentDescription = "Open ${popup.extensionName} dashboard",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                ShiiraFeedback.click()
                                onDismiss()
                            },
                            modifier = Modifier.testTag("extension_popup_close_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Close extension panel",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            ExtensionPopupHostFrame(ctx, coverColorInt).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            }
                        },
                        update = { host ->
                            host.geckoView.coverUntilFirstPaint(coverColorInt)
                            ExtensionActionController.attachPopupView(
                                session = popup.session,
                                view = host.geckoView
                            )
                        },
                        onRelease = { host ->
                            ExtensionActionController.detachPopupView(
                                view = host.geckoView,
                                expectedSession = popup.session
                            )
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("extension_popup_geckoview_${popup.extensionId}")
                    )

                    if (popup.isLoading && popup.loadError == null) {
                        LinearProgressIndicator(
                            progress = { (popup.progress.coerceIn(5, 100)) / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp)
                                .align(Alignment.TopCenter)
                        )
                    }

                    popup.loadError?.let { errorMessage ->
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(surfaceContainerLow)
                                .padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = {
                                        ShiiraFeedback.click()
                                        ExtensionActionController.reloadActivePopup()
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retry")
                                }
                                if (!popup.optionsPageUrl.isNullOrBlank()) {
                                    OutlinedButton(
                                        onClick = {
                                            ShiiraFeedback.click()
                                            val targetUrl = popup.optionsPageUrl
                                            onDismiss()
                                            onOpenOptionsPage(targetUrl, popup.extensionName)
                                        }
                                    ) {
                                        Text("Open Dashboard")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
