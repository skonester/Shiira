package com.skonester.shiira.browser.arc

/*
 * The rules for Spaces, pins, folders and the archive, as functions from one ArcState to the
 * next. Nothing here touches Android, so it is all covered by unit tests. Ported from the desktop
 * app's spaces-model.js and sidebar.js.
 */

private const val HOUR_MS = 60L * 60L * 1000L
private const val MAX_FOLDER_DEPTH = 64

/** One row of a pinned section: a pin, or a folder with its contents. */
sealed interface PinnedEntry {
    val id: String
    val position: Int

    data class Pin(val pin: ArcPin) : PinnedEntry {
        override val id get() = pin.id
        override val position get() = pin.position
    }

    data class Folder(val folder: ArcFolder) : PinnedEntry {
        override val id get() = folder.id
        override val position get() = folder.position
    }
}

/** A pinned row together with how deep it is nested. */
data class PinnedRow(val entry: PinnedEntry, val depth: Int)

/** Repairs anything a damaged or older file could contain, so the UI never sees a dangling id. */
fun ArcState.normalized(): ArcState {
    val cleanSpaces = spaces.distinctBy { it.id }.sortedBy { it.position }
        .mapIndexed { index, space -> space.copy(position = index) }
        .ifEmpty { listOf(defaultSpace()) }
    val spaceIds = cleanSpaces.map { it.id }.toSet()
    val spaceFolders = folders.distinctBy { it.id }.filter { it.spaceId in spaceIds }
    val folderById = spaceFolders.associateBy { it.id }
    val cleanFolders = spaceFolders.map { folder ->
        val parent = folder.parentId?.let { folderById[it] }
        val valid = parent != null && parent.spaceId == folder.spaceId &&
            !isInsideFolder(spaceFolders, parent.id, folder.id)
        if (folder.parentId == null || valid) folder else folder.copy(parentId = null)
    }
    val usedTabs = mutableSetOf<String>()
    val cleanPins = pins.distinctBy { it.id }
        .filter { it.section == PinSection.FAVORITE || it.spaceId in spaceIds }
        .map { pin ->
            val parentOk = pin.section == PinSection.PINNED &&
                folderById[pin.parentId]?.spaceId == pin.spaceId
            pin.copy(
                spaceId = if (pin.section == PinSection.FAVORITE) null else pin.spaceId,
                parentId = if (parentOk) pin.parentId else null,
                tabId = pin.tabId?.takeIf { usedTabs.add(it) }
            )
        }
    return copy(
        spaces = cleanSpaces,
        activeSpaceId = activeSpaceId.takeIf { it in spaceIds } ?: cleanSpaces.first().id,
        folders = cleanFolders,
        pins = cleanPins,
        tabSpaces = tabSpaces.filter { (tabId, spaceId) -> spaceId in spaceIds && tabId !in usedTabs },
        lastTabBySpace = lastTabBySpace.filterKeys { it in spaceIds },
        archive = archive.take(MAX_ARCHIVED_TABS)
            .map { if (it.spaceId == null || it.spaceId in spaceIds) it else it.copy(spaceId = null) },
        options = options.copy(
            archiveHours = options.archiveHours.coerceAtLeast(0),
            pageBrightness = options.pageBrightness.coerceIn(MIN_PAGE_BRIGHTNESS, 100)
        )
    )
}

/**
 * Brings the state in line with the tabs that are actually open. New tabs join their opener's
 * Space, or the Space on screen; closed tabs are forgotten; and the Space on screen follows the
 * active tab. [open] must not contain private tabs. Returns this same object when nothing changed.
 */
