package com.nudgepal.app.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nudgepal.app.data.datastore.UserPreferencesStore
import com.nudgepal.app.data.datastore.UserSettings
import com.nudgepal.app.domain.companion.CompanionPersonality
import com.nudgepal.app.domain.companion.NudgeIntensity
import com.nudgepal.app.util.TimeFormatters
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ProfileUiState(
    val settings: UserSettings = UserSettings()
) {
    val isNudgesPausedToday: Boolean
        get() = settings.nudgesPausedDate == TimeFormatters.todayDateKey()
}

class ProfileViewModel(
    private val preferencesStore: UserPreferencesStore
) : ViewModel() {

    val uiState: StateFlow<ProfileUiState> = preferencesStore.settingsFlow
        .map { ProfileUiState(settings = it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ProfileUiState()
        )

    fun setPersonality(personality: CompanionPersonality) {
        viewModelScope.launch { preferencesStore.setPersonality(personality) }
    }

    fun setIntensity(intensity: NudgeIntensity) {
        viewModelScope.launch { preferencesStore.setIntensity(intensity) }
    }

    fun setNudgeCaps(maxPerHour: Int, maxPerDay: Int) {
        viewModelScope.launch { preferencesStore.setNudgeCaps(maxPerHour, maxPerDay) }
    }

    fun setQuietHours(start: String, end: String) {
        viewModelScope.launch { preferencesStore.setQuietHours(start, end) }
    }

    fun setPauseNudgesToday(paused: Boolean) {
        viewModelScope.launch {
            preferencesStore.setNudgesPausedDate(if (paused) TimeFormatters.todayDateKey() else "")
        }
    }

    fun setMonitoringEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setMonitoringEnabled(enabled) }
    }

    fun setBubbleEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setBubbleEnabled(enabled) }
    }

    fun setNickname(nickname: String) {
        viewModelScope.launch { preferencesStore.setNickname(nickname) }
    }

    companion object {
        fun factory(preferencesStore: UserPreferencesStore): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ProfileViewModel(preferencesStore) as T
                }
            }
        }
    }
}
