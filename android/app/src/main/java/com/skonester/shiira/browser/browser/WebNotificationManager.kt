package com.skonester.shiira.browser.browser

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Base64
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.skonester.shiira.browser.MainActivity
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.SitePermission
import com.skonester.shiira.browser.data.SitePermissionStore
import com.skonester.shiira.browser.updater.RemoteRelease
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.mozilla.geckoview.WebNotification
import org.mozilla.geckoview.WebNotificationDelegate
import java.net.HttpURLConnection
import java.net.URL
import java.util.IdentityHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

/**
 * Chrome-parity Website & Browser Notification engine for GeckoView.
 *
 * Bridges GeckoView's [WebNotificationDelegate] to Android O+ notification channels with:
 * - Tag-based replacement (`notification.tag` + host) per Web Notifications spec
 * - Expandable [Notification.BigTextStyle] & [Notification.BigPictureStyle] + async site icon/image loading
 * - Custom sound, vibration (`notification.vibrate`), silent mode (`notification.silent`), and `requireInteraction`
 * - Action buttons ("Site settings" & 1-tap "Mute site") plus proper swipe-dismiss (`notification.dismiss()`)
 * - Incognito lock-screen redaction and automatic cleanup when private browsing tabs close
 * - In-app recent website notifications feed + system update & test notifications
 */
object WebNotificationManager {

    private const val TAG = "WebNotificationManager"

    const val CHANNEL_WEB_HIGH = "shiira_web_notifications"
    const val CHANNEL_WEB_SILENT = "shiira_web_notifications_silent"
    const val CHANNEL_APP_UPDATES = "shiira_app_updates"

    const val ACTION_OPEN_WEB_NOTIFICATION = "com.skonester.shiira.browser.action.OPEN_WEB_NOTIFICATION"
    const val ACTION_OPEN_NOTIFICATION_SETTINGS = "com.skonester.shiira.browser.action.OPEN_NOTIFICATION_SETTINGS"
    const val ACTION_OPEN_UPDATE_SHEET = "com.skonester.shiira.browser.action.OPEN_UPDATE_SHEET"
    const val ACTION_DISMISS_WEB_NOTIFICATION = "com.skonester.shiira.browser.action.DISMISS_WEB_NOTIFICATION"
    const val ACTION_MUTE_SITE_NOTIFICATIONS = "com.skonester.shiira.browser.action.MUTE_SITE_NOTIFICATIONS"

    const val EXTRA_NOTIF_KEY = "web_notif_key"
    const val EXTRA_ANDROID_NOTIF_ID = "android_notif_id"
    const val EXTRA_SOURCE_URL = "source_url"
    const val EXTRA_HOST = "notif_host"

    private const val BASE_WEB_NOTIF_ID = 20_000
    private const val WEB_NOTIF_ID_SPAN = 100_000
    private const val UPDATE_NOTIF_ID = 19_500
    private const val TEST_NOTIF_ID = 19_501
    private const val MAX_RECENT_HISTORY = 40
    private const val MAX_IMAGE_BYTES = 1024 * 1024
    private const val MAX_IMAGE_DIM_PX = 768

    data class RecentWebNotification(
        val id: String,
        val title: String,
        val text: String,
        val host: String,
        val sourceUrl: String,
        val timestampMs: Long,
        val wasSilent: Boolean = false
    )

    private data class TrackedNotification(
        val key: String,
        val androidId: Int,
        val host: String,
        val sourceUrl: String,
        val tag: String,
        val title: String,
        val text: String,
        val imageUrl: String,
        val silent: Boolean,
        val requireInteraction: Boolean,
        val privateBrowsing: Boolean,
        val vibrate: IntArray,
        val textDirection: String,
        val webNotification: WebNotification?
    )

    private val lock = Any()
    private val activeByKey = ConcurrentHashMap<String, TrackedNotification>()
    private val activeKeyByWebNotif = IdentityHashMap<WebNotification, String>()
    private val nextIdSeq = AtomicInteger(BASE_WEB_NOTIF_ID + 100)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var latestSettings: BrowserSettings = BrowserSettings()

