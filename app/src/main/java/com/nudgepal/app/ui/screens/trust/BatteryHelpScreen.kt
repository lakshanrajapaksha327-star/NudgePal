package com.nudgepal.app.ui.screens.trust

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.R
import com.nudgepal.app.ui.components.GlassCard
import com.nudgepal.app.ui.components.NudgeBackground
import com.nudgepal.app.ui.components.PillButton
import com.nudgepal.app.ui.theme.NudgeColors
import com.nudgepal.app.ui.theme.NudgePalTheme

@Composable
fun BatteryHelpScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isIgnoring = isIgnoringBatteryOptimizations(context)

    NudgeBackground(modifier = modifier) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = NudgeColors.TextPrimary
                        )
                    }
                    Text(
                        text = stringResource(R.string.battery_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = NudgeColors.TextPrimary
                    )
                }
            }

            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BatteryChargingFull,
                            contentDescription = null,
                            tint = if (isIgnoring) NudgeColors.SuccessTeal else NudgeColors.AccentOrange
                        )
                        Text(
                            text = if (isIgnoring) {
                                stringResource(R.string.battery_already_ignored)
                            } else {
                                stringResource(R.string.battery_intro)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = NudgeColors.TextSecondary
                        )
                    }
                    if (!isIgnoring) {
                        Spacer(modifier = Modifier.height(14.dp))
                        PillButton(
                            text = stringResource(R.string.battery_request_button),
                            onClick = { openBatteryOptimizationSettings(context) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("battery_request_button")
                        )
                    }
                }
            }

            item {
                val oemSteps = listOf(
                    R.string.battery_oem_xiaomi,
                    R.string.battery_oem_oppo,
                    R.string.battery_oem_vivo,
                    R.string.battery_oem_samsung,
                    R.string.battery_oem_huawei
                )
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    oemSteps.forEachIndexed { idx, resId ->
                        Text(
                            text = stringResource(resId),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NudgeColors.TextSecondary
                        )
                        if (idx < oemSteps.lastIndex) {
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    }
                }
            }
        }
    }
}

fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}

fun openBatteryOptimizationSettings(context: Context) {
    val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
        data = Uri.parse("package:${context.packageName}")
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }
    val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }
    runCatching { context.startActivity(direct) }
        .onFailure { runCatching { context.startActivity(fallback) } }
}

@Preview(showBackground = true)
@Composable
private fun BatteryHelpPreview() {
    NudgePalTheme {
        BatteryHelpScreen(onBack = {})
    }
}
