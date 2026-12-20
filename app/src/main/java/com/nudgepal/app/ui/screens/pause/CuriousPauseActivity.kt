package com.nudgepal.app.ui.screens.pause

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.example.R
import com.nudgepal.app.NudgePalApplication
import com.nudgepal.app.data.datastore.UserSettings
import com.nudgepal.app.data.entity.PauseLog
import com.nudgepal.app.domain.companion.CompanionMessages
import com.nudgepal.app.domain.companion.CompanionMood
import com.nudgepal.app.ui.components.CompanionAvatar
import com.nudgepal.app.ui.components.GlassCard
import com.nudgepal.app.ui.components.PillButton
import com.nudgepal.app.ui.components.PillButtonVariant
import com.nudgepal.app.ui.theme.NudgeColors
import com.nudgepal.app.ui.theme.NudgePalTheme
import com.nudgepal.app.util.TimeFormatters
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Translucent, autonomy-supportive Curious Pause screen shown when a user opens a selected
 * limited app (and has Display Over Other Apps enabled). Never traps or hard-blocks the user.
 */
class CuriousPauseActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as NudgePalApplication
        val container = app.appContainer

        val targetPackage = intent.getStringExtra(EXTRA_PACKAGE_NAME).orEmpty()
        val appName = intent.getStringExtra(EXTRA_APP_NAME).orEmpty()
            .ifBlank { container.usageRepository.getAppName(targetPackage) }
        val usedMinutes = intent.getIntExtra(EXTRA_USED_MINUTES, 0)
        val isScrolling = intent.getBooleanExtra(EXTRA_IS_SCROLLING, false)

        var settingsState by mutableStateOf<UserSettings?>(null)
        var questionPair by mutableStateOf(0 to CompanionMessages.reflectiveQuestions.first())

        lifecycleScope.launch {
            val loaded = container.preferencesStore.settingsFlow.first()
            val picked = CompanionMessages.pickReflectiveQuestion(
                previousIndex = loaded.lastReflectionIndex,
                seed = System.currentTimeMillis()
            )
            container.preferencesStore.setLastReflectionIndex(picked.first)
            questionPair = picked
            settingsState = loaded
        }

        fun persistAndFinish(
            outcome: String,
            reflection: String,
            goHome: Boolean = false,
            snooze: Boolean = false
        ) {
            lifecycleScope.launch {
                val now = System.currentTimeMillis()
                container.pauseLogRepository.insert(
                    PauseLog(
                        timestamp = now,
                        dateKey = TimeFormatters.todayDateKey(now),
                        packageName = targetPackage,
                        outcome = outcome,
                        reflectionText = reflection.trim(),
                        questionIndex = questionPair.first
                    )
                )
                if (snooze && targetPackage.isNotBlank()) {
                    container.nudgeRuntimeState.setSnoozedForMinutes(targetPackage, 10, now)
                }
                if (goHome) {
                    val home = Intent(Intent.ACTION_MAIN).apply {
                        addCategory(Intent.CATEGORY_HOME)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    runCatching { startActivity(home) }
                }
                finish()
            }
        }

        setContent {
            NudgePalTheme {
                val settings = settingsState ?: return@NudgePalTheme
                CuriousPauseContent(
                    nickname = settings.nickname,
                    appName = appName,
                    usedMinutes = usedMinutes,
                    isScrolling = isScrolling,
                    whyText = settings.whyText.ifBlank {
                        stringResource(CompanionMessages.whyChoiceLabelRes(settings.whyChoice))
                    },
                    waitSeconds = settings.intensity.pauseWaitSeconds,
                    reflectiveQuestion = questionPair.second,
                    onBreatherDone = { reflection ->
                        persistAndFinish(PauseLog.OUTCOME_BREATHER, reflection, goHome = true)
                    },
                    onSnooze10 = { reflection ->
                        persistAndFinish(PauseLog.OUTCOME_SNOOZED, reflection, goHome = false, snooze = true)
                    },
                    onDoneForNow = { reflection ->
                        persistAndFinish(PauseLog.OUTCOME_DONE, reflection, goHome = true)
                    },
                    onContinue = { reflection ->
                        persistAndFinish(PauseLog.OUTCOME_CONTINUED, reflection, goHome = false)
                    }
                )
            }
        }
    }

    companion object {
        const val EXTRA_PACKAGE_NAME = "extra_package_name"
        const val EXTRA_APP_NAME = "extra_app_name"
        const val EXTRA_USED_MINUTES = "extra_used_minutes"
        const val EXTRA_IS_SCROLLING = "extra_is_scrolling"
    }
}

