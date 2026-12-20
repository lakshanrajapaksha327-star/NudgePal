package com.nudgepal.app.ui.screens.permission

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.R
import com.nudgepal.app.domain.companion.CompanionMood
import com.nudgepal.app.ui.components.CompanionAvatar
import com.nudgepal.app.ui.components.GlassCard
import com.nudgepal.app.ui.components.NudgeBackground
import com.nudgepal.app.ui.components.PillButton
import com.nudgepal.app.ui.components.PillButtonVariant
import com.nudgepal.app.ui.theme.NudgeColors
import com.nudgepal.app.ui.theme.NudgePalTheme

@Composable
fun OverlayPermissionScreen(
    onOpenSettings: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    NudgeBackground(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .align(Alignment.Center)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            CompanionAvatar(size = 84.dp, mood = CompanionMood.Happy)
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.permission_overlay_title),
                style = MaterialTheme.typography.headlineMedium,
                color = NudgeColors.TextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(14.dp))
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(18.dp)
            ) {
                Text(
                    text = stringResource(R.string.permission_overlay_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NudgeColors.TextSecondary
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
            PillButton(
                text = stringResource(R.string.permission_overlay_cta),
                onClick = onOpenSettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("overlay_open_settings_button")
            )
            Spacer(modifier = Modifier.height(10.dp))
            PillButton(
                text = stringResource(R.string.action_not_now),
                onClick = onSkip,
                variant = PillButtonVariant.Secondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("overlay_skip_button")
            )
        }
    }
}

fun openOverlayPermissionSettings(context: android.content.Context) {
    val intent = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${context.packageName}")
    ).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }
    runCatching { context.startActivity(intent) }
}

@Preview(showBackground = true)
@Composable
private fun OverlayPermissionPreview() {
    NudgePalTheme {
        OverlayPermissionScreen(onOpenSettings = {}, onSkip = {})
    }
}
