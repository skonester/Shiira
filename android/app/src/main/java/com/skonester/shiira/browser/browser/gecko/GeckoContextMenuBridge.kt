package com.skonester.shiira.browser.browser.gecko

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class GeckoContextMenuRequest(
    val tabId: String,
    val linkUrl: String?,
    val srcUrl: String?,
    val title: String?,
    val altText: String?,
    val isImage: Boolean,
    val isIncognito: Boolean
)

data class PendingGeckoAndroidPermission(
    val tabId: String,
    val permissions: List<String>,
    val onResult: (Boolean) -> Unit
)

/**
 * Reactive UI bridge for GeckoView context menus, fullscreen mode, and Android runtime
 * permission requests originating from [GeckoSessionRegistry].
 */
object GeckoContextMenuBridge {

    private val _pendingContextMenu = MutableStateFlow<GeckoContextMenuRequest?>(null)
    val pendingContextMenu: StateFlow<GeckoContextMenuRequest?> = _pendingContextMenu.asStateFlow()

    private val _fullscreenTabId = MutableStateFlow<String?>(null)
    val fullscreenTabId: StateFlow<String?> = _fullscreenTabId.asStateFlow()

    private val permissionLock = Any()
    private val pendingPermissionQueue = ArrayDeque<PendingGeckoAndroidPermission>()

    private val _pendingAndroidPermission = MutableStateFlow<PendingGeckoAndroidPermission?>(null)
    val pendingAndroidPermission: StateFlow<PendingGeckoAndroidPermission?> = _pendingAndroidPermission.asStateFlow()

    fun showContextMenu(request: GeckoContextMenuRequest) {
        if (request.linkUrl.isNullOrBlank() && request.srcUrl.isNullOrBlank()) return
        _pendingContextMenu.value = request
    }

    fun dismissContextMenu() {
        _pendingContextMenu.value = null
    }

    fun setFullscreen(tabId: String, fullscreen: Boolean) {
        if (fullscreen) {
            _fullscreenTabId.value = tabId
        } else if (_fullscreenTabId.value == tabId || _fullscreenTabId.value != null) {
            _fullscreenTabId.value = null
        }
    }

    fun exitFullscreen() {
        val tabId = _fullscreenTabId.value
        _fullscreenTabId.value = null
        if (tabId != null) {
            runCatching { GeckoSessionRegistry.getSession(tabId)?.exitFullScreen() }
        }
    }

    fun requestAndroidPermissions(
        tabId: String,
        permissions: List<String>,
        onResult: (Boolean) -> Unit
    ) {
        if (permissions.isEmpty()) {
            onResult(true)
            return
        }
        val req = PendingGeckoAndroidPermission(
            tabId = tabId,
            permissions = permissions,
            onResult = onResult
        )
        synchronized(permissionLock) {
            if (_pendingAndroidPermission.value == null) {
                _pendingAndroidPermission.value = req
            } else {
                pendingPermissionQueue.addLast(req)
            }
        }
    }

    fun resolveAndroidPermissions(allGranted: Boolean) {
        val resolved: PendingGeckoAndroidPermission = synchronized(permissionLock) {
            val current = _pendingAndroidPermission.value ?: return
            _pendingAndroidPermission.value = if (pendingPermissionQueue.isNotEmpty()) {
                pendingPermissionQueue.removeFirst()
            } else {
                null
            }
            current
        }
        runCatching { resolved.onResult(allGranted) }
    }

    fun clearPendingPermissionsForTab(tabId: String) {
        val toReject = mutableListOf<PendingGeckoAndroidPermission>()
        synchronized(permissionLock) {
            val iter = pendingPermissionQueue.iterator()
            while (iter.hasNext()) {
                val queued = iter.next()
                if (queued.tabId == tabId) {
                    iter.remove()
                    toReject.add(queued)
                }
            }
            val active = _pendingAndroidPermission.value
            if (active != null && active.tabId == tabId) {
                toReject.add(active)
                _pendingAndroidPermission.value = if (pendingPermissionQueue.isNotEmpty()) {
                    pendingPermissionQueue.removeFirst()
                } else {
                    null
                }
            }
        }
        toReject.forEach { req -> runCatching { req.onResult(false) } }
    }
}