fun ArcState.reconcile(open: List<OpenTab>, activeTabId: String?): ArcState {
    val openById = open.associateBy { it.id }
    val newPins = pins.map { pin ->
        val tab = pin.tabId?.let { openById[it] }
        when {
            pin.tabId != null && tab == null -> pin.copy(tabId = null)
            tab != null && tab.title.isNotBlank() && tab.title != pin.title && tab.url == pin.url ->
                pin.copy(title = tab.title)
            else -> pin
        }
    }
    val pinByTab = newPins.filter { it.tabId != null }.associateBy { it.tabId!! }
    val spaceIds = spaces.map { it.id }.toSet()
    val newTabSpaces = LinkedHashMap<String, String>()
    for (tab in open) {
        if (tab.id in pinByTab) continue
        val known = tabSpaces[tab.id]?.takeIf { it in spaceIds }
        val fromOpener = tab.openerTabId?.let { opener ->
            newTabSpaces[opener] ?: tabSpaces[opener] ?: pinByTab[opener]?.spaceId
        }?.takeIf { it in spaceIds }
        newTabSpaces[tab.id] = known ?: fromOpener ?: activeSpaceId
    }
    val activeTab = activeTabId?.let { openById[it] }
    val activeTabSpace = activeTab?.let { newTabSpaces[it.id] ?: pinByTab[it.id]?.spaceId }
    val newActiveSpace = activeTabSpace ?: activeSpaceId
    val newLast = lastTabBySpace.filterValues { it in openById } +
        (if (activeTabSpace != null) mapOf(activeTabSpace to activeTab.id) else emptyMap())

    if (newPins == pins && newTabSpaces == tabSpaces && newActiveSpace == activeSpaceId &&
        newLast == lastTabBySpace
    ) {
        return this
    }
    return copy(
        pins = newPins,
        tabSpaces = newTabSpaces,
        activeSpaceId = newActiveSpace,
        lastTabBySpace = newLast
    )
}

// ---------- Spaces ----------

fun ArcState.addSpace(title: String, icon: String, color: Long, id: String = newArcId("s-")): ArcState {
    val space = ArcSpace(
        id = id,
        title = title.trim().take(60).ifBlank { "New Space" },
        icon = icon.ifBlank { SPACE_ICONS[spaces.size % SPACE_ICONS.size] },
        color = color,
        position = (spaces.maxOfOrNull { it.position } ?: -1) + 1
    )
    return copy(spaces = spaces + space)
}

fun ArcState.editSpace(spaceId: String, title: String, icon: String, color: Long): ArcState =
    copy(spaces = spaces.map {
        if (it.id != spaceId) it
        else it.copy(title = title.trim().take(60).ifBlank { it.title }, icon = icon.ifBlank { it.icon }, color = color)
    })

fun ArcState.moveSpace(spaceId: String, step: Int): ArcState {
    val ordered = orderedSpaces.toMutableList()
    val index = ordered.indexOfFirst { it.id == spaceId }
    val target = index + step
    if (index < 0 || target !in ordered.indices) return this
    ordered.add(target, ordered.removeAt(index))
    return copy(spaces = ordered.mapIndexed { i, space -> space.copy(position = i) })
}

/** Removes a Space with its pins and folders. The last Space cannot be removed. */
fun ArcState.removeSpace(spaceId: String): ArcState {
    if (spaces.size <= 1 || spaces.none { it.id == spaceId }) return this
    val next = orderedSpaces.first { it.id != spaceId }.id
    return copy(
        spaces = spaces.filterNot { it.id == spaceId },
        activeSpaceId = if (activeSpaceId == spaceId) next else activeSpaceId,
        folders = folders.filterNot { it.spaceId == spaceId },
        pins = pins.filterNot { it.spaceId == spaceId },
        tabSpaces = tabSpaces.filterValues { it != spaceId },
        archive = archive.map { if (it.spaceId == spaceId) it.copy(spaceId = null) else it }
    ).normalized()
}

/** Open tabs that belong to a Space: its Today tabs and its opened pins. Not favorites. */
fun ArcState.openTabIdsInSpace(spaceId: String): Set<String> =
    tabSpaces.filterValues { it == spaceId }.keys +
        pins.filter { it.spaceId == spaceId }.mapNotNull { it.tabId }

/** The Today tabs of a Space, in the browser's tab order. */
fun ArcState.todayTabs(open: List<OpenTab>, spaceId: String): List<OpenTab> {
    val linked = pins.mapNotNull { it.tabId }.toSet()
    return open.filter { it.id !in linked && (tabSpaces[it.id] ?: activeSpaceId) == spaceId }
}

