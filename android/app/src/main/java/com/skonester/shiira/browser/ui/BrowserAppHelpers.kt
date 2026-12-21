package com.skonester.shiira.browser.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.skonester.shiira.browser.MainActivity
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.viewmodel.PageError
import com.skonester.shiira.browser.viewmodel.BrowserViewModel
import com.skonester.shiira.browser.viewmodel.addShortcut
import com.skonester.shiira.browser.viewmodel.showSnackbar

internal fun shareBrowserText(context: Context, title: String, text: String) {
    runCatching {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text.take(65_536))
        }
        val chooser = Intent.createChooser(sendIntent, context.getString(R.string.share_via)).apply {
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(chooser)
    }
}

internal fun copyBrowserUrlToClipboard(context: Context, viewModel: BrowserViewModel, text: String) {
    runCatching {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("URL", text.take(65_536)))
        viewModel.showSnackbar(context.getString(R.string.snackbar_link_copied))
    }
}

internal const val EXTRA_STANDALONE_WEBAPP = "com.skonester.shiira.browser.EXTRA_STANDALONE_WEBAPP"
internal const val EXTRA_STANDALONE_LABEL = "com.skonester.shiira.browser.EXTRA_STANDALONE_LABEL"
internal const val EXTRA_STANDALONE_TOKEN = "com.skonester.shiira.browser.EXTRA_STANDALONE_TOKEN"

private const val STANDALONE_PREFS_NAME = "shiira_installed_webapps"
private const val KEY_STANDALONE_SECRET = "install_secret"
private const val KEY_STANDALONE_URLS = "installed_urls"

internal fun computeStandaloneWebAppToken(context: Context, url: String): String {
    val prefs = context.applicationContext.getSharedPreferences(STANDALONE_PREFS_NAME, Context.MODE_PRIVATE)
    var secret = prefs.getString(KEY_STANDALONE_SECRET, null)
    if (secret.isNullOrBlank()) {
        val bytes = ByteArray(24).also { java.security.SecureRandom().nextBytes(it) }
        secret = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        prefs.edit().putString(KEY_STANDALONE_SECRET, secret).apply()
    }
    val digest = java.security.MessageDigest.getInstance("SHA-256")
        .digest("$secret|${url.trim()}".toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

internal fun isAuthorizedStandaloneWebAppIntent(context: Context, intent: Intent, url: String): Boolean {
    if (!intent.getBooleanExtra(EXTRA_STANDALONE_WEBAPP, false)) return false
    val suppliedToken = intent.getStringExtra(EXTRA_STANDALONE_TOKEN)?.trim().orEmpty()
    if (suppliedToken.isBlank()) return false
    val prefs = context.applicationContext.getSharedPreferences(STANDALONE_PREFS_NAME, Context.MODE_PRIVATE)
    val installedUrls = prefs.getStringSet(KEY_STANDALONE_URLS, emptySet()).orEmpty()
    if (url.trim() !in installedUrls) return false
    val expected = computeStandaloneWebAppToken(context, url)
    return java.security.MessageDigest.isEqual(
        suppliedToken.toByteArray(Charsets.UTF_8),
        expected.toByteArray(Charsets.UTF_8)
    )
}

internal fun createBrowserLauncherShortcut(
    context: Context,
    viewModel: BrowserViewModel,
    activeTab: BrowserTab,
    label: String,
    startUrl: String,
    mode: com.skonester.shiira.browser.ui.components.HomeScreenPinMode = com.skonester.shiira.browser.ui.components.HomeScreenPinMode.CREATE_SHORTCUT
) {
    val cleanUrl = startUrl.trim()
    if (cleanUrl.isBlank()) {
        viewModel.showSnackbar(context.getString(R.string.snackbar_nothing_to_share))
        return
    }
    val isWebApp = mode == com.skonester.shiira.browser.ui.components.HomeScreenPinMode.INSTALL_WEB_APP &&
        (cleanUrl.startsWith("https://", ignoreCase = true) || cleanUrl.startsWith("http://", ignoreCase = true))
    // Also add to Shiira Quick Access on the Home screen so it's immediately accessible in-app
    viewModel.addShortcut(label, cleanUrl)

    val pinned = runCatching {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return@runCatching false
        val parsedUri = Uri.parse(cleanUrl)
        val standaloneToken = if (isWebApp) {
            val prefs = context.applicationContext.getSharedPreferences(STANDALONE_PREFS_NAME, Context.MODE_PRIVATE)
            val updatedUrls = (prefs.getStringSet(KEY_STANDALONE_URLS, emptySet()).orEmpty() + cleanUrl)
            prefs.edit().putStringSet(KEY_STANDALONE_URLS, updatedUrls).apply()
            computeStandaloneWebAppToken(context, cleanUrl)
        } else {
            null
        }
        val shortcutIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = parsedUri
            putExtra(EXTRA_STANDALONE_WEBAPP, isWebApp)
            putExtra(EXTRA_STANDALONE_LABEL, label)
            if (standaloneToken != null) {
                putExtra(EXTRA_STANDALONE_TOKEN, standaloneToken)
            }
        }
        val safeFavicon = activeTab.favicon?.takeIf {
            !it.isRecycled && it.width > 0 && it.height > 0
        }?.let { bmp ->
            val maxEdge = maxOf(bmp.width, bmp.height)
            if (maxEdge > 192) {
                val scale = 192f / maxEdge.toFloat()
                android.graphics.Bitmap.createScaledBitmap(
                    bmp,
                    (bmp.width * scale).toInt().coerceAtLeast(1),
                    (bmp.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                bmp
            }
        }
        val icon = safeFavicon?.let { IconCompat.createWithBitmap(it) }
            ?: IconCompat.createWithResource(context, R.mipmap.ic_launcher)
        val shortcutId = if (isWebApp) {
            "shiira_webapp_${cleanUrl.hashCode()}"
        } else {
            "shiira_shortcut_${cleanUrl.hashCode()}"
        }
        val shortcutInfo = ShortcutInfoCompat.Builder(context, shortcutId)
            .setShortLabel(label.take(24).ifBlank { "Shortcut" })
            .setLongLabel(if (isWebApp) "$label (App)" else label.take(30).ifBlank { "Shortcut" })
            .setIcon(icon)
            .setIntent(shortcutIntent)
            .build()
        ShortcutManagerCompat.requestPinShortcut(context, shortcutInfo, null)
    }.getOrDefault(false)

    if (pinned) {
        viewModel.showSnackbar(
            if (isWebApp) "Installing $label as Web App…" else context.getString(R.string.snackbar_shortcut_requested)
        )
    } else {
        viewModel.showSnackbar(
            if (isWebApp) "$label installed to Quick Access" else context.getString(R.string.snackbar_shortcut_added)
        )
    }
}

/**
 * Shown over a page that failed to load, so a network or certificate failure never leaves a
 * blank screen behind the toolbar.
 */
@Composable
internal fun PageErrorOverlay(
    error: PageError,
    onRetry: () -> Unit,
    onClose: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .padding(24.dp)
                .widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(
                        if (error.isSslError) R.string.page_error_ssl_title else R.string.page_error_load_title
                    ),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = error.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start
                )
                if (error.url.isNotBlank()) {
                    Text(
                        text = error.url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(onClick = onRetry) {
                        Text(stringResource(R.string.try_again))
                    }
                    TextButton(onClick = onClose) {
                        Text(stringResource(R.string.close_tab))
                    }
                }
            }
        }
    }
}
