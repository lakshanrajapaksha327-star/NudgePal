package com.nudgepal.app.ui.screens.permission

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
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
fun UsagePermissionScreen(
    onOpenSettings: () -> Unit,
    onSkipForNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    NudgeBackground(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .widthIn(max = 560.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 22.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Spacer(modifier = Modifier.height(20.dp))
                CompanionAvatar(size = 112.dp, mood = CompanionMood.Happy)
                Text(
                    text = stringResource(R.string.permission_usage_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = NudgeColors.TextPrimary,
                    textAlign = TextAlign.Center
                )
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        PermissionInfoRow(
                            icon = Icons.Rounded.Visibility,
                            text = stringResource(R.string.permission_usage_body),
                            tint = NudgeColors.AccentLight
                        )
                        PermissionInfoRow(
                            icon = Icons.Rounded.Lock,
                            text = stringResource(R.string.permission_usage_privacy),
                            tint = NudgeColors.SuccessTeal
                        )
                        PermissionInfoRow(
                            icon = Icons.Rounded.Settings,
                            text = stringResource(R.string.permission_usage_how),
                            tint = NudgeColors.CompanionYellow
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PillButton(
                    text = stringResource(R.string.permission_usage_cta),
                    onClick = onOpenSettings,
                    variant = PillButtonVariant.Primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("usage_permission_open_settings")
                )
                PillButton(
                    text = stringResource(R.string.action_not_now),
                    onClick = onSkipForNow,
                    variant = PillButtonVariant.Secondary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("usage_permission_skip")
                )
            }
        }
    }
}

@Composable
private fun PermissionInfoRow(
    icon: ImageVector,
    text: String,
    tint: androidx.compose.ui.graphics.Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(22.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = NudgeColors.TextPrimary
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun UsagePermissionScreenPreview() {
    NudgePalTheme {
        UsagePermissionScreen(
            onOpenSettings = {},
            onSkipForNow = {}
        )
    }
}
