package com.skonester.shiira.browser.arc.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.Boost
import com.skonester.shiira.browser.arc.MAX_BOOST_CSS
import kotlinx.coroutines.delay

/** Ready-made CSS, for those who would rather not type it on a phone. */
private val SNIPPETS = listOf(
    R.string.arc_boost_larger_text to "body { font-size: 118% !important; }",
    R.string.arc_boost_serif to "body, p, li, td { font-family: Georgia, serif !important; }",
    R.string.arc_boost_calm to "html { filter: saturate(0.6); }",
    R.string.arc_boost_no_images to "img, picture, video { visibility: hidden !important; }"
)

/** Edits one site's Boost. Changes are saved, and show in the page, as they are made. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BoostSheet(
    origin: String,
    boost: Boost?,
    canZap: Boolean,
    onSave: (Boost) -> Unit,
    onZap: () -> Unit,
    onDismiss: () -> Unit
) {
    val saved = boost ?: Boost()
    // An empty Boost is not stored, so the switch keeps its own position until there is something to store.
    var enabled by remember(origin) { mutableStateOf(saved.enabled) }
    var css by remember(origin) { mutableStateOf(saved.css) }
    val latest by rememberUpdatedState(saved)
    val latestSave by rememberUpdatedState(onSave)

    fun save(zaps: List<String> = latest.zaps) {
        val next = Boost(enabled = enabled, css = css, zaps = zaps)
        if (next != latest) latestSave(next)
    }
    LaunchedEffect(css, enabled) {
        delay(450L)
        save()
    }
    // Closing the sheet mid-word must not lose what was typed.
    DisposableEffect(origin) { onDispose { save() } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 20.dp)
                .testTag("arc_boost_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val switchLabel = stringResource(R.string.arc_boost_enable)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.arc_boost_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = origin.substringAfter("://"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = { enabled = it },
                    modifier = Modifier.semantics { contentDescription = switchLabel }.testTag("arc_boost_enabled")
                )
            }
            Text(
                text = stringResource(R.string.arc_boost_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (canZap) {
                FilledTonalButton(onClick = { save(); onZap() }, modifier = Modifier.fillMaxWidth().testTag("arc_boost_zap")) {
                    Icon(Icons.Outlined.Bolt, contentDescription = null)
                    Spacer(Modifier.padding(start = 8.dp))
                    Text(stringResource(R.string.arc_boost_zap))
                }
            }
            saved.zaps.forEach { selector ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = selector,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.StartEllipsis,
                        modifier = Modifier.weight(1f)
                    )
                    SmallIconButton(
                        Icons.Outlined.Close, stringResource(R.string.arc_boost_stop_hiding_fmt, selector),
                        { save(saved.zaps - selector) }, "arc_boost_unzap"
                    )
                }
            }

            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SNIPPETS.forEach { (label, rule) ->
                    if (rule !in css) {
                        AssistChip(
                            onClick = { css = (css.trimEnd() + "\n" + rule).trim() },
                            label = { Text(stringResource(label)) }
                        )
                    }
                }
            }
            OutlinedTextField(
                value = css,
                onValueChange = { css = it.take(MAX_BOOST_CSS) },
                label = { Text(stringResource(R.string.arc_boost_css)) },
                placeholder = { Text("body { font-size: 18px !important; }", fontFamily = FontFamily.Monospace, fontSize = 13.sp) },
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 260.dp).testTag("arc_boost_css")
            )
            if (css.isNotBlank() || saved.zaps.isNotEmpty()) {
                TextButton(
                    onClick = {
                        css = ""
                        save(zaps = emptyList())
                    },
                    modifier = Modifier.testTag("arc_boost_reset")
                ) { Text(stringResource(R.string.arc_boost_reset), color = MaterialTheme.colorScheme.error) }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}
