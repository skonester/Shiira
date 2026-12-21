package com.skonester.shiira.browser.ui.crash

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.MainActivity
import com.skonester.shiira.browser.browser.ShiiraCrashGuardian
import org.json.JSONObject

/**
 * Isolated crash recovery screen launched in `:crash_recovery` process whenever an unhandled
 * runtime exception occurs. Runs with zero dependency on Room or DataStore so it always opens
 * even if the database or preferences caused the crash.
 */
class CrashRecoveryActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { enableEdgeToEdge() }

        val isPreview = intent?.getBooleanExtra(ShiiraCrashGuardian.EXTRA_IS_PREVIEW, false) == true
        val reportJson = intent?.getStringExtra(ShiiraCrashGuardian.EXTRA_CRASH_JSON)
        val report = runCatching {
            if (!reportJson.isNullOrBlank()) {
                ShiiraCrashGuardian.CrashReportEntry.fromJson(JSONObject(reportJson))
            } else {
                ShiiraCrashGuardian.readLastFatalReport(applicationContext)
            }
        }.getOrNull() ?: ShiiraCrashGuardian.CrashReportEntry(
            id = System.currentTimeMillis(),
            timestampMs = System.currentTimeMillis(),
            isFatal = !isPreview,
            tag = "RUNTIME_CRASH",
            exceptionClass = "java.lang.RuntimeException",
            message = "Unexpected runtime failure captured by Shiira Crash Guardian.",
            primaryLocation = "Unknown source location",
            threadName = "main",
            appVersion = "Shiira",
            deviceInfo = "Android",
            stackTrace = "No stack trace available."
        )

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Color(0xFF0E0D14),
                    surface = Color(0xFF181622),
                    surfaceVariant = Color(0xFF232031),
                    primary = Color(0xFFFFB4AB),
                    onPrimary = Color(0xFF690005),
                    errorContainer = Color(0xFF5C1922),
                    onErrorContainer = Color(0xFFFFDAD6)
                )
            ) {
                CrashRecoveryScreenContent(
                    report = report,
                    isPreview = isPreview,
                    onRestartNormal = {
                        if (isPreview) {
                            finish()
                        } else {
                            restartMainActivity()
                        }
                    },
                    onRestartSafeMode = {
                        ShiiraCrashGuardian.performSafeModeCleanup(applicationContext)
                        restartMainActivity()
                    },
                    onClosePreview = { finish() }
                )
            }
        }
    }

    private fun restartMainActivity() {
        runCatching {
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            startActivity(intent)
        }
        finish()
    }
}

