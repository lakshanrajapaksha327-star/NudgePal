package com.nudgepal.app.ui.screens.trust

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import com.nudgepal.app.ui.components.PillButtonVariant
import com.nudgepal.app.ui.theme.NudgeColors
import com.nudgepal.app.ui.theme.NudgePalTheme
import kotlinx.coroutines.launch

@Composable
fun AboutDataScreen(
    onBack: () -> Unit,
    onExportJson: suspend () -> Unit,
    onDeleteAllData: suspend () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showDeleteConfirm by remember { mutableStateOf(false) }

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
                        text = stringResource(R.string.about_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = NudgeColors.TextPrimary
                    )
                }
            }

            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircleOutline,
                            contentDescription = null,
                            tint = NudgeColors.SuccessTeal
                        )
                        Text(
                            text = stringResource(R.string.about_does_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = NudgeColors.TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    BulletLine(stringResource(R.string.about_does_1))
                    BulletLine(stringResource(R.string.about_does_2))
                    BulletLine(stringResource(R.string.about_does_3))
                }
            }

            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = NudgeColors.AccentOrange
                        )
                        Text(
                            text = stringResource(R.string.about_doesnt_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = NudgeColors.TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    BulletLine(stringResource(R.string.about_doesnt_1))
                    BulletLine(stringResource(R.string.about_doesnt_2))
                    BulletLine(stringResource(R.string.about_doesnt_3))
                }
            }

            item {
                PillButton(
                    text = stringResource(R.string.about_export_button),
                    onClick = { scope.launch { onExportJson() } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("about_export_button")
                )
                Spacer(modifier = Modifier.height(10.dp))
                PillButton(
                    text = stringResource(R.string.about_delete_button),
                    onClick = { showDeleteConfirm = true },
                    variant = PillButtonVariant.Secondary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("about_delete_button")
                )
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = NudgeColors.BackgroundMid,
            title = {
                Text(
                    text = stringResource(R.string.about_delete_confirm_title),
                    color = NudgeColors.TextPrimary
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.about_delete_confirm_body),
                    color = NudgeColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        scope.launch {
                            onDeleteAllData()
                            Toast.makeText(
                                context,
                                context.getString(R.string.about_deleted_toast),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                ) {
                    Text(stringResource(R.string.about_delete_confirm_cta), color = NudgeColors.AccentOrange)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.action_cancel), color = NudgeColors.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun BulletLine(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(text = "•", style = MaterialTheme.typography.bodyMedium, color = NudgeColors.AccentLight)
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = NudgeColors.TextSecondary)
    }
}

@Preview(showBackground = true)
@Composable
private fun AboutDataPreview() {
    NudgePalTheme {
        AboutDataScreen(onBack = {}, onExportJson = {}, onDeleteAllData = {})
    }
}
