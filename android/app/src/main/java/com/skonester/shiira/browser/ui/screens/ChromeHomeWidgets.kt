package com.skonester.shiira.browser.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.BookmarkEntity
import com.skonester.shiira.browser.data.SearchEngine
import com.skonester.shiira.browser.data.ServiceId
import com.skonester.shiira.browser.data.ShortcutEntity
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.FlowerSearchEnginePickerButton
import com.skonester.shiira.browser.ui.components.SiteAvatar
import com.skonester.shiira.browser.ui.components.buildScallop12Path
import com.skonester.shiira.browser.ui.components.buildWaveRibbonPath
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import com.skonester.shiira.browser.ui.components.computeShortcutSwapTarget
import com.skonester.shiira.browser.ui.components.desktopHoverAndFocus
import com.skonester.shiira.browser.ui.components.desktopRightClick
import com.skonester.shiira.browser.ui.components.reorderListItems
import com.skonester.shiira.browser.ui.theme.LocalAppFontStyle
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme
import com.skonester.shiira.browser.ui.theme.resolveDisplayFontFamily
import com.skonester.shiira.browser.ui.theme.resolveHeroBrandFontFamily
import kotlin.math.roundToInt

internal data class HomeDefaultBookmarkItem(
    val title: String,
    val url: String
)

/**
 * Six built-in Home starter bookmarks displayed when the user has not saved any bookmarks yet.
 * Kept strictly separate from the Room [BookmarkEntity] table so they are NEVER synced to cloud accounts.
 */
private val HOME_DEFAULT_BOOKMARKS = listOf(
    HomeDefaultBookmarkItem(title = "Maps", url = "https://maps.google.com"),
    HomeDefaultBookmarkItem(title = "News", url = "https://news.google.com"),
    HomeDefaultBookmarkItem(title = "Weather", url = "https://weather.com"),
    HomeDefaultBookmarkItem(title = "Canva", url = "https://www.canva.com"),
    HomeDefaultBookmarkItem(title = "Notion", url = "https://www.notion.so"),
    HomeDefaultBookmarkItem(title = "IMDb", url = "https://www.imdb.com")
)

/**
 * External section header row placed outside above each Home card
 * (`Home Shortcuts`, `Bookmarks`, `Shiira Services`, `Quick Access`).
 */
@Composable
internal fun HomeCardSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    headerTestTag: String? = null,
    actionTestTag: String? = null
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val titleColor = when {
        isSimple -> MaterialTheme.colorScheme.onSurfaceVariant
        isDark -> ShiiraTokens.DarkOnSurfaceVariant
        else -> ShiiraTokens.LightOnSurfaceVariant
    }
    val actionColor = when {
        isSimple -> MaterialTheme.colorScheme.primary
        isDark -> ShiiraTokens.DarkPrimary
        else -> ShiiraTokens.LightPrimary
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 22.dp, end = 16.dp, bottom = 6.dp)
            .then(if (headerTestTag != null) Modifier.testTag(headerTestTag) else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = resolveDisplayFontFamily(LocalAppFontStyle.current),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = titleColor,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!actionLabel.isNullOrBlank() && onActionClick != null) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = resolveDisplayFontFamily(LocalAppFontStyle.current),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = actionColor,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        ShiiraFeedback.click()
                        onActionClick()
                    }
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .then(if (actionTestTag != null) Modifier.testTag(actionTestTag) else Modifier)
            )
        }
    }
}

