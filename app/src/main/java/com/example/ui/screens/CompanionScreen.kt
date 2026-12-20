package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.engine.CompanionEngine
import com.example.domain.engine.ReplacementActivityEngine
import com.example.domain.model.AiCompanionState
import com.example.domain.model.CompanionMood
import com.example.domain.model.CompanionPersonality
import com.example.domain.model.ScrollNeed
import com.example.ui.components.CompanionAvatar
import com.example.ui.components.SectionHeaderRow
import com.example.ui.theme.LocalNudgeColors
import com.example.ui.viewmodel.NudgePalUiState

@Composable
fun CompanionScreen(
    state: NudgePalUiState,
    onBack: () -> Unit,
    onSelectPersonality: (CompanionPersonality) -> Unit,
    onSelectMood: (CompanionMood) -> Unit,
    onSendPrompt: (String) -> Unit,
    onToggleAiCompanion: (Boolean) -> Unit,
    onToggleAiShareGoal: (Boolean) -> Unit,
    onRetryAi: () -> Unit,
    onUseOfflineFallback: () -> Unit,
    onCycleReflection: () -> Unit,
    onSaveReflection: (String, String) -> Unit,
    onDeleteReflection: (Long) -> Unit,
    onUpdateWhy: (String) -> Unit,
    onOpenPausePreview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val prefs = state.preferences
    var chatInput by remember { mutableStateOf("") }
    var reflectionInput by remember { mutableStateOf("") }
    var selectedNeed by remember { mutableStateOf<ScrollNeed?>(null) }
    var editingWhy by remember { mutableStateOf(false) }
    var whyDraft by remember(prefs.statedWhy) { mutableStateOf(prefs.statedWhy) }

    val questions = remember { CompanionEngine.reflectionQuestions() }
    val currentQuestion = questions[state.currentReflectionIndex % questions.size]
    val suggestedActivities = remember(selectedNeed) {
        if (selectedNeed == null) ReplacementActivityEngine.activities
        else ReplacementActivityEngine.activities.filter { it.need == selectedNeed }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("companion_back")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Navigate back"
                            )
                        }
                        Text(
                            text = "Your Companion",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    FilledTonalButton(
                        onClick = onOpenPausePreview,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Breathe")
                    }
                }
            }

            // Companion Avatar Hero Card + Mood display
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CompanionAvatar(
                            mood = state.activeMood,
                            size = 112.dp
                        )
                        Text(
                            text = prefs.personality.displayName,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Feeling ${state.activeMood.label} · ${state.activeMood.note}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )

                        // Mood selector chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CompanionMood.entries.forEach { mood ->
                                FilterChip(
                                    selected = prefs.mood == mood,
                                    onClick = { onSelectMood(mood) },
                                    label = { Text(mood.label) }
                                )
                            }
                        }
                    }
                }
            }

            // Stated "Why" card (autonomy foundation)
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, LocalNudgeColors.current.cardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Your stated \"why\"",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            TextButton(onClick = { editingWhy = !editingWhy }) {
                                Text(if (editingWhy) "Close" else "Edit")
                            }
                        }
                        if (editingWhy) {
                            OutlinedTextField(
                                value = whyDraft,
                                onValueChange = { whyDraft = it },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("What would you like more of in your life?") },
                                maxLines = 3
                            )
                            Button(
                                onClick = {
                                    onUpdateWhy(whyDraft)
                                    editingWhy = false
                                },
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text("Save")
                            }
                        } else {
                            Text(
                                text = "\"${prefs.statedWhy}\"",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "I will gently reflect your own words back when scrolling gets sticky.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Personality selection
            item {
                SectionHeaderRow(title = "Companion Voice")
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CompanionPersonality.entries.forEach { personality ->
                        val selected = prefs.personality == personality
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { onSelectPersonality(personality) }
                                .testTag("personality_${personality.name.lowercase()}"),
                            shape = RoundedCornerShape(20.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else LocalNudgeColors.current.cardBorder
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = personality.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = personality.tagline,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "\"${personality.sampleLine}\"",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            // Quick check-in with offline local fallback and optional opt-in Gemini AI Companion
            item {
                SectionHeaderRow(title = "Quick Check-in")
            }
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, LocalNudgeColors.current.cardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Optional AI toggle + privacy promise
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = "Optional AI Companion (Gemini)",
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = if (prefs.aiCompanionEnabled) {
                                                "Only sends what you type below. Never sends usage logs, app opens, medications, or schedule."
                                            } else {
                                                "Off — using private on-device coaching replies only."
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = prefs.aiCompanionEnabled,
                                        onCheckedChange = onToggleAiCompanion,
                                        modifier = Modifier.testTag("companion_ai_switch")
                                    )
                                }
                                if (prefs.aiCompanionEnabled) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onToggleAiShareGoal(!prefs.aiShareGoalContext) },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = prefs.aiShareGoalContext,
                                            onCheckedChange = onToggleAiShareGoal,
                                            modifier = Modifier.testTag("companion_ai_share_goal_checkbox")
                                        )
                                        Text(
                                            text = "Include my daily goal & \"why\" (optional)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        state.conversation.takeLast(6).forEach { message ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (message.fromCompanion) Arrangement.Start else Arrangement.End
                            ) {
                                Column(
                                    horizontalAlignment = if (message.fromCompanion) Alignment.Start else Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .widthIn(max = 280.dp)
                                            .clip(
                                                RoundedCornerShape(
                                                    topStart = 18.dp,
                                                    topEnd = 18.dp,
                                                    bottomStart = if (message.fromCompanion) 6.dp else 18.dp,
                                                    bottomEnd = if (message.fromCompanion) 18.dp else 6.dp
                                                )
                                            )
                                            .background(
                                                if (message.fromCompanion) {
                                                    MaterialTheme.colorScheme.surfaceContainer
                                                } else {
                                                    MaterialTheme.colorScheme.primary
                                                }
                                            )
                                            .padding(horizontal = 14.dp, vertical = 10.dp)
                                    ) {
                                        Text(
                                            text = message.text,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (message.fromCompanion) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onPrimary
                                            }
                                        )
                                    }
                                    if (!message.tag.isNullOrBlank()) {
                                        Text(
                                            text = message.tag,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Live AI state cards (Loading, Streaming, Offline, Error + Retry)
                        when (val aiState = state.aiState) {
                            AiCompanionState.Idle, is AiCompanionState.Success -> Unit
                            AiCompanionState.Loading -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Text(
                                        text = "Thinking with ${prefs.personality.displayName}...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            is AiCompanionState.Streaming -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = aiState.text,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (aiState.usedFallback) "Streaming via Gemini Lite..." else "Streaming reply...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            is AiCompanionState.Offline -> {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "No internet connection. Your offline companion is ready:",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Text(
                                            text = aiState.fallbackText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(onClick = onRetryAi) { Text("Retry AI") }
                                            FilledTonalButton(onClick = onUseOfflineFallback) { Text("Keep offline reply") }
                                        }
                                    }
                                }
                            }
                            is AiCompanionState.Error -> {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = aiState.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (aiState.canRetry) {
                                                OutlinedButton(
                                                    onClick = onRetryAi,
                                                    modifier = Modifier.testTag("companion_retry_ai")
                                                ) { Text("Retry") }
                                            }
                                            FilledTonalButton(
                                                onClick = onUseOfflineFallback,
                                                modifier = Modifier.testTag("companion_offline_fallback")
                                            ) { Text("Use offline reply") }
                                        }
                                    }
                                }
                            }
                        }

                        // Quick prompt chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CompanionEngine.quickPrompts.forEach { prompt ->
                                FilterChip(
                                    selected = false,
                                    onClick = { onSendPrompt(prompt) },
                                    label = { Text(prompt) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = chatInput,
                                onValueChange = { chatInput = it },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("companion_chat_input"),
                                placeholder = { Text("Share a quick thought...") },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp)
                            )
                            IconButton(
                                onClick = {
                                    if (chatInput.isNotBlank()) {
                                        onSendPrompt(chatInput)
                                        chatInput = ""
                                    }
                                },
                                modifier = Modifier.testTag("companion_send_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Send,
                                    contentDescription = "Send message",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            // Suggested Replacement Activities
            item {
                SectionHeaderRow(title = "Suggested Activities")
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedNeed == null,
                        onClick = { selectedNeed = null },
                        label = { Text("All") }
                    )
                    ScrollNeed.entries.forEach { need ->
                        FilterChip(
                            selected = selectedNeed == need,
                            onClick = { selectedNeed = if (selectedNeed == need) null else need },
                            label = { Text(need.label) }
                        )
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    suggestedActivities.forEach { activity ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, LocalNudgeColors.current.cardBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = "${activity.need.label} · ${activity.durationLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = activity.title,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = activity.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Daily Reflection Question + local journal entries
            item {
                SectionHeaderRow(title = "Daily Reflection")
            }
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = currentQuestion,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            IconButton(onClick = onCycleReflection) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = "Next reflection question"
                                )
                            }
                        }
                        OutlinedTextField(
                            value = reflectionInput,
                            onValueChange = { reflectionInput = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reflection_input"),
                            placeholder = { Text("Write a short private note (stored locally)...") },
                            maxLines = 3,
                            shape = RoundedCornerShape(16.dp)
                        )
                        Button(
                            onClick = {
                                onSaveReflection(currentQuestion, reflectionInput)
                                reflectionInput = ""
                            },
                            enabled = reflectionInput.isNotBlank(),
                            modifier = Modifier
                                .align(Alignment.End)
                                .testTag("save_reflection_button")
                        ) {
                            Text("Save Reflection")
                        }

                        if (state.reflections.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            state.reflections.take(3).forEach { entry ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = entry.dateLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = entry.answer,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        IconButton(onClick = { onDeleteReflection(entry.id) }) {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = "Delete reflection",
                                                modifier = Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
