package com.skonester.shiira.browser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.browser.gecko.GeckoPromptBridge
import com.skonester.shiira.browser.browser.gecko.GeckoPromptBridge.PendingPrompt
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import org.mozilla.geckoview.GeckoSession.PromptDelegate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GeckoPromptDialogHost() {
    val activePrompt by GeckoPromptBridge.activePrompt.collectAsState()

    when (val prompt = activePrompt) {
        null -> Unit

        is PendingPrompt.FilePicker -> {
            FileUploadChooserSheet(prompt = prompt)
        }

        is PendingPrompt.Alert -> {
            AlertDialog(
                onDismissRequest = { prompt.dismiss() },
                title = { Text(prompt.title) },
                text = { Text(prompt.message) },
                confirmButton = {
                    TextButton(
                        onClick = { prompt.dismiss() },
                        modifier = Modifier.testTag("gecko_prompt_alert_ok")
                    ) {
                        Text(stringResource(R.string.ok))
                    }
                }
            )
        }

        is PendingPrompt.Confirm -> {
            AlertDialog(
                onDismissRequest = { prompt.dismiss() },
                title = { Text(prompt.title) },
                text = { Text(prompt.message) },
                confirmButton = {
                    TextButton(
                        onClick = { prompt.confirm(true) },
                        modifier = Modifier.testTag("gecko_prompt_confirm_ok")
                    ) {
                        Text(stringResource(R.string.ok))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { prompt.confirm(false) },
                        modifier = Modifier.testTag("gecko_prompt_confirm_cancel")
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            )
        }

        is PendingPrompt.TextInput -> {
            var draft by remember(prompt) { mutableStateOf(prompt.defaultValue) }
            AlertDialog(
                onDismissRequest = { prompt.dismiss() },
                title = { Text(prompt.title) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (prompt.message.isNotBlank()) {
                            Text(prompt.message, style = MaterialTheme.typography.bodyMedium)
                        }
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gecko_prompt_text_input")
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = { prompt.confirm(draft) },
                        modifier = Modifier.testTag("gecko_prompt_text_ok")
                    ) {
                        Text(stringResource(R.string.ok))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { prompt.dismiss() },
                        modifier = Modifier.testTag("gecko_prompt_text_cancel")
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            )
        }

        is PendingPrompt.Choice -> {
            var selectedIds by remember(prompt) {
                mutableStateOf(prompt.items.filter { it.selected }.map { it.id }.toSet())
            }
            AlertDialog(
                onDismissRequest = { prompt.dismiss() },
                title = { Text(prompt.title) },
                text = {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                    ) {
                        itemsIndexed(prompt.items, key = { idx, item -> "${idx}_${item.id}" }) { _, item ->
                            val isSelected = item.id in selectedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !item.disabled) {
                                        if (prompt.isMultiple) {
                                            selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                        } else {
                                            prompt.confirmSingle(item.id)
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (prompt.isMultiple) {
                                    Checkbox(
                                        checked = isSelected,
                                        enabled = !item.disabled,
                                        onCheckedChange = null
                                    )
                                } else {
                                    RadioButton(
                                        selected = isSelected,
                                        enabled = !item.disabled,
                                        onClick = null
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = item.label,
                                    color = if (item.disabled) {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    if (prompt.isMultiple) {
                        TextButton(
                            onClick = { prompt.confirmMultiple(selectedIds.toTypedArray()) },
                            modifier = Modifier.testTag("gecko_prompt_choice_ok")
                        ) {
                            Text(stringResource(R.string.ok))
                        }
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { prompt.dismiss() },
                        modifier = Modifier.testTag("gecko_prompt_choice_cancel")
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            )
        }

        is PendingPrompt.Auth -> {
            var username by remember(prompt) { mutableStateOf(prompt.defaultUsername) }
            var password by remember(prompt) { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { prompt.dismiss() },
                title = { Text(prompt.title) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (prompt.message.isNotBlank()) {
                            Text(prompt.message, style = MaterialTheme.typography.bodySmall)
                        }
                        if (!prompt.passwordOnly) {
                            OutlinedTextField(
                                value = username,
                                onValueChange = { username = it },
                                label = { Text("Username") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("gecko_prompt_auth_user")
                            )
                        }
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gecko_prompt_auth_pass")
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = { prompt.confirm(username, password) },
                        modifier = Modifier.testTag("gecko_prompt_auth_submit")
                    ) {
                        Text("Sign in")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { prompt.dismiss() },
                        modifier = Modifier.testTag("gecko_prompt_auth_cancel")
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            )
        }

        is PendingPrompt.DateTime -> {
            GeckoDateTimePickerDialog(prompt = prompt)
        }

        is PendingPrompt.ColorPicker -> {
            GeckoColorPickerDialog(prompt = prompt)
        }

        is PendingPrompt.BeforeUnload -> {
            AlertDialog(
                onDismissRequest = { prompt.confirm(false) },
                title = { Text(prompt.title) },
                text = { Text("Changes you made may not be saved.") },
                confirmButton = {
                    TextButton(
                        onClick = { prompt.confirm(true) },
                        modifier = Modifier.testTag("gecko_prompt_beforeunload_leave")
                    ) {
                        Text("Leave")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { prompt.confirm(false) },
                        modifier = Modifier.testTag("gecko_prompt_beforeunload_stay")
                    ) {
                        Text("Stay")
                    }
                }
            )
        }

        is PendingPrompt.RepostConfirm -> {
            AlertDialog(
                onDismissRequest = { prompt.confirm(false) },
                title = { Text(prompt.title) },
                text = {
                    Text("To display this page, Shiira must resend data you previously submitted. Continue?")
                },
                confirmButton = {
                    TextButton(
                        onClick = { prompt.confirm(true) },
                        modifier = Modifier.testTag("gecko_prompt_repost_resend")
                    ) {
                        Text("Resend")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { prompt.confirm(false) },
                        modifier = Modifier.testTag("gecko_prompt_repost_cancel")
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            )
        }

        is PendingPrompt.PopupRequest -> {
            AlertDialog(
                onDismissRequest = { prompt.confirm(false) },
                title = { Text(prompt.title) },
                text = {
                    val target = prompt.targetUri.ifBlank { "a new window" }
                    Text("This site wants to open a pop-up window:\n$target")
                },
                confirmButton = {
                    TextButton(
                        onClick = { prompt.confirm(true) },
                        modifier = Modifier.testTag("gecko_prompt_popup_allow")
                    ) {
                        Text("Allow")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { prompt.confirm(false) },
                        modifier = Modifier.testTag("gecko_prompt_popup_block")
                    ) {
                        Text("Block")
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GeckoDateTimePickerDialog(prompt: PendingPrompt.DateTime) {
    when (prompt.type) {
        PromptDelegate.DateTimePrompt.Type.DATE -> {
            val initialMillis = remember(prompt) { parseIsoDateToUtcMillis(prompt.defaultValue) }
            val dateState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
            DatePickerDialog(
                onDismissRequest = { prompt.dismiss() },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val formatted = dateState.selectedDateMillis?.let { formatUtcMillisToIsoDate(it) }
                                ?: prompt.defaultValue
                            prompt.confirm(formatted)
                        },
                        modifier = Modifier.testTag("gecko_date_picker_ok")
                    ) {
                        Text(stringResource(R.string.ok))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { prompt.dismiss() },
                        modifier = Modifier.testTag("gecko_date_picker_cancel")
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            ) {
                DatePicker(state = dateState)
            }
        }

        PromptDelegate.DateTimePrompt.Type.TIME -> {
            val (initHour, initMinute) = remember(prompt) { parseIsoTime(prompt.defaultValue) }
            val timeState = rememberTimePickerState(
                initialHour = initHour,
                initialMinute = initMinute,
                is24Hour = true
            )
            AlertDialog(
                onDismissRequest = { prompt.dismiss() },
                title = { Text(prompt.title) },
                text = {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        TimePicker(state = timeState)
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val formatted = String.format(Locale.US, "%02d:%02d", timeState.hour, timeState.minute)
                            prompt.confirm(formatted)
                        },
                        modifier = Modifier.testTag("gecko_time_picker_ok")
                    ) {
                        Text(stringResource(R.string.ok))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { prompt.dismiss() },
                        modifier = Modifier.testTag("gecko_time_picker_cancel")
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            )
        }

        PromptDelegate.DateTimePrompt.Type.DATETIME_LOCAL -> {
            val datePart = remember(prompt) { prompt.defaultValue.substringBefore('T') }
            val timePart = remember(prompt) { prompt.defaultValue.substringAfter('T', "") }
            val initialDateMillis = remember(prompt) { parseIsoDateToUtcMillis(datePart) }
            val (initHour, initMinute) = remember(prompt) { parseIsoTime(timePart) }
            val dateState = rememberDatePickerState(initialSelectedDateMillis = initialDateMillis)
            val timeState = rememberTimePickerState(
                initialHour = initHour,
                initialMinute = initMinute,
                is24Hour = true
            )
            var activeStep by remember(prompt) { mutableIntStateOf(0) }

            DatePickerDialog(
                onDismissRequest = { prompt.dismiss() },
                confirmButton = {
                    TextButton(
                        onClick = {
                            if (activeStep == 0) {
                                activeStep = 1
                            } else {
                                val d = dateState.selectedDateMillis?.let { formatUtcMillisToIsoDate(it) }
                                    ?: formatUtcMillisToIsoDate(System.currentTimeMillis())
                                val t = String.format(Locale.US, "%02d:%02d", timeState.hour, timeState.minute)
                                prompt.confirm("${d}T$t")
                            }
                        },
                        modifier = Modifier.testTag("gecko_datetime_picker_ok")
                    ) {
                        Text(if (activeStep == 0) "Next: Time" else stringResource(R.string.ok))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { prompt.dismiss() },
                        modifier = Modifier.testTag("gecko_datetime_picker_cancel")
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = activeStep == 0,
                            onClick = { activeStep = 0 },
                            label = { Text("Date") }
                        )
                        FilterChip(
                            selected = activeStep == 1,
                            onClick = { activeStep = 1 },
                            label = { Text("Time") }
                        )
                    }
                    if (activeStep == 0) {
                        DatePicker(state = dateState)
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            TimePicker(state = timeState)
                        }
                    }
                }
            }
        }

        else -> {
            // Month (YYYY-MM) / Week (YYYY-Www) fallback with clear format hint
            val hint = when (prompt.type) {
                PromptDelegate.DateTimePrompt.Type.MONTH -> "YYYY-MM (e.g. 2026-08)"
                PromptDelegate.DateTimePrompt.Type.WEEK -> "YYYY-Www (e.g. 2026-W32)"
                else -> "Date / Time (ISO)"
            }
            var draft by remember(prompt) { mutableStateOf(prompt.defaultValue) }
            AlertDialog(
                onDismissRequest = { prompt.dismiss() },
                title = { Text(prompt.title) },
                text = {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        label = { Text(hint) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gecko_datetime_fallback_input")
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = { prompt.confirm(draft.trim()) },
                        modifier = Modifier.testTag("gecko_datetime_fallback_ok")
                    ) {
                        Text(stringResource(R.string.ok))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { prompt.dismiss() },
                        modifier = Modifier.testTag("gecko_datetime_fallback_cancel")
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GeckoColorPickerDialog(prompt: PendingPrompt.ColorPicker) {
    val swatches = remember {
        listOf(
            "#EF4444", "#F97316", "#F59E0B", "#EAB308",
            "#84CC16", "#22C55E", "#10B981", "#14B8A6",
            "#06B6D4", "#0EA5E9", "#3B82F6", "#6366F1",
            "#8B5CF6", "#A855F7", "#D946EF", "#EC4899",
            "#000000", "#4B5563", "#9CA3AF", "#FFFFFF"
        )
    }
    var hexDraft by remember(prompt) { mutableStateOf(prompt.defaultHex.uppercase(Locale.US)) }
    val previewColor = remember(hexDraft) {
        runCatching {
            val clean = if (hexDraft.startsWith("#")) hexDraft else "#$hexDraft"
            Color(android.graphics.Color.parseColor(clean))
        }.getOrNull() ?: Color(0xFF3B82F6)
    }

    AlertDialog(
        onDismissRequest = { prompt.dismiss() },
        title = { Text(prompt.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(previewColor)
                            .border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                    )
                    OutlinedTextField(
                        value = hexDraft,
                        onValueChange = { hexDraft = it.take(7).uppercase(Locale.US) },
                        label = { Text("Hex (#RRGGBB)") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("gecko_color_picker_hex")
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    swatches.forEach { swatchHex ->
                        val swatchColor = remember(swatchHex) {
                            Color(android.graphics.Color.parseColor(swatchHex))
                        }
                        val isSelected = hexDraft.equals(swatchHex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(swatchColor)
                                .border(
                                    width = if (isSelected) 3.dp else 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                    shape = CircleShape
                                )
                                .clickable { hexDraft = swatchHex }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val normalized = hexDraft.trim().let { if (it.startsWith("#")) it else "#$it" }
                    val valid = Regex("^#[0-9A-Fa-f]{6}$").matches(normalized)
                    prompt.confirm(if (valid) normalized.lowercase(Locale.US) else prompt.defaultHex)
                },
                modifier = Modifier.testTag("gecko_color_picker_ok")
            ) {
                Text(stringResource(R.string.ok))
            }
        },
        dismissButton = {
            TextButton(
                onClick = { prompt.dismiss() },
                modifier = Modifier.testTag("gecko_color_picker_cancel")
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

private fun parseIsoDateToUtcMillis(raw: String): Long? {
    val clean = raw.trim()
    if (clean.isBlank()) return null
    return runCatching {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        sdf.parse(clean)?.time
    }.getOrNull()
}

private fun formatUtcMillisToIsoDate(utcMillis: Long): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    return sdf.format(Date(utcMillis))
}

private fun parseIsoTime(raw: String): Pair<Int, Int> {
    val parts = raw.trim().split(":")
    val h = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23)
    val m = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59)
    if (h != null && m != null) return h to m
    val now = Calendar.getInstance()
    return now.get(Calendar.HOUR_OF_DAY) to now.get(Calendar.MINUTE)
}
