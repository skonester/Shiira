package com.skonester.shiira.browser.ui.screens.support

import androidx.compose.material3.MaterialTheme
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import com.skonester.shiira.browser.browser.GeckoEngineController
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.BuildConfig
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.SettingsSubScreen
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.feedback.stepScrollSound
import com.skonester.shiira.browser.ui.components.ShiiraPastelPair
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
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

private data class FaqGuideTopic(
    val id: String,
    val title: String,
    val summary: String,
    val details: String,
    val pastel: ShiiraPastelPair,
    val relatedScreen: SettingsSubScreen? = null,
    val relatedLabel: String? = null
)

@Composable
fun HelpSupportScreen(
    settings: BrowserSettings,
    etpBlockedCount: Long,
    onBack: () -> Unit,
    onNavigateSubScreen: (SettingsSubScreen) -> Unit,
    onShowSnackbar: (String) -> Unit,
    onOpenPublicReports: () -> Unit = {}
) {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val isDark = LocalIsDarkBrowserTheme.current
    val canvas = if (isDark) ShiiraTokens.DarkBackground else ShiiraTokens.LightBackground
    val container = if (isDark) ShiiraTokens.DarkContainer else ShiiraTokens.LightContainer
    val onSurface = if (isDark) ShiiraTokens.DarkOnSurface else ShiiraTokens.LightOnSurface
    val onVariant = if (isDark) ShiiraTokens.DarkOnSurfaceVariant else ShiiraTokens.LightOnSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    val activePastel = ShiiraPastelPalette.Cyan

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var expandedFaqId by rememberSaveable { mutableStateOf<String?>("faq_adblock") }

    val engineVersion = remember {
        "Mozilla GeckoView (${GeckoEngineController.GECKO_RELEASE_VERSION})"
    }

    val faqs = remember {
        listOf(
            FaqGuideTopic(
                id = "faq_adblock",
                title = "Tracker Shield & Ad-Block Extensions",
                summary = "How Gecko Enhanced Tracking Protection & uBlock Origin work together",
                details = "Shiira uses Mozilla GeckoView's Enhanced Tracking Protection (ETP) to block cross-site trackers, cryptominers, and fingerprinters without breaking pages. For full ad blocking, install uBlock Origin directly from Extensions.",
                pastel = ShiiraPastelPalette.Rose,
                relatedScreen = SettingsSubScreen.BLOCKING_PERMISSIONS,
                relatedLabel = "Open Tracker Shield & Permissions"
            ),
            FaqGuideTopic(
                id = "faq_sync",
                title = "Sending pages between devices",
                summary = "How Shiira pairs your phone and computer, and what it sends",
                details = "Turn on Device sharing in Settings > Devices, then pair with Shiira on another device using a one-time pairing link. You can then send the current page to a paired device; it asks before opening anything. Pages are end-to-end encrypted with PeerPayload Connect and pass through a mailbox server that cannot read them. History, passwords and private tabs are never shared.",
                pastel = ShiiraPastelPalette.Blue,
                relatedScreen = SettingsSubScreen.SHIIRA_ACCOUNT,
                relatedLabel = "Open Devices"
            ),
            FaqGuideTopic(
                id = "faq_dpi",
                title = "Device Form Factor & Custom DPI",
                summary = "Switch between Phone, Tablet, Desktop & Android TV or tune app DPI",
                details = "Under Device & Display, you can force Desktop Chrome-style top tabs, Tablet layouts, or Android TV margins. You can also override device DPI independently with built-in safety clamping (160–640 DPI).",
                pastel = ShiiraPastelPalette.Cyan,
                relatedScreen = SettingsSubScreen.DEVICE_DISPLAY,
                relatedLabel = "Open Device & Display"
            ),
            FaqGuideTopic(
                id = "faq_sound",
                title = "Tactile Sound & Haptic Vibration",
                summary = "Control UI sound volume (10% default), haptics, and per-event triggers",
                details = "Shiira includes a real-time procedural audio & haptic engine for clicks, scrolling, tab switches, and page loads. Customize master volume (default 10%), vibration intensity, or mute individual events anytime.",
                pastel = ShiiraPastelPalette.Purple,
                relatedScreen = SettingsSubScreen.SOUND_VIBRATION,
                relatedLabel = "Open Sound & Vibration"
            ),
            FaqGuideTopic(
                id = "faq_captcha",
                title = "Cloudflare & Google Bot Verification",
                summary = "Why sites verify cleanly without captcha loops",
                details = "Shiira uses Mozilla GeckoView with normalized User-Agent and aligned cookie & tracking settings so Cloudflare Turnstile and Google reCAPTCHA verify cleanly without loops.",
                pastel = ShiiraPastelPalette.Mint,
                relatedScreen = SettingsSubScreen.PRIVACY_SECURITY,
                relatedLabel = "Open Privacy & Security"
            )
        )
    }

    val filteredFaqs = remember(searchQuery, faqs) {
        if (searchQuery.isBlank()) {
            faqs
        } else {
            faqs.filter {
                it.title.contains(searchQuery, ignoreCase = true) ||
                    it.summary.contains(searchQuery, ignoreCase = true) ||
                    it.details.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    CompositionLocalProvider(LocalExpressiveSurfacePastel provides activePastel) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(canvas)
                .drawBehind {
                    drawAmbientSettingsCanvas(
                        isDark = isDark,
                        primaryPastel = activePastel,
                        includeTopGradientWash = true
                    )
                }
                .stepScrollSound()
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("help_support_screen"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item(key = "help_header") {
                ExpressivePastelHeroHeader(
                    title = "Help & support",
                    subtitle = "Troubleshooting guides, 5-star app feedback, and bug & FOSS contribution reporting.",
                    icon = Icons.Outlined.HelpOutline,
                    pastel = activePastel,
                    onBack = onBack,
                    inScrollableList = true
                )
                Spacer(Modifier.height(10.dp))
            }

            // Two Hero Action Cards: Rate & Feedback (1-5 Stars) + Report Bug / Contribute
            item(key = "help_primary_actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SupportHeroActionCard(
                        icon = Icons.Outlined.Star,
                        badge = "1–5 ★ RATING",
                        title = "Send Feedback",
                        subtitle = "Rate Shiira & share feature ideas",
                        pastel = ShiiraPastelPalette.Peach,
                        isDark = isDark,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("help_open_feedback_card"),
                        onClick = { onNavigateSubScreen(SettingsSubScreen.FEEDBACK) }
                    )
                    SupportHeroActionCard(
                        icon = Icons.Outlined.BugReport,
                        badge = "CONTRIBUTE",
                        title = "Report a Bug",
                        subtitle = "Broken site, tracker issue or bug",
                        pastel = ShiiraPastelPalette.Rose,
                        isDark = isDark,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("help_open_bug_report_card"),
                        onClick = { onNavigateSubScreen(SettingsSubScreen.BUG_REPORT) }
                    )
                }
                Spacer(Modifier.height(10.dp))
                ExpressiveGroupedCard(index = 0, totalCount = 1, pastel = ShiiraPastelPalette.Blue) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                ShiiraFeedback.click()
                                onOpenPublicReports()
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("help_open_public_reports_card"),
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
                                text = "View all reports on github.com/skonester/Shiira/issues",
                                color = onVariant,
                                fontSize = 12.sp
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = "Open public reports",
                            tint = if (isDark) ShiiraPastelPalette.Blue.container else ShiiraPastelPalette.Blue.onContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                ExpressiveGroupedCard(index = 0, totalCount = 1, pastel = ShiiraPastelPalette.Mint) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                ShiiraFeedback.click()
                                onNavigateSubScreen(SettingsSubScreen.MY_REPORTS)
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("help_open_my_reports_card"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ExpressivePastelIconBadge(
                            icon = Icons.Outlined.Notifications,
                            pastel = ShiiraPastelPalette.Mint
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "My Reports & Updates",
                                color = onSurface,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Read Shiira Team replies & see when fixes ship",
                                color = onVariant,
                                fontSize = 12.sp
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = "Open my reports",
                            tint = if (isDark) ShiiraPastelPalette.Mint.container else ShiiraPastelPalette.Mint.onContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            // Search bar for Help topics
            item(key = "help_search_bar") {
                val border = if (isDark) activePastel.container.copy(alpha = 0.22f) else activePastel.onContainer.copy(alpha = 0.14f)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(ShiiraTokens.FullShape)
                        .background(container, ShiiraTokens.FullShape)
                        .border(1.dp, border, ShiiraTokens.FullShape)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(color = onSurface, fontSize = 14.5.sp),
                        cursorBrush = SolidColor(accent),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Search help topics, DPI, sync, extensions...",
                                    color = onVariant,
                                    fontSize = 14.sp
                                )
                            }
                            inner()
                        }
                    )
                }
                Spacer(Modifier.height(8.dp))
            }

            // Expandable Troubleshooting & FAQ Section
            item(key = "help_faq_section_title") {
                ExpressiveSettingsSectionTitle("Troubleshooting & quick guides")
            }

            items(
                count = filteredFaqs.size,
                key = { idx -> filteredFaqs[idx].id }
            ) { idx ->
                val topic = filteredFaqs[idx]
                val isExpanded = expandedFaqId == topic.id
                ExpressiveGroupedCard(
                    index = idx,
                    totalCount = filteredFaqs.size,
                    pastel = activePastel,
                    artSeed = idx + 3
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                ShiiraFeedback.selection()
                                expandedFaqId = if (isExpanded) null else topic.id
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ExpressivePastelIconBadge(
                                icon = Icons.Outlined.HelpOutline,
                                pastel = topic.pastel
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = topic.title,
                                    color = onSurface,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = topic.summary,
                                    color = onVariant,
                                    fontSize = 12.5.sp
                                )
                            }
                            Icon(
                                imageVector = if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = null,
                                tint = onVariant
                            )
                        }
                        AnimatedVisibility(visible = isExpanded) {
                            Column(modifier = Modifier.padding(top = 12.dp)) {
                                Text(
                                    text = topic.details,
                                    color = onSurface.copy(alpha = 0.90f),
                                    fontSize = 13.5.sp,
                                    lineHeight = 19.sp
                                )
                                if (topic.relatedScreen != null && topic.relatedLabel != null) {
                                    Spacer(Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier
                                            .clip(ShiiraTokens.FullShape)
                                            .background(topic.pastel.container.copy(alpha = if (isDark) 0.22f else 0.75f))
                                            .clickable {
                                                ShiiraFeedback.click()
                                                onNavigateSubScreen(topic.relatedScreen)
                                            }
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = topic.relatedLabel,
                                            color = if (isDark) topic.pastel.container else topic.pastel.onContainer,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.Outlined.ChevronRight,
                                            contentDescription = null,
                                            tint = if (isDark) topic.pastel.container else topic.pastel.onContainer,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Quick Settings Shortcuts
            item(key = "help_quick_links_title") {
                Spacer(Modifier.height(8.dp))
                ExpressiveSettingsSectionTitle("Quick diagnostic tools")
            }

            item(key = "help_quick_links_group") {
                val quickLinks = listOf(
                    Triple("Run Safety Check", "Verify HTTPS, Safe Browsing & tracker shields", SettingsSubScreen.SAFETY_CHECK to Icons.Outlined.CheckCircle),
                    Triple("Device & Display DPI", "Form factor (${settings.deviceFormFactor.displayName}) & DPI (${config.densityDpi})", SettingsSubScreen.DEVICE_DISPLAY to Icons.Outlined.Devices),
                    Triple("Sound & Vibration", "${if (settings.soundEnabled) "Volume ${(settings.soundVolume * 100).toInt()}%" else "Sounds off"} • Haptics ${(settings.hapticIntensity * 100).toInt()}%", SettingsSubScreen.SOUND_VIBRATION to Icons.Outlined.VolumeUp),
                    Triple("About Shiira", "Version ${BuildConfig.VERSION_NAME}, updates & build info", SettingsSubScreen.ABOUT to Icons.Outlined.Info)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    quickLinks.forEachIndexed { index, (title, sub, pair) ->
                        val (target, icon) = pair
                        ExpressiveGroupedCard(
                            index = index,
                            totalCount = quickLinks.size,
                            pastel = ShiiraPastelPalette.Purple
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        ShiiraFeedback.click()
                                        onNavigateSubScreen(target)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ExpressivePastelIconBadge(
                                    icon = icon,
                                    pastel = ShiiraPastelPalette.Purple
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(text = title, color = onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                    Text(text = sub, color = onVariant, fontSize = 12.5.sp)
                                }
                                Icon(imageVector = Icons.Outlined.ChevronRight, contentDescription = null, tint = onVariant)
                            }
                        }
                    }
                }
            }

            item(key = "help_diagnostics_card") {
                Spacer(Modifier.height(12.dp))
                val diagReport = remember(settings, etpBlockedCount, config.densityDpi, engineVersion) {
                    buildString {
                        appendLine("Shiira v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})")
                        appendLine("Engine: $engineVersion")
                        appendLine("Form Factor: ${settings.deviceFormFactor.displayName} • DPI: ${config.densityDpi}")
                        appendLine("Shields: ETP=${settings.geckoEtpLevel.name} ($etpBlockedCount blocked), HTTPS-First=${settings.httpsFirstEnabled}")
                    }
                }
                ExpressiveGroupedCard(index = 0, totalCount = 1, pastel = ShiiraPastelPalette.Mint) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(imageVector = Icons.Outlined.Shield, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(text = "System Diagnostic Snapshot", color = onSurface, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Row(
                                modifier = Modifier
                                    .clip(ShiiraTokens.FullShape)
                                    .background(ShiiraPastelPalette.Mint.container.copy(alpha = if (isDark) 0.25f else 0.85f))
                                    .clickable {
                                        ShiiraFeedback.click()
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("Shiira Diagnostics", diagReport))
                                        onShowSnackbar("Diagnostic snapshot copied to clipboard")
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val mintFg = if (isDark) ShiiraPastelPalette.Mint.container else ShiiraPastelPalette.Mint.onContainer
                                Icon(imageVector = Icons.Outlined.ContentCopy, contentDescription = null, tint = mintFg, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(text = "Copy Info", color = mintFg, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Text(text = diagReport.trim(), color = onVariant, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, lineHeight = 16.sp)
                    }
                }
            }
        }
    }
}