/**
 * Brand header on the Home Page, laid out like the desktop home page: the floating Shiira logo,
 * the "Quiet by default" tagline, "Shiira" in the theme's glowing accent, and the desktop's
 * short description when the screen is tall enough for it.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
internal fun Wordmark(
    isIncognito: Boolean,
    currentSearchEngine: SearchEngine = SearchEngine.BRAVE,
    onSelectSearchEngine: (SearchEngine) -> Unit = {},
    onVoiceSearchClick: () -> Unit = {}
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val accent = if (isIncognito) Color(0xFFC2C0FF) else MaterialTheme.colorScheme.primary
    val accentSecondary = if (isIncognito) accent else MaterialTheme.colorScheme.secondary
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val taglineColor = when {
        isIncognito -> Color.White.copy(alpha = 0.74f)
        isSimple -> MaterialTheme.colorScheme.onSurfaceVariant
        isDark -> Color.White.copy(alpha = 0.76f)
        else -> ShiiraTokens.LightOnSurfaceVariant
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("ntp_brand_big_pill")
    ) {
        val brandFontSize = when {
            maxWidth < 330.dp -> 38.sp
            maxWidth < 380.dp -> 43.sp
            else -> 48.sp
        }
        val topGap = when {
            screenHeightDp < 480 -> 12.dp
            maxWidth < 420.dp -> 24.dp
            else -> 32.dp
        }
        val logoSize = when {
            screenHeightDp < 480 -> 60.dp
            screenHeightDp < 680 -> 80.dp
            else -> 104.dp
        }
        val bottomGap = when {
            maxWidth < 340.dp -> 18.dp
            maxWidth < 420.dp -> 22.dp
            else -> 26.dp
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = topGap, bottom = bottomGap),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ShiiraFloatingLogo(
                size = logoSize,
                glow = accent,
                glowSecondary = accentSecondary
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.home_tagline),
                fontFamily = resolveDisplayFontFamily(LocalAppFontStyle.current),
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                color = taglineColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.testTag("ntp_tagline")
            )

            Text(
                text = "Shiira",
                style = MaterialTheme.typography.displayMedium.copy(
                    fontFamily = resolveHeroBrandFontFamily(LocalAppFontStyle.current),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = brandFontSize,
                    lineHeight = brandFontSize * 1.15f,
                    letterSpacing = (-0.6).sp,
                    shadow = Shadow(
                        color = accent.copy(alpha = if (isDark || isIncognito) 0.55f else 0.22f),
                        blurRadius = 28f
                    )
                ),
                color = accent,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (!isIncognito && screenHeightDp >= 700) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.home_description),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, lineHeight = 20.sp),
                    color = taglineColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .widthIn(max = 420.dp)
                        .padding(horizontal = 16.dp)
                        .testTag("ntp_description")
                )
            }
        }
    }
}

/**
 * Clean single unified Search Bar capsule on the Home Page:
 * - Zero internal fluid/wave pattern inside the pill.
 * - Left *inside* the pill: Plain circle Search Engine switcher (`useFlowerShape = false`, soft circle background)
 * - Middle *inside* the pill: `"Search With Shiira"` prompt tapping directly to the Omnibox
 * - Right *inside* the pill: Plain circle Voice Microphone button (soft circle background, no flower shape)
 */
