package com.skonester.shiira.browser.arc.ui

import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.MediaCommand
import com.skonester.shiira.browser.arc.TabMedia
import com.skonester.shiira.browser.arc.mediaTime
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.ui.components.SiteAvatar
import kotlinx.coroutines.delay

/** What a background tab plays, with its controls. Tapping the title goes to the tab. */
@Composable
internal fun MiniPlayer(
    media: TabMedia,
    tab: BrowserTab?,
    isMuted: Boolean,
    /** Leaves out the seek bar where there is no room for it. */
    compact: Boolean,
    onOpen: () -> Unit,
    onCommand: (MediaCommand) -> Unit,
    onSeek: (Long) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val position by produceState(media.positionNow(SystemClock.elapsedRealtime()), media) {
        while (true) {
            value = media.positionNow(SystemClock.elapsedRealtime())
            if (!media.isPlaying) break
            delay(500)
        }
    }
    val title = media.title ?: tab?.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.arc_media_untitled)
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
            .testTag("arc_media_${media.tabId}")
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.arc_media_open), onClick = onOpen)
                    .heightIn(min = 56.dp)
                    .padding(start = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val artwork = media.artwork?.takeUnless { it.isRecycled }
                if (artwork != null) {
                    Image(
                        artwork.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(36.dp).clip(RoundedCornerShape(8.dp))
                    )
                } else {
                    SiteAvatar(title = title, url = tab?.url.orEmpty(), favicon = tab?.favicon, size = 30.dp)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val times = if (media.canSeek) "${mediaTime(position)} / ${mediaTime(media.durationMs)}" else null
                    val line = listOfNotNull(times, media.artist).joinToString(" · ")
                    if (line.isNotEmpty()) {
                        Text(
                            line,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            SmallIconButton(
                if (media.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                stringResource(if (media.isPlaying) R.string.arc_media_pause else R.string.arc_media_play),
                { onCommand(MediaCommand.PLAY_PAUSE) },
                "arc_media_play_pause"
            )
            SmallIconButton(Icons.Default.Close, stringResource(R.string.arc_media_dismiss), onDismiss, "arc_media_dismiss")
        }
        if (media.canSeek && !compact) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SmallIconButton(Icons.Outlined.Replay10, stringResource(R.string.arc_media_back), { onCommand(MediaCommand.BACK) }, "arc_media_back")
                // While a finger is on the bar, it follows the finger and not the page.
                var dragged by remember(media.tabId) { mutableStateOf<Float?>(null) }
                val label = stringResource(R.string.arc_media_position)
                val spoken = mediaTime(dragged?.toLong() ?: position)
                Slider(
                    value = dragged ?: position.toFloat(),
                    onValueChange = { dragged = it },
                    onValueChangeFinished = {
                        dragged?.let { onSeek(it.toLong()) }
                        dragged = null
                    },
                    valueRange = 0f..media.durationMs.toFloat(),
                    modifier = Modifier
                        .weight(1f)
                        .semantics {
                            contentDescription = label
                            stateDescription = spoken
                        }
                        .testTag("arc_media_seek")
                )
                SmallIconButton(Icons.Outlined.Forward10, stringResource(R.string.arc_media_forward), { onCommand(MediaCommand.FORWARD) }, "arc_media_forward")
                SmallIconButton(
                    if (isMuted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                    stringResource(if (isMuted) R.string.arc_media_unmute else R.string.arc_media_mute),
                    { onCommand(MediaCommand.MUTE) },
                    "arc_media_mute"
                )
            }
        }
    }
}
