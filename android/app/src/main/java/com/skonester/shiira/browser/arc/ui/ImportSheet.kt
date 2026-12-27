package com.skonester.shiira.browser.arc.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.ArcSpace
import com.skonester.shiira.browser.arc.BookmarkFile
import com.skonester.shiira.browser.viewmodel.ImportTarget

/** Shows what a bookmarks file holds and asks where it goes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ImportSheet(
    file: BookmarkFile,
    space: ArcSpace,
    onDismiss: () -> Unit,
    onImport: (ImportTarget, String) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        ImportForm(file, space, onDismiss, onImport)
    }
}

@Composable
internal fun ImportForm(
    file: BookmarkFile,
    space: ArcSpace,
    onDismiss: () -> Unit,
    onImport: (ImportTarget, String) -> Unit
) {
    val defaultName = stringResource(R.string.arc_import_default_name)
    var target by rememberSaveable { mutableStateOf(ImportTarget.NEW_SPACE) }
    var name by rememberSaveable { mutableStateOf(file.title.ifEmpty { defaultName }) }
    Column(Modifier.fillMaxWidth().imePadding().navigationBarsPadding().testTag("arc_import")) {
        Column(
            // The buttons below stay in view while the keyboard is open.
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(stringResource(R.string.arc_import_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            val found = pluralStringResource(R.plurals.arc_import_found, file.bookmarks, file.bookmarks)
            Text(
                if (file.folders == 0) found else pluralStringResource(R.plurals.arc_import_folders, file.folders, found, file.folders),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.testTag("arc_import_found")
            )
            if (file.dropped > 0) Note(pluralStringResource(R.plurals.arc_import_dropped, file.dropped, file.dropped))
            if (file.truncated) Note(stringResource(R.string.arc_import_truncated))
            Text(stringResource(R.string.arc_import_to), style = MaterialTheme.typography.labelLarge)
            Column(Modifier.selectableGroup()) {
                Choice(
                    stringResource(R.string.arc_import_new_space), stringResource(R.string.arc_import_new_space_body),
                    target == ImportTarget.NEW_SPACE, "arc_import_new_space"
                ) { target = ImportTarget.NEW_SPACE }
                Choice(
                    "${space.icon} ${space.title}", stringResource(R.string.arc_import_this_space_body),
                    target == ImportTarget.THIS_SPACE, "arc_import_this_space"
                ) { target = ImportTarget.THIS_SPACE }
                Choice(
                    stringResource(R.string.bookmarks), stringResource(R.string.arc_import_bookmarks_body),
                    target == ImportTarget.BOOKMARKS, "arc_import_bookmarks"
                ) { target = ImportTarget.BOOKMARKS }
            }
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(60) },
                label = { Text(stringResource(if (target == ImportTarget.NEW_SPACE) R.string.arc_space_name else R.string.arc_folder_name)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().testTag("arc_import_name")
            )
            Note(stringResource(R.string.arc_import_note))
        }
        Row(
            horizontalArrangement = Arrangement.End,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)
        ) {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = { onImport(target, name) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("arc_import_action")
            ) { Text(stringResource(R.string.arc_import_action)) }
        }
    }
}

@Composable
private fun Note(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Choice(title: String, body: String, isSelected: Boolean, testTag: String, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 56.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = isSelected, onClick = null)
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
