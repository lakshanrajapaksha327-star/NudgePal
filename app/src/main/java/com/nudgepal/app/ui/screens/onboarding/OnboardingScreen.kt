package com.nudgepal.app.ui.screens.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.nudgepal.app.data.datastore.UserSettings
import com.nudgepal.app.domain.companion.CompanionMessages
import com.nudgepal.app.domain.companion.CompanionMood
import com.nudgepal.app.domain.companion.CompanionPersonality
import com.nudgepal.app.domain.companion.NudgeIntensity
import com.nudgepal.app.domain.companion.WhyChoice
import com.nudgepal.app.ui.components.CompanionAvatar
import com.nudgepal.app.ui.components.GlassCard
import com.nudgepal.app.ui.components.NudgeBackground
import com.nudgepal.app.ui.components.PillButton
import com.nudgepal.app.ui.theme.NudgeColors
import com.nudgepal.app.ui.theme.NudgePalTheme
import com.nudgepal.app.util.TimeFormatters

@Composable
fun OnboardingScreen(
    state: OnboardingUiState,
    onSelectWhyChoice: (WhyChoice) -> Unit,
    onUpdateWhyText: (String) -> Unit,
    onSelectPersonality: (CompanionPersonality) -> Unit,
    onUpdateNickname: (String) -> Unit,
    onSelectIntensity: (NudgeIntensity) -> Unit,
    onUpdateQuietStart: (String) -> Unit,
    onUpdateQuietEnd: (String) -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = state.currentStep > 0) { onBack() }

    val progressDesc = stringResource(
        R.string.cd_onboarding_progress,
        state.currentStep + 1,
        OnboardingUiState.TOTAL_STEPS
    )

    NudgeBackground(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .widthIn(max = 560.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            // Top bar: Back button + progress indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (state.currentStep > 0) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("onboarding_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = NudgeColors.TextPrimary
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(48.dp))
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .semantics { contentDescription = progressDesc },
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        repeat(OnboardingUiState.TOTAL_STEPS) { index ->
                            val filled = index <= state.currentStep
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        if (filled) NudgeColors.AccentOrange else NudgeColors.TrackFill
                                    )
                            )
                        }
                    }
                    Text(
                        text = stringResource(
                            R.string.onboarding_step_label,
                            state.currentStep + 1,
                            OnboardingUiState.TOTAL_STEPS
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = NudgeColors.TextSecondary,
                        modifier = Modifier.align(Alignment.End)
                    )
                }
            }

            // Step content
            AnimatedContent(
                targetState = state.currentStep,
                transitionSpec = {
                    val forward = targetState > initialState
                    (slideInHorizontally { if (forward) it / 3 else -it / 3 } + fadeIn()) togetherWith
                        (slideOutHorizontally { if (forward) -it / 3 else it / 3 } + fadeOut())
                },
                label = "onboardingStep",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { step ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(top = 12.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    when (step) {
                        0 -> WelcomeStep()
                        1 -> WhyStep(
                            selectedChoice = state.whyChoice,
                            whyText = state.whyText,
                            onSelectChoice = onSelectWhyChoice,
                            onUpdateWhyText = onUpdateWhyText
                        )
                        2 -> CompanionStep(
                            selectedPersonality = state.personality,
                            nickname = state.nickname,
                            onSelectPersonality = onSelectPersonality,
                            onUpdateNickname = onUpdateNickname
                        )
                        else -> GuardrailsStep(
                            selectedIntensity = state.intensity,
                            quietStart = state.quietStart,
                            quietEnd = state.quietEnd,
                            onSelectIntensity = onSelectIntensity,
                            onUpdateQuietStart = onUpdateQuietStart,
                            onUpdateQuietEnd = onUpdateQuietEnd
                        )
                    }
                }
            }

            // Bottom primary CTA pill
            PillButton(
                text = if (state.currentStep == OnboardingUiState.TOTAL_STEPS - 1) {
                    stringResource(R.string.action_finish)
                } else {
                    stringResource(R.string.action_next)
                },
                onClick = {
                    if (state.currentStep == OnboardingUiState.TOTAL_STEPS - 1) onFinish() else onNext()
                },
                enabled = !state.isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .testTag("onboarding_next_button")
            )
        }
    }
}

