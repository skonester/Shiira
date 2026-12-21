package com.skonester.shiira.browser.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.DiscoverArticle
import com.skonester.shiira.browser.data.DiscoverImageCache
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.LocalAppFontStyle
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme
import com.skonester.shiira.browser.ui.theme.resolveDisplayFontFamily
import com.skonester.shiira.browser.ui.theme.resolveFontFamily

/**
 * Header block for the Home Discover section:
 * - External heading ("Discover" + "Refresh") aligned consistently with all other Home headings
 *   (no leading icon, no timestamp text, and no category filter pills — always Top Stories).
 */
@Composable
fun DiscoverSectionHeader(
    isRefreshing: Boolean,
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val displayFont = resolveDisplayFontFamily(LocalAppFontStyle.current)
    val titleColor = when {
        isSimple -> MaterialTheme.colorScheme.onSurfaceVariant
        isDark -> ShiiraTokens.DarkOnSurfaceVariant
        else -> ShiiraTokens.LightOnSurfaceVariant
    }
    val accentColor = when {
        isSimple -> MaterialTheme.colorScheme.primary
        isDark -> ShiiraTokens.DarkPrimary
        else -> ShiiraTokens.LightPrimary
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 22.dp, end = 16.dp, bottom = 5.dp)
            .testTag("ntp_discover_header"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.home_discover_section),
            fontFamily = displayFont,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = titleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(enabled = !isRefreshing) {
                    ShiiraFeedback.click()
                    onRefreshClick()
                }
                .padding(horizontal = 8.dp, vertical = 3.dp)
                .testTag("ntp_discover_header_refresh"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isRefreshing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(12.dp),
                    strokeWidth = 1.8.dp,
                    color = accentColor
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.home_discover_refresh_cd),
                    tint = accentColor,
                    modifier = Modifier.size(14.dp)
                )
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = if (isRefreshing) {
                    stringResource(R.string.home_discover_loading_short)
                } else {
                    stringResource(R.string.home_discover_refresh_label)
                },
                fontFamily = displayFont,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = accentColor
            )
        }
    }
}

