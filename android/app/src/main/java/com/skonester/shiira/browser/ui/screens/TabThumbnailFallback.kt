package com.skonester.shiira.browser.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.browser.ThumbnailStore
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.ui.components.ShiiraPastelPair
import com.skonester.shiira.browser.ui.components.SiteAvatar
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.IncognitoBackground
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Shared resilient tab preview renderer used by the Tab Switcher grid, group folder mini-tiles,
 * swipe-peek overlay, and Home right-edge Quick Tabs sidebar.
 *
 * Resolution order (Incognito never reads disk):
 * 1. New Tab miniature artwork
 * 2. Live in-memory `tab.thumbnail`
 * 3. Instant `ThumbnailStore.peekMemory(tab.id)`
 * 4. Async `ThumbnailStore.loadWithFallback(context, tab.id, tab.url)` (primary → mirror → URL → host)
 * 5. Branded [SitePreviewFallbackCard] with favicon, title, and domain so a preview card never looks empty.
 */
@Composable
internal fun TabThumbnailImage(
    tab: BrowserTab,
    pastel: ShiiraPastelPair,
    isDark: Boolean,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.FillWidth,
    compact: Boolean = false
) {
    if (tab.isNewTab) {
        Box(modifier = modifier) {
            if (compact) {
                NewTabCompactPreview(isIncognito = tab.isIncognito, isDark = isDark)
            } else {
                NewTabPageCardPreview(isIncognito = tab.isIncognito, isDark = isDark)
            }
        }
        return
    }

    val context = LocalContext.current
    val initialBitmap = remember(tab.id, tab.thumbnail) {
        tab.thumbnail?.takeIf { !it.isRecycled }
            ?: if (!tab.isIncognito) ThumbnailStore.peekMemory(tab.id) else null
    }
    var resolvedBitmap by remember(tab.id, tab.url, initialBitmap) {
        mutableStateOf<Bitmap?>(initialBitmap)
    }

    LaunchedEffect(tab.id, tab.url, tab.thumbnail, tab.isIncognito) {
        val currentLive = tab.thumbnail?.takeIf { !it.isRecycled }
        if (currentLive != null) {
            resolvedBitmap = currentLive
            return@LaunchedEffect
        }
        if (tab.isIncognito) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            ThumbnailStore.loadWithFallback(context, tab.id, tab.url)
        }
        if (loaded != null && !loaded.isRecycled) {
            resolvedBitmap = loaded
        }
    }

    val imageBitmap = remember(resolvedBitmap) {
        resolvedBitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    Box(modifier = modifier) {
        if (imageBitmap != null) {
            Image(
                bitmap = imageBitmap,
                contentDescription = contentDescription,
                contentScale = contentScale,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            SitePreviewFallbackCard(
                tab = tab,
                pastel = pastel,
                isDark = isDark,
                compact = compact
            )
        }
    }
}

@Composable
private fun NewTabCompactPreview(isIncognito: Boolean, isDark: Boolean) {
    val bg = when {
        isIncognito -> IncognitoBackground
        isDark -> ShiiraTokens.DarkBackground
        else -> ShiiraTokens.LightBackground
    }
    val accent = when {
        isIncognito -> ShiiraTokens.CardPurple
        isDark -> ShiiraTokens.DarkPrimary
        else -> ShiiraTokens.LightPrimary
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(bg, accent.copy(alpha = if (isDark) 0.22f else 0.14f))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.20f))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.65f)
                    .height(6.dp)
                    .clip(ShiiraTokens.FullShape)
                    .background(accent.copy(alpha = 0.32f))
            )
        }
    }
}

/**
 * Branded visual fallback card shown only when a website has never rendered a bitmap on this
 * device yet — displays its favicon, clean title, and domain over a softly tinted page surface.
 */
@Composable
internal fun SitePreviewFallbackCard(
    tab: BrowserTab,
    pastel: ShiiraPastelPair,
    isDark: Boolean,
    compact: Boolean = false
) {
    val isSimple = LocalIsSimpleTheme.current
    val host = remember(tab.url) {
        runCatching {
            Uri.parse(tab.url).host?.removePrefix("www.").orEmpty()
        }.getOrDefault("")
    }
    val titleText = remember(tab.title, host) {
        tab.title.takeIf { it.isNotBlank() && !it.equals("about:blank", ignoreCase = true) }
            ?: host.ifBlank { "Web page" }
    }
    val pageBg = when {
        tab.isIncognito -> IncognitoBackground
        isSimple && isDark -> MaterialTheme.colorScheme.surfaceContainerLow
        isSimple -> MaterialTheme.colorScheme.surface
        isDark -> ShiiraTokens.DarkBackground
        else -> Color.White
    }
    val tintColor = when {
        tab.isIncognito -> ShiiraTokens.CardPurple
        isSimple -> MaterialTheme.colorScheme.primary
        isDark -> pastel.container
        else -> pastel.onContainer
    }
    val softWash = tintColor.copy(alpha = if (isDark) 0.14f else 0.10f)
    val lineColor = tintColor.copy(alpha = if (isDark) 0.18f else 0.14f)

    if (compact) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(listOf(softWash, pageBg))
                ),
            contentAlignment = Alignment.Center
        ) {
            SiteAvatar(
                title = titleText,
                url = tab.url,
                favicon = tab.favicon,
                size = 24.dp
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(softWash, pageBg, pageBg))
            )
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(tintColor.copy(alpha = if (isDark) 0.22f else 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            SiteAvatar(
                title = titleText,
                url = tab.url,
                favicon = tab.favicon,
                size = 28.dp
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = titleText,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = if (tab.isIncognito) Color.White else MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        if (host.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = host,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                color = if (tab.isIncognito) Color.White.copy(alpha = 0.68f) else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(12.dp))
        Column(
            modifier = Modifier.fillMaxWidth(0.76f),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(ShiiraTokens.FullShape)
                    .background(lineColor)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.7f)
                    .height(4.dp)
                    .clip(ShiiraTokens.FullShape)
                    .background(lineColor.copy(alpha = 0.65f))
            )
        }
    }
}