@Composable
private fun WelcomeStep() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        CompanionAvatar(size = 132.dp, mood = CompanionMood.Happy)
        Text(
            text = stringResource(R.string.onboarding_welcome_title),
            style = MaterialTheme.typography.headlineLarge,
            textAlign = TextAlign.Center,
            color = NudgeColors.TextPrimary
        )
        Text(
            text = stringResource(R.string.onboarding_welcome_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = NudgeColors.TextSecondary
        )
        Spacer(modifier = Modifier.height(4.dp))
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                WelcomeBullet(
                    icon = Icons.Rounded.Visibility,
                    text = stringResource(R.string.onboarding_welcome_point_1)
                )
                WelcomeBullet(
                    icon = Icons.Rounded.AutoGraph,
                    text = stringResource(R.string.onboarding_welcome_point_2)
                )
                WelcomeBullet(
                    icon = Icons.Rounded.Lock,
                    text = stringResource(R.string.onboarding_welcome_point_3)
                )
            }
        }
    }
}

@Composable
private fun WelcomeBullet(icon: ImageVector, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = NudgeColors.SuccessTeal,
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

@Composable
private fun WhyStep(
    selectedChoice: WhyChoice,
    whyText: String,
    onSelectChoice: (WhyChoice) -> Unit,
    onUpdateWhyText: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(R.string.onboarding_why_title),
            style = MaterialTheme.typography.headlineLarge,
            color = NudgeColors.TextPrimary
        )
        Text(
            text = stringResource(R.string.onboarding_why_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = NudgeColors.TextSecondary
        )
        Spacer(modifier = Modifier.height(2.dp))
        WhyChoice.entries.forEach { choice ->
            val selected = choice == selectedChoice
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp),
                fillColor = if (selected) NudgeColors.AccentOrange.copy(alpha = 0.16f) else NudgeColors.GlassFill,
                borderColor = if (selected) NudgeColors.AccentOrange else NudgeColors.GlassBorder,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                onClick = { onSelectChoice(choice) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(CompanionMessages.whyChoiceLabelRes(choice)),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (selected) NudgeColors.AccentLight else NudgeColors.TextPrimary
                    )
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = NudgeColors.AccentOrange,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        OutlinedTextField(
            value = whyText,
            onValueChange = onUpdateWhyText,
            label = { Text(stringResource(R.string.onboarding_why_field_label)) },
            placeholder = { Text(stringResource(R.string.onboarding_why_field_hint)) },
            supportingText = {
                Text(
                    text = stringResource(
                        R.string.onboarding_why_char_count,
                        whyText.length,
                        UserSettings.MAX_WHY_LENGTH
                    ),
                    color = NudgeColors.TextSecondary
                )
            },
            maxLines = 3,
            shape = RoundedCornerShape(18.dp),
            colors = nudgeFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("onboarding_why_input")
        )
    }
}

