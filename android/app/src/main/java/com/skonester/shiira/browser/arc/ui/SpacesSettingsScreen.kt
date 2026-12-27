package com.skonester.shiira.browser.arc.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.PictureInPicture
import androidx.compose.material.icons.outlined.ViewSidebar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skonester.shiira.browser.arc.SidebarMenu
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.ARCHIVE_HOUR_CHOICES
import com.skonester.shiira.browser.arc.ArcOptions
import com.skonester.shiira.browser.arc.ArcState
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.ExpressiveTopHeader
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor
import com.skonester.shiira.browser.ui.screens.ExpressiveRadioCard
import com.skonester.shiira.browser.ui.screens.ExpressiveSettingsSectionTitle
import com.skonester.shiira.browser.ui.screens.ExpressiveSwitchCard
import com.skonester.shiira.browser.viewmodel.*

@Composable
internal fun SpacesSettingsHost(viewModel: BrowserViewModel) {
    val state by viewModel.arcState.collectAsStateWithLifecycle()
    SpacesSettingsScreen(
        state = state,
        onBack = { viewModel.navigateSettingsBack() },
        onUpdateOptions = { viewModel.updateArcOptions(it) },
        onMenu = { viewModel.showArcMenu(it) }
    )
}

/** Settings > Spaces and sidebar. */
@Composable
internal fun SpacesSettingsScreen(
    state: ArcState,
    onBack: () -> Unit,
    onUpdateOptions: ((ArcOptions) -> ArcOptions) -> Unit,
    onMenu: (SidebarMenu) -> Unit
) {
    BackHandler { onBack() }
    val options = state.options
    Scaffold(
        containerColor = expressiveCanvasColor(),
        topBar = { ExpressiveTopHeader(title = stringResource(R.string.arc_settings_title), onBack = onBack) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).navigationBarsPadding().testTag("arc_settings_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item(key = "sidebar_button") {
                ExpressiveSettingsSectionTitle(stringResource(R.string.arc_sidebar))
                ExpressiveSwitchCard(
                    index = 0,
                    totalCount = 2,
                    title = stringResource(R.string.arc_settings_button_title),
                    subtitle = stringResource(R.string.arc_settings_button_body),
                    checked = options.sidebarButtonOnPages,
                    icon = Icons.Outlined.ViewSidebar,
                    pastel = ShiiraPastelPalette.Mint,
                    testTag = "arc_settings_sidebar_button",
                    onCheckedChange = { on -> onUpdateOptions { it.copy(sidebarButtonOnPages = on) } }
                )
                Spacer(Modifier.height(2.dp))
                ExpressiveSwitchCard(
                    index = 1,
                    totalCount = 2,
                    title = stringResource(R.string.arc_settings_peek_title),
                    subtitle = stringResource(R.string.arc_settings_peek_body),
                    checked = options.peekLinks,
                    icon = Icons.Outlined.PictureInPicture,
                    pastel = ShiiraPastelPalette.Purple,
                    testTag = "arc_settings_peek_links",
                    onCheckedChange = { on -> onUpdateOptions { it.copy(peekLinks = on) } }
                )
            }
            item(key = "archive_title") {
                Spacer(Modifier.height(14.dp))
                ExpressiveSettingsSectionTitle(stringResource(R.string.arc_settings_archive_title))
                Text(
                    text = stringResource(R.string.arc_settings_archive_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 2.dp, bottom = 10.dp)
                )
            }
            itemsIndexed(ARCHIVE_HOUR_CHOICES, key = { _, hours -> "hours_$hours" }) { index, hours ->
                ExpressiveRadioCard(
                    index = index,
                    totalCount = ARCHIVE_HOUR_CHOICES.size,
                    title = archiveHoursLabel(hours),
                    subtitle = null,
                    selected = options.archiveHours == hours,
                    testTag = "arc_settings_archive_$hours",
                    onSelect = { onUpdateOptions { it.copy(archiveHours = hours) } }
                )
            }
            item(key = "spaces_title") {
                Spacer(Modifier.height(14.dp))
                ExpressiveSettingsSectionTitle(stringResource(R.string.arc_settings_spaces))
            }
            val spaces = state.orderedSpaces
            itemsIndexed(spaces, key = { _, space -> space.id }) { index, space ->
                ExpressiveGroupedCard(index = index, totalCount = spaces.size + 2) {
                    SpaceRow(space) { onMenu(SidebarMenu.Space(space.id)) }
                }
            }
            item(key = "new_space") {
                ExpressiveGroupedCard(index = spaces.size, totalCount = spaces.size + 2) {
                    MenuRow(
                        icon = Icons.Default.Add,
                        label = stringResource(R.string.arc_new_space),
                        testTag = "arc_settings_new_space"
                    ) { onMenu(SidebarMenu.NewSpace) }
                }
            }
            item(key = "import_bookmarks") {
                ExpressiveGroupedCard(index = spaces.size + 1, totalCount = spaces.size + 2) {
                    MenuRow(
                        icon = Icons.Outlined.FileOpen,
                        label = stringResource(R.string.arc_import_title),
                        testTag = "arc_settings_import"
                    ) { onMenu(SidebarMenu.PickBookmarks) }
                }
            }
        }
    }
}