    @Volatile
    private var blockedNotificationHosts: Set<String> = emptySet()

    @Volatile
    private var lastNotifiedUpdateVersion: String = ""

    private val _recentNotifications = MutableStateFlow<List<RecentWebNotification>>(emptyList())
    val recentNotifications: StateFlow<List<RecentWebNotification>> = _recentNotifications.asStateFlow()

    val delegate: WebNotificationDelegate = object : WebNotificationDelegate {
        override fun onShowNotification(notification: WebNotification) {
            handleShowNotification(notification)
        }

        override fun onCloseNotification(notification: WebNotification) {
            handleCloseNotification(notification)
        }
    }

    fun init(context: Context, settings: BrowserSettings? = null) {
        val app = context.applicationContext
        appContext = app
        if (settings != null) {
            latestSettings = settings
        }
        ensureChannels(app)
    }

    fun updateSettings(settings: BrowserSettings) {
        latestSettings = settings
        val ctx = appContext
        if (!settings.notificationsEnabled && ctx != null) {
            cancelAllActiveWebNotifications(ctx)
        }
    }

    fun updateBlockedHosts(hosts: Set<String>) {
        val normalized = hosts.map { normalizeHost(it) }.filter { it.isNotBlank() }.toSet()
        blockedNotificationHosts = normalized
        val ctx = appContext ?: return
        if (normalized.isNotEmpty()) {
            cancelNotificationsForHosts(ctx, normalized)
        }
    }

