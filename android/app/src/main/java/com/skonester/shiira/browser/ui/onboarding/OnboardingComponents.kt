package com.skonester.shiira.browser.ui.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.components.buildScallop12Path

internal enum class OnboardingStep {
    WELCOME,
    CUSTOMIZE,
    PRIVACY,
    DEFAULT_BROWSER,
    ACCOUNT
}

internal data class OnboardingVisualSpec(
    val scallopFill: Color,
    val accentTint: Color,
    val icon: ImageVector?
)

@Composable
internal fun onboardingVisualSpec(
    step: OnboardingStep,
    isDark: Boolean
): OnboardingVisualSpec {
    return when (step) {
        OnboardingStep.WELCOME -> OnboardingVisualSpec(
            scallopFill = if (isDark) Color(0xFF1D243B) else MaterialTheme.colorScheme.primaryContainer,
            accentTint = if (isDark) Color(0xFF9FB4FF) else MaterialTheme.colorScheme.primary,
            icon = null
        )
        OnboardingStep.CUSTOMIZE -> OnboardingVisualSpec(
            scallopFill = if (isDark) Color(0xFF291F3D) else Color(0xFFEDE2FF),
            accentTint = if (isDark) Color(0xFFC9A8FF) else Color(0xFF6B3FA0),
            icon = Icons.Outlined.Palette
        )
        OnboardingStep.PRIVACY -> OnboardingVisualSpec(
            scallopFill = if (isDark) Color(0xFF102E23) else Color(0xFFD5F4E5),
            accentTint = if (isDark) Color(0xFF26D08A) else Color(0xFF0E7D4E),
            icon = Icons.Outlined.Shield
        )
        OnboardingStep.DEFAULT_BROWSER -> OnboardingVisualSpec(
            scallopFill = if (isDark) Color(0xFF132C3A) else Color(0xFFD7EFFA),
            accentTint = if (isDark) Color(0xFF5CD1F5) else Color(0xFF006D8C),
            icon = Icons.Outlined.OpenInBrowser
        )
        OnboardingStep.ACCOUNT -> OnboardingVisualSpec(
            scallopFill = if (isDark) Color(0xFF102E23) else Color(0xFFD5F4E5),
            accentTint = if (isDark) Color(0xFF26D08A) else Color(0xFF0E7D4E),
            icon = Icons.Outlined.CheckCircle
        )
    }
}

@Composable
internal fun OnboardingTopBar(
    currentIndex: Int,
    totalSteps: Int,
    showBack: Boolean,
    showSkip: Boolean,
    onBack: () -> Unit,
    onSkip: () -> Unit
) {
    val indicatorCd = stringResource(R.string.onboarding_step_indicator_cd, currentIndex + 1, totalSteps)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showBack) {
            IconButton(
                onClick = {
                    ShiiraFeedback.click()
                    onBack()
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("onboarding_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Spacer(modifier = Modifier.size(48.dp))
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .semantics { contentDescription = indicatorCd }
                .testTag("onboarding_page_indicator"),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(totalSteps) { index ->
                val isCurrent = index == currentIndex
                val dotWidth by animateDpAsState(
                    targetValue = if (isCurrent) 22.dp else 6.dp,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "onboarding_dot_width"
                )
                val dotColor by animateColorAsState(
                    targetValue = when {
                        isCurrent -> MaterialTheme.colorScheme.primary
                        index < currentIndex -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.24f)
                    },
                    animationSpec = tween(180),
                    label = "onboarding_dot_color"
                )
                Box(
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .width(dotWidth)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
        }

        if (showSkip) {
            TextButton(
                onClick = {
                    ShiiraFeedback.click()
                    onSkip()
                },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("onboarding_top_skip_button")
            ) {
                Text(
                    text = stringResource(R.string.onboarding_skip),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        } else {
            Spacer(modifier = Modifier.width(64.dp))
        }
    }
}

@Composable
internal fun OnboardingScallopEmblem(
    spec: OnboardingVisualSpec,
    showBrandLogo: Boolean
) {
    Box(
        modifier = Modifier.size(92.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawPath(
                path = buildScallop12Path(size),
                color = spec.scallopFill
            )
        }
        if (showBrandLogo || spec.icon == null) {
            Surface(
                shape = CircleShape,
                color = Color.White,
                shadowElevation = 2.dp,
                modifier = Modifier.size(52.dp)
            ) {
                Image(
                    painter = painterResource(id = R.mipmap.ic_launcher_foreground),
                    contentDescription = stringResource(R.string.onboarding_welcome_brand),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .scale(1.48f)
                )
            }
        } else {
            Icon(
                imageVector = spec.icon,
                contentDescription = null,
                tint = spec.accentTint,
                modifier = Modifier.size(36.dp)
            )
        }
    }
}

@Composable
internal fun OnboardingStatusPill(text: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Text(
            text = text,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp)
        )
    }
}

@Composable
internal fun OnboardingBottomActions(
    primaryLabel: String,
    secondaryLabel: String?,
    secondaryTestTag: String,
    onPrimaryClick: () -> Unit,
    onSecondaryClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (secondaryLabel != null) {
            Surface(
                onClick = {
                    ShiiraFeedback.click()
                    onSecondaryClick()
                },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag(secondaryTestTag)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = secondaryLabel,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Surface(
            onClick = {
                ShiiraFeedback.click()
                onPrimaryClick()
            },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("onboarding_primary_button")
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = primaryLabel,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