@Composable
fun DiscoverArticleCard(
    article: DiscoverArticle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    applyOuterPadding: Boolean = true,
    compactDesktop: Boolean = false
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val appFontStyle = LocalAppFontStyle.current
    val displayFont = resolveDisplayFontFamily(appFontStyle)
    val bodyFont = resolveFontFamily(appFontStyle)
    val context = LocalContext.current.applicationContext

    val cardContainer = when {
        isSimple -> MaterialTheme.colorScheme.surfaceContainer
        isDark -> ShiiraTokens.DarkContainer
        else -> ShiiraTokens.LightContainer
    }
    val cardBorder = when {
        isSimple -> MaterialTheme.colorScheme.outlineVariant
        isDark -> Color.White.copy(alpha = 0.09f)
        else -> Color.Black.copy(alpha = 0.06f)
    }
    val titleColor = when {
        isSimple -> MaterialTheme.colorScheme.onSurface
        isDark -> Color.White.copy(alpha = 0.95f)
        else -> ShiiraTokens.LightOnSurface
    }
    val metaColor = when {
        isSimple -> MaterialTheme.colorScheme.onSurfaceVariant
        isDark -> ShiiraTokens.DarkOnSurfaceVariant
        else -> ShiiraTokens.LightOnSurfaceVariant
    }
    val placeholderBg = when {
        isSimple -> MaterialTheme.colorScheme.surfaceContainerHigh
        isDark -> Color.White.copy(alpha = 0.05f)
        else -> Color.Black.copy(alpha = 0.04f)
    }

    val thumbUrl = article.imageUrl
    var thumbBitmap by remember(thumbUrl) {
        mutableStateOf(DiscoverImageCache.peekMemory(thumbUrl))
    }
    if (!thumbUrl.isNullOrBlank()) {
        LaunchedEffect(thumbUrl) {
            if (thumbBitmap == null || thumbBitmap?.isRecycled == true) {
                thumbBitmap = DiscoverImageCache.load(context, thumbUrl)
            }
        }
    }

    val shape = RoundedCornerShape(if (compactDesktop) 18.dp else 22.dp)
    Surface(
        shape = shape,
        color = cardContainer,
        modifier = modifier
            .then(
                if (applyOuterPadding) {
                    Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .border(1.dp, cardBorder, shape)
            .clickable {
                ShiiraFeedback.click()
                onClick()
            }
            .testTag("ntp_discover_article_${article.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth().then(if (compactDesktop) Modifier.fillMaxHeight() else Modifier)) {
            // 16:9 thumbnail scales cleanly to the column width (compact on 3-4 column desktop rows)
            if (!thumbUrl.isNullOrBlank()) {
                val loadedThumb = thumbBitmap
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .background(placeholderBg),
                    contentAlignment = Alignment.Center
                ) {
                    if (loadedThumb != null && !loadedThumb.isRecycled) {
                        Image(
                            bitmap = loadedThumb.asImageBitmap(),
                            contentDescription = article.title,
                            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                            contentScale = ContentScale.Crop
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = if (compactDesktop) 12.dp else 15.dp,
                        vertical = if (compactDesktop) 10.dp else 13.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(if (compactDesktop) 5.dp else 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SiteAvatar(
                        title = article.source,
                        url = article.url,
                        size = if (compactDesktop) 16.dp else 18.dp
                    )
                    Text(
                        text = article.source,
                        fontFamily = bodyFont,
                        fontSize = if (compactDesktop) 10.5.sp else 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = metaColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = "• ${article.relativeTime}",
                        fontFamily = bodyFont,
                        fontSize = if (compactDesktop) 10.sp else 11.sp,
                        color = metaColor.copy(alpha = 0.78f),
                        maxLines = 1
                    )
                }

                Text(
                    text = article.title,
                    fontFamily = displayFont,
                    fontSize = if (compactDesktop) 13.5.sp else 15.5.sp,
                    lineHeight = if (compactDesktop) 18.sp else 21.sp,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                    maxLines = if (compactDesktop) 3 else 3,
                    overflow = TextOverflow.Ellipsis
                )

                if (article.description.isNotBlank()) {
                    Text(
                        text = article.description,
                        fontFamily = bodyFont,
                        fontSize = if (compactDesktop) 11.5.sp else 13.sp,
                        lineHeight = if (compactDesktop) 16.sp else 18.5.sp,
                        fontWeight = FontWeight.Normal,
                        color = metaColor.copy(alpha = 0.90f),
                        maxLines = if (compactDesktop) 2 else 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun DiscoverLoadingPlaceholderCard(
    modifier: Modifier = Modifier,
    applyOuterPadding: Boolean = true,
    compactDesktop: Boolean = false
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val cardContainer = when {
        isSimple -> MaterialTheme.colorScheme.surfaceContainer
        isDark -> ShiiraTokens.DarkContainer
        else -> ShiiraTokens.LightContainer
    }
    val shimmerFill = when {
        isSimple -> MaterialTheme.colorScheme.surfaceContainerHighest
        isDark -> Color.White.copy(alpha = 0.08f)
        else -> Color.Black.copy(alpha = 0.07f)
    }
    val shape = RoundedCornerShape(if (compactDesktop) 18.dp else 22.dp)

    Surface(
        shape = shape,
        color = cardContainer,
        modifier = modifier
            .then(
                if (applyOuterPadding) {
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp)
                } else {
                    Modifier
                }
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(shimmerFill)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = if (compactDesktop) 12.dp else 15.dp,
                        vertical = if (compactDesktop) 10.dp else 13.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(if (compactDesktop) 88.dp else 120.dp)
                        .height(11.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(shimmerFill)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.95f)
                        .height(if (compactDesktop) 13.dp else 15.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(shimmerFill)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(shimmerFill)
                )
            }
        }
    }
}

@Composable
fun DiscoverEmptyErrorCard(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val cardContainer = when {
        isSimple -> MaterialTheme.colorScheme.surfaceContainer
        isDark -> ShiiraTokens.DarkContainer
        else -> ShiiraTokens.LightContainer
    }
    val accent = if (isSimple) MaterialTheme.colorScheme.primary else if (isDark) ShiiraTokens.DarkPrimary else ShiiraTokens.LightPrimary
    val textColor = if (isSimple) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) ShiiraTokens.DarkOnSurfaceVariant else ShiiraTokens.LightOnSurfaceVariant
    val shape = RoundedCornerShape(20.dp)

    Surface(
        shape = shape,
        color = cardContainer,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(shape)
            .clickable {
                ShiiraFeedback.click()
                onRetry()
            }
            .testTag("ntp_discover_retry_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = message,
                fontSize = 13.sp,
                color = textColor,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = stringResource(R.string.home_discover_tap_retry),
                fontSize = 12.5.sp,
                color = accent,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

/**
 * Interactive bottom note for the Discover section ("Pull More to refresh").
 * Supports BOTH bottom pull-up overscroll and direct tap: reloads fresh stories
 * and smoothly scrolls back to the start of the Discover section header.
 */
@Composable
fun DiscoverPullMoreFooterCard(
    pullProgress: Float,
    isRefreshing: Boolean,
    onTriggerRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val clampedProgress = pullProgress.coerceIn(0f, 1f)
    val accent = when {
        isSimple -> MaterialTheme.colorScheme.primary
        isDark -> ShiiraTokens.DarkPrimary
        else -> ShiiraTokens.LightPrimary
    }
    val cardContainer = when {
        isSimple -> MaterialTheme.colorScheme.surfaceContainerHigh
        isDark -> ShiiraTokens.DarkContainer
        else -> ShiiraTokens.LightContainer
    }
    val cardBorder = when {
        clampedProgress >= 0.9f -> accent.copy(alpha = 0.55f)
        isSimple -> MaterialTheme.colorScheme.outlineVariant
        isDark -> Color.White.copy(alpha = 0.10f)
        else -> Color.Black.copy(alpha = 0.07f)
    }
    val titleColor = when {
        isSimple -> MaterialTheme.colorScheme.onSurface
        isDark -> Color.White.copy(alpha = 0.92f)
        else -> ShiiraTokens.LightOnSurface
    }
    val subtitleColor = when {
        isSimple -> MaterialTheme.colorScheme.onSurfaceVariant
        isDark -> ShiiraTokens.DarkOnSurfaceVariant
        else -> ShiiraTokens.LightOnSurfaceVariant
    }

    val shape = RoundedCornerShape(20.dp)
    Surface(
        shape = shape,
        color = cardContainer,
        modifier = modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .clip(shape)
            .border(1.dp, cardBorder, shape)
            .clickable(enabled = !isRefreshing) {
                ShiiraFeedback.click()
                onTriggerRefresh()
            }
            .testTag("ntp_discover_pull_more_footer")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = if (isDark) 0.18f else 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = accent
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.ArrowUpward,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Text(
                    text = when {
                        isRefreshing -> stringResource(R.string.home_discover_loading_fresh)
                        clampedProgress >= 0.95f -> stringResource(R.string.home_discover_release_refresh)
                        else -> stringResource(R.string.home_discover_pull_more_title)
                    },
                    fontFamily = resolveDisplayFontFamily(LocalAppFontStyle.current),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = titleColor
                )
            }

            Text(
                text = stringResource(R.string.home_discover_pull_more_subtitle),
                fontSize = 11.5.sp,
                color = subtitleColor
            )

            LinearProgressIndicator(
                progress = { if (clampedProgress > 0.04f && !isRefreshing) clampedProgress else 0f },
                modifier = Modifier
                    .fillMaxWidth(0.55f)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .alpha(if (clampedProgress > 0.04f && !isRefreshing) 1f else 0f),
                color = accent,
                trackColor = accent.copy(alpha = 0.16f)
            )
        }
    }
}