@Composable
private fun CompanionStep(
    selectedPersonality: CompanionPersonality,
    nickname: String,
    onSelectPersonality: (CompanionPersonality) -> Unit,
    onUpdateNickname: (String) -> Unit
) {
    val previewName = nickname.trim().ifEmpty { stringResource(R.string.onboarding_nickname_default) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(R.string.onboarding_companion_title),
            style = MaterialTheme.typography.headlineLarge,
            color = NudgeColors.TextPrimary
        )
        Text(
            text = stringResource(R.string.onboarding_companion_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = NudgeColors.TextSecondary
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            CompanionAvatar(
                size = 84.dp,
                mood = when (selectedPersonality) {
                    CompanionPersonality.CHEERFUL_BUDDY -> CompanionMood.Celebrating
                    CompanionPersonality.CALM_COACH -> CompanionMood.Happy
                    CompanionPersonality.PLAYFUL_FRIEND -> CompanionMood.Happy
                }
            )
        }
        CompanionPersonality.entries.forEach { personality ->
            val selected = personality == selectedPersonality
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                fillColor = if (selected) NudgeColors.AccentOrange.copy(alpha = 0.16f) else NudgeColors.GlassFill,
                borderColor = if (selected) NudgeColors.AccentOrange else NudgeColors.GlassBorder,
                contentPadding = PaddingValues(16.dp),
                onClick = { onSelectPersonality(personality) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(CompanionMessages.personalityTitleRes(personality)),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (selected) NudgeColors.AccentLight else NudgeColors.TextPrimary
                        )
                        Text(
                            text = stringResource(CompanionMessages.personalitySampleRes(personality), previewName),
                            style = MaterialTheme.typography.bodySmall,
                            color = NudgeColors.TextSecondary
                        )
                    }
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = NudgeColors.AccentOrange,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        OutlinedTextField(
            value = nickname,
            onValueChange = onUpdateNickname,
            label = { Text(stringResource(R.string.onboarding_nickname_label)) },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            colors = nudgeFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("onboarding_nickname_input")
        )
    }
}

@Composable
private fun GuardrailsStep(
    selectedIntensity: NudgeIntensity,
    quietStart: String,
    quietEnd: String,
    onSelectIntensity: (NudgeIntensity) -> Unit,
    onUpdateQuietStart: (String) -> Unit,
    onUpdateQuietEnd: (String) -> Unit
) {
    var editingStart by remember { mutableStateOf(false) }
    var editingEnd by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(R.string.onboarding_pace_title),
            style = MaterialTheme.typography.headlineLarge,
            color = NudgeColors.TextPrimary
        )
        Text(
            text = stringResource(R.string.onboarding_pace_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = NudgeColors.TextSecondary
        )
        Text(
            text = stringResource(R.string.onboarding_intensity_label),
            style = MaterialTheme.typography.titleMedium,
            color = NudgeColors.TextPrimary,
            modifier = Modifier.padding(top = 4.dp)
        )
        NudgeIntensity.entries.forEach { intensity ->
            val selected = intensity == selectedIntensity
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                fillColor = if (selected) NudgeColors.AccentOrange.copy(alpha = 0.16f) else NudgeColors.GlassFill,
                borderColor = if (selected) NudgeColors.AccentOrange else NudgeColors.GlassBorder,
                contentPadding = PaddingValues(16.dp),
                onClick = { onSelectIntensity(intensity) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(CompanionMessages.intensityTitleRes(intensity)),
                            style = MaterialTheme.typography.titleSmall,
                            color = if (selected) NudgeColors.AccentLight else NudgeColors.TextPrimary
                        )
                        Text(
                            text = stringResource(CompanionMessages.intensityDescRes(intensity)),
                            style = MaterialTheme.typography.bodySmall,
                            color = NudgeColors.TextSecondary
                        )
                    }
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = NudgeColors.AccentOrange,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bedtime,
                        contentDescription = null,
                        tint = NudgeColors.CompanionYellow,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.onboarding_quiet_hours_label),
                            style = MaterialTheme.typography.titleSmall,
                            color = NudgeColors.TextPrimary
                        )
                        Text(
                            text = stringResource(R.string.onboarding_quiet_hours_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = NudgeColors.TextSecondary
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuietTimeTile(
                        label = stringResource(R.string.onboarding_quiet_start),
                        value = quietStart,
                        onClick = { editingStart = true },
                        modifier = Modifier.weight(1f)
                    )
                    QuietTimeTile(
                        label = stringResource(R.string.onboarding_quiet_end),
                        value = quietEnd,
                        onClick = { editingEnd = true },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    if (editingStart) {
        val (h, m) = TimeFormatters.parseHourMinute(quietStart, 22, 0)
        QuietTimePickerDialog(
            initialHour = h,
            initialMinute = m,
            onDismiss = { editingStart = false },
            onConfirm = { newH, newM ->
                onUpdateQuietStart(TimeFormatters.formatHourMinute(newH, newM))
                editingStart = false
            }
        )
    }

    if (editingEnd) {
        val (h, m) = TimeFormatters.parseHourMinute(quietEnd, 7, 0)
        QuietTimePickerDialog(
            initialHour = h,
            initialMinute = m,
            onDismiss = { editingEnd = false },
            onConfirm = { newH, newM ->
                onUpdateQuietEnd(TimeFormatters.formatHourMinute(newH, newM))
                editingEnd = false
            }
        )
    }
}

@Composable
private fun QuietTimeTile(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = 56.dp),
        shape = RoundedCornerShape(16.dp),
        color = NudgeColors.SecondaryButtonFill,
        border = BorderStroke(1.dp, NudgeColors.GlassBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(label, style = MaterialTheme.typography.labelSmall, color = NudgeColors.TextSecondary)
                Text(value, style = MaterialTheme.typography.titleMedium, color = NudgeColors.TextPrimary)
            }
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = null,
                tint = NudgeColors.AccentLight,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuietTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    val pickerState = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = true
    )
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = NudgeColors.BackgroundMid,
            border = BorderStroke(1.dp, NudgeColors.GlassBorder)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.onboarding_quiet_picker_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = NudgeColors.TextPrimary
                )
                TimePicker(
                    state = pickerState,
                    colors = TimePickerDefaults.colors(
                        selectorColor = NudgeColors.AccentOrange,
                        clockDialSelectedContentColor = NudgeColors.OnAccentDark,
                        clockDialColor = NudgeColors.GlassFill,
                        clockDialUnselectedContentColor = NudgeColors.TextPrimary,
                        timeSelectorSelectedContainerColor = NudgeColors.AccentOrange.copy(alpha = 0.25f),
                        timeSelectorUnselectedContainerColor = NudgeColors.GlassFill,
                        timeSelectorSelectedContentColor = NudgeColors.AccentLight,
                        timeSelectorUnselectedContentColor = NudgeColors.TextSecondary
                    )
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.action_cancel), color = NudgeColors.TextSecondary)
                    }
                    TextButton(onClick = { onConfirm(pickerState.hour, pickerState.minute) }) {
                        Text(stringResource(R.string.action_save), color = NudgeColors.AccentOrange)
                    }
                }
            }
        }
    }
}

