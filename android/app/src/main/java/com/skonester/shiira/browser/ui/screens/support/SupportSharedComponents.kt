package com.skonester.shiira.browser.ui.screens.support

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.BuildConfig
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.components.ShiiraPastelPair
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.buildPolarFlowerPath
import com.skonester.shiira.browser.ui.components.buildScallop12Path
import com.skonester.shiira.browser.ui.components.buildWaveRibbonPath
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SavedFeedbackEntry(
    val id: String,
    val stars: Int,
    val category: String,
    val message: String,
    val contact: String,
    val timestamp: String,
    val jsonPayload: String
)

data class SavedBugContribution(
    val id: String,
    val contributionType: String,
    val severity: String,
    val title: String,
    val affectedUrl: String,
    val steps: String,
    val timestamp: String,
    val jsonPayload: String
)

@Composable
internal fun SupportHeroActionCard(
    icon: ImageVector,
    badge: String,
    title: String,
    subtitle: String,
    pastel: ShiiraPastelPair,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val isSimpleTheme = LocalIsSimpleTheme.current
    val container = if (isSimpleTheme) MaterialTheme.colorScheme.surfaceContainer else if (isDark) ShiiraTokens.DarkContainer else ShiiraTokens.LightContainer
    val onSurface = if (isSimpleTheme) MaterialTheme.colorScheme.onSurface else if (isDark) ShiiraTokens.DarkOnSurface else ShiiraTokens.LightOnSurface
    val onVariant = if (isSimpleTheme) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) ShiiraTokens.DarkOnSurfaceVariant else ShiiraTokens.LightOnSurfaceVariant
    val border = if (isSimpleTheme) MaterialTheme.colorScheme.outlineVariant else if (isDark) pastel.container.copy(alpha = 0.28f) else pastel.onContainer.copy(alpha = 0.16f)
    val emblemFill = if (isSimpleTheme) MaterialTheme.colorScheme.surfaceContainerHigh else if (isDark) ShiiraTokens.DarkContainerHighest else pastel.container
    val emblemTint = if (isSimpleTheme) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) pastel.container else pastel.onContainer

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = container,
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .border(1.dp, border, RoundedCornerShape(22.dp))
            .clickable {
                ShiiraFeedback.click()
                onClick()
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (!isSimpleTheme) {
                        Modifier.drawBehind {
                            drawPath(
                                path = buildWaveRibbonPath(size.width, size.height, startXRatio = 0.2f, crestRatio = 0.4f),
                                color = if (isDark) pastel.container.copy(alpha = 0.08f) else pastel.container.copy(alpha = 0.40f)
                            )
                            drawPath(
                                path = buildPolarFlowerPath(
                                    cx = size.width - 14.dp.toPx(),
                                    cy = 18.dp.toPx(),
                                    baseRadius = 28.dp.toPx(),
                                    amplitude = 4.5.dp.toPx(),
                                    petals = 12,
                                    phaseRad = 0.2f
                                ),
                                color = if (isDark) pastel.container.copy(alpha = 0.12f) else pastel.container.copy(alpha = 0.62f)
                            )
                        }
                    } else {
                        Modifier
                    }
                )
                .padding(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .then(
                                if (isSimpleTheme) Modifier.clip(CircleShape).background(emblemFill, CircleShape)
                                else Modifier
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!isSimpleTheme) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val flower = buildScallop12Path(size)
                                drawPath(path = flower, color = emblemFill)
                                drawPath(path = flower, color = border, style = Stroke(width = 1.1.dp.toPx()))
                            }
                        }
                        Icon(imageVector = icon, contentDescription = null, tint = emblemTint, modifier = Modifier.size(19.dp))
                    }
                    Text(
                        text = badge,
                        color = emblemTint,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Text(text = title, color = onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(text = subtitle, color = onVariant, fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
    }
}

@Composable
internal fun SupportSubmittedPayloadCard(
    icon: ImageVector,
    headerTitle: String,
    shareSubject: String,
    jsonPayload: String,
    isDark: Boolean,
    context: Context,
    onShowSnackbar: (String) -> Unit,
    onOpenPublicReports: (() -> Unit)? = null
) {
    val onSurface = if (isDark) ShiiraTokens.DarkOnSurface else ShiiraTokens.LightOnSurface
    val onVariant = if (isDark) ShiiraTokens.DarkOnSurfaceVariant else ShiiraTokens.LightOnSurfaceVariant
    val mintTint = if (isDark) ShiiraPastelPalette.Mint.container else ShiiraPastelPalette.Mint.onContainer
    val blueTint = if (isDark) ShiiraPastelPalette.Blue.container else ShiiraPastelPalette.Blue.onContainer

    ExpressiveGroupedCard(
        index = 0,
        totalCount = 1,
        pastel = ShiiraPastelPalette.Mint
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = icon, contentDescription = null, tint = mintTint, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(text = headerTitle, color = onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(ShiiraPastelPalette.Mint.container.copy(alpha = if (isDark) 0.25f else 0.85f))
                            .clickable {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText(shareSubject, jsonPayload))
                                onShowSnackbar("JSON payload copied to clipboard")
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Outlined.ContentCopy, contentDescription = null, tint = mintTint, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(text = "Copy JSON", color = mintTint, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(ShiiraPastelPalette.Blue.container.copy(alpha = if (isDark) 0.25f else 0.85f))
                            .clickable {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, shareSubject)
                                    putExtra(Intent.EXTRA_TEXT, jsonPayload)
                                }
                                runCatching { context.startActivity(Intent.createChooser(intent, "Share Report")) }
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Icon(imageVector = Icons.Outlined.Share, contentDescription = "Share", tint = blueTint, modifier = Modifier.size(14.dp))
                    }
                }
            }
            Text(text = jsonPayload, color = onVariant, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            if (onOpenPublicReports != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(50))
                        .background(ShiiraPastelPalette.Blue.container.copy(alpha = if (isDark) 0.24f else 0.85f))
                        .clickable {
                            ShiiraFeedback.click()
                            onOpenPublicReports()
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "View on GitHub issues",
                            color = blueTint,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            tint = blueTint,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

internal fun saveFeedbackSubmission(
    prefs: SharedPreferences,
    stars: Int,
    category: String,
    message: String,
    contact: String,
    includeMeta: Boolean,
    settings: BrowserSettings,
    serverId: String? = null
): SavedFeedbackEntry {
    val id = serverId?.takeIf { it.isNotBlank() } ?: "#FB-${(1000..9999).random()}"
    val timestamp = SimpleDateFormat("dd MMM HH:mm", Locale.US).format(Date())
    val json = JSONObject().apply {
        put("id", id)
        put("type", "user_feedback")
        put("stars", stars)
        put("category", category)
        put("message", message)
        if (contact.isNotBlank()) put("contact", contact)
        put("timestamp", timestamp)
        if (includeMeta) {
            put("appVersion", BuildConfig.VERSION_NAME)
            put("formFactor", settings.deviceFormFactor.name)
            put("androidRelease", Build.VERSION.RELEASE)
            put("deviceModel", Build.MODEL)
        }
    }
    val entry = SavedFeedbackEntry(id, stars, category, message, contact, timestamp, json.toString(2))
    runCatching {
        val arr = JSONArray(prefs.getString("feedback_history_json", "[]") ?: "[]")
        val newArr = JSONArray().apply {
            put(json)
            for (i in 0 until minOf(arr.length(), 19)) put(arr.getJSONObject(i))
        }
        prefs.edit().putString("feedback_history_json", newArr.toString()).apply()
    }
    return entry
}

internal fun loadSavedFeedbackEntries(prefs: SharedPreferences): List<SavedFeedbackEntry> =
    runCatching {
        val arr = JSONArray(prefs.getString("feedback_history_json", "[]") ?: "[]")
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(
                    SavedFeedbackEntry(
                        id = obj.optString("id", "#FB"),
                        stars = obj.optInt("stars", 5),
                        category = obj.optString("category", "General"),
                        message = obj.optString("message", ""),
                        contact = obj.optString("contact", ""),
                        timestamp = obj.optString("timestamp", ""),
                        jsonPayload = obj.toString(2)
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

internal fun saveBugContribution(
    prefs: SharedPreferences,
    contributionType: String,
    severity: String,
    title: String,
    affectedUrl: String,
    steps: String,
    attachDiagnostics: Boolean,
    settings: BrowserSettings,
    densityDpi: Int,
    etpBlockedCount: Long,
    serverId: String? = null
): SavedBugContribution {
    val id = serverId?.takeIf { it.isNotBlank() } ?: "#BANS-${(1000..9999).random()}"
    val timestamp = SimpleDateFormat("dd MMM HH:mm", Locale.US).format(Date())
    val json = JSONObject().apply {
        put("id", id)
        put("type", contributionType)
        put("severity", severity)
        put("title", title)
        if (affectedUrl.isNotBlank()) put("affectedUrl", affectedUrl)
        put("stepsToReproduce", steps)
        put("timestamp", timestamp)
        if (attachDiagnostics) {
            put(
                "diagnostics",
                JSONObject().apply {
                    put("appVersion", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                    put("androidOs", "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
                    put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
                    put("formFactor", settings.deviceFormFactor.name)
                    put("dpi", densityDpi)
                    put("geckoEtpLevel", settings.geckoEtpLevel.name)
                    put("etpBlockedTotal", etpBlockedCount)
                }
            )
        }
    }
    val entry = SavedBugContribution(id, contributionType, severity, title, affectedUrl, steps, timestamp, json.toString(2))
    runCatching {
        val arr = JSONArray(prefs.getString("bug_contributions_json", "[]") ?: "[]")
        val newArr = JSONArray().apply {
            put(json)
            for (i in 0 until minOf(arr.length(), 19)) put(arr.getJSONObject(i))
        }
        prefs.edit().putString("bug_contributions_json", newArr.toString()).apply()
    }
    return entry
}

internal fun loadBugContributions(prefs: SharedPreferences): List<SavedBugContribution> =
    runCatching {
        val arr = JSONArray(prefs.getString("bug_contributions_json", "[]") ?: "[]")
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(
                    SavedBugContribution(
                        id = obj.optString("id", "#BANS"),
                        contributionType = obj.optString("type", "Bug Report"),
                        severity = obj.optString("severity", "Medium"),
                        title = obj.optString("title", ""),
                        affectedUrl = obj.optString("affectedUrl", ""),
                        steps = obj.optString("stepsToReproduce", ""),
                        timestamp = obj.optString("timestamp", ""),
                        jsonPayload = obj.toString(2)
                    )
                )
            }
        }
    }.getOrDefault(emptyList())
