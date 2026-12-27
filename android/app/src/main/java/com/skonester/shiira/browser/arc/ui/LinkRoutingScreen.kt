package com.skonester.shiira.browser.arc.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.ArcSpace
import com.skonester.shiira.browser.arc.LinkDestination
import com.skonester.shiira.browser.arc.LinkRouting
import com.skonester.shiira.browser.arc.MAX_ROUTE_RULES
import com.skonester.shiira.browser.arc.RouteRule
import com.skonester.shiira.browser.arc.isWebUrl
import com.skonester.shiira.browser.arc.routeMatches
import com.skonester.shiira.browser.arc.routeText
import com.skonester.shiira.browser.data.BrowserOverlay
import com.skonester.shiira.browser.data.SettingsSubScreen
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.ExpressiveTopHeader
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor
import com.skonester.shiira.browser.ui.screens.ExpressiveRadioCard
import com.skonester.shiira.browser.ui.screens.ExpressiveSettingsSectionTitle
import com.skonester.shiira.browser.viewmodel.*

@Composable
internal fun LinkRoutingHost(viewModel: BrowserViewModel) {
    val state by viewModel.arcState.collectAsStateWithLifecycle()
    val routing by viewModel.linkRouting.collectAsStateWithLifecycle()
    LinkRoutingScreen(
        routing = routing,
        spaces = state.orderedSpaces,
        onBack = { viewModel.navigateSettingsBack() },
        onSave = { viewModel.saveLinkRouting(it) },
        onOpenDefaultBrowser = { viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.DEFAULT_BROWSER)) }
    )
}

@Composable
private fun destinationLabel(destination: LinkDestination, spaces: List<ArcSpace>): String = when (destination) {
    LinkDestination.Main -> stringResource(R.string.arc_route_tab)
    LinkDestination.Little -> stringResource(R.string.arc_little)
    is LinkDestination.Space -> spaces.firstOrNull { it.id == destination.spaceId }?.let { "${it.icon} ${it.title}" }
        ?: stringResource(R.string.arc_route_space_gone)
}

private fun destinations(spaces: List<ArcSpace>): List<LinkDestination> =
    listOf(LinkDestination.Main, LinkDestination.Little) + spaces.map { LinkDestination.Space(it.id) }

/** Settings > Link Routing: where links from other apps open. */
@Composable
internal fun LinkRoutingScreen(
    routing: LinkRouting,
    spaces: List<ArcSpace>,
    onBack: () -> Unit,
    onSave: (LinkRouting) -> Unit,
    onOpenDefaultBrowser: () -> Unit
) {
    BackHandler { onBack() }
    // The rule being edited: its place in the list, or -1 for a new one.
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    val rules = routing.rules
    Scaffold(
        containerColor = expressiveCanvasColor(),
        topBar = { ExpressiveTopHeader(title = stringResource(R.string.arc_route_title), onBack = onBack) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).navigationBarsPadding().imePadding().testTag("arc_route_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item(key = "intro") {
                Hint(stringResource(R.string.arc_route_body))
                ExpressiveGroupedCard(index = 0, totalCount = 1) {
                    MenuRow(Icons.Outlined.CheckCircle, stringResource(R.string.arc_route_default_browser), "arc_route_default_browser", onClick = onOpenDefaultBrowser)
                }
                Spacer(Modifier.height(14.dp))
                ExpressiveSettingsSectionTitle(stringResource(R.string.arc_route_otherwise))
            }
            val choices = destinations(spaces)
            itemsIndexed(choices, key = { _, it -> it.saved }) { index, choice ->
                ExpressiveRadioCard(
                    index = index,
                    totalCount = choices.size,
                    title = destinationLabel(choice, spaces),
                    subtitle = null,
                    // A default Space that was deleted acts as a normal tab, so show that.
                    selected = choice == routing.defaultDestination || (choice == LinkDestination.Main && routing.defaultDestination !in choices),
                    testTag = "arc_route_default_${choice.saved}",
                    onSelect = { onSave(routing.copy(defaultDestination = choice)) }
                )
            }
            item(key = "rules_title") {
                Spacer(Modifier.height(14.dp))
                ExpressiveSettingsSectionTitle(stringResource(R.string.arc_route_rules))
                Hint(stringResource(R.string.arc_route_rules_body))
            }
            val cards = rules.size + if (rules.size < MAX_ROUTE_RULES) 1 else 0
            itemsIndexed(rules, key = { _, rule -> "rule_${rule.match}" }) { index, rule ->
                ExpressiveGroupedCard(index = index, totalCount = cards) {
                    RuleRow(
                        rule = rule,
                        destination = destinationLabel(rule.to, spaces),
                        canMoveUp = index > 0,
                        onEdit = { editing = index },
                        onMoveUp = {
                            onSave(routing.copy(rules = rules.toMutableList().apply { add(index - 1, removeAt(index)) }))
                        },
                        onRemove = { onSave(routing.copy(rules = rules - rule)) }
                    )
                }
            }
            if (cards > rules.size) {
                item(key = "add_rule") {
                    ExpressiveGroupedCard(index = rules.size, totalCount = cards) {
                        MenuRow(Icons.Default.Add, stringResource(R.string.arc_route_add), "arc_route_add") { editing = -1 }
                    }
                }
            }
            item(key = "try") {
                Spacer(Modifier.height(14.dp))
                ExpressiveSettingsSectionTitle(stringResource(R.string.arc_route_try))
                TryAddress(routing, spaces)
            }
        }
    }

    editing?.let { index ->
        val current = rules.getOrNull(index)
        RuleDialog(
            rule = current,
            spaces = spaces,
            taken = rules.filterNot { it == current }.map { it.match }.toSet(),
            onDismiss = { editing = null },
            onSave = { rule ->
                editing = null
                onSave(routing.copy(rules = if (current == null) rules + rule else rules.map { if (it == current) rule else it }))
            }
        )
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 2.dp, bottom = 10.dp)
    )
}

