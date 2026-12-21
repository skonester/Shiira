package com.skonester.shiira.browser.ui.screens.support

import android.content.Context
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.BuildConfig
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.CommunityReportApi
import com.skonester.shiira.browser.data.CommunityReportCategory
import com.skonester.shiira.browser.data.CommunityReportKind
import com.skonester.shiira.browser.data.ReportTrackingStore
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.feedback.stepScrollSound
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.ShiiraPillSwitch
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.ExpressivePastelHeroHeader
import com.skonester.shiira.browser.ui.components.ExpressivePastelIconBadge
import com.skonester.shiira.browser.ui.components.LocalExpressiveSurfacePastel
import com.skonester.shiira.browser.ui.components.drawAmbientSettingsCanvas
import com.skonester.shiira.browser.ui.screens.ExpressiveSettingsSectionTitle
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BugReportContributionScreen(
    settings: BrowserSettings,
    activeTabUrl: String,
    etpBlockedCount: Long,
    onBack: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    onOpenPublicReports: () -> Unit = {}
) {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val isDark = LocalIsDarkBrowserTheme.current
    val canvas = if (isDark) ShiiraTokens.DarkBackground else ShiiraTokens.LightBackground
    val onSurface = if (isDark) ShiiraTokens.DarkOnSurface else ShiiraTokens.LightOnSurface
    val onVariant = if (isDark) ShiiraTokens.DarkOnSurfaceVariant else ShiiraTokens.LightOnSurfaceVariant
    val activePastel = ShiiraPastelPalette.Rose

    val prefs = remember { context.getSharedPreferences("shiira_support_store", Context.MODE_PRIVATE) }
    val contributions = remember {
        mutableStateListOf<SavedBugContribution>().apply { addAll(loadBugContributions(prefs)) }
    }

    val initialUrl = remember(activeTabUrl) {
        if (activeTabUrl.startsWith("http://") || activeTabUrl.startsWith("https://")) activeTabUrl else ""
    }

    val availableCategories = remember { CommunityReportCategory.entries.toList() }
    val defaultCategorySlug = CommunityReportCategory.GECKOVIEW.slug

    var selectedCategorySlug by rememberSaveable { mutableStateOf(defaultCategorySlug) }
    val selectedCategory = remember(selectedCategorySlug, availableCategories) {
        availableCategories.firstOrNull { it.slug == selectedCategorySlug } ?: CommunityReportCategory.GECKOVIEW
    }
    var contributionType by rememberSaveable { mutableStateOf("Bug / Issue Report") }
    var severity by rememberSaveable { mutableStateOf("Medium") }
    var issueTitle by rememberSaveable { mutableStateOf("") }
    var affectedUrl by rememberSaveable { mutableStateOf(initialUrl) }
    var stepsToReproduce by rememberSaveable { mutableStateOf("") }
    var attachDiagnostics by rememberSaveable { mutableStateOf(true) }
    var isSubmitting by remember { mutableStateOf(false) }
    var submitError by remember { mutableStateOf<String?>(null) }
    var lastSubmitted by remember { mutableStateOf<SavedBugContribution?>(null) }

    val contributionTypes = remember {
        listOf("Bug / Issue Report", "Broken Website", "Tracker Shield / Filter Issue", "UI / Layout Glitch", "Open-Source Contribution")
    }
    val severities = remember { listOf("Low", "Medium", "High", "Critical") }
    val titleTooShortMsg = stringResource(R.string.home_report_err_title_short)
    val detailsTooShortMsg = stringResource(R.string.home_report_err_details_short)

    CompositionLocalProvider(LocalExpressiveSurfacePastel provides activePastel) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(canvas)
                .drawBehind {
                    drawAmbientSettingsCanvas(isDark = isDark, primaryPastel = activePastel, includeTopGradientWash = true)
                }
                .stepScrollSound()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .testTag("bug_report_screen"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item(key = "bug_report_header") {
                ExpressivePastelHeroHeader(
                    title = "Report bug",
                    subtitle = "Report bugs on the Shiira GitHub issue tracker.",
                    icon = Icons.Outlined.BugReport,
                    pastel = activePastel,
                    onBack = onBack,
                    inScrollableList = true
                )
                Spacer(Modifier.height(10.dp))
            }

            item(key = "bug_report_portal_banner") {
                ExpressiveGroupedCard(index = 0, totalCount = 1, pastel = ShiiraPastelPalette.Blue) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                ShiiraFeedback.click()
                                onOpenPublicReports()
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("bug_report_open_portal_banner"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ExpressivePastelIconBadge(
                            icon = Icons.Outlined.Forum,
                            pastel = ShiiraPastelPalette.Blue
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Public Bug & Feature Tracker",
                                color = onSurface,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Browse reports on github.com/skonester/Shiira/issues",
                                color = onVariant,
                                fontSize = 12.sp
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = stringResource(R.string.cd_open_public_reports),
                            tint = if (isDark) ShiiraPastelPalette.Blue.container else ShiiraPastelPalette.Blue.onContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            item(key = "bug_report_type_card") {
                ExpressiveSettingsSectionTitle("Category, type & impact")
                ExpressiveGroupedCard(index = 0, totalCount = 3, pastel = activePastel) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(text = "Area / Category (for public tracker)", color = onSurface, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            availableCategories.forEach { cat ->
                                val selected = cat == selectedCategory
                                val bg = if (selected) {
                                    if (isDark) activePastel.container else activePastel.onContainer
                                } else {
                                    if (isDark) ShiiraTokens.DarkContainerHighest else ShiiraTokens.LightContainerHigh
                                }
                                val fg = if (selected) {
                                    if (isDark) activePastel.onContainer else Color.White
                                } else {
                                    onSurface
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(ShiiraTokens.FullShape)
                                        .background(bg)
                                        .clickable(enabled = !isSubmitting) {
                                            ShiiraFeedback.selection()
                                            selectedCategorySlug = cat.slug
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                        .testTag("bug_report_cat_${cat.slug}")
                                ) {
                                    Text(
                                        text = stringResource(cat.labelRes),
                                        color = fg,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        Text(text = "Contribution type", color = onSurface, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            contributionTypes.forEach { type ->
                                val selected = type == contributionType
                                val bg = if (selected) {
                                    if (isDark) ShiiraPastelPalette.Blue.container else ShiiraPastelPalette.Blue.onContainer
                                } else {
                                    if (isDark) ShiiraTokens.DarkContainerHighest else ShiiraTokens.LightContainerHigh
                                }
                                val fg = if (selected) {
                                    if (isDark) ShiiraPastelPalette.Blue.onContainer else Color.White
                                } else {
                                    onSurface
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(ShiiraTokens.FullShape)
                                        .background(bg)
                                        .clickable(enabled = !isSubmitting) {
                                            ShiiraFeedback.selection()
                                            contributionType = type
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Text(text = type, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        Text(text = "Severity / Priority", color = onSurface, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            severities.forEach { level ->
                                val selected = level == severity
                                val bg = if (selected) {
                                    if (isDark) ShiiraPastelPalette.Purple.container else ShiiraPastelPalette.Purple.onContainer
                                } else {
                                    if (isDark) ShiiraTokens.DarkContainerHighest else ShiiraTokens.LightContainerHigh
                                }
                                val fg = if (selected) {
                                    if (isDark) ShiiraPastelPalette.Purple.onContainer else Color.White
                                } else {
                                    onSurface
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(ShiiraTokens.FullShape)
                                        .background(bg)
                                        .clickable(enabled = !isSubmitting) {
                                            ShiiraFeedback.selection()
                                            severity = level
                                        }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(text = level, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            item(key = "bug_report_fields_card") {
                ExpressiveGroupedCard(index = 1, totalCount = 3, pastel = activePastel) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = issueTitle,
                            onValueChange = {
                                if (it.length <= 120) issueTitle = it
                                submitError = null
                            },
                            enabled = !isSubmitting,
                            label = { Text("Issue summary / contribution title *") },
                            placeholder = { Text("e.g., Extension panel not opening on site") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("bug_report_title_input")
                        )
                        OutlinedTextField(
                            value = affectedUrl,
                            onValueChange = { if (it.length <= 300) affectedUrl = it },
                            enabled = !isSubmitting,
                            label = { Text("Affected website URL (optional)") },
                            placeholder = { Text("https://example.com") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("bug_report_url_input")
                        )
                        OutlinedTextField(
                            value = stepsToReproduce,
                            onValueChange = {
                                if (it.length <= 1600) stepsToReproduce = it
                                submitError = null
                            },
                            enabled = !isSubmitting,
                            label = { Text("Steps to reproduce & expected behavior *") },
                            placeholder = { Text("1. Open URL\n2. Tap button...\nExpected: Page loads cleanly without layout shift") },
                            minLines = 4,
                            maxLines = 8,
                            modifier = Modifier.fillMaxWidth().testTag("bug_report_steps_input")
                        )
                    }
                }
            }

            item(key = "bug_report_diagnostics_toggle") {
                ExpressiveGroupedCard(index = 2, totalCount = 3, pastel = activePastel) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isSubmitting) {
                                ShiiraFeedback.selection()
                                attachDiagnostics = !attachDiagnostics
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(text = "Attach anonymous diagnostic metadata", color = onSurface, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                            Text(
                                text = "Includes Android ${Build.VERSION.RELEASE}, ${Build.MODEL}, ${config.densityDpi} DPI & ETP ${settings.geckoEtpLevel.label} ($etpBlockedCount blocked). No personal data.",
                                color = onVariant,
                                fontSize = 12.sp
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        ShiiraPillSwitch(
                            checked = attachDiagnostics,
                            onCheckedChange = { if (!isSubmitting) attachDiagnostics = it }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            submitError?.let { errText ->
                item(key = "bug_report_error_banner") {
                    ExpressiveGroupedCard(index = 0, totalCount = 1, pastel = ShiiraPastelPalette.Rose) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = if (isDark) ShiiraPastelPalette.Rose.container else ShiiraPastelPalette.Rose.onContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = errText,
                                color = if (isDark) ShiiraPastelPalette.Rose.container else ShiiraPastelPalette.Rose.onContainer,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }

            item(key = "bug_report_submit_cta") {
                val primaryBg = if (isDark) ShiiraTokens.DarkPrimaryContainer else ShiiraTokens.LightPrimary
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(ShiiraTokens.FullShape)
                        .background(if (isSubmitting) primaryBg.copy(alpha = 0.7f) else primaryBg)
                        .clickable(enabled = !isSubmitting) {
                            ShiiraFeedback.click()
                            val cleanTitle = issueTitle.trim()
                            val cleanSteps = stepsToReproduce.trim()
                            val cleanUrl = affectedUrl.trim()
                            if (cleanTitle.length < 4) {
                                submitError = titleTooShortMsg
                                return@clickable
                            }
                            if (cleanSteps.length < 10) {
                                submitError = detailsTooShortMsg
                                return@clickable
                            }
                            submitError = null
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            isSubmitting = true

                            val composedDescription = buildString {
                                append("[Type: $contributionType | Severity: $severity]")
                                if (cleanUrl.isNotEmpty()) {
                                    append("\nURL: $cleanUrl")
                                }
                                if (attachDiagnostics) {
                                    append("\nDevice: ${Build.MODEL} • ${config.densityDpi} DPI • ETP=${settings.geckoEtpLevel.name}")
                                }
                                append("\n\n")
                                append(cleanSteps)
                            }

                            scope.launch {
                                val followToken = ReportTrackingStore.generateFollowToken()
                                val result = CommunityReportApi.submitAnonymousReport(
                                    kind = CommunityReportKind.BUG,
                                    category = selectedCategory,
                                    title = cleanTitle,
                                    description = composedDescription,
                                    followToken = followToken
                                )
                                isSubmitting = false
                                result.onSuccess { reportId ->
                                    ReportTrackingStore.saveTrackedReport(
                                        context = context,
                                        reportId = reportId,
                                        followToken = followToken,
                                        title = cleanTitle
                                    )
                                    val entry = saveBugContribution(
                                        prefs = prefs,
                                        contributionType = contributionType,
                                        severity = severity,
                                        title = cleanTitle,
                                        affectedUrl = cleanUrl,
                                        steps = cleanSteps,
                                        attachDiagnostics = attachDiagnostics,
                                        settings = settings,
                                        densityDpi = config.densityDpi,
                                        etpBlockedCount = etpBlockedCount,
                                        serverId = reportId
                                    )
                                    contributions.add(0, entry)
                                    lastSubmitted = entry
                                    issueTitle = ""
                                    stepsToReproduce = ""
                                    onShowSnackbar("Bug report $reportId submitted! Track replies under My Reports.")
                                }.onFailure { err ->
                                    val msg = err.message ?: "Could not submit report. Please try again."
                                    submitError = msg
                                    onShowSnackbar(msg)
                                }
                            }
                        }
                        .testTag("bug_report_submit_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.home_report_submitting),
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Send,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Submit Report Anonymously",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.home_report_privacy_note),
                    color = onVariant,
                    fontSize = 11.5.sp,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
                Spacer(Modifier.height(14.dp))
            }

            lastSubmitted?.let { submitted ->
                item(key = "bug_report_submitted_card") {
                    SupportSubmittedPayloadCard(
                        icon = Icons.Outlined.Verified,
                        headerTitle = "Submitted Report ${submitted.id}",
                        shareSubject = "Shiira Bug Report ${submitted.id}: ${submitted.title}",
                        jsonPayload = submitted.jsonPayload,
                        isDark = isDark,
                        context = context,
                        onShowSnackbar = onShowSnackbar,
                        onOpenPublicReports = onOpenPublicReports
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }

            if (contributions.isNotEmpty()) {
                item(key = "bug_report_history_title") {
                    ExpressiveSettingsSectionTitle("Your submitted reports (${contributions.size})")
                }
                items(count = contributions.size, key = { idx -> "${contributions[idx].id}_$idx" }) { idx ->
                    val item = contributions[idx]
                    ExpressiveGroupedCard(index = idx, totalCount = contributions.size, pastel = activePastel) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${item.title} • [${item.severity}]",
                                    color = onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(text = "${item.id} • ${item.timestamp}", color = onVariant, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            }
                            if (item.affectedUrl.isNotBlank()) {
                                Text(
                                    text = item.affectedUrl,
                                    color = if (isDark) activePastel.container else activePastel.onContainer,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Text(text = item.steps, color = onVariant, fontSize = 12.5.sp)
                        }
                    }
                }
            }
        }
    }
}
