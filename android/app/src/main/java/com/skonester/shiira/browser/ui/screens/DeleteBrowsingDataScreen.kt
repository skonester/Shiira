package com.skonester.shiira.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.TimeRange
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.drawBehind
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.ExpressivePastelHeroHeader
import com.skonester.shiira.browser.ui.components.LocalExpressiveSurfacePastel
import com.skonester.shiira.browser.ui.components.drawAmbientSettingsCanvas
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeleteBrowsingDataScreen(
    historyCount: Int,
    openNormalTabCount: Int,
    onBack: () -> Unit,
    onConfirmClear: (
        timeRange: TimeRange,
        clearHistory: Boolean,
        clearCookies: Boolean,
        clearCache: Boolean,
        clearSiteData: Boolean,
        closeOpenTabs: Boolean
    ) -> Unit
) {
    BackHandler { onBack() }

    val isDark = LocalIsDarkBrowserTheme.current
    val canvasBg = expressiveCanvasColor()
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Basic, 1 = Advanced
    var timeRange by remember { mutableStateOf(TimeRange.LAST_24_HOURS) }
    var timeMenuExpanded by remember { mutableStateOf(false) }

    var clearHistory by remember { mutableStateOf(true) }
    var clearCookies by remember { mutableStateOf(true) }
    var clearCache by remember { mutableStateOf(true) }
    var clearSiteData by remember { mutableStateOf(false) }
    var closeOpenTabs by remember { mutableStateOf(false) }

    CompositionLocalProvider(LocalExpressiveSurfacePastel provides ShiiraPastelPalette.Rose) {
        Scaffold(
            containerColor = canvasBg,
            contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
            bottomBar = {
                Surface(
                    tonalElevation = 2.dp,
                    color = canvasBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        Button(
                            onClick = {
                                onConfirmClear(
                                    timeRange,
                                    clearHistory,
                                    clearCookies,
                                    clearCache,
                                    clearSiteData,
                                    closeOpenTabs
                                )
                            },
                            enabled = clearHistory || clearCookies || clearCache || clearSiteData || closeOpenTabs,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("confirm_delete_browsing_data")
                        ) {
                            Text(
                                text = stringResource(R.string.delete_data_confirm_button),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(canvasBg)
                    .drawBehind {
                        drawAmbientSettingsCanvas(
                            isDark = isDark,
                            primaryPastel = ShiiraPastelPalette.Rose,
                            includeTopGradientWash = true
                        )
                    }
                    .padding(innerPadding)
                    .statusBarsPadding(),
                contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                item(key = "delete_header") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        ExpressivePastelHeroHeader(
                            title = "Delete data",
                            subtitle = stringResource(R.string.delete_data_cookies_summary),
                            icon = Icons.Outlined.DeleteOutline,
                            pastel = ShiiraPastelPalette.Rose,
                            onBack = onBack,
                            inScrollableList = true
                        )
                    }
                }

            // Basic / Advanced Expressive Pill Toggle
            item(key = "mode_selector") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val tabs = listOf(
                        0 to stringResource(R.string.tab_basic),
                        1 to stringResource(R.string.tab_advanced)
                    )
                    tabs.forEach { (idx, label) ->
                        val isSelected = selectedTab == idx
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                ShiiraTokens.surfaceContainer()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .clickable { selectedTab = idx }
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        ShiiraTokens.onSurfaceVariant()
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Time Range Picker Card
            item(key = "time_range_card") {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    ExpressiveGroupedCard(index = 0, totalCount = 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { timeMenuExpanded = true }
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.delete_data_time_range),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Box {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = ShiiraTokens.surfaceContainerHigh()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = timeRangeLabel(timeRange),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Icon(
                                            imageVector = Icons.Default.ArrowDropDown,
                                            contentDescription = stringResource(R.string.cd_select_time_range),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = timeMenuExpanded,
                                    onDismissRequest = { timeMenuExpanded = false }
                                ) {
                                    TimeRange.entries.forEach { range ->
                                        DropdownMenuItem(
                                            text = { Text(timeRangeLabel(range)) },
                                            onClick = {
                                                timeRange = range
                                                timeMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val totalRows = if (selectedTab == 1) 5 else 3

            item(key = "row_history") {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    ExpressiveGroupedCard(index = 0, totalCount = totalRows) {
                        ClearDataCheckRow(
                            title = stringResource(R.string.delete_data_browsing_history_title),
                            summary = if (historyCount == 0) {
                                stringResource(R.string.delete_data_no_items)
                            } else {
                                stringResource(R.string.delete_data_visited_items_fmt, historyCount)
                            },
                            checked = clearHistory,
                            onCheckedChange = { clearHistory = it }
                        )
                    }
                }
            }

            item(key = "row_cookies") {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    ExpressiveGroupedCard(index = 1, totalCount = totalRows) {
                        ClearDataCheckRow(
                            title = stringResource(R.string.cookies_and_site_data),
                            summary = stringResource(R.string.delete_data_cookies_summary),
                            checked = clearCookies,
                            onCheckedChange = { clearCookies = it }
                        )
                    }
                }
            }

            item(key = "row_cache") {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    ExpressiveGroupedCard(index = 2, totalCount = totalRows) {
                        ClearDataCheckRow(
                            title = stringResource(R.string.delete_data_cached_images_title),
                            summary = stringResource(R.string.delete_data_cached_images_summary),
                            checked = clearCache,
                            onCheckedChange = { clearCache = it }
                        )
                    }
                }
            }

            if (selectedTab == 1) {
                item(key = "row_site_data") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        ExpressiveGroupedCard(index = 3, totalCount = totalRows) {
                            ClearDataCheckRow(
                                title = stringResource(R.string.delete_data_web_storage_title),
                                summary = stringResource(R.string.delete_data_web_storage_summary),
                                checked = clearSiteData,
                                onCheckedChange = { clearSiteData = it }
                            )
                        }
                    }
                }

                item(key = "row_open_tabs") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        ExpressiveGroupedCard(index = 4, totalCount = totalRows) {
                            ClearDataCheckRow(
                                title = stringResource(R.string.account_sync_open_tabs_title),
                                summary = stringResource(R.string.delete_data_open_tabs_summary_fmt, openNormalTabCount),
                                checked = closeOpenTabs,
                                onCheckedChange = { closeOpenTabs = it }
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
private fun timeRangeLabel(range: TimeRange): String =
    stringResource(
        when (range) {
            TimeRange.LAST_15_MIN -> R.string.time_range_last_15_min
            TimeRange.LAST_HOUR -> R.string.time_range_last_hour
            TimeRange.LAST_24_HOURS -> R.string.time_range_last_24_hours
            TimeRange.LAST_7_DAYS -> R.string.time_range_last_7_days
            TimeRange.LAST_4_WEEKS -> R.string.time_range_last_4_weeks
            TimeRange.ALL_TIME -> R.string.time_range_all_time
        }
    )

@Composable
private fun ClearDataCheckRow(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = summary,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