@Composable
internal fun SearchPill(
    isIncognito: Boolean,
    currentSearchEngine: SearchEngine = SearchEngine.BRAVE,
    onSelectSearchEngine: (SearchEngine) -> Unit = {},
    onSearchClick: () -> Unit,
    onVoiceSearchClick: () -> Unit,
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val surface = when {
        isIncognito -> Color(0xFF282633)
        isSimple && isDark -> MaterialTheme.colorScheme.surfaceContainerLow
        isSimple -> Color.White
        isDark -> ShiiraTokens.DarkContainer
        else -> ShiiraTokens.LightContainer
    }
    val pillBorder = when {
        isIncognito -> Color.White.copy(alpha = 0.14f)
        isSimple -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.9f else 0.95f)
        isDark -> ShiiraTokens.CardPurple.copy(alpha = 0.24f)
        else -> ShiiraTokens.OnCardPurple.copy(alpha = 0.12f)
    }
    val placeholderColor = when {
        isIncognito -> Color.White.copy(alpha = 0.72f)
        isSimple -> MaterialTheme.colorScheme.onSurfaceVariant
        isDark -> ShiiraTokens.DarkOnSurfaceVariant
        else -> ShiiraTokens.LightOnSurfaceVariant
    }
    val micPastel = ShiiraPastelPalette.Purple
    val micCircleBg = when {
        isIncognito -> Color(0xFF3A3846)
        isSimple -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.65f else 0.85f)
        isDark -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> micPastel.container.copy(alpha = 0.45f)
    }
    val micTint = when {
        isIncognito -> Color(0xFFC2C0FF)
        isSimple -> MaterialTheme.colorScheme.primary
        isDark -> micPastel.container
        else -> micPastel.onContainer
    }

    val pillShape = RoundedCornerShape(26.dp)
    Surface(
        shape = pillShape,
        color = surface,
        shadowElevation = if (isSimple && !isDark) 3.dp else if (isSimple) 1.dp else 0.dp,
        tonalElevation = if (isSimple && isDark) 1.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(52.dp)
            .border(1.dp, pillBorder, pillShape)
            .clip(pillShape)
            .clickable {
                ShiiraFeedback.click()
                onSearchClick()
            }
            .testTag("ntp_search_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
        // Left inside pill: Clean circular Search Engine switcher (no flower petals)
        FlowerSearchEnginePickerButton(
            currentEngine = currentSearchEngine,
            onSelectEngine = onSelectSearchEngine,
            size = 40.dp,
            isIncognito = isIncognito,
            useFlowerShape = false,
            testTag = "ntp_search_engine_picker"
        )

        Spacer(Modifier.width(10.dp))

        // Center: "Search With Shiira" prompt
        Text(
            text = if (isIncognito) {
                stringResource(R.string.home_search_incognito)
            } else if (currentSearchEngine == SearchEngine.CUSTOM) {
                stringResource(R.string.home_search_with_shiira)
            } else {
                stringResource(R.string.home_search_engine_fmt, homeEngineLabel(currentSearchEngine))
            },
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            ),
            color = placeholderColor,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(Modifier.width(8.dp))

        // Right inside pill: Clean circular Voice Search Mic button (soft light background, no flower petals)
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(micCircleBg, CircleShape)
                .clickable {
                    ShiiraFeedback.click()
                    onVoiceSearchClick()
                }
                .testTag("ntp_mic_button"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Mic,
                contentDescription = stringResource(R.string.cd_voice_search),
                tint = micTint,
                modifier = Modifier.size(19.dp)
            )
        }
        }
    }
}

/**
 * Shiira Apps Dock Card placed below Bookmarks.
 * Houses the 6 Shiira apps in a single horizontal row:
 * 1. Mail (`mail.bansify.com`)
 * 2. Drive (`drive.bansify.com`)
 * 3. Accounts (`accounts.bansify.com`)
 * 4. Notes (`notes.bansify.com`)
 * 5. Pay (`pay.bansify.com`)
 * 6. Files (File Manager)
 */
