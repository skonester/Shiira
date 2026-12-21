package com.skonester.shiira.browser.ui.screens.support

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.ContributorRankEntry
import com.skonester.shiira.browser.data.DiscoverImageCache
import com.skonester.shiira.browser.data.GitHubCommunityRepository
import com.skonester.shiira.browser.data.IssueReporterRankEntry
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.feedback.stepScrollSound
import com.skonester.shiira.browser.ui.components.ShiiraPastelPair
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.ExpressiveHeaderScallopAction
import com.skonester.shiira.browser.ui.components.ExpressiveTopHeader
import com.skonester.shiira.browser.ui.components.LocalExpressiveSurfacePastel
import com.skonester.shiira.browser.ui.components.drawAmbientSettingsCanvas
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor
import com.skonester.shiira.browser.ui.components.expressiveCardColor
import com.skonester.shiira.browser.ui.screens.ExpressiveSettingsSectionTitle
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme
import kotlinx.coroutines.launch

/**
 * Dual Creator cards (`@BansifyOfficial` and Pawan Kumar Meena / `@PawanGothwaad`)
 * plus live GitHub Contributors & Issue Reporters leaderboard.
 */
@Composable
fun CommunityCreditsScreen(
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val canvasBg = expressiveCanvasColor()
    val activePastel = ShiiraPastelPalette.Purple

    var snapshot by remember { mutableStateOf(GitHubCommunityRepository.loadCachedSnapshot(context)) }
    var isLoading by remember { mutableStateOf(snapshot == null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Contributors, 1 = Issue Reporters

    fun refreshLeaderboard(force: Boolean) {
        scope.launch {
            isLoading = true
            errorMessage = null
            GitHubCommunityRepository.fetchCommunitySnapshot(context, forceRefresh = force)
                .onSuccess { data ->
                    snapshot = data
                    isLoading = false
                }
                .onFailure { err ->
                    isLoading = false
                    if (snapshot == null) {
                        errorMessage = err.message?.takeIf { it.isNotBlank() }
                            ?: "Unable to load GitHub leaderboard right now."
                    }
                }
        }
    }

    LaunchedEffect(Unit) {
        refreshLeaderboard(force = false)
    }

    CompositionLocalProvider(LocalExpressiveSurfacePastel provides activePastel) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasBg)
                .drawBehind {
                    if (!isSimple) {
                        drawAmbientSettingsCanvas(
                            isDark = isDark,
                            primaryPastel = activePastel,
                            includeTopGradientWash = true
                        )
                    }
                }
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("community_credits_screen"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ExpressiveTopHeader(
                title = stringResource(R.string.community_credits_title),
                onBack = onBack,
                backTestTag = "community_credits_back_button",
                actions = {
                    ExpressiveHeaderScallopAction(
                        icon = Icons.Outlined.Refresh,
                        contentDescription = stringResource(R.string.community_credits_refresh),
                        onClick = { refreshLeaderboard(force = true) },
                        pastel = activePastel,
                        modifier = Modifier.testTag("community_credits_refresh_button")
                    )
                }
            )

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .stepScrollSound(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Creators section header + two separate matching Creator cards
                item(key = "creators_section_heading") {
                    ExpressiveSettingsSectionTitle("Creators")
                }

                item(key = "creator_card_shiira") {
                    CreatorProfileCard(
                        displayName = snapshot?.creator?.name?.takeIf { it.isNotBlank() }
                            ?: GitHubCommunityRepository.CREATOR_USERNAME,
                        username = snapshot?.creator?.login?.takeIf { it.isNotBlank() }
                            ?: GitHubCommunityRepository.CREATOR_USERNAME,
                        bio = snapshot?.creator?.bio?.takeIf { it.isNotBlank() }
                            ?: "Official creator of Shiira.",
                        avatarUrl = snapshot?.creator?.avatarUrl,
                        fallbackInitial = "B",
                        pastel = ShiiraPastelPalette.Purple,
                        testTag = "community_creator_card_shiira",
                        onClick = {
                            onOpenUrl(snapshot?.creator?.htmlUrl ?: GitHubCommunityRepository.CREATOR_PROFILE_URL)
                        }
                    )
                }

                item(key = "creator_card_pawan") {
                    CreatorProfileCard(
                        displayName = snapshot?.manager?.name?.takeIf { it.isNotBlank() }
                            ?: GitHubCommunityRepository.MANAGER_DISPLAY_NAME,
                        username = snapshot?.manager?.login?.takeIf { it.isNotBlank() }
                            ?: GitHubCommunityRepository.MANAGER_USERNAME,
                        bio = snapshot?.manager?.bio?.takeIf { it.isNotBlank() }
                            ?: "Creator of Shiira.",
                        avatarUrl = snapshot?.manager?.avatarUrl,
                        fallbackInitial = "P",
                        pastel = ShiiraPastelPalette.Peach,
                        testTag = "community_creator_card_pawan",
                        onClick = {
                            onOpenUrl(snapshot?.manager?.htmlUrl ?: GitHubCommunityRepository.MANAGER_PROFILE_URL)
                        }
                    )
                }

                // 2. Segmented Full-Pill Switcher (Contributors | Issue Reporters)
                item(key = "community_tab_switcher") {
                    CommunitySegmentedTabs(
                        selectedIndex = selectedTab,
                        contributorsCount = snapshot?.contributors?.size ?: 0,
                        reportersCount = snapshot?.topIssueReporters?.size ?: 0,
                        onSelect = { selectedTab = it }
                    )
                }

                if (isLoading && snapshot == null) {
                    item(key = "community_loading") {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = expressiveCardColor(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.4.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = stringResource(R.string.community_credits_loading),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else if (errorMessage != null && snapshot == null) {
                    item(key = "community_error") {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = expressiveCardColor(),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Surface(
                                        onClick = {
                                            ShiiraFeedback.click()
                                            refreshLeaderboard(force = true)
                                        },
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("Retry", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                        }
                                    }
                                    Surface(
                                        onClick = {
                                            ShiiraFeedback.click()
                                            onOpenUrl(GitHubCommunityRepository.REPO_URL)
                                        },
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("Open GitHub", fontWeight = FontWeight.Medium, fontSize = 14.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val data = snapshot
                    if (selectedTab == 0) {
                        val contributors = data?.contributors.orEmpty()
                        val maxContributions = contributors.maxOfOrNull { it.contributions }?.coerceAtLeast(1) ?: 1

                        item(key = "contributors_header") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                ExpressiveSettingsSectionTitle(stringResource(R.string.community_contributors_heading))
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp
                                    )
                                }
                            }
                        }

                        if (contributors.isEmpty()) {
                            item(key = "contributors_empty") {
                                EmptyLeaderboardCard(
                                    text = "No contributors returned from GitHub yet.",
                                    onOpenGitHub = { onOpenUrl(GitHubCommunityRepository.REPO_URL) }
                                )
                            }
                        } else {
                            itemsIndexed(
                                items = contributors,
                                key = { _, item -> "contributor_${item.login}" }
                            ) { index, entry ->
                                ContributorRankCard(
                                    index = index,
                                    totalCount = contributors.size,
                                    entry = entry,
                                    maxContributions = maxContributions,
                                    onClick = { onOpenUrl(entry.htmlUrl) }
                                )
                            }
                        }
                    } else {
                        val reporters = data?.topIssueReporters.orEmpty()

                        item(key = "issues_summary_strip") {
                            IssuesSummaryMetricsRow(
                                totalIssues = data?.totalIssuesCount ?: 0,
                                totalComments = data?.totalCommentsCount ?: 0,
                                totalReporters = reporters.size
                            )
                        }

                        item(key = "issue_reporters_heading") {
                            ExpressiveSettingsSectionTitle(stringResource(R.string.community_issue_reporters_heading))
                        }

                        if (reporters.isEmpty()) {
                            item(key = "issue_reporters_empty") {
                                EmptyLeaderboardCard(
                                    text = "No public GitHub issue reporters found yet.",
                                    onOpenGitHub = { onOpenUrl(GitHubCommunityRepository.ISSUES_URL) }
                                )
                            }
                        } else {
                            itemsIndexed(
                                items = reporters,
                                key = { _, item -> "reporter_${item.login}" }
                            ) { index, entry ->
                                IssueReporterRankCard(
                                    index = index,
                                    totalCount = reporters.size,
                                    entry = entry,
                                    onClick = { onOpenUrl(entry.htmlUrl) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreatorProfileCard(
    displayName: String,
    username: String,
    bio: String,
    avatarUrl: String?,
    fallbackInitial: String,
    pastel: ShiiraPastelPair,
    testTag: String,
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current

    val cardBrush = if (isSimple) {
        Brush.horizontalGradient(listOf(expressiveCardColor(), expressiveCardColor()))
    } else {
        Brush.horizontalGradient(
            listOf(
                pastel.container.copy(alpha = if (isDark) 0.16f else 0.42f),
                expressiveCardColor()
            )
        )
    }

    val borderColor = if (isSimple) {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    } else {
        pastel.container.copy(alpha = if (isDark) 0.48f else 0.95f)
    }

    val accentColor = if (isSimple || isDark) {
        MaterialTheme.colorScheme.primary
    } else {
        pastel.onContainer
    }

    Surface(
        onClick = {
            ShiiraFeedback.click()
            onClick()
        },
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent,
        border = BorderStroke(1.2.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(cardBrush)
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            GitHubAvatarCircle(
                avatarUrl = avatarUrl,
                fallbackInitial = fallbackInitial,
                size = 56.dp,
                ringColor = accentColor
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.5.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    RoleBadgePill(
                        label = "CREATOR",
                        icon = Icons.Outlined.Verified,
                        pastel = pastel,
                        compact = true
                    )
                }

                Text(
                    text = "@$username",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = bio,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 16.sp
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                contentDescription = "Open $username GitHub profile",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun RoleBadgePill(
    label: String,
    icon: ImageVector? = null,
    pastel: ShiiraPastelPair,
    compact: Boolean = false
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val bg = when {
        isSimple || isDark -> MaterialTheme.colorScheme.primaryContainer
        else -> pastel.container
    }
    val fg = when {
        isSimple || isDark -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> pastel.onContainer
    }
    Surface(shape = CircleShape, color = bg) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 7.dp else 10.dp,
                vertical = if (compact) 2.dp else 4.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(if (compact) 11.dp else 13.dp)
                )
            }
            Text(
                text = label,
                fontSize = if (compact) 8.5.sp else 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.55.sp,
                color = fg,
                maxLines = 1
            )
        }
    }
}


@Composable
private fun CommunitySegmentedTabs(
    selectedIndex: Int,
    contributorsCount: Int,
    reportersCount: Int,
    onSelect: (Int) -> Unit
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val contribTitle = if (contributorsCount > 0) "Contributors ($contributorsCount)" else "Contributors"
            val issuesTitle = if (reportersCount > 0) "Issues ($reportersCount)" else "Issues"

            listOf(contribTitle, issuesTitle).forEachIndexed { idx, label ->
                val selected = selectedIndex == idx
                Surface(
                    onClick = {
                        ShiiraFeedback.selection()
                        onSelect(idx)
                    },
                    shape = CircleShape,
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    contentColor = if (selected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag(if (idx == 0) "community_tab_contributors" else "community_tab_issues")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text(
                            text = label,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContributorRankCard(
    index: Int,
    totalCount: Int,
    entry: ContributorRankEntry,
    maxContributions: Int,
    onClick: () -> Unit
) {
    val share = (entry.contributions.toFloat() / maxContributions.coerceAtLeast(1)).coerceIn(0.05f, 1f)
    val isTopThree = entry.rank <= 3

    ExpressiveGroupedCard(
        index = index,
        totalCount = totalCount,
        pastel = when (entry.rank) {
            1 -> ShiiraPastelPalette.Peach
            2 -> ShiiraPastelPalette.Blue
            3 -> ShiiraPastelPalette.Mint
            else -> ShiiraPastelPalette.Purple
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("contributor_card_${entry.login}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    ShiiraFeedback.click()
                    onClick()
                }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RankBadgePill(rank = entry.rank)

            GitHubAvatarCircle(
                avatarUrl = entry.avatarUrl,
                fallbackInitial = entry.login.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                size = 44.dp,
                ringColor = if (isTopThree) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "@${entry.login}",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (entry.isCreator || entry.isManager) {
                        RoleBadgePill(
                            label = "CREATOR",
                            pastel = if (entry.isCreator) ShiiraPastelPalette.Purple else ShiiraPastelPalette.Peach,
                            compact = true
                        )
                    }
                }

                LinearProgressIndicator(
                    progress = { share },
                    color = if (isTopThree) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape)
                )
            }

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Text(
                    text = "${entry.contributions}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun IssuesSummaryMetricsRow(
    totalIssues: Int,
    totalComments: Int,
    totalReporters: Int
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SummaryMetricTile(
            label = "Issues",
            value = totalIssues.toString(),
            pastel = ShiiraPastelPalette.Peach,
            modifier = Modifier.weight(1f)
        )
        SummaryMetricTile(
            label = "Comments",
            value = totalComments.toString(),
            pastel = ShiiraPastelPalette.Blue,
            modifier = Modifier.weight(1f)
        )
        SummaryMetricTile(
            label = "Reporters",
            value = totalReporters.toString(),
            pastel = ShiiraPastelPalette.Mint,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SummaryMetricTile(
    label: String,
    value: String,
    pastel: ShiiraPastelPair,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isSimple || isDark) {
            MaterialTheme.colorScheme.surfaceContainer
        } else {
            pastel.container.copy(alpha = 0.65f)
        },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontFamily = FontFamily.Monospace,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = if (isSimple || isDark) MaterialTheme.colorScheme.onSurface else pastel.onContainer
            )
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = if (isSimple || isDark) MaterialTheme.colorScheme.onSurfaceVariant else pastel.onContainer.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
private fun IssueReporterRankCard(
    index: Int,
    totalCount: Int,
    entry: IssueReporterRankEntry,
    onClick: () -> Unit
) {
    ExpressiveGroupedCard(
        index = index,
        totalCount = totalCount,
        pastel = ShiiraPastelPalette.Blue,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("issue_reporter_card_${entry.login}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    ShiiraFeedback.click()
                    onClick()
                }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RankBadgePill(rank = entry.rank)

            GitHubAvatarCircle(
                avatarUrl = entry.avatarUrl,
                fallbackInitial = entry.login.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                size = 44.dp,
                ringColor = if (entry.rank <= 3) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "@${entry.login}",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (entry.isCreator || entry.isManager) {
                        RoleBadgePill(
                            label = "CREATOR",
                            pastel = if (entry.isCreator) ShiiraPastelPalette.Purple else ShiiraPastelPalette.Peach,
                            compact = true
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BugReport,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "${entry.issuesCreated} issues (${entry.openIssues} open)",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "${entry.commentsReceived}",
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                contentDescription = "Open GitHub profile",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun EmptyLeaderboardCard(
    text: String,
    onOpenGitHub: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = expressiveCardColor(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Surface(
                onClick = {
                    ShiiraFeedback.click()
                    onOpenGitHub()
                },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 18.dp)
                ) {
                    Text("Open on GitHub", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
internal fun RankBadgePill(
    rank: Int,
    isCreatorFallback: Boolean = false
) {
    val (bg, fg) = when (rank) {
        1 -> Color(0xFFFEF3C7) to Color(0xFF92400E) // Gold
        2 -> Color(0xFFE5E7EB) to Color(0xFF374151) // Silver
        3 -> Color(0xFFFFEDD5) to Color(0xFF9A3412) // Bronze
        else -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = CircleShape,
        color = bg,
        border = if (rank in 1..3) BorderStroke(1.dp, fg.copy(alpha = 0.25f)) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (rank in 1..3 || isCreatorFallback) {
                Icon(
                    imageVector = Icons.Outlined.EmojiEvents,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(12.dp)
                )
            }
            Text(
                text = "#$rank",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = fg
            )
        }
    }
}

@Composable
internal fun GitHubAvatarCircle(
    avatarUrl: String?,
    fallbackInitial: String,
    size: Dp,
    ringColor: Color
) {
    val context = LocalContext.current
    var bitmap by remember(avatarUrl) {
        mutableStateOf<Bitmap?>(DiscoverImageCache.peekMemory(avatarUrl))
    }

    LaunchedEffect(avatarUrl) {
        val url = avatarUrl?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        if (bitmap == null) {
            bitmap = DiscoverImageCache.load(context, url)
        }
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .border(1.5.dp, ringColor.copy(alpha = 0.55f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null && !bmp.isRecycled) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "GitHub avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = fallbackInitial.take(1).uppercase(),
                fontSize = (size.value * 0.40f).sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}
