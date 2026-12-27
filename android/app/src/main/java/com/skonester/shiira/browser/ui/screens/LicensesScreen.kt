package com.skonester.shiira.browser.ui.screens

import android.content.res.AssetManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.ExpressiveTopHeader
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor

internal data class LicenseEntry(val file: String, val title: String, val license: String)

/** The license files the build copies into assets/licenses from THIRD_PARTY_NOTICES. */
internal object LicenseFiles {
    private const val DIRECTORY = "licenses"

    /** Names for the files, in the order they are listed: the app's own parts first. */
    val known = listOf(
        LicenseEntry("shiira-LICENSE.txt", "Shiira", "GPL 3.0"),
        LicenseEntry("GPL-3.0.txt", "GNU General Public License 3.0", "Full text"),
        LicenseEntry("bansify-browser-GPL-3.0-NOTICE.txt", "Bansify Browser", "GPL 3.0"),
        LicenseEntry("geckoview-MPL-2.0.txt", "Mozilla GeckoView", "MPL 2.0"),
        LicenseEntry("android-libraries.txt", "Android libraries", "Apache 2.0 and others"),
        LicenseEntry("APACHE-2.0.txt", "Apache License 2.0", "Full text"),
        LicenseEntry("trove-LGPL-2.1.txt", "GNU Trove", "LGPL 2.1"),
        LicenseEntry("android-fonts-OFL.txt", "Android fonts", "SIL Open Font License 1.1"),
        LicenseEntry("peerpayload-APACHE-2.0.txt", "PeerPayload", "Apache 2.0"),
        LicenseEntry("orbe-MIT.txt", "Orbe", "MIT"),
        LicenseEntry("solamar-GPL-3.0-NOTICE.txt", "Solamar", "GPL 3.0"),
        LicenseEntry("yarc-GPL-3.0-NOTICE.txt", "YARC", "GPL 3.0"),
        LicenseEntry("silas-MIT.txt", "Silas", "MIT"),
        LicenseEntry("zenium-APACHE-2.0.txt", "Zenium", "Apache 2.0"),
        LicenseEntry("litube-GPL-3.0-NOTICE.txt", "Litube and MediaServiceCore", "GPL 3.0"),
        LicenseEntry("stream-tube-MIT.txt", "Stream Tube", "MIT"),
        LicenseEntry("youtubei-MIT.txt", "YouTube.js", "MIT"),
        LicenseEntry("shaka-player-LICENSE.txt", "Shaka Player", "Apache 2.0 and others"),
        LicenseEntry("fastpix-shaka-analytics-MIT.txt", "FastPix Shaka analytics", "MIT"),
        LicenseEntry("onest-OFL.txt", "Onest font", "SIL Open Font License 1.1"),
        LicenseEntry("jetbrains-mono-OFL.txt", "JetBrains Mono font", "SIL Open Font License 1.1")
    )

    /** Every packed file. One without a name above is still listed, under its file name. */
    fun list(assets: AssetManager): List<LicenseEntry> {
        val files = assets.list(DIRECTORY).orEmpty().toSet()
        val names = known.map { it.file }.toSet()
        return known.filter { it.file in files } +
            (files - names).sorted().map { LicenseEntry(it, it.removeSuffix(".txt"), "") }
    }

    fun paragraphs(assets: AssetManager, file: String): List<String> =
        paragraphs(assets.open("$DIRECTORY/$file").bufferedReader().use { it.readText() })

    /**
     * Splits a license into paragraphs for the screen. The files are wrapped at about 80 columns,
     * which breaks every line twice on a phone, so a line that fills its row is joined to the next.
     */
    fun paragraphs(text: String): List<String> =
        text.replace("\r\n", "\n").split(Regex("\n[ \t\u000C]*\n")).mapNotNull { block ->
            val lines = block.lines().filter { it.isNotBlank() }
            buildString {
                lines.forEachIndexed { index, line ->
                    if (index > 0) append(if (lines[index - 1].trimEnd().length >= FULL_LINE) ' ' else '\n')
                    append(line.trim())
                }
            }.takeIf { it.isNotEmpty() }
        }

    private const val FULL_LINE = 58
}

/** Settings > About > Licenses: the list of license files, and the text of the one opened. */
@Composable
internal fun LicensesScreen(onBack: () -> Unit) {
    val assets = LocalContext.current.assets
    val entries = remember(assets) { LicenseFiles.list(assets) }
    var openFile by rememberSaveable { mutableStateOf<String?>(null) }
    val open = entries.firstOrNull { it.file == openFile }
    val listState = rememberLazyListState()
    val goBack = { if (open != null) openFile = null else onBack() }

    BackHandler { goBack() }
    Scaffold(
        containerColor = expressiveCanvasColor(),
        topBar = {
            ExpressiveTopHeader(
                title = open?.title ?: stringResource(R.string.licenses_title),
                onBack = goBack,
                backTestTag = "licenses_back"
            )
        }
    ) { padding ->
        val listModifier = Modifier.fillMaxSize().padding(padding).navigationBarsPadding()
        val contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)
        if (open != null) {
            val paragraphs = remember(open.file) { LicenseFiles.paragraphs(assets, open.file) }
            SelectionContainer {
                LazyColumn(
                    modifier = listModifier.testTag("license_text"),
                    contentPadding = contentPadding,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(paragraphs) { paragraph ->
                        // Focusable, so a TV remote can move through the text.
                        Text(
                            text = paragraph,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxWidth().focusable()
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = listModifier.testTag("licenses_list"),
                contentPadding = contentPadding,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                item(key = "intro") {
                    Text(
                        text = stringResource(R.string.licenses_intro),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 2.dp, bottom = 10.dp)
                    )
                }
                itemsIndexed(entries, key = { _, entry -> entry.file }) { index, entry ->
                    ExpressiveGroupedCard(index = index, totalCount = entries.size) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) { openFile = entry.file }
                                .heightIn(min = 64.dp)
                                .padding(horizontal = 20.dp, vertical = 10.dp)
                                .testTag("license_${entry.file}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(entry.title, style = MaterialTheme.typography.bodyLarge)
                                if (entry.license.isNotEmpty()) {
                                    Text(
                                        text = entry.license,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Outlined.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
