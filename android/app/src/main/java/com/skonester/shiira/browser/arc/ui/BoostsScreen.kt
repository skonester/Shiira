package com.skonester.shiira.browser.arc.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.Boost
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.ExpressiveTopHeader
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor
import com.skonester.shiira.browser.viewmodel.*

@Composable
internal fun BoostsHost(viewModel: BrowserViewModel) {
    val boosts by viewModel.boosts.collectAsStateWithLifecycle()
    BoostsScreen(
        boosts = boosts,
        onBack = { viewModel.navigateSettingsBack() },
        onEdit = { viewModel.openBoostEditor(it) },
        onSave = { origin, boost -> viewModel.saveBoost(origin, boost) }
    )
}

/** Settings > Boosts: the sites the user has changed. */
@Composable
internal fun BoostsScreen(
    boosts: Map<String, Boost>,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onSave: (String, Boost) -> Unit
) {
    BackHandler { onBack() }
    val sites = boosts.entries.sortedBy { it.key.substringAfter("://") }
    Scaffold(
        containerColor = expressiveCanvasColor(),
        topBar = { ExpressiveTopHeader(title = stringResource(R.string.arc_boosts_title), onBack = onBack) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).navigationBarsPadding().testTag("arc_boosts_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item(key = "intro") {
                Text(
                    text = stringResource(R.string.arc_boost_body) + " " +
                        stringResource(if (sites.isEmpty()) R.string.arc_boosts_empty else R.string.arc_boosts_how),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 2.dp, bottom = 10.dp)
                )
            }
            itemsIndexed(sites, key = { _, it -> it.key }) { index, (origin, boost) ->
                val host = origin.substringAfter("://")
                val switchLabel = stringResource(R.string.arc_boosts_switch_fmt, host)
                ExpressiveGroupedCard(index = index, totalCount = sites.size) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { onEdit(origin) }
                            .heightIn(min = 64.dp)
                            .padding(start = 20.dp, end = 16.dp)
                            .testTag("arc_boost_site_$host"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(host, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val parts = listOfNotNull(
                                stringResource(R.string.arc_boosts_css).takeIf { boost.css.isNotBlank() },
                                boost.zaps.size.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.arc_zap_hidden, it, it) }
                            )
                            Text(
                                text = parts.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = boost.enabled,
                            onCheckedChange = { onSave(origin, boost.copy(enabled = it)) },
                            modifier = Modifier.semantics { contentDescription = switchLabel }
                        )
                    }
                }
            }
        }
    }
}