@Composable
private fun CuriousPauseContent(
    nickname: String,
    appName: String,
    usedMinutes: Int,
    isScrolling: Boolean,
    whyText: String,
    waitSeconds: Int,
    reflectiveQuestion: String,
    onBreatherDone: (String) -> Unit,
    onSnooze10: (String) -> Unit,
    onDoneForNow: (String) -> Unit,
    onContinue: (String) -> Unit
) {
    var reflectionText by remember { mutableStateOf("") }
    var remainingWait by remember(waitSeconds) { mutableIntStateOf(waitSeconds) }
    var breathingMode by remember { mutableStateOf(false) }
    var breathSecondsLeft by remember { mutableIntStateOf(60) }

    LaunchedEffect(waitSeconds) {
        while (remainingWait > 0) {
            delay(1_000L)
            remainingWait -= 1
        }
    }

    LaunchedEffect(breathingMode) {
        if (!breathingMode) return@LaunchedEffect
        breathSecondsLeft = 60
        while (breathSecondsLeft > 0) {
            delay(1_000L)
            breathSecondsLeft -= 1
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.68f))
            .systemBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.Center
    ) {
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .padding(horizontal = 20.dp),
            fillColor = NudgeColors.BackgroundMid.copy(alpha = 0.94f),
            borderColor = NudgeColors.AccentLight.copy(alpha = 0.25f),
            contentPadding = PaddingValues(22.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (breathingMode) {
                    BreathingCircleSection(
                        secondsLeft = breathSecondsLeft,
                        onGoHome = { onBreatherDone(reflectionText) },
                        onContinue = { onContinue(reflectionText) }
                    )
                } else {
                    CompanionAvatar(size = 76.dp, mood = CompanionMood.Happy)
                    Text(
                        text = stringResource(R.string.pause_title, nickname),
                        style = MaterialTheme.typography.headlineMedium,
                        color = NudgeColors.TextPrimary,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = if (isScrolling && usedMinutes > 0) {
                            stringResource(R.string.pause_subtitle_scrolling, usedMinutes)
                        } else {
                            stringResource(R.string.pause_subtitle_fresh)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = NudgeColors.TextSecondary,
                        textAlign = TextAlign.Center
                    )

                    // App & My Why card
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 16.dp,
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Text(
                            text = "${stringResource(R.string.home_my_why_label)} · $appName",
                            style = MaterialTheme.typography.labelSmall,
                            color = NudgeColors.AccentLight
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = whyText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = NudgeColors.TextPrimary
                        )
                    }

                    // Reflective question (local-only, never twice in a row)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = reflectiveQuestion,
                            style = MaterialTheme.typography.titleSmall,
                            color = NudgeColors.TextPrimary
                        )
                        OutlinedTextField(
                            value = reflectionText,
                            onValueChange = { if (it.length <= 160) reflectionText = it },
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.pause_reflection_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NudgeColors.TextSecondary.copy(alpha = 0.7f)
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = NudgeColors.AccentOrange,
                                unfocusedBorderColor = NudgeColors.GlassBorder,
                                focusedTextColor = NudgeColors.TextPrimary,
                                unfocusedTextColor = NudgeColors.TextPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pause_reflection_input")
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    PillButton(
                        text = stringResource(R.string.pause_btn_breather),
                        onClick = { breathingMode = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pause_breather_button")
                    )

                    PillButton(
                        text = stringResource(R.string.pause_btn_snooze),
                        onClick = { onSnooze10(reflectionText) },
                        variant = PillButtonVariant.Secondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pause_snooze_button")
                    )

                    PillButton(
                        text = stringResource(R.string.pause_btn_done),
                        onClick = { onDoneForNow(reflectionText) },
                        variant = PillButtonVariant.Secondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pause_done_button")
                    )

                    // Clear one-tap Continue after optional calm wait (0s Chill, 3s Balanced, 5s Firm)
                    val continueLabel = if (remainingWait > 0) {
                        stringResource(R.string.pause_wait_label, remainingWait)
                    } else {
                        stringResource(R.string.pause_btn_continue)
                    }
                    TextButton(
                        onClick = { onContinue(reflectionText) },
                        enabled = remainingWait == 0,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pause_continue_button")
                    ) {
                        Text(
                            text = continueLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (remainingWait == 0) NudgeColors.TextPrimary else NudgeColors.TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BreathingCircleSection(
    secondsLeft: Int,
    onGoHome: () -> Unit,
    onContinue: () -> Unit
) {
    val cycle = (60 - secondsLeft) % 12
    val phaseLabel = when {
        secondsLeft == 0 -> stringResource(R.string.pause_breathing_done)
        cycle < 4 -> stringResource(R.string.pause_breathing_inhale)
        cycle < 8 -> stringResource(R.string.pause_breathing_hold)
        else -> stringResource(R.string.pause_breathing_exhale)
    }
    val targetScale = when {
        secondsLeft == 0 -> 0.85f
        cycle < 4 -> 1.0f
        cycle < 8 -> 1.0f
        else -> 0.62f
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val animationsOn = remember(context) {
        com.nudgepal.app.util.AnimationPrefs.areAnimationsEnabled(context)
    }
    val animatedScale by animateFloatAsState(
        targetValue = if (animationsOn) targetScale else 0.85f,
        animationSpec = tween(durationMillis = if (animationsOn) 1_000 else 0),
        label = "breath_scale"
    )

    Text(
        text = stringResource(R.string.pause_breathing_title),
        style = MaterialTheme.typography.headlineMedium,
        color = NudgeColors.TextPrimary
    )
    Box(
        modifier = Modifier.size(160.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size((140f * animatedScale).dp)
                .clip(CircleShape)
                .background(NudgeColors.SuccessTeal.copy(alpha = 0.25f))
        )
        Text(
            text = "${secondsLeft}s",
            style = MaterialTheme.typography.headlineLarge,
            color = NudgeColors.TextPrimary
        )
    }
    Text(
        text = phaseLabel,
        style = MaterialTheme.typography.bodyLarge,
        color = NudgeColors.AccentLight,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(8.dp))
    PillButton(
        text = stringResource(R.string.pause_go_home),
        onClick = onGoHome,
        modifier = Modifier.fillMaxWidth()
    )
    TextButton(
        onClick = onContinue,
        modifier = Modifier.height(48.dp)
    ) {
        Text(
            text = stringResource(R.string.pause_btn_continue),
            style = MaterialTheme.typography.labelLarge,
            color = NudgeColors.TextSecondary
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CuriousPausePreview() {
    NudgePalTheme {
        CuriousPauseContent(
            nickname = "Chief",
            appName = "Social Feed",
            usedMinutes = 25,
            isScrolling = true,
            whyText = "I want to read more before bed.",
            waitSeconds = 0,
            reflectiveQuestion = CompanionMessages.reflectiveQuestions.first(),
            onBreatherDone = {},
            onSnooze10 = {},
            onDoneForNow = {},
            onContinue = {}
        )
    }
}