/**
 * The tab to show when a Space is chosen: the one last used there, else the most recent Today
 * tab, else an open pinned tab. Null means the Space needs a new tab.
 */
fun ArcState.tabToShow(open: List<OpenTab>, spaceId: String): String? {
    val openIds = open.map { it.id }.toSet()
    val inSpace = openTabIdsInSpace(spaceId)
    lastTabBySpace[spaceId]?.takeIf { it in openIds && it in inSpace }?.let { return it }
    todayTabs(open, spaceId).maxByOrNull { it.lastAccessedAt }?.let { return it.id }
    return open.filter { it.id in inSpace }.maxByOrNull { it.lastAccessedAt }?.id
}

// ---------- Pins and favorites ----------

/** The pins and folders directly under one parent, in order. */
fun ArcState.siblings(spaceId: String, parentId: String?): List<PinnedEntry> {
    val pinRows = pins
        .filter { it.section == PinSection.PINNED && it.spaceId == spaceId && it.parentId == parentId }
        .map { PinnedEntry.Pin(it) }
    val folderRows = folders
        .filter { it.spaceId == spaceId && it.parentId == parentId }
        .map { PinnedEntry.Folder(it) }
    return (pinRows + folderRows).sortedBy { it.position }
}

/** The pinned section as rows from top to bottom, leaving out what is inside closed folders. */
fun ArcState.pinnedRows(spaceId: String, includeCollapsed: Boolean = false): List<PinnedRow> {
    val rows = mutableListOf<PinnedRow>()
    fun walk(parentId: String?, depth: Int) {
        if (depth > MAX_FOLDER_DEPTH) return
        for (entry in siblings(spaceId, parentId)) {
            rows += PinnedRow(entry, depth)
            if (entry is PinnedEntry.Folder && (includeCollapsed || !entry.folder.collapsed)) {
                walk(entry.id, depth + 1)
            }
        }
    }
    walk(null, 0)
    return rows
}

/** Pins an open tab to its Space, or turns a favorite into a pin of the Space on screen. */
fun ArcState.pinTab(tab: OpenTab, parentId: String? = null, id: String = newArcId("p-")): ArcState {
    val existing = pinForTab(tab.id)
    if (existing != null) return placePin(existing.id, PinSection.PINNED, spaceId = existing.spaceId, parentId = parentId)
    if (!isWebUrl(tab.url)) return this
    val spaceId = tabSpaces[tab.id] ?: activeSpaceId
    val pin = ArcPin(id = id, section = PinSection.PINNED, spaceId = spaceId, title = tab.title, url = tab.url, tabId = tab.id)
    return copy(pins = pins + pin, tabSpaces = tabSpaces - tab.id)
        .placePin(id, PinSection.PINNED, spaceId, parentId)
}

fun ArcState.favoriteTab(tab: OpenTab, id: String = newArcId("p-")): ArcState {
    val existing = pinForTab(tab.id)
    if (existing != null) return placePin(existing.id, PinSection.FAVORITE, null, null)
    if (!isWebUrl(tab.url)) return this
    val pin = ArcPin(id = id, section = PinSection.FAVORITE, title = tab.title, url = tab.url, tabId = tab.id)
    return copy(pins = pins + pin, tabSpaces = tabSpaces - tab.id)
        .placePin(id, PinSection.FAVORITE, null, null)
}

/** Moves a pin to a section, Space and folder, at [index] among its new neighbours. */
fun ArcState.placePin(
    pinId: String,
    section: PinSection,
    spaceId: String?,
    parentId: String?,
    index: Int = Int.MAX_VALUE
): ArcState {
    val pin = pins.firstOrNull { it.id == pinId } ?: return this
    if (section == PinSection.FAVORITE) {
        val others = favorites.filterNot { it.id == pinId }.toMutableList()
        others.add(index.coerceIn(0, others.size), pin)
        val order = others.withIndex().associate { (i, item) -> item.id to i }
        return copy(pins = pins.map {
            when {
                it.id == pinId -> it.copy(section = section, spaceId = null, parentId = null, position = order.getValue(it.id))
                it.id in order -> it.copy(position = order.getValue(it.id))
                else -> it
            }
        })
    }
    val target = spaceId?.takeIf { id -> spaces.any { it.id == id } } ?: activeSpaceId
    val folder = parentId?.takeIf { id -> folders.any { it.id == id && it.spaceId == target } }
    val moved = copy(pins = pins.map {
        if (it.id == pinId) it.copy(section = section, spaceId = target, parentId = folder) else it
    })
    return moved.renumber(target, folder, pinId, index)
}

