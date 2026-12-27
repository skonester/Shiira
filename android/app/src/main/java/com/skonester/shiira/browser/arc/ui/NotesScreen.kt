package com.skonester.shiira.browser.arc.ui

import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.MAX_NOTE_TITLE
import com.skonester.shiira.browser.arc.NoteKind
import com.skonester.shiira.browser.arc.NoteSummary
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.ExpressivePillSearchBar
import com.skonester.shiira.browser.ui.components.ExpressiveTopHeader
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor
import com.skonester.shiira.browser.viewmodel.*

/** Shows the list of notes, or the one that is open. */
@Composable
internal fun NotesHost(viewModel: BrowserViewModel) {
    val current by viewModel.notes.current.collectAsStateWithLifecycle()
    val list by viewModel.notes.list.collectAsStateWithLifecycle()
    LaunchedEffect(current == null) { if (current == null) viewModel.loadNotes() }
    val document = current
    when (document?.kind) {
        null -> NotesScreen(
            notes = list,
            onClose = { viewModel.closeNotes() },
            onNew = { viewModel.newNote(it) },
            onOpen = { viewModel.openNote(it) },
            onDelete = { viewModel.notes.delete(it) }
        )
        NoteKind.NOTE -> NoteEditor(document, viewModel)
        NoteKind.EASEL -> EaselEditor(document, viewModel)
    }
}

@Composable
internal fun NotesScreen(
    notes: List<NoteSummary>,
    onClose: () -> Unit,
    onNew: (NoteKind) -> Unit,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    BackHandler { onClose() }
    var query by rememberSaveable { mutableStateOf("") }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    val shown = remember(notes, query) { notes.filter { it.matches(query) } }
    Scaffold(
        containerColor = expressiveCanvasColor(),
        topBar = { ExpressiveTopHeader(title = stringResource(R.string.arc_notes_title), onBack = onClose, backTestTag = "arc_notes_back") }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).navigationBarsPadding().testTag("arc_notes_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item(key = "new") {
                Row(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NewButton(Icons.Outlined.EditNote, stringResource(R.string.arc_new_note), "arc_new_note") { onNew(NoteKind.NOTE) }
                    NewButton(Icons.Outlined.Brush, stringResource(R.string.arc_new_easel), "arc_new_easel") { onNew(NoteKind.EASEL) }
                }
            }
            if (notes.isNotEmpty()) {
                item(key = "search") {
                    ExpressivePillSearchBar(
                        query = query,
                        onQueryChange = { query = it },
                        placeholder = stringResource(R.string.arc_notes_search),
                        testTag = "arc_notes_search",
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                }
            }
            if (shown.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = stringResource(if (notes.isEmpty()) R.string.arc_notes_empty else R.string.arc_notes_no_match),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp)
                    )
                }
            }
            itemsIndexed(shown, key = { _, note -> note.id }) { index, note ->
                ExpressiveGroupedCard(index = index, totalCount = shown.size) {
                    NoteRow(note, onOpen = { onOpen(note.id) }, onDelete = { deleting = note.id })
                }
            }
        }
    }

    notes.firstOrNull { it.id == deleting }?.let { note ->
        DeleteNoteDialog(noteTitle(note), onDismiss = { deleting = null }) {
            deleting = null
            onDelete(note.id)
        }
    }
}

@Composable
private fun RowScope.NewButton(icon: ImageVector, label: String, testTag: String, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag(testTag)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        // Two lines, so large text does not turn both labels into "New…".
        Text(label, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun noteTitle(note: NoteSummary): String =
    note.heading.ifBlank { stringResource(if (note.kind == NoteKind.NOTE) R.string.arc_untitled_note else R.string.arc_untitled_easel) }

@Composable
internal fun DeleteNoteDialog(title: String, onDismiss: () -> Unit, onDelete: () -> Unit) {
    ConfirmDialog(
        title = stringResource(R.string.arc_note_delete_title),
        body = stringResource(R.string.arc_note_delete_body_fmt, title),
        confirm = stringResource(R.string.arc_note_delete),
        onDismiss = onDismiss,
        onConfirm = onDelete
    )
}

@Composable
private fun NoteRow(note: NoteSummary, onOpen: () -> Unit, onDelete: () -> Unit) {
    val justNow = stringResource(R.string.arc_just_now)
    val age = remember(note.updatedAt) {
        val now = System.currentTimeMillis()
        if (now - note.updatedAt < DateUtils.MINUTE_IN_MILLIS) justNow
        else DateUtils.getRelativeTimeSpanString(note.updatedAt, now, DateUtils.MINUTE_IN_MILLIS).toString()
    }
    val title = noteTitle(note)
    val preview = note.text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && it != title }.take(3).joinToString(" ").take(120)
    val progress = when {
        note.tasks > 0 -> stringResource(R.string.arc_note_progress_fmt, note.done, note.tasks)
        note.kind == NoteKind.EASEL -> pluralStringResource(R.plurals.arc_easel_items, note.itemCount, note.itemCount)
        else -> null
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onOpen)
            .testTag("arc_note_${note.id}")
            .padding(start = 18.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            if (note.kind == NoteKind.NOTE) Icons.Outlined.EditNote else Icons.Outlined.Brush,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (preview.isNotEmpty()) {
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = listOfNotNull(progress, age).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        SmallIconButton(Icons.Outlined.DeleteOutline, stringResource(R.string.arc_note_delete_fmt, title), onDelete, "arc_note_delete_${note.id}")
    }
}

/** The bar above an open note or easel: back, its title, and what else it can do. */
@Composable
internal fun NoteTopBar(title: String, onTitle: (String) -> Unit, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit) {
    val hint = stringResource(R.string.arc_note_title_hint)
    Row(
        modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SmallIconButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.arc_note_back), onBack, "arc_note_back")
        BasicTextField(
            value = title,
            onValueChange = { onTitle(it.replace('\n', ' ').take(MAX_NOTE_TITLE)) },
            singleLine = true,
            textStyle = MaterialTheme.typography.titleMedium.copy(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 6.dp)
                .semantics { contentDescription = hint }
                .testTag("arc_note_title"),
            decorationBox = { field ->
                Box(Modifier.height(44.dp), contentAlignment = Alignment.CenterStart) {
                    if (title.isEmpty()) {
                        Text(hint, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    field()
                }
            }
        )
        actions()
    }
}
