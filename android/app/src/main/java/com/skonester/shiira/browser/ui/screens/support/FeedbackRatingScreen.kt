package com.skonester.shiira.browser.ui.screens.support

import android.content.Context
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.skonester.shiira.browser.ui.components.buildPolarFlowerPath
import com.skonester.shiira.browser.ui.components.buildScallop12Path
import com.skonester.shiira.browser.ui.components.buildWaveRibbonPath
import com.skonester.shiira.browser.ui.components.drawAmbientSettingsCanvas
import com.skonester.shiira.browser.ui.screens.ExpressiveSettingsSectionTitle
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeedbackRatingScreen(
    settings: BrowserSettings,
    onBack: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    onOpenPublicReports: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val isDark = LocalIsDarkBrowserTheme.current
    val canvas = if (isDark) ShiiraTokens.DarkBackground else ShiiraTokens.LightBackground
    val container = if (isDark) ShiiraTokens.DarkContainer else ShiiraTokens.LightContainer
    val onSurface = if (isDark) ShiiraTokens.DarkOnSurface else ShiiraTokens.LightOnSurface
    val onVariant = if (isDark) ShiiraTokens.DarkOnSurfaceVariant else ShiiraTokens.LightOnSurfaceVariant
    val activePastel = ShiiraPastelPalette.Peach

    val prefs = remember { context.getSharedPreferences("shiira_support_store", Context.MODE_PRIVATE) }
    val savedEntries = remember {
        mutableStateListOf<SavedFeedbackEntry>().apply { addAll(loadSavedFeedbackEntries(prefs)) }
    }

    val availableCategories = remember { CommunityReportCategory.entries.toList() }

    var selectedStars by rememberSaveable { mutableIntStateOf(5) }
    var selectedCategorySlug by rememberSaveable { mutableStateOf(CommunityReportCategory.UI_HOME.slug) }
    val selectedCategory = remember(selectedCategorySlug, availableCategories) {
        availableCategories.firstOrNull { it.slug == selectedCategorySlug } ?: CommunityReportCategory.UI_HOME
    }
    var featureTitle by rememberSaveable { mutableStateOf("") }
    var feedbackMessage by rememberSaveable { mutableStateOf("") }
    var includeDeviceMeta by rememberSaveable { mutableStateOf(true) }
    var isSubmitting by remember { mutableStateOf(false) }
    var submitError by remember { mutableStateOf<String?>(null) }
    var lastSubmittedEntry by remember { mutableStateOf<SavedFeedbackEntry?>(null) }

    val selectedCategoryLabel = stringResource(selectedCategory.labelRes)
    val titleTooShortMsg = stringResource(R.string.home_report_err_title_short)
    val detailsTooShortMsg = stringResource(R.string.home_report_err_details_short)

    val ratingHeadline = when (selectedStars) {
        5 -> "5 ★ — Loved it! Fast, Private & Expressive"
        4 -> "4 ★ — Great browser experience"
        3 -> "3 ★ — Good, with room for polish"
        2 -> "2 ★ — Needs improvement"
        else -> "1 ★ — Encountered major issues"
    }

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
                .testTag("feedback_rating_screen"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item(key = "feedback_header") {
                ExpressivePastelHeroHeader(
                    title = "Send feedback",
                    subtitle = "Request features on the Shiira GitHub issue tracker.",
                    icon = Icons.Outlined.RateReview,
                    pastel = activePastel,
                    onBack = onBack,
                    inScrollableList = true
                )
                Spacer(Modifier.height(10.dp))
            }

            item(key = "feedback_portal_banner") {
                ExpressiveGroupedCard(index = 0, totalCount = 1, pastel = ShiiraPastelPalette.Blue) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                ShiiraFeedback.click()
                                onOpenPublicReports()
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("feedback_open_portal_banner"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ExpressivePastelIconBadge(
                            icon = Icons.Outlined.Forum,
                            pastel = ShiiraPastelPalette.Blue
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Public Feature & Feedback Board",
                                color = onSurface,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "See requests on github.com/skonester/Shiira/issues",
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
                Spacer(Modifier.height(10.dp))
            }

            item(key = "feedback_star_card") {
                val border = if (isDark) activePastel.container.copy(alpha = 0.25f) else activePastel.onContainer.copy(alpha = 0.14f)
                Surface(
                    shape = ShiiraTokens.CardShape,
                    color = container,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ShiiraTokens.CardShape)
                        .border(1.dp, border, ShiiraTokens.CardShape)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .drawBehind {
                                drawPath(
                                    path = buildWaveRibbonPath(size.width, size.height, startXRatio = 0.28f, crestRatio = 0.35f),
                                    color = if (isDark) activePastel.container.copy(alpha = 0.10f) else activePastel.container.copy(alpha = 0.45f)
                                )
                                drawPath(
                                    path = buildPolarFlowerPath(
                                        cx = size.width - 24.dp.toPx(),
                                        cy = 24.dp.toPx(),
                                        baseRadius = 42.dp.toPx(),
                                        amplitude = 7.dp.toPx(),
                                        petals = 12,
                                        phaseRad = 0.25f
                                    ),
                                    color = if (isDark) activePastel.container.copy(alpha = 0.12f) else activePastel.container.copy(alpha = 0.65f)
                                )
                            }
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "How would you rate Shiira?",
                            color = onSurface,
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            for (star in 1..5) {
                                val isFilled = star <= selectedStars
                                val starFill = if (isFilled) {
                                    if (isDark) activePastel.container else Color(0xFFFFB300)
                                } else {
                                    if (isDark) ShiiraTokens.DarkContainerHighest else ShiiraTokens.LightContainerHigh
                                }
                                val starIconTint = if (isFilled) {
                                    if (isDark) activePastel.onContainer else Color.White
                                } else {
                                    onVariant
                                }
                                Box(
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clickable(enabled = !isSubmitting) {
                                            ShiiraFeedback.selection()
                                            selectedStars = star
                                        }
                                        .testTag("feedback_star_$star"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val flower = buildScallop12Path(size)
                                        drawPath(path = flower, color = starFill)
                                        drawPath(path = flower, color = border, style = Stroke(width = 1.2.dp.toPx()))
                                    }
                                    Icon(
                                        imageVector = if (isFilled) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                        contentDescription = "$star stars",
                                        tint = starIconTint,
                                        modifier = Modifier.size(25.dp)
                                    )
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(ShiiraTokens.FullShape)
                                .background(if (isDark) ShiiraTokens.DarkContainerHighest else activePastel.container.copy(alpha = 0.85f))
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = ratingHeadline,
                                color = if (isDark) activePastel.container else activePastel.onContainer,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            item(key = "feedback_form_section") {
                ExpressiveSettingsSectionTitle("Your feature idea or feedback")
                ExpressiveGroupedCard(index = 0, totalCount = 2, pastel = activePastel) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(text = "Category (for public board)", color = onSurface, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            availableCategories.forEach { cat ->
                                val selected = cat == selectedCategory
                                val chipBg = if (selected) {
                                    if (isDark) activePastel.container else activePastel.onContainer
                                } else {
                                    if (isDark) ShiiraTokens.DarkContainerHighest else ShiiraTokens.LightContainerHigh
                                }
                                val chipFg = if (selected) {
                                    if (isDark) activePastel.onContainer else Color.White
                                } else {
                                    onSurface
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(ShiiraTokens.FullShape)
                                        .background(chipBg)
                                        .clickable(enabled = !isSubmitting) {
                                            ShiiraFeedback.selection()
                                            selectedCategorySlug = cat.slug
                                        }
                                        .padding(horizontal = 13.dp, vertical = 7.dp)
                                        .testTag("feedback_cat_${cat.slug}")
                                ) {
                                    Text(
                                        text = stringResource(cat.labelRes),
                                        color = chipFg,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = featureTitle,
                            onValueChange = {
                                if (it.length <= 120) featureTitle = it
                                submitError = null
                            },
                            enabled = !isSubmitting,
                            label = { Text("Feature / feedback headline (optional)") },
                            placeholder = { Text("e.g., Custom background image on Home") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("feedback_title_input")
                        )

                        OutlinedTextField(
                            value = feedbackMessage,
                            onValueChange = {
                                if (it.length <= 1600) feedbackMessage = it
                                submitError = null
                            },
                            enabled = !isSubmitting,
                            label = { Text("Describe your idea or feedback *") },
                            placeholder = { Text("Tell us what you love, what feels fast, or what feature we should build next...") },
                            minLines = 4,
                            maxLines = 7,
                            modifier = Modifier.fillMaxWidth().testTag("feedback_message_input")
                        )
                    }
                }
            }

            item(key = "feedback_meta_toggle") {
                ExpressiveGroupedCard(index = 1, totalCount = 2, pastel = activePastel) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isSubmitting) {
                                ShiiraFeedback.selection()
                                includeDeviceMeta = !includeDeviceMeta
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(text = "Include form-factor in description", color = onSurface, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                            Text(
                                text = "Attaches v${BuildConfig.VERSION_NAME}, ${settings.deviceFormFactor.displayName} mode & Android ${Build.VERSION.RELEASE}. Always anonymous.",
                                color = onVariant,
                                fontSize = 12.sp
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        ShiiraPillSwitch(
                            checked = includeDeviceMeta,
                            onCheckedChange = { if (!isSubmitting) includeDeviceMeta = it }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            submitError?.let { errText ->
                item(key = "feedback_error_banner") {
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

            item(key = "feedback_submit_cta") {
                val primaryBg = if (isDark) ShiiraTokens.DarkPrimaryContainer else ShiiraTokens.LightPrimary
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(ShiiraTokens.FullShape)
                        .background(if (isSubmitting) primaryBg.copy(alpha = 0.7f) else primaryBg)
                        .clickable(enabled = !isSubmitting) {
                            ShiiraFeedback.click()
                            val typedTitle = featureTitle.trim()
                            val cleanMsg = feedbackMessage.trim()
                            if (typedTitle.isNotEmpty() && typedTitle.length < 4) {
                                submitError = titleTooShortMsg
                                return@clickable
                            }
                            if (cleanMsg.length < 10) {
                                submitError = detailsTooShortMsg
                                return@clickable
                            }
                            val finalTitle = typedTitle.ifBlank {
                                "$selectedStars★ feedback — $selectedCategoryLabel"
                            }
                            val composedDescription = buildString {
                                append("Rating: $selectedStars/5 ★")
                                if (includeDeviceMeta) {
                                    append(" • ${settings.deviceFormFactor.displayName} mode")
                                }
                                append("\n\n")
                                append(cleanMsg)
                            }
                            submitError = null
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            isSubmitting = true

                            scope.launch {
                                val followToken = ReportTrackingStore.generateFollowToken()
                                val result = CommunityReportApi.submitAnonymousReport(
                                    kind = CommunityReportKind.FEATURE,
                                    category = selectedCategory,
                                    title = finalTitle,
                                    description = composedDescription,
                                    followToken = followToken
                                )
                                isSubmitting = false
                                result.onSuccess { reportId ->
                                    ReportTrackingStore.saveTrackedReport(
                                        context = context,
                                        reportId = reportId,
                                        followToken = followToken,
                                        title = finalTitle
                                    )
                                    val entry = saveFeedbackSubmission(
                                        prefs = prefs,
                                        stars = selectedStars,
                                        category = selectedCategoryLabel,
                                        message = cleanMsg,
                                        contact = "",
                                        includeMeta = includeDeviceMeta,
                                        settings = settings,
                                        serverId = reportId
                                    )
                                    savedEntries.add(0, entry)
                                    lastSubmittedEntry = entry
                                    featureTitle = ""
                                    feedbackMessage = ""
                                    onShowSnackbar("Submitted ($reportId)! Track replies under My Reports.")
                                }.onFailure { err ->
                                    val msg = err.message ?: "Could not submit feedback. Please try again."
                                    submitError = msg
                                    onShowSnackbar(msg)
                                }
                            }
                        }
                        .testTag("feedback_submit_button"),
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
                                text = "Submit $selectedStars★ Anonymously",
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

            lastSubmittedEntry?.let { submitted ->
                item(key = "feedback_submitted_preview") {
                    SupportSubmittedPayloadCard(
                        icon = Icons.Outlined.CheckCircle,
                        headerTitle = "Submitted (${submitted.id})",
                        shareSubject = "Shiira Feedback ${submitted.id}",
                        jsonPayload = submitted.jsonPayload,
                        isDark = isDark,
                        context = context,
                        onShowSnackbar = onShowSnackbar,
                        onOpenPublicReports = onOpenPublicReports
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }

            if (savedEntries.isNotEmpty()) {
                item(key = "feedback_history_title") {
                    ExpressiveSettingsSectionTitle("Your submitted feedback (${savedEntries.size})")
                }
                items(count = savedEntries.size, key = { idx -> "${savedEntries[idx].id}_$idx" }) { idx ->
                    val item = savedEntries[idx]
                    ExpressiveGroupedCard(index = idx, totalCount = savedEntries.size, pastel = activePastel) {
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
                                    text = "${"★".repeat(item.stars)} • ${item.category}",
                                    color = onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(text = "${item.id} • ${item.timestamp}", color = onVariant, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            }
                            Text(text = item.message, color = onVariant, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}