/** Moves a folder, with everything in it, to another folder of the same Space or to the top level. */
fun ArcState.placeFolder(folderId: String, parentId: String?, index: Int = Int.MAX_VALUE): ArcState {
    val folder = folders.firstOrNull { it.id == folderId } ?: return this
    if (parentId != null && isInsideFolder(folders, parentId, folderId)) return this
    val parent = parentId?.takeIf { id -> folders.any { it.id == id && it.spaceId == folder.spaceId } }
    return copy(folders = folders.map { if (it.id == folderId) it.copy(parentId = parent) else it })
        .renumber(folder.spaceId, parent, folderId, index)
}

private fun ArcState.renumber(spaceId: String, parentId: String?, movedId: String, index: Int): ArcState {
    val all = siblings(spaceId, parentId)
    val moved = all.firstOrNull { it.id == movedId } ?: return this
    val ordered = all.filterNot { it.id == movedId }.toMutableList()
    ordered.add(index.coerceIn(0, ordered.size), moved)
    val order = ordered.withIndex().associate { (i, entry) -> entry.id to i }
    return copy(
        pins = pins.map { pin -> order[pin.id]?.let { pin.copy(position = it) } ?: pin },
        folders = folders.map { folder -> order[folder.id]?.let { folder.copy(position = it) } ?: folder }
    )
}

/** Moves a pin one place up or down among its neighbours. */
fun ArcState.nudgePin(pinId: String, step: Int): ArcState {
    val pin = pins.firstOrNull { it.id == pinId } ?: return this
    val ids = if (pin.section == PinSection.FAVORITE) {
        favorites.map { it.id }
    } else {
        siblings(pin.spaceId ?: return this, pin.parentId).map { it.id }
    }
    val target = ids.indexOf(pinId) + step
    if (target !in ids.indices) return this
    return placePin(pinId, pin.section, pin.spaceId, pin.parentId, target)
}

/** Removes the pin. If its tab is open, the tab stays open as a Today tab. */
fun ArcState.unpin(pinId: String): ArcState {
    val pin = pins.firstOrNull { it.id == pinId } ?: return this
    val space = pin.spaceId ?: activeSpaceId
    return copy(
        pins = pins.filterNot { it.id == pinId },
        tabSpaces = if (pin.tabId != null) tabSpaces + (pin.tabId to space) else tabSpaces
    )
}

fun ArcState.linkPin(pinId: String, tabId: String): ArcState = copy(
    pins = pins.map {
        when {
            it.id == pinId -> it.copy(tabId = tabId)
            it.tabId == tabId -> it.copy(tabId = null)
            else -> it
        }
    },
    tabSpaces = tabSpaces - tabId
)

fun ArcState.renamePin(pinId: String, name: String): ArcState =
    copy(pins = pins.map { if (it.id == pinId) it.copy(customTitle = name.trim().take(120)) else it })

/** Makes [url] the page a pin opens. */
fun ArcState.repointPin(pinId: String, url: String, title: String): ArcState {
    if (!isWebUrl(url)) return this
    return copy(pins = pins.map { if (it.id == pinId) it.copy(url = url, title = title) else it })
}

/** Moves an open tab to another Space. A favorite becomes a Today tab there. */
fun ArcState.moveTabToSpace(tabId: String, spaceId: String): ArcState {
    if (spaces.none { it.id == spaceId }) return this
    val pin = pinForTab(tabId)
    return when {
        pin == null -> copy(tabSpaces = tabSpaces + (tabId to spaceId))
        pin.section == PinSection.PINNED -> placePin(pin.id, PinSection.PINNED, spaceId, null)
        else -> unpin(pin.id).let { it.copy(tabSpaces = it.tabSpaces + (tabId to spaceId)) }
    }
}