    fun canPostNotifications(context: Context): Boolean {
        val app = context.applicationContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                app,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(app).areNotificationsEnabled()
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        if (nm.getNotificationChannel(CHANNEL_WEB_HIGH) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_WEB_HIGH,
                    "Website notifications",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts and messages from websites you allow"
                    enableVibration(true)
                    setShowBadge(true)
                }
            )
        }

        if (nm.getNotificationChannel(CHANNEL_WEB_SILENT) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_WEB_SILENT,
                    "Silent website notifications",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Quiet updates from websites without sound or pop-ups"
                    enableVibration(false)
                    setSound(null, null)
                    setShowBadge(true)
                }
            )
        }

        if (nm.getNotificationChannel(CHANNEL_APP_UPDATES) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_APP_UPDATES,
                    "Browser updates",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Alerts when a new Shiira release or beta update is available"
                    setShowBadge(true)
                }
            )
        }
    }

    private fun handleShowNotification(notification: WebNotification) {
        val ctx = appContext ?: return
        val settings = latestSettings
        val sourceUrl = notification.source.orEmpty().trim()
        val host = extractHost(sourceUrl)
        val normHost = normalizeHost(host)

        if (!settings.notificationsEnabled ||
            !canPostNotifications(ctx) ||
            (normHost.isNotBlank() && normHost in blockedNotificationHosts)
        ) {
            dismissSafely(notification)
            return
        }

        ensureChannels(ctx)

        val cleanTag = notification.tag.orEmpty().trim()
        val key = if (cleanTag.isNotEmpty()) {
            "tag:${normHost.ifBlank { "site" }}:$cleanTag"
        } else {
            "seq:${nextIdSeq.incrementAndGet()}"
        }

        val existing = activeByKey[key]
        val isTagReplacement = existing != null && cleanTag.isNotEmpty()
        val androidId = existing?.androidId ?: if (cleanTag.isNotEmpty()) {
            BASE_WEB_NOTIF_ID + (abs(key.hashCode()) % WEB_NOTIF_ID_SPAN)
        } else {
            nextIdSeq.incrementAndGet()
        }

        val cleanTitle = formatDirectionalText(
            notification.title.orEmpty().trim().ifBlank { host.ifBlank { "Website notification" } },
            notification.textDirection
        )
        val cleanText = formatDirectionalText(notification.text.orEmpty().trim(), notification.textDirection)
        val imageUrl = notification.imageUrl.orEmpty().trim()
        val tracked = TrackedNotification(
            key = key,
            androidId = androidId,
            host = host,
            sourceUrl = sourceUrl,
            tag = cleanTag,
            title = cleanTitle,
            text = cleanText,
            imageUrl = imageUrl,
            silent = notification.silent,
            requireInteraction = notification.requireInteraction,
            privateBrowsing = notification.privateBrowsing,
            vibrate = notification.vibrate ?: IntArray(0),
            textDirection = notification.textDirection.orEmpty(),
            webNotification = notification
        )

        synchronized(lock) {
            existing?.webNotification?.let { prev ->
                if (prev !== notification) {
                    activeKeyByWebNotif.remove(prev)
                }
            }
            activeByKey[key] = tracked
            activeKeyByWebNotif[notification] = key
        }

        if (!notification.privateBrowsing) {
            recordRecentNotification(
                RecentWebNotification(
                    id = key,
                    title = cleanTitle,
                    text = cleanText,
                    host = host.ifBlank { "Website" },
                    sourceUrl = sourceUrl,
                    timestampMs = System.currentTimeMillis(),
                    wasSilent = notification.silent || !settings.webNotificationSoundEnabled
                )
            )
        }

        val cachedFavicon = if (!notification.privateBrowsing && sourceUrl.isNotBlank()) {
            FaviconCache.get(sourceUrl)
        } else {
            null
        }

        postAndroidNotification(
            ctx = ctx,
            tracked = tracked,
            settings = settings,
            bitmap = cachedFavicon,
            isBannerPicture = false,
            onlyAlertOnce = isTagReplacement
        )

        if (!isTagReplacement &&
            !notification.silent &&
            settings.webNotificationSoundEnabled &&
            settings.webNotificationVibrateEnabled &&
            tracked.vibrate.isNotEmpty()
        ) {
            triggerCustomWebVibration(ctx, tracked.vibrate)
        }

        // Load rich notification image / avatar / manifest icon asynchronously without blocking UI.
        scope.launch {
            val loaded = loadRichBitmap(ctx, imageUrl, sourceUrl, isIncognito = notification.privateBrowsing)
                ?: return@launch
            if (activeByKey[key] !== tracked) return@launch
            val isWideBanner = imageUrl.isNotBlank() &&
                loaded.bitmap.width >= 240 &&
                loaded.bitmap.width >= loaded.bitmap.height * 1.2f
            postAndroidNotification(
                ctx = ctx,
                tracked = tracked,
                settings = latestSettings,
                bitmap = loaded.bitmap,
                isBannerPicture = isWideBanner,
                onlyAlertOnce = true
            )
        }
    }

    private fun handleCloseNotification(notification: WebNotification) {
        val ctx = appContext ?: return
        val key = synchronized(lock) { activeKeyByWebNotif.remove(notification) } ?: return
        val tracked = activeByKey[key]
        if (tracked != null && tracked.webNotification === notification) {
            activeByKey.remove(key)
            cancelAndroidNotification(ctx, tracked.androidId)
        }
    }

    /**
     * Invoked when the user taps a website notification body in the Android shade.
     */
    fun handleNotificationClicked(key: String?) {
        if (key.isNullOrBlank()) return
        val tracked = activeByKey.remove(key) ?: return
        synchronized(lock) {
            tracked.webNotification?.let { activeKeyByWebNotif.remove(it) }
        }
        appContext?.let { cancelAndroidNotification(it, tracked.androidId) }
        tracked.webNotification?.let { webNotif ->
            mainHandler.post {
                runCatching { webNotif.click() }
                    .onFailure { t -> Log.w(TAG, "WebNotification.click() failed", t) }
            }
        }
    }

    /**
     * Invoked when the user swipes away a website notification.
     */
    fun handleNotificationDismissed(key: String?) {
        if (key.isNullOrBlank()) return
        val tracked = activeByKey.remove(key) ?: return
        synchronized(lock) {
            tracked.webNotification?.let { activeKeyByWebNotif.remove(it) }
        }
        tracked.webNotification?.let { webNotif ->
            mainHandler.post {
                runCatching { webNotif.dismiss() }
                    .onFailure { t -> Log.w(TAG, "WebNotification.dismiss() failed", t) }
            }
        }
    }

    /**
     * Invoked from the "Mute site" notification action button. Blocks future notifications
     * from [host] in [SitePermissionStore] and dismisses all active alerts from that host.
     */
    fun handleMuteSiteAction(context: Context, key: String?, host: String?, androidId: Int) {
        val app = context.applicationContext
        if (androidId > 0) {
            cancelAndroidNotification(app, androidId)
        }
        if (!key.isNullOrBlank()) {
            val tracked = activeByKey.remove(key)
            synchronized(lock) {
                tracked?.webNotification?.let { activeKeyByWebNotif.remove(it) }
            }
            tracked?.webNotification?.let { dismissSafely(it) }
        }
        val cleanHost = normalizeHost(host.orEmpty())
        if (cleanHost.isNotBlank()) {
            blockedNotificationHosts = blockedNotificationHosts + cleanHost
            cancelNotificationsForHosts(app, setOf(cleanHost))
            scope.launch {
                runCatching {
                    SitePermissionStore(app).remember(cleanHost, SitePermission.NOTIFICATIONS, false)
                }.onFailure { t ->
                    Log.w(TAG, "Failed to persist muted site notification permission for $cleanHost", t)
                }
            }
        }
    }

    fun clearPrivateNotifications() {
        val ctx = appContext ?: return
        val privateEntries = activeByKey.values.filter { it.privateBrowsing }
        privateEntries.forEach { tracked ->
            activeByKey.remove(tracked.key)
            synchronized(lock) {
                tracked.webNotification?.let { activeKeyByWebNotif.remove(it) }
            }
            tracked.webNotification?.let { dismissSafely(it) }
            cancelAndroidNotification(ctx, tracked.androidId)
        }
    }

    fun clearRecentNotifications() {
        _recentNotifications.value = emptyList()
    }

    fun removeRecentNotification(id: String) {
        _recentNotifications.update { list -> list.filterNot { it.id == id } }
    }

    /**
     * Posts a local Android notification for an available app or beta update when enabled.
     */
    fun postUpdateAvailableNotification(
        context: Context,
        release: RemoteRelease,
        settings: BrowserSettings
    ) {
        if (!settings.updateNotificationsEnabled || !canPostNotifications(context)) return
        val cleanVer = release.versionName.removePrefix("v").trim()
        if (cleanVer.isBlank() || cleanVer.equals(lastNotifiedUpdateVersion, ignoreCase = true)) return
        lastNotifiedUpdateVersion = cleanVer

        val app = context.applicationContext
        ensureChannels(app)

        val tapIntent = Intent(app, MainActivity::class.java).apply {
            action = ACTION_OPEN_UPDATE_SHEET
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            app,
            UPDATE_NOTIF_ID,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (release.isPrerelease) {
            "Beta update available: v$cleanVer"
        } else {
            "Shiira update: v$cleanVer"
        }
        val body = release.whatsChangedSummary

        val builder = buildBaseBuilder(app, CHANNEL_APP_UPDATES)
            .setSmallIcon(R.drawable.ic_notification_logo)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(contentPending)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)

        notifySafely(app, UPDATE_NOTIF_ID, builder.build())
    }

    /**
     * Fires an immediate sample Chrome-style website notification so the user can test
     * OS permissions, heads-up display, sound/vibration, and notification channels.
     */
    fun postTestNotification(context: Context, settings: BrowserSettings): Boolean {
        val app = context.applicationContext
        if (!canPostNotifications(app)) return false
        ensureChannels(app)

        val channelId = if (settings.webNotificationSoundEnabled) CHANNEL_WEB_HIGH else CHANNEL_WEB_SILENT
        val settingsIntent = Intent(app, MainActivity::class.java).apply {
            action = ACTION_OPEN_NOTIFICATION_SETTINGS
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            app,
            TEST_NOTIF_ID,
            settingsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = "Website notifications are active"
        val body = "Sites you allow can show rich alerts with badges, icons, and quick mute controls while tabs are open."
        val builder = buildBaseBuilder(app, channelId)
            .setSmallIcon(R.drawable.ic_notification_logo)
            .setContentTitle(title)
            .setContentText(body)
            .setSubText("Shiira")
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(contentPending)
            .setAutoCancel(true)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)

        if (!settings.webNotificationSoundEnabled) {
            builder.setOnlyAlertOnce(true)
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O && !settings.webNotificationSoundEnabled) {
            @Suppress("DEPRECATION")
            builder.setPriority(Notification.PRIORITY_LOW)
            @Suppress("DEPRECATION")
            builder.setSound(null)
            @Suppress("DEPRECATION")
            builder.setVibrate(longArrayOf())
        } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            @Suppress("DEPRECATION")
            builder.setPriority(Notification.PRIORITY_HIGH)
        }

        notifySafely(app, TEST_NOTIF_ID, builder.build())
        return true
    }

    private fun postAndroidNotification(
        ctx: Context,
        tracked: TrackedNotification,
        settings: BrowserSettings,
        bitmap: Bitmap?,
        isBannerPicture: Boolean,
        onlyAlertOnce: Boolean
    ) {
        val useSilentChannel = tracked.silent || !settings.webNotificationSoundEnabled
        val channelId = if (useSilentChannel) CHANNEL_WEB_SILENT else CHANNEL_WEB_HIGH

        val openIntent = Intent(ctx, MainActivity::class.java).apply {
            action = ACTION_OPEN_WEB_NOTIFICATION
            putExtra(EXTRA_NOTIF_KEY, tracked.key)
            putExtra(EXTRA_SOURCE_URL, tracked.sourceUrl)
            putExtra(EXTRA_HOST, tracked.host)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            ctx,
            tracked.androidId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(ctx, WebNotificationActionReceiver::class.java).apply {
            action = ACTION_DISMISS_WEB_NOTIFICATION
            putExtra(EXTRA_NOTIF_KEY, tracked.key)
        }
        val deletePending = PendingIntent.getBroadcast(
            ctx,
            tracked.androidId + 1,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val settingsIntent = Intent(ctx, MainActivity::class.java).apply {
            action = ACTION_OPEN_NOTIFICATION_SETTINGS
            putExtra(EXTRA_HOST, tracked.host)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val settingsPending = PendingIntent.getActivity(
            ctx,
            tracked.androidId + 2,
            settingsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = buildBaseBuilder(ctx, channelId)
            .setSmallIcon(R.drawable.ic_notification_logo)
            .setContentTitle(tracked.title)
            .setContentIntent(contentPending)
            .setDeleteIntent(deletePending)
            .setAutoCancel(!tracked.requireInteraction)
            .setOnlyAlertOnce(onlyAlertOnce)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)

        if (tracked.text.isNotBlank()) {
            builder.setContentText(tracked.text)
        }

        val subLabel = when {
            tracked.privateBrowsing -> "Private tab"
            tracked.host.isNotBlank() -> tracked.host
            else -> "Website"
        }
        builder.setSubText(subLabel)

        if (useSilentChannel) {
            builder.setOnlyAlertOnce(true)
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            @Suppress("DEPRECATION")
            builder.setPriority(if (useSilentChannel) Notification.PRIORITY_LOW else Notification.PRIORITY_HIGH)
            if (useSilentChannel) {
                @Suppress("DEPRECATION")
                builder.setSound(null)
                @Suppress("DEPRECATION")
                builder.setVibrate(longArrayOf())
            } else if (settings.webNotificationVibrateEnabled && tracked.vibrate.isNotEmpty()) {
                @Suppress("DEPRECATION")
                builder.setVibrate(buildSafeVibratePattern(tracked.vibrate))
            }
        }

        if (bitmap != null && !bitmap.isRecycled) {
            builder.setLargeIcon(bitmap)
            if (isBannerPicture) {
                val picStyle = Notification.BigPictureStyle()
                    .bigPicture(bitmap)
                    .setBigContentTitle(tracked.title)
                if (tracked.text.isNotBlank()) {
                    picStyle.setSummaryText(tracked.text)
                }
                builder.setStyle(picStyle)
            } else if (tracked.text.isNotBlank()) {
                builder.setStyle(Notification.BigTextStyle().bigText(tracked.text))
            }
        } else if (tracked.text.isNotBlank()) {
            builder.setStyle(Notification.BigTextStyle().bigText(tracked.text))
        }

        // Actions: "Site settings" + (for normal tabs) "Mute site"
        builder.addAction(
            Notification.Action.Builder(
                null,
                ctx.getString(R.string.notification_action_site_settings),
                settingsPending
            ).build()
        )
        if (!tracked.privateBrowsing && tracked.host.isNotBlank()) {
            val muteIntent = Intent(ctx, WebNotificationActionReceiver::class.java).apply {
                action = ACTION_MUTE_SITE_NOTIFICATIONS
                putExtra(EXTRA_NOTIF_KEY, tracked.key)
                putExtra(EXTRA_HOST, tracked.host)
                putExtra(EXTRA_ANDROID_NOTIF_ID, tracked.androidId)
            }
            val mutePending = PendingIntent.getBroadcast(
                ctx,
                tracked.androidId + 3,
                muteIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                Notification.Action.Builder(
                    null,
                    ctx.getString(R.string.notification_action_mute_site),
                    mutePending
                ).build()
            )
        }

        if (tracked.privateBrowsing && settings.incognitoHideNotificationContent) {
            val publicVersion = buildBaseBuilder(ctx, channelId)
                .setSmallIcon(R.drawable.ic_notification_logo)
                .setContentTitle(ctx.getString(R.string.notification_incognito_public_title))
                .setContentText(ctx.getString(R.string.notification_incognito_public_body))
                .build()
            builder.setVisibility(Notification.VISIBILITY_PRIVATE)
            builder.setPublicVersion(publicVersion)
        } else {
            builder.setVisibility(Notification.VISIBILITY_PUBLIC)
        }

        notifySafely(ctx, tracked.androidId, builder.build())
    }

    private fun buildBaseBuilder(context: Context, channelId: String): Notification.Builder {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }
    }

    private fun notifySafely(context: Context, id: Int, notification: Notification) {
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.notify(id, notification)
        }.onFailure { t ->
            Log.w(TAG, "Notification notify failed for id=$id", t)
        }
    }

    private fun cancelAndroidNotification(context: Context, id: Int) {
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(id)
        }
    }

    private fun cancelAllActiveWebNotifications(context: Context) {
        val entries = activeByKey.values.toList()
        entries.forEach { tracked ->
            activeByKey.remove(tracked.key)
            synchronized(lock) {
                tracked.webNotification?.let { activeKeyByWebNotif.remove(it) }
            }
            tracked.webNotification?.let { dismissSafely(it) }
            cancelAndroidNotification(context, tracked.androidId)
        }
    }

    private fun cancelNotificationsForHosts(context: Context, targetHosts: Set<String>) {
        val matches = activeByKey.values.filter { normalizeHost(it.host) in targetHosts }
        matches.forEach { tracked ->
            activeByKey.remove(tracked.key)
            synchronized(lock) {
                tracked.webNotification?.let { activeKeyByWebNotif.remove(it) }
            }
            tracked.webNotification?.let { dismissSafely(it) }
            cancelAndroidNotification(context, tracked.androidId)
        }
    }

    private fun dismissSafely(notification: WebNotification) {
        mainHandler.post {
            runCatching { notification.dismiss() }
        }
    }

    private fun recordRecentNotification(entry: RecentWebNotification) {
        _recentNotifications.update { current ->
            val filtered = current.filterNot { it.id == entry.id }
            (listOf(entry) + filtered).take(MAX_RECENT_HISTORY)
        }
    }

    private fun triggerCustomWebVibration(context: Context, rawPattern: IntArray) {
        val pattern = buildSafeVibratePattern(rawPattern)
        if (pattern.size < 2) return
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, -1)
            }
        }
    }

    internal fun buildSafeVibratePattern(raw: IntArray): LongArray {
        if (raw.isEmpty()) return longArrayOf()
        val capped = raw.take(8).map { it.coerceIn(0, 600).toLong() }
        // Android waveform expects [initialDelay, vibrate, pause, vibrate, ...]
        return (listOf(0L) + capped).toLongArray()
    }

    internal fun formatDirectionalText(raw: String, textDirection: String?): String {
        if (raw.isBlank()) return ""
        return when (textDirection?.lowercase()) {
            "rtl" -> "\u200F$raw"
            "ltr" -> "\u200E$raw"
            else -> raw
        }
    }

    internal fun extractHost(sourceUrl: String): String {
        if (sourceUrl.isBlank()) return ""
        return runCatching { Uri.parse(sourceUrl).host?.lowercase().orEmpty() }
            .getOrDefault("")
    }

    internal fun normalizeHost(host: String): String =
        host.trim().lowercase().removePrefix("www.")

    private data class LoadedBitmap(val bitmap: Bitmap)

    private suspend fun loadRichBitmap(
        ctx: Context,
        imageUrl: String,
        sourceUrl: String,
        isIncognito: Boolean
    ): LoadedBitmap? {
        if (imageUrl.startsWith("data:image/", ignoreCase = true)) {
            val comma = imageUrl.indexOf(',')
            if (comma > 0 && imageUrl.substring(0, comma).contains("base64", ignoreCase = true)) {
                val decoded = runCatching {
                    val b64 = imageUrl.substring(comma + 1)
                    val bytes = Base64.decode(b64, Base64.DEFAULT)
                    if (bytes.size <= MAX_IMAGE_BYTES) decodeBounded(bytes) else null
                }.getOrNull()
                if (decoded != null) return LoadedBitmap(decoded)
            }
        }
        if (imageUrl.startsWith("https://", ignoreCase = true) ||
            imageUrl.startsWith("http://", ignoreCase = true)
        ) {
            val downloaded = downloadBoundedImage(imageUrl)
            if (downloaded != null) return LoadedBitmap(downloaded)
        }
        if (!isIncognito && sourceUrl.isNotBlank()) {
            val fav = runCatching { FaviconCache.loadOrFetch(sourceUrl, null, ctx) }.getOrNull()
            if (fav != null && !fav.isRecycled) return LoadedBitmap(fav)
        }
        return null
    }

    private fun downloadBoundedImage(rawUrl: String): Bitmap? = runCatching {
        var currentUrl = rawUrl
        var redirects = 0
        while (redirects <= 3) {
            val url = URL(currentUrl)
            val proto = url.protocol.lowercase()
            if (proto != "http" && proto != "https") return null
            val host = url.host?.lowercase().orEmpty()
            if (host.isBlank() || isPrivateHost(host)) return null
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 4_000
                readTimeout = 4_000
                instanceFollowRedirects = false
                setRequestProperty("Accept", "image/png,image/jpeg,image/webp,image/*,*/*;q=0.8")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location")?.trim().orEmpty()
                    if (loc.isBlank()) return null
                    currentUrl = URL(url, loc).toString()
                    redirects++
                    continue
                }
                if (code !in 200..299) return null
                if (conn.contentLengthLong > MAX_IMAGE_BYTES) return null
                val bytes = conn.inputStream.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > MAX_IMAGE_BYTES) return null
                        out.write(buf, 0, n)
                    }
                    out.toByteArray()
                }
                return decodeBounded(bytes)
            } finally {
                conn.disconnect()
            }
        }
        null
    }.getOrNull()

    private fun decodeBounded(bytes: ByteArray): Bitmap? {
        if (bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while ((bounds.outWidth / sample) > MAX_IMAGE_DIM_PX * 2 ||
            (bounds.outHeight / sample) > MAX_IMAGE_DIM_PX * 2
        ) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            ?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }
    }

    private fun isPrivateHost(host: String): Boolean {
        val h = host.trim().trimEnd('.').lowercase()
        if (h == "localhost" || h.endsWith(".localhost") || h.endsWith(".local") ||
            h.endsWith(".internal") || h.endsWith(".lan") || h.startsWith("[") || h.contains(':')
        ) {
            return true
        }
        val parts = h.split('.')
        if (parts.size == 4 && parts.all { p -> p.toIntOrNull()?.let { it in 0..255 } == true }) {
            val a = parts[0].toInt()
            val b = parts[1].toInt()
            return a == 10 || a == 127 || a == 0 ||
                (a == 169 && b == 254) || (a == 192 && b == 168) ||
                (a == 172 && b in 16..31) || (a == 100 && b in 64..127)
        }
        return false
    }
}
