package com.skonester.shiira.browser.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.BrowserTab

@Composable
internal fun TabSwitcherDialogsHost(
    showCreateGroupDialog: Boolean,
    onDismissCreateGroup: () -> Unit,
    renamingGroup: String?,
    onDismissRenamingGroup: () -> Unit,
    recoloringGroup: Pair<String, Long>?,
    onDismissRecoloringGroup: () -> Unit,
    closingGroupConfirm: String?,
    onDismissClosingGroupConfirm: () -> Unit,
    movingTabToGroup: BrowserTab?,
    onDismissMovingTabToGroup: () -> Unit,
    displayedTabs: List<BrowserTab>,
    activeTabId: String,
    showingIncognito: Boolean,
    groupedMap: Map<String, List<BrowserTab>>,
    existingGroupNames: List<String>,
    groupColors: List<Long>,
    collapsedGroupNames: Set<String>,
    onUpdateCollapsedGroupNames: (Set<String>) -> Unit,
    onCreateGroupWithTabs: (tabIds: List<String>, groupName: String, groupColor: Long) -> Unit,
    onAssignTabToGroup: (tabId: String, groupName: String, groupColor: Long?) -> Unit,
    onRemoveTabFromGroup: (tabId: String) -> Unit,
    onRenameGroup: (oldName: String, newName: String, isIncognito: Boolean) -> Unit,
    onRecolorGroup: (groupName: String, newColor: Long, isIncognito: Boolean) -> Unit,
    onCloseGroup: (groupName: String, isIncognito: Boolean) -> Unit
) {
    // 1. Create New Tab Group Dialog (select multiple tabs, name, and color)
    if (showCreateGroupDialog) {
        val defaultGroupName = stringResource(R.string.tab_group_name_fmt, existingGroupNames.size + 1)
        var groupNameInput by remember { mutableStateOf(defaultGroupName) }
        var selectedColor by remember { mutableLongStateOf(groupColors.firstOrNull() ?: 0xFF8AB4F8L) }
        val selectedTabIds = remember {
            mutableStateListOf<String>().apply {
                val activeInMode = displayedTabs.firstOrNull { it.id == activeTabId } ?: displayedTabs.firstOrNull()
                if (activeInMode != null) add(activeInMode.id)
            }
        }

        AlertDialog(
            onDismissRequest = onDismissCreateGroup,
            title = { Text(stringResource(R.string.tab_group_new_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = groupNameInput,
                        onValueChange = { groupNameInput = it },
                        label = { Text(stringResource(R.string.tab_group_name_label)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tab_group_name_input")
                    )

                    Text(
                        text = stringResource(R.string.tab_group_color_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    GroupColorSwatchesRow(
                        colors = groupColors,
                        selectedColor = selectedColor,
                        onSelectColor = { selectedColor = it }
                    )

                    Text(
                        text = stringResource(R.string.tab_group_select_tabs_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        displayedTabs.forEach { tab ->
                            val isChecked = selectedTabIds.contains(tab.id)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        if (isChecked) selectedTabIds.remove(tab.id) else selectedTabIds.add(tab.id)
                                    }
                                    .padding(vertical = 4.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            if (!selectedTabIds.contains(tab.id)) selectedTabIds.add(tab.id)
                                        } else {
                                            selectedTabIds.remove(tab.id)
                                        }
                                    }
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = tab.title.ifBlank { stringResource(R.string.new_tab) },
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val finalName = groupNameInput.trim().ifBlank { defaultGroupName }
                        onCreateGroupWithTabs(selectedTabIds.toList(), finalName, selectedColor)
                        onDismissCreateGroup()
                    },
                    enabled = selectedTabIds.isNotEmpty(),
                    modifier = Modifier.testTag("tab_group_create_confirm")
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissCreateGroup) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // 2. Rename Tab Group Dialog
    renamingGroup?.let { oldName ->
        var newNameInput by remember(oldName) { mutableStateOf(oldName) }
        AlertDialog(
            onDismissRequest = onDismissRenamingGroup,
            title = { Text(stringResource(R.string.tab_group_rename_title)) },
            text = {
                OutlinedTextField(
                    value = newNameInput,
                    onValueChange = { newNameInput = it },
                    label = { Text(stringResource(R.string.tab_group_name_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tab_group_rename_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clean = newNameInput.trim()
                        if (clean.isNotBlank()) {
                            if (collapsedGroupNames.contains(oldName)) {
                                onUpdateCollapsedGroupNames((collapsedGroupNames - oldName) + clean)
                            }
                            onRenameGroup(oldName, clean, showingIncognito)
                        }
                        onDismissRenamingGroup()
                    },
                    enabled = newNameInput.isNotBlank(),
                    modifier = Modifier.testTag("tab_group_rename_confirm")
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissRenamingGroup) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // 3. Recolor Tab Group Dialog
    recoloringGroup?.let { (groupName, currentColor) ->
        var chosenColor by remember(currentColor) { mutableLongStateOf(currentColor) }
        AlertDialog(
            onDismissRequest = onDismissRecoloringGroup,
            title = { Text(stringResource(R.string.tab_group_recolor_title)) },
            text = {
                GroupColorSwatchesRow(
                    colors = groupColors,
                    selectedColor = chosenColor,
                    onSelectColor = { chosenColor = it }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRecolorGroup(groupName, chosenColor, showingIncognito)
                        onDismissRecoloringGroup()
                    },
                    modifier = Modifier.testTag("tab_group_recolor_confirm")
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissRecoloringGroup) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // 4. Close Whole Tab Group Confirmation Dialog
    closingGroupConfirm?.let { groupName ->
        val tabCountInGroup = groupedMap[groupName]?.size ?: 0
        AlertDialog(
            onDismissRequest = onDismissClosingGroupConfirm,
            title = { Text(stringResource(R.string.tab_group_close_confirm_title_fmt, groupName)) },
            text = {
                Text(stringResource(R.string.tab_group_close_confirm_body, groupName, tabCountInGroup))
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateCollapsedGroupNames(collapsedGroupNames - groupName)
                        onCloseGroup(groupName, showingIncognito)
                        onDismissClosingGroupConfirm()
                    },
                    modifier = Modifier.testTag("tab_group_close_confirm_button")
                ) {
                    Text(stringResource(R.string.tab_group_action_close_group))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissClosingGroupConfirm) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // 5. Move Tab Into / Out Of a Group Dialog
    movingTabToGroup?.let { targetTab ->
        val fallbackNewGroup = stringResource(R.string.tab_group_name_fmt, existingGroupNames.size + 1)
        var customGroupName by remember { mutableStateOf("") }
        var selectedColor by remember { mutableLongStateOf(groupColors.firstOrNull() ?: 0xFF8AB4F8L) }

        AlertDialog(
            onDismissRequest = onDismissMovingTabToGroup,
            title = { Text(stringResource(R.string.tab_group_move_tab_title)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (existingGroupNames.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.tab_group_existing_groups_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        existingGroupNames.forEach { existingName ->
                            val existingColor = groupedMap[existingName]?.firstOrNull()?.groupColor ?: 0xFF8AB4F8L
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onAssignTabToGroup(targetTab.id, existingName, existingColor)
                                        onDismissMovingTabToGroup()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(Color(existingColor))
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = existingName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = customGroupName,
                        onValueChange = { customGroupName = it },
                        label = { Text(stringResource(R.string.tab_group_new_name_placeholder)) },
                        placeholder = { Text(fallbackNewGroup) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    GroupColorSwatchesRow(
                        colors = groupColors,
                        selectedColor = selectedColor,
                        onSelectColor = { selectedColor = it }
                    )

                    if (!targetTab.groupName.isNullOrBlank()) {
                        TextButton(
                            onClick = {
                                onRemoveTabFromGroup(targetTab.id)
                                onDismissMovingTabToGroup()
                            }
                        ) {
                            Icon(Icons.Outlined.FolderOff, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.tab_group_action_remove_from_group))
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val finalGroupName = customGroupName.trim().ifBlank { fallbackNewGroup }
                        onAssignTabToGroup(targetTab.id, finalGroupName, selectedColor)
                        onDismissMovingTabToGroup()
                    }
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissMovingTabToGroup) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
internal fun GroupColorSwatchesRow(
    colors: List<Long>,
    selectedColor: Long,
    onSelectColor: (Long) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        colors.forEach { colorHex ->
            val isSelected = colorHex == selectedColor
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(colorHex))
                    .then(
                        if (isSelected) {
                            Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                        } else {
                            Modifier
                        }
                    )
                    .clickable { onSelectColor(colorHex) },
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