@Composable
private fun CrashRecoveryScreenContent(
    report: ShiiraCrashGuardian.CrashReportEntry,
    isPreview: Boolean,
    onRestartNormal: () -> Unit,
    onRestartSafeMode: () -> Unit,
    onClosePreview: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var copiedNotice by remember { mutableStateOf<String?>(null) }
    var showOnlyAppFrames by remember { mutableStateOf(false) }
    var sendingAnon by remember { mutableStateOf(false) }
    var sentReportId by remember { mutableStateOf<String?>(null) }
    var sendError by remember { mutableStateOf<String?>(null) }

    val shortException = remember(report.exceptionClass) {
        report.exceptionClass.substringAfterLast('.')
    }

    fun sendAnonymously() {
        if (sendingAnon || sentReportId != null) return
        sendingAnon = true
        sendError = null
        scope.launch {
            CrashReportSubmitHelper.submitAnonymously(report)
                .onSuccess { id ->
                    sentReportId = id
                    copiedNotice = "Crash sent anonymously (ID: $id). URLs and personal data removed."
                }
                .onFailure { err ->
                    sendError = err.message ?: "Could not send report. Check your connection and retry."
                }
            sendingAnon = false
        }
    }

    fun copyFullReport() {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("shiira_crash_report", report.formatFullReport()))
        copiedNotice = "Full crash report copied to clipboard!"
    }

    fun openGitHubIssue() {
        copyFullReport()
        val url = ShiiraCrashGuardian.buildGitHubIssueUrl(report)
        runCatching {
            val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(browserIntent, "Report Crash on GitHub"))
        }.onFailure {
            copiedNotice = "Crash log copied! Paste it into github.com/skonester/Shiira/issues"
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF1A1019),
                        Color(0xFF0E0D14),
                        Color(0xFF0B0A10)
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF5C1922)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = "Crash Guardian",
                            tint = Color(0xFFFFB4AB),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = if (isPreview) "CRASH GUARDIAN PREVIEW" else "SHIIRA CRASH GUARDIAN",
                            color = Color(0xFFFFB4AB),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                        Text(
                            text = if (isPreview) "Diagnostic Screen Preview" else "Runtime Crash Intercepted",
                            color = Color(0xFFF5EFF7),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (isPreview) {
                    IconButton(
                        onClick = onClosePreview,
                        modifier = Modifier.testTag("crash_preview_close")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close preview",
                            tint = Color(0xFFE6E1E9)
                        )
                    }
                }
            }

            // Copy confirmation banner
            copiedNotice?.let { notice ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF153B2B),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = Color(0xFF77F8B8),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = notice,
                            color = Color(0xFFD2FBE4),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Root Cause Hero Card (Exact file & line number)
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF1F1622),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color(0xFF5C2330), RoundedCornerShape(22.dp))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF690005)
                        ) {
                            Text(
                                text = if (report.isFatal) "FATAL" else report.tag,
                                color = Color(0xFFFFDAD6),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = shortException,
                            color = Color(0xFFFFB4AB),
                            fontSize = 16.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Highlighted exact file + line number box
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF130F17),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Code,
                                contentDescription = null,
                                tint = Color(0xFF8CD3FF),
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "EXACT SOURCE FILE & LINE",
                                    color = Color(0xFF9C95A6),
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = report.primaryLocation,
                                    color = Color(0xFF8CD3FF),
                                    fontSize = 14.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    if (report.message.isNotBlank()) {
                        Text(
                            text = report.message,
                            color = Color(0xFFF0EBF4),
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Thread: ${report.threadName}",
                            color = Color(0xFFA9A2B4),
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = ShiiraCrashGuardian.formatFullTimestamp(report.timestampMs),
                            color = Color(0xFFA9A2B4),
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            // Primary Recovery Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onRestartNormal,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF7AD0FF),
                        contentColor = Color(0xFF003549)
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("crash_action_restart")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isPreview) "Return to App" else "Restart App",
                        fontWeight = FontWeight.Bold
                    )
                }

                Button(
                    onClick = onRestartSafeMode,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF312A3D),
                        contentColor = Color(0xFFE7DEFF)
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("crash_action_safe_mode")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.HealthAndSafety,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Safe Mode",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // 1-Tap Anonymous Send to Shiira
            if (!isPreview) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (sentReportId != null) Color(0xFF153B2B) else Color(0xFF1E1B2B),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (sentReportId != null) Color(0xFF3E9C71) else Color(0xFF38324F),
                            RoundedCornerShape(16.dp)
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (sentReportId != null) {
                                "Anonymous report sent ($sentReportId)"
                            } else {
                                "Help fix this crash (1-tap, anonymous)"
                            },
                            color = if (sentReportId != null) Color(0xFF9FF6C9) else Color(0xFFF0EBF4),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Only sanitized app stack frames, exception type, and app/Android version are sent. No URLs, history, accounts, or analytics SDKs.",
                            color = Color(0xFFB7B0C2),
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp
                        )
                        sendError?.let { err ->
                            Text(
                                text = err,
                                color = Color(0xFFFFB4AB),
                                fontSize = 11.5.sp
                            )
                        }
                        if (sentReportId == null) {
                            Button(
                                onClick = { sendAnonymously() },
                                enabled = !sendingAnon,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF77E5B4),
                                    contentColor = Color(0xFF063823)
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("crash_action_send_anon")
                            ) {
                                if (sendingAnon) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = Color(0xFF063823)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Sending anonymously…", fontWeight = FontWeight.Bold)
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.Send,
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Send anonymously to Shiira", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // Copy & GitHub Issue Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { copyFullReport() },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("crash_action_copy")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        tint = Color(0xFFE6E1E9),
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Copy Crash Log",
                        color = Color(0xFFE6E1E9),
                        fontSize = 13.sp
                    )
                }

                OutlinedButton(
                    onClick = { openGitHubIssue() },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("crash_action_github")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.BugReport,
                        contentDescription = null,
                        tint = Color(0xFFFFB4AB),
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "GitHub Issue",
                        color = Color(0xFFFFB4AB),
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Outlined.OpenInNew,
                        contentDescription = null,
                        tint = Color(0xFFFFB4AB),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            // Stack Trace Terminal Viewer
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF14121C),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color(0xFF2B2738), RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Terminal,
                                contentDescription = null,
                                tint = Color(0xFF8CD3FF),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "STACK TRACE (${report.appVersion})",
                                color = Color(0xFFD6CEE2),
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (showOnlyAppFrames) Color(0xFF26465B) else Color(0xFF232030),
                            modifier = Modifier.clickable { showOnlyAppFrames = !showOnlyAppFrames }
                        ) {
                            Text(
                                text = if (showOnlyAppFrames) "App Frames Only" else "All Frames",
                                color = if (showOnlyAppFrames) Color(0xFF8CD3FF) else Color(0xFFB7B0C2),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    val stackLines = remember(report.stackTrace, showOnlyAppFrames) {
                        val lines = report.stackTrace.lines()
                        if (!showOnlyAppFrames) {
                            lines
                        } else {
                            lines.filterIndexed { idx, line ->
                                idx == 0 ||
                                    line.contains("com.skonester.shiira.browser") ||
                                    line.trimStart().startsWith("Caused by:")
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        stackLines.forEach { line ->
                            val isShiiraFrame = line.contains("com.skonester.shiira.browser")
                            val isCausedBy = line.trimStart().startsWith("Caused by:")
                            Text(
                                text = line,
                                color = when {
                                    isCausedBy -> Color(0xFFFFB4AB)
                                    isShiiraFrame -> Color(0xFF8CD3FF)
                                    else -> Color(0xFF9E97AA)
                                },
                                fontSize = 11.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = if (isShiiraFrame || isCausedBy) FontWeight.Bold else FontWeight.Normal,
                                modifier = if (isShiiraFrame) {
                                    Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color(0xFF1A2938))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                } else {
                                    Modifier.padding(horizontal = 2.dp)
                                }
                            )
                        }
                    }
                }
            }

            // Safe mode explanation footer
            Text(
                text = "Tip: 'Safe Mode' clears only temporary open-tab snapshots and temporary browser cache if a broken webpage caused the crash. Your Bookmarks, History, Downloads, and Saved Passwords remain 100% safe.",
                color = Color(0xFF938C9E),
                fontSize = 12.sp,
                lineHeight = 17.sp,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
    }
}
