package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.engine.TaperPlanner
import com.example.domain.model.AppCategory
import com.example.ui.components.AppUsageRow
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.UsageAccessOnboardingCard
import com.example.ui.components.UsageAccessStatusPill
import com.example.ui.theme.LocalNudgeColors
import com.example.ui.viewmodel.NudgePalUiState

@Composable
fun AppsScreen(
    state: NudgePalUiState,
    onOpenAppDetail: (String) -> Unit,
    onEnableUsageAccess: () -> Unit,
    onRefreshUsage: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<AppCategory?>(null) }
    var monitoredOnly by remember { mutableStateOf(false) }

    val filteredApps = remember(state.apps, searchQuery, selectedCategory, monitoredOnly) {
        state.apps.filter { app ->
            val matchesQuery = searchQuery.isBlank() ||
                app.appName.contains(searchQuery.trim(), ignoreCase = true) ||
                app.category.label.contains(searchQuery.trim(), ignoreCase = true)
            val matchesCategory = selectedCategory == null || app.category == selectedCategory
            val matchesMonitored = !monitoredOnly || app.monitoringEnabled
            matchesQuery && matchesCategory && matchesMonitored
        }
    }

    val monitoredCount = state.apps.count { it.monitoringEnabled }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "App Usage & Limits",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "$monitoredCount apps coached · tap any app to configure limits",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onRefreshUsage) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Refresh app usage"
                        )
                    }
                }
            }

            item { UsageAccessStatusPill(hasAccess = state.hasUsageAccess) }

            if (!state.hasUsageAccess) {
                item {
                    UsageAccessOnboardingCard(
                        onEnableClick = onEnableUsageAccess,
                        onRefreshClick = onRefreshUsage
                    )
                }
            } else {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.50f),
                        border = BorderStroke(1.dp, LocalNudgeColors.current.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("Foreground apps", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    TaperPlanner.formatDuration(state.totalMinutesToday),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Device interactive", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    TaperPlanner.formatDuration(state.deviceInteractiveMinutesToday),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Launches", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "${state.totalOpensToday}",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("apps_search_input"),
                    placeholder = { Text("Search apps or categories") },
                    leadingIcon = {
                        Icon(imageVector = Icons.Outlined.Search, contentDescription = "Search applications")
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(imageVector = Icons.Outlined.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    shape = RoundedCornerShape(18.dp),
                    singleLine = true
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null && !monitoredOnly,
                        onClick = {
                            selectedCategory = null
                            monitoredOnly = false
                        },
                        label = { Text("All (${state.apps.size})") },
                        modifier = Modifier.testTag("filter_all_apps")
                    )
                    FilterChip(
                        selected = monitoredOnly,
                        onClick = { monitoredOnly = !monitoredOnly },
                        leadingIcon = {
                            Icon(imageVector = Icons.Outlined.FilterList, contentDescription = null)
                        },
                        label = { Text("Coached") },
                        modifier = Modifier.testTag("filter_monitored_apps")
                    )
                    AppCategory.entries.forEach { category ->
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = {
                                selectedCategory = if (selectedCategory == category) null else category
                            },
                            label = { Text(category.label) }
                        )
                    }
                }
            }

            if (filteredApps.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = if (state.apps.isEmpty()) Icons.Outlined.PhoneAndroid else Icons.Outlined.SearchOff,
                        title = if (state.apps.isEmpty()) {
                            if (state.hasUsageAccess) "No app activity today yet" else "Usage Access required"
                        } else {
                            "No matching apps"
                        },
                        description = if (state.apps.isEmpty()) {
                            if (state.hasUsageAccess) "Use apps normally and tap refresh to see your real foreground breakdown."
                            else "Grant Usage Access to view your real Android app usage and set gentle limits."
                        } else {
                            "Try clearing your search or choosing another category filter."
                        },
                        actionLabel = if (state.apps.isEmpty()) {
                            if (state.hasUsageAccess) "Refresh" else "Enable Usage Access"
                        } else "Reset filters",
                        onActionClick = {
                            if (state.apps.isEmpty()) {
                                if (state.hasUsageAccess) onRefreshUsage() else onEnableUsageAccess()
                            } else {
                                searchQuery = ""
                                selectedCategory = null
                                monitoredOnly = false
                            }
                        }
                    )
                }
            } else {
                items(filteredApps, key = { it.packageName }) { app ->
                    AppUsageRow(
                        app = app,
                        onClick = { onOpenAppDetail(app.packageName) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}
