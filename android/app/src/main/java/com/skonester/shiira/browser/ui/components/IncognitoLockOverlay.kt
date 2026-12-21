package com.skonester.shiira.browser.ui.components

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Full-screen privacy shield shown over Incognito tabs when `lockIncognitoOnLeave` is enabled
 * and the user returns to Shiira after leaving the app.
 *
 * Uses Android's system device-credential / biometric confirmation flow via [KeyguardManager]
 * so unlocking never requires a separate custom password. Fails closed if device security is
 * active and the authentication prompt cannot be launched.
 */
@Composable
fun IncognitoLockOverlay(
    incognitoTabCount: Int,
    onUnlocked: () -> Unit,
    onSwitchToNormalTabs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var authError by remember { mutableStateOf<String?>(null) }

    BackHandler {
        onSwitchToNormalTabs()
    }

    val unlockLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            authError = null
            onUnlocked()
        } else {
            authError = "Authentication cancelled. Verify your screen lock to unlock Incognito tabs."
        }
    }

    fun requestUnlock() {
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (keyguard == null) {
            authError = "Unable to verify device lock on this device."
            return
        }
        if (!keyguard.isDeviceSecure) {
            // Device has no screen lock configured — allow immediate unlock.
            authError = null
            onUnlocked()
            return
        }
        @Suppress("DEPRECATION")
        val confirmIntent = runCatching {
            keyguard.createConfirmDeviceCredentialIntent(
                "Unlock Incognito tabs",
                "Verify your identity to view your private browsing session"
            )
        }.getOrNull()
        if (confirmIntent != null) {
            runCatching {
                authError = null
                unlockLauncher.launch(confirmIntent)
            }.onFailure {
                authError = "Could not open screen lock prompt. Please try again."
            }
        } else {
            authError = "Screen lock verification is unavailable right now. Please try again."
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF141518))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = {}
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 360.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF282A30)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = "Incognito locked",
                    tint = Color(0xFFE3E3E8),
                    modifier = Modifier.size(38.dp)
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "Incognito tabs are locked",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            val countText = if (incognitoTabCount == 1) {
                "1 private tab is hidden for your privacy."
            } else {
                "$incognitoTabCount private tabs are hidden for your privacy."
            }
            Text(
                text = countText,
                color = Color(0xFFB5B8C0),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )

            authError?.let { msg ->
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = msg,
                    color = Color(0xFFF28B82),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("incognito_unlock_error")
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            Button(
                onClick = { requestUnlock() },
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF8AB4F8),
                    contentColor = Color(0xFF111318)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("incognito_unlock_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.LockOpen,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Unlock Incognito",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = onSwitchToNormalTabs,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("incognito_switch_normal_button")
            ) {
                Text(
                    text = "Switch to normal tabs",
                    color = Color(0xFFE3E3E8),
                    fontSize = 14.sp
                )
            }
        }
    }
}
