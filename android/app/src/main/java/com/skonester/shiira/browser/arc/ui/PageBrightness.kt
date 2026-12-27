package com.skonester.shiira.browser.arc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.MIN_PAGE_BRIGHTNESS
import com.skonester.shiira.browser.viewmodel.*
import kotlin.math.roundToInt

/**
 * Darkens the page under it, down to a fifth of its brightness, like the desktop's brightness
 * slider. It has no touch handling, so taps reach the page.
 */
@Composable
internal fun PageDim(viewModel: BrowserViewModel) {
    val state by viewModel.arcState.collectAsStateWithLifecycle()
    val brightness = state.options.pageBrightness
    if (brightness < 100) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 1f - brightness / 100f)).testTag("arc_page_dim"))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BrightnessSheet(brightness: Int, onChange: (Int) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        // The page above shows how dark it gets.
        scrimColor = Color.Transparent,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        BrightnessForm(brightness, onChange)
    }
}

@Composable
internal fun BrightnessForm(brightness: Int, onChange: (Int) -> Unit) {
    val label = stringResource(R.string.arc_brightness)
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    stringResource(R.string.arc_brightness_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = { onChange(100) }, enabled = brightness < 100, modifier = Modifier.testTag("arc_brightness_reset")) {
                Text("$brightness%")
            }
        }
        Slider(
            value = brightness.toFloat(),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = MIN_PAGE_BRIGHTNESS.toFloat()..100f,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label }.testTag("arc_brightness_slider")
        )
    }
}