@Composable
private fun nudgeFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = NudgeColors.AccentOrange,
    unfocusedBorderColor = NudgeColors.GlassBorder,
    focusedLabelColor = NudgeColors.AccentLight,
    unfocusedLabelColor = NudgeColors.TextSecondary,
    focusedTextColor = NudgeColors.TextPrimary,
    unfocusedTextColor = NudgeColors.TextPrimary,
    cursorColor = NudgeColors.AccentOrange,
    focusedContainerColor = NudgeColors.GlassFill,
    unfocusedContainerColor = NudgeColors.GlassFill
)

@Preview(showBackground = true)
@Composable
private fun OnboardingWelcomePreview() {
    NudgePalTheme {
        OnboardingScreen(
            state = OnboardingUiState(currentStep = 0),
            onSelectWhyChoice = {},
            onUpdateWhyText = {},
            onSelectPersonality = {},
            onUpdateNickname = {},
            onSelectIntensity = {},
            onUpdateQuietStart = {},
            onUpdateQuietEnd = {},
            onBack = {},
            onNext = {},
            onFinish = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun OnboardingWhyPreview() {
    NudgePalTheme {
        OnboardingScreen(
            state = OnboardingUiState(currentStep = 1),
            onSelectWhyChoice = {},
            onUpdateWhyText = {},
            onSelectPersonality = {},
            onUpdateNickname = {},
            onSelectIntensity = {},
            onUpdateQuietStart = {},
            onUpdateQuietEnd = {},
            onBack = {},
            onNext = {},
            onFinish = {}
        )
    }
}