@Composable
internal fun ShiiraWorkspaceSuiteSection(
    onOpenService: (ServiceId) -> Unit,
    onOpenFiles: () -> Unit = {}
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val cardContainer = when {
        isSimple && isDark -> MaterialTheme.colorScheme.surfaceContainerLow
        isSimple -> Color.White
        isDark -> ShiiraTokens.DarkContainer
        else -> ShiiraTokens.LightContainer
    }
    val cardBorder = when {
        isSimple -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.78f else 0.9f)
        isDark -> ShiiraTokens.CardPurple.copy(alpha = 0.20f)
        else -> ShiiraTokens.OnCardPurple.copy(alpha = 0.10f)
    }
    val labelColor = if (isSimple) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) ShiiraTokens.DarkOnSurfaceVariant else ShiiraTokens.LightOnSurfaceVariant
    val dockShape = RoundedCornerShape(24.dp)

    val services = remember {
        listOf(
            ServiceId.MAIL,
            ServiceId.DRIVE,
            ServiceId.ACCOUNTS,
            ServiceId.NOTES,
            ServiceId.PAY
        )
    }

    Surface(
        shape = dockShape,
        color = cardContainer,
        shadowElevation = if (isSimple && !isDark) 2.dp else 0.dp,
        tonalElevation = if (isSimple && isDark) 1.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(dockShape)
            .border(1.dp, cardBorder, dockShape)
            .then(
                if (isSimple) {
                    Modifier
                } else {
                    Modifier.drawBehind {
                        val waveColor = if (isDark) {
                            ShiiraTokens.CardMint.copy(alpha = 0.07f)
                        } else {
                            ShiiraTokens.CardMint.copy(alpha = 0.38f)
                        }
                        drawPath(
                            path = buildWaveRibbonPath(
                                width = size.width,
                                height = size.height,
                                startXRatio = 0.42f,
                                crestRatio = 0.26f
                            ),
                            color = waveColor
                        )
                    }
                }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            services.forEach { service ->
                val pastel = service.pastel()
                val fill = when {
                    isSimple -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (isDark) 0.92f else 0.85f)
                    isDark -> ShiiraTokens.DarkContainerHighest
                    else -> pastel.container.copy(alpha = 0.85f)
                }
                val stroke = when {
                    isSimple -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.58f else 0.78f)
                    isDark -> pastel.container.copy(alpha = 0.28f)
                    else -> pastel.onContainer.copy(alpha = 0.14f)
                }
                val iconTint = when {
                    isSimple -> MaterialTheme.colorScheme.primary
                    isDark -> pastel.container
                    else -> pastel.onContainer
                }
                val simpleIconShape = RoundedCornerShape(13.dp)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            ShiiraFeedback.click()
                            onOpenService(service)
                        }
                        .padding(horizontal = 2.dp, vertical = 2.dp)
                        .testTag("ntp_service_${service.name.lowercase()}_tile"),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .then(
                                if (isSimple) {
                                    Modifier
                                        .clip(simpleIconShape)
                                        .background(fill, simpleIconShape)
                                        .border(0.8.dp, stroke, simpleIconShape)
                                } else Modifier
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!isSimple) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val flowerPath = buildScallop12Path(this.size)
                                drawPath(path = flowerPath, color = fill)
                                drawPath(
                                    path = flowerPath,
                                    color = stroke,
                                    style = Stroke(width = 1.1.dp.toPx())
                                )
                            }
                        }
                        Icon(
                            imageVector = service.icon(),
                            contentDescription = stringResource(service.labelRes()),
                            tint = iconTint,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = stringResource(service.labelRes()),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = labelColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // 6th item: Files (File Manager)
            val filesPastel = ShiiraPastelPalette.Rose
            val filesFill = when {
                isSimple -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (isDark) 0.92f else 0.85f)
                isDark -> ShiiraTokens.DarkContainerHighest
                else -> filesPastel.container.copy(alpha = 0.85f)
            }
            val filesStroke = when {
                isSimple -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.58f else 0.78f)
                isDark -> filesPastel.container.copy(alpha = 0.28f)
                else -> filesPastel.onContainer.copy(alpha = 0.14f)
            }
            val filesTint = when {
                isSimple -> MaterialTheme.colorScheme.primary
                isDark -> filesPastel.container
                else -> filesPastel.onContainer
            }
            val simpleFilesShape = RoundedCornerShape(13.dp)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        ShiiraFeedback.click()
                        onOpenFiles()
                    }
                    .padding(horizontal = 2.dp, vertical = 2.dp)
                    .testTag("ntp_service_files_tile"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .then(
                            if (isSimple) {
                                Modifier
                                    .clip(simpleFilesShape)
                                    .background(filesFill, simpleFilesShape)
                                    .border(0.8.dp, filesStroke, simpleFilesShape)
                            } else Modifier
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (!isSimple) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val flowerPath = buildScallop12Path(this.size)
                            drawPath(path = flowerPath, color = filesFill)
                            drawPath(
                                path = flowerPath,
                                color = filesStroke,
                                style = Stroke(width = 1.1.dp.toPx())
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Outlined.Folder,
                        contentDescription = stringResource(R.string.service_files),
                        tint = filesTint,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    text = stringResource(R.string.service_files),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/**
 * Quick Shortcuts Part 1 — Home Shortcuts Dock Card:
 * - External heading ("Home Shortcuts" + "Add Shortcut") lives cleanly outside above this card.
 * - Houses 1 horizontal row (**6 items per page**) flowing onto swipeable pages via [HorizontalPager]
 *   with centered animated dots when > 6 shortcuts exist, matching [HomeBookmarksDockCard].
 */
@Suppress("UNUSED_PARAMETER")
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HomeShortcutsDockCard(
    shortcuts: List<ShortcutEntity>,
    onOpenUrl: (String) -> Unit,
    onOpenService: (ServiceId) -> Unit = {},
    onAddClick: () -> Unit,
    onEditShortcut: (ShortcutEntity) -> Unit,
    onDeleteShortcut: (Long) -> Unit = {},
    onReorderShortcuts: (List<ShortcutEntity>) -> Unit = {}
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val accent = if (isSimple) MaterialTheme.colorScheme.primary else if (isDark) ShiiraTokens.DarkPrimary else ShiiraTokens.LightPrimary
    val cardContainer = when {
        isSimple && isDark -> MaterialTheme.colorScheme.surfaceContainerLow
        isSimple -> Color.White
        isDark -> ShiiraTokens.DarkContainer
        else -> ShiiraTokens.LightContainer
    }
    val cardBorder = when {
        isSimple -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.78f else 0.9f)
        isDark -> ShiiraTokens.CardPurple.copy(alpha = 0.20f)
        else -> ShiiraTokens.OnCardPurple.copy(alpha = 0.10f)
    }
    val labelColor = if (isSimple) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) ShiiraTokens.DarkOnSurfaceVariant else ShiiraTokens.LightOnSurfaceVariant
    val activeDotColor = if (isSimple) MaterialTheme.colorScheme.primary else if (isDark) ShiiraTokens.DarkPrimary else ShiiraTokens.LightPrimary
    val inactiveDotColor = if (isSimple) {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    } else if (isDark) {
        ShiiraTokens.DarkOnSurfaceVariant.copy(alpha = 0.35f)
    } else {
        ShiiraTokens.LightOnSurfaceVariant.copy(alpha = 0.30f)
    }
    val dockShape = RoundedCornerShape(24.dp)

    val columnsPerRow = 6
    val pages: List<List<ShortcutEntity>> = remember(shortcuts) {
        shortcuts.chunked(columnsPerRow)
    }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { pages.size.coerceAtLeast(1) })
    LaunchedEffect(pages.size) {
        val safeMax = (pages.size - 1).coerceAtLeast(0)
        if (pagerState.currentPage > safeMax) {
            pagerState.scrollToPage(safeMax)
        }
    }

    Surface(
        shape = dockShape,
        color = cardContainer,
        shadowElevation = if (isSimple && !isDark) 2.dp else 0.dp,
        tonalElevation = if (isSimple && isDark) 1.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(dockShape)
            .border(1.dp, cardBorder, dockShape)
            .then(
                if (isSimple) {
                    Modifier
                } else {
                    Modifier.drawBehind {
                        val waveColor = if (isDark) {
                            ShiiraTokens.CardBlue.copy(alpha = 0.07f)
                        } else {
                            ShiiraTokens.CardBlue.copy(alpha = 0.38f)
                        }
                        drawPath(
                            path = buildWaveRibbonPath(
                                width = size.width,
                                height = size.height,
                                startXRatio = 0.35f,
                                crestRatio = 0.30f
                            ),
                            color = waveColor
                        )
                    }
                }
            )
            .testTag("ntp_most_visited_section")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp)
                .testTag("ntp_most_visited_row"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when {
                pages.isEmpty() -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(61.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                ShiiraFeedback.click()
                                onAddClick()
                            }
                            .padding(horizontal = 12.dp)
                            .testTag("ntp_shortcuts_empty_row"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = if (isDark) 0.16f else 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = stringResource(R.string.home_add_shortcut_action),
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.home_shortcuts_empty),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = labelColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                pages.size == 1 -> {
                    ShortcutSingleRowPage(
                        pageItems = pages.first(),
                        columnsPerRow = columnsPerRow,
                        labelColor = labelColor,
                        onOpenUrl = onOpenUrl,
                        onEditShortcut = onEditShortcut,
                        onDeleteShortcut = onDeleteShortcut,
                        onReorderPageItems = { reorderedPage ->
                            onReorderShortcuts(reorderedPage)
                        }
                    )
                }

                else -> {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(61.dp)
                            .testTag("ntp_shortcuts_pager"),
                        verticalAlignment = Alignment.CenterVertically
                    ) { pageIndex ->
                        val pageStart = pageIndex * columnsPerRow
                        val pageItems = pages[pageIndex]
                        ShortcutSingleRowPage(
                            pageItems = pageItems,
                            columnsPerRow = columnsPerRow,
                            labelColor = labelColor,
                            onOpenUrl = onOpenUrl,
                            onEditShortcut = onEditShortcut,
                            onDeleteShortcut = onDeleteShortcut,
                            onReorderPageItems = { reorderedPage ->
                                val updated = shortcuts.toMutableList()
                                reorderedPage.forEachIndexed { idx, item ->
                                    val globalIdx = pageStart + idx
                                    if (globalIdx in updated.indices) {
                                        updated[globalIdx] = item
                                    }
                                }
                                onReorderShortcuts(updated)
                            }
                        )
                    }

                    Spacer(Modifier.height(6.dp))

                    Row(
                        modifier = Modifier
                            .testTag("ntp_shortcuts_pager_dots")
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(pages.size) { index ->
                            val isSelected = pagerState.currentPage == index
                            val dotWidth by animateDpAsState(
                                targetValue = if (isSelected) 20.dp else 7.dp,
                                label = "shortcut_page_dot_width"
                            )
                            Box(
                                modifier = Modifier
                                    .width(dotWidth)
                                    .height(7.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) activeDotColor else inactiveDotColor)
                                    .testTag("ntp_shortcut_page_dot_$index")
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShortcutSingleRowPage(
    pageItems: List<ShortcutEntity>,
    columnsPerRow: Int,
    labelColor: Color,
    onOpenUrl: (String) -> Unit,
    onEditShortcut: (ShortcutEntity) -> Unit,
    onDeleteShortcut: (Long) -> Unit = {},
    onReorderPageItems: (List<ShortcutEntity>) -> Unit = {}
) {
    var localItems by remember(pageItems) { mutableStateOf(pageItems) }
    var rowWidthPx by remember { mutableFloatStateOf(0f) }
    var draggingId by remember { mutableStateOf<Long?>(null) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragMoved by remember { mutableStateOf(false) }
    var contextMenuShortcutId by remember { mutableStateOf<Long?>(null) }
    val slotWidthPx = if (columnsPerRow > 0 && rowWidthPx > 0f) rowWidthPx / columnsPerRow else 1f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(61.dp)
            .onSizeChanged { rowWidthPx = it.width.toFloat() },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        localItems.forEachIndexed { index, shortcut ->
            val rawLabel = shortcut.title.ifBlank { shortcut.url.hostLabel() }
            val shortLabel = rawLabel.firstWordLabel()
            val isDragging = draggingId == shortcut.id
            val tileShape = RoundedCornerShape(14.dp)

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(61.dp)
                    .zIndex(if (isDragging) 2f else 0f)
                    .offset {
                        IntOffset(x = if (isDragging) dragOffsetX.roundToInt() else 0, y = 0)
                    }
                    .graphicsLayer {
                        val scale = if (isDragging) 1.08f else 1f
                        scaleX = scale
                        scaleY = scale
                        shadowElevation = if (isDragging) 8f else 0f
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(tileShape)
                        .desktopHoverAndFocus(shape = tileShape)
                        .desktopRightClick(key = "shortcut_rc_${shortcut.id}") {
                            contextMenuShortcutId = shortcut.id
                        }
                        .pointerInput(shortcut.id, localItems.size, slotWidthPx) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    ShiiraFeedback.selection()
                                    draggingId = shortcut.id
                                    dragOffsetX = 0f
                                    dragMoved = false
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffsetX += dragAmount.x
                                    val currentIdx = localItems.indexOfFirst { it.id == shortcut.id }
                                    if (currentIdx >= 0 && slotWidthPx > 1f) {
                                        val targetIdx = computeShortcutSwapTarget(
                                            currentIndex = currentIdx,
                                            dragOffsetPx = dragOffsetX,
                                            slotWidthPx = slotWidthPx,
                                            itemCount = localItems.size
                                        )
                                        if (targetIdx != currentIdx) {
                                            val reordered = reorderListItems(localItems, currentIdx, targetIdx)
                                            localItems = reordered
                                            dragOffsetX -= (targetIdx - currentIdx) * slotWidthPx
                                            dragMoved = true
                                            ShiiraFeedback.dialTick()
                                        }
                                    }
                                },
                                onDragEnd = {
                                    val moved = dragMoved
                                    val finalItems = localItems
                                    draggingId = null
                                    dragOffsetX = 0f
                                    dragMoved = false
                                    if (moved) {
                                        onReorderPageItems(finalItems)
                                    } else {
                                        onEditShortcut(shortcut)
                                    }
                                },
                                onDragCancel = {
                                    draggingId = null
                                    dragOffsetX = 0f
                                    dragMoved = false
                                    localItems = pageItems
                                }
                            )
                        }
                        .combinedClickable(
                            onClick = {
                                ShiiraFeedback.click()
                                onOpenUrl(shortcut.url)
                            },
                            onLongClick = { onEditShortcut(shortcut) }
                        )
                        .padding(vertical = 2.dp)
                        .testTag("ntp_shortcut_tile_${shortcut.id}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    SiteAvatar(
                        title = rawLabel,
                        url = shortcut.url,
                        accentColor = shortcut.accentColor,
                        size = 40.dp
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = shortLabel,
                        fontSize = 10.5.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = labelColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }

                DropdownMenu(
                    expanded = contextMenuShortcutId == shortcut.id,
                    onDismissRequest = { contextMenuShortcutId = null }
                ) {
                    DropdownMenuItem(
                        text = { Text("Open") },
                        leadingIcon = { Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            contextMenuShortcutId = null
                            onOpenUrl(shortcut.url)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Edit") },
                        leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            contextMenuShortcutId = null
                            onEditShortcut(shortcut)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Remove", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            contextMenuShortcutId = null
                            onDeleteShortcut(shortcut.id)
                        }
                    )
                }
            }
        }

        val emptySlots = (columnsPerRow - localItems.size).coerceAtLeast(0)
        repeat(emptySlots) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

/**
 * Quick Shortcuts Part 2 — Bookmarks Dock Card:
 * - External heading ("Bookmarks" + "See all") lives cleanly outside above this card.
 * - Controlled independently by `settings.showNtpBookmarks` (OFF by default).
 * - When the user has saved bookmarks, displays them (6 per row, swipeable if > 6).
 * - When no user bookmarks exist yet, displays 6 built-in local starter bookmarks (`HOME_DEFAULT_BOOKMARKS`)
 *   that remain strictly local and are NEVER inserted into Room or synced to any cloud account.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HomeBookmarksDockCard(
    bookmarks: List<BookmarkEntity>,
    onOpenUrl: (String) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val cardContainer = when {
        isSimple && isDark -> MaterialTheme.colorScheme.surfaceContainerLow
        isSimple -> Color.White
        isDark -> ShiiraTokens.DarkContainer
        else -> ShiiraTokens.LightContainer
    }
    val cardBorder = when {
        isSimple -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.78f else 0.9f)
        isDark -> ShiiraTokens.CardPurple.copy(alpha = 0.20f)
        else -> ShiiraTokens.OnCardPurple.copy(alpha = 0.10f)
    }
    val labelColor = if (isSimple) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) ShiiraTokens.DarkOnSurfaceVariant else ShiiraTokens.LightOnSurfaceVariant
    val activeDotColor = if (isSimple) MaterialTheme.colorScheme.primary else if (isDark) ShiiraTokens.DarkPrimary else ShiiraTokens.LightPrimary
    val inactiveDotColor = if (isSimple) {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    } else if (isDark) {
        ShiiraTokens.DarkOnSurfaceVariant.copy(alpha = 0.35f)
    } else {
        ShiiraTokens.LightOnSurfaceVariant.copy(alpha = 0.30f)
    }
    val dockShape = RoundedCornerShape(24.dp)

    val columnsPerRow = 6
    val displayItems: List<HomeDefaultBookmarkItem> = remember(bookmarks) {
        if (bookmarks.isNotEmpty()) {
            bookmarks.map { bm ->
                HomeDefaultBookmarkItem(
                    title = bm.title.ifBlank { bm.url.hostLabel() },
                    url = bm.url
                )
            }
        } else {
            HOME_DEFAULT_BOOKMARKS
        }
    }
    val pages: List<List<HomeDefaultBookmarkItem>> = remember(displayItems) {
        displayItems.chunked(columnsPerRow)
    }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { pages.size.coerceAtLeast(1) })
    LaunchedEffect(pages.size) {
        val safeMax = (pages.size - 1).coerceAtLeast(0)
        if (pagerState.currentPage > safeMax) {
            pagerState.scrollToPage(safeMax)
        }
    }

    Surface(
        shape = dockShape,
        color = cardContainer,
        shadowElevation = if (isSimple && !isDark) 2.dp else 0.dp,
        tonalElevation = if (isSimple && isDark) 1.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(dockShape)
            .border(1.dp, cardBorder, dockShape)
            .then(
                if (isSimple) {
                    Modifier
                } else {
                    Modifier.drawBehind {
                        val waveColor = if (isDark) {
                            ShiiraTokens.CardPurple.copy(alpha = 0.07f)
                        } else {
                            ShiiraTokens.CardPurple.copy(alpha = 0.32f)
                        }
                        drawPath(
                            path = buildWaveRibbonPath(
                                width = size.width,
                                height = size.height,
                                startXRatio = 0.52f,
                                crestRatio = 0.28f
                            ),
                            color = waveColor
                        )
                    }
                }
            )
            .testTag("ntp_bookmarks_section")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (pages.size <= 1) {
                BookmarkSingleRowPage(
                    pageItems = pages.first(),
                    columnsPerRow = columnsPerRow,
                    labelColor = labelColor,
                    onOpenUrl = onOpenUrl
                )
            } else {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(61.dp)
                        .testTag("ntp_bookmarks_pager"),
                    verticalAlignment = Alignment.CenterVertically
                ) { pageIndex ->
                    BookmarkSingleRowPage(
                        pageItems = pages[pageIndex],
                        columnsPerRow = columnsPerRow,
                        labelColor = labelColor,
                        onOpenUrl = onOpenUrl
                    )
                }

                Spacer(Modifier.height(6.dp))

                Row(
                    modifier = Modifier
                        .testTag("ntp_bookmarks_pager_dots")
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(pages.size) { index ->
                        val isSelected = pagerState.currentPage == index
                        val dotWidth by animateDpAsState(
                            targetValue = if (isSelected) 20.dp else 7.dp,
                            label = "bookmark_page_dot_width"
                        )
                        Box(
                            modifier = Modifier
                                .width(dotWidth)
                                .height(7.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) activeDotColor else inactiveDotColor)
                                .testTag("ntp_bookmark_page_dot_$index")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BookmarkSingleRowPage(
    pageItems: List<HomeDefaultBookmarkItem>,
    columnsPerRow: Int,
    labelColor: Color,
    onOpenUrl: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(61.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        pageItems.forEach { bookmark ->
            val shortLabel = bookmark.title.firstWordLabel()

            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(61.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        ShiiraFeedback.click()
                        onOpenUrl(bookmark.url)
                    }
                    .padding(vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                SiteAvatar(
                    title = bookmark.title,
                    url = bookmark.url,
                    size = 40.dp
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = shortLabel,
                    fontSize = 10.5.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }

        val emptySlots = (columnsPerRow - pageItems.size).coerceAtLeast(0)
        repeat(emptySlots) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

internal fun String.hostLabel(): String =
    removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore('/').ifBlank { this }

internal fun String.initial(): String =
    hostLabel().take(1).uppercase().ifBlank { "?" }

/**
 * Extracts only the clean first word of a site or tab title so every icon tile in the dock cards
 * displays a consistent single-word label.
 */
internal fun String.firstWordLabel(): String {
    val clean = trim()
        .removePrefix("https://")
        .removePrefix("http://")
        .removePrefix("www.")
    val token = clean.split(Regex("[\\s|\\-–—:•/._]+")).firstOrNull { it.isNotBlank() }.orEmpty()
    return token.ifBlank { clean.take(8) }
}