@Composable
private fun RuleRow(
    rule: RouteRule,
    destination: String,
    canMoveUp: Boolean,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onRemove: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onEdit)
            .heightIn(min = 60.dp)
            .padding(start = 20.dp, end = 6.dp)
            .testTag("arc_route_rule_${rule.match}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(rule.match, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = destination,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (canMoveUp) {
            SmallIconButton(Icons.Outlined.ArrowUpward, stringResource(R.string.arc_route_up_fmt, rule.match), onMoveUp, "arc_route_up")
        }
        SmallIconButton(Icons.Outlined.DeleteOutline, stringResource(R.string.arc_route_remove_fmt, rule.match), onRemove, "arc_route_remove")
    }
}

@Composable
private fun TryAddress(routing: LinkRouting, spaces: List<ArcSpace>) {
    var typed by rememberSaveable { mutableStateOf("") }
    val url = typed.trim().let { if (it.isEmpty() || "://" in it) it else "https://$it" }
    OutlinedTextField(
        value = typed,
        onValueChange = { typed = it.take(2_000) },
        singleLine = true,
        placeholder = { Text("https://example.com/path") },
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Uri
        ),
        modifier = Modifier.fillMaxWidth().testTag("arc_route_try")
    )
    val result = when {
        url.isEmpty() -> ""
        !isWebUrl(url) -> stringResource(R.string.arc_route_try_invalid)
        else -> {
            val destination = destinationLabel(routing.destinationFor(url, spaces.map { it.id }), spaces)
            val rule = routing.rules.firstOrNull { routeMatches(it.match, url) }
            if (rule == null) stringResource(R.string.arc_route_try_default_fmt, destination)
            else stringResource(R.string.arc_route_try_rule_fmt, destination, rule.match)
        }
    }
    Text(
        text = result,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(start = 2.dp, top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }.testTag("arc_route_try_result")
    )
}

@Composable
private fun RuleDialog(
    rule: RouteRule?,
    spaces: List<ArcSpace>,
    taken: Set<String>,
    onDismiss: () -> Unit,
    onSave: (RouteRule) -> Unit
) {
    var site by rememberSaveable { mutableStateOf(rule?.match.orEmpty()) }
    var destination by rememberSaveable { mutableStateOf((rule?.to ?: LinkDestination.Little).saved) }
    val match = remember(site) { routeText(site) }
    val problem = when {
        site.isBlank() -> null
        match == null -> stringResource(R.string.arc_route_site_invalid)
        match in taken -> stringResource(R.string.arc_route_site_taken)
        else -> null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (rule == null) R.string.arc_route_add else R.string.arc_route_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = site,
                    onValueChange = { site = it.take(200) },
                    label = { Text(stringResource(R.string.arc_route_site)) },
                    placeholder = { Text("github.com/MyOrg") },
                    singleLine = true,
                    isError = problem != null,
                    supportingText = problem?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Uri
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("arc_route_site")
                )
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.arc_route_open_in), style = MaterialTheme.typography.labelLarge)
                Column(Modifier.selectableGroup()) {
                    destinations(spaces).forEach { choice ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(selected = destination == choice.saved, role = Role.RadioButton) { destination = choice.saved }
                                .heightIn(min = 48.dp)
                                .testTag("arc_route_to_${choice.saved}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = destination == choice.saved, onClick = null)
                            Text(
                                text = destinationLabel(choice, spaces),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 12.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { match?.let { onSave(RouteRule(it, LinkDestination.fromSaved(destination))) } },
                enabled = match != null && match !in taken,
                modifier = Modifier.testTag("arc_route_save")
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