// ---------- Folders ----------

/** True when [folderId] is [ancestorId] or sits somewhere inside it. */
fun isInsideFolder(folders: List<ArcFolder>, folderId: String, ancestorId: String): Boolean {
    val byId = folders.associateBy { it.id }
    var current: String? = folderId
    repeat(MAX_FOLDER_DEPTH) {
        val id = current ?: return false
        if (id == ancestorId) return true
        current = byId[id]?.parentId
    }
    return false
}

fun ArcState.addFolder(
    title: String,
    spaceId: String = activeSpaceId,
    parentId: String? = null,
    id: String = newArcId("f-")
): ArcState {
    if (spaces.none { it.id == spaceId }) return this
    val parent = parentId?.takeIf { p -> folders.any { it.id == p && it.spaceId == spaceId } }
    val folder = ArcFolder(id, spaceId, parent, title.trim().take(120).ifBlank { "New Folder" })
    return copy(folders = folders + folder).renumber(spaceId, parent, id, Int.MAX_VALUE)
}

fun ArcState.renameFolder(folderId: String, title: String): ArcState {
    val name = title.trim().take(120)
    if (name.isEmpty()) return this
    return copy(folders = folders.map { if (it.id == folderId) it.copy(title = name) else it })
}

fun ArcState.toggleFolder(folderId: String): ArcState =
    copy(folders = folders.map { if (it.id == folderId) it.copy(collapsed = !it.collapsed) else it })

/** Removes a folder. Whatever was inside takes its place. */
fun ArcState.removeFolder(folderId: String): ArcState {
    val folder = folders.firstOrNull { it.id == folderId } ?: return this
    val inside = siblings(folder.spaceId, folderId).map { it.id }
    val order = siblings(folder.spaceId, folder.parentId)
        .flatMap { if (it.id == folderId) inside else listOf(it.id) }
        .withIndex().associate { (i, id) -> id to i }
    return copy(
        folders = folders.filterNot { it.id == folderId }.map {
            if (it.id in order) it.copy(parentId = folder.parentId, position = order.getValue(it.id)) else it
        },
        pins = pins.map {
            if (it.id in order) it.copy(parentId = folder.parentId, position = order.getValue(it.id)) else it
        }
    )
}

// ---------- Archive ----------

/** Puts tabs at the top of the archive. An address already there moves up instead of repeating. */
fun ArcState.archiveTabs(tabs: List<OpenTab>, now: Long): ArcState {
    val entries = tabs.filter { isWebUrl(it.url) }.distinctBy { it.url }.map {
        ArchivedTab(newArcId("a-"), it.url, it.title.ifBlank { hostOf(it.url) }, spaceOfTab(it.id), now)
    }
    if (entries.isEmpty()) return this
    val urls = entries.map { it.url }.toSet()
    return copy(archive = (entries + archive.filterNot { it.url in urls }).take(MAX_ARCHIVED_TABS))
}

fun ArcState.removeArchived(ids: Set<String>): ArcState =
    copy(archive = archive.filterNot { it.id in ids })

/** Clears archived tabs from [since] onwards; 0 clears all of them. */
fun ArcState.clearArchive(since: Long = 0L): ArcState =
    copy(archive = if (since <= 0L) emptyList() else archive.filterNot { it.archivedAt >= since })

/** Today tabs nobody opened for [ArcOptions.archiveHours]. Never the tab on screen or a home page. */
fun ArcState.tabsToArchive(
    open: List<OpenTab>,
    activeTabId: String?,
    now: Long,
    protectedIds: Set<String> = emptySet()
): List<OpenTab> {
    val hours = options.archiveHours
    if (hours <= 0) return emptyList()
    val linked = pins.mapNotNull { it.tabId }.toSet()
    return open.filter {
        it.id != activeTabId && it.id !in linked && it.id !in protectedIds && !it.isNewTab &&
            isWebUrl(it.url) && it.lastAccessedAt > 0L && now - it.lastAccessedAt >= hours * HOUR_MS
    }
}
