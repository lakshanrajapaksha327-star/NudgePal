package com.nudgepal.app.ui.screens.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nudgepal.app.data.datastore.UserPreferencesStore
import com.nudgepal.app.data.datastore.UserSettings
import com.nudgepal.app.domain.companion.CompanionPersonality
import com.nudgepal.app.domain.companion.NudgeIntensity
import com.nudgepal.app.domain.companion.WhyChoice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OnboardingUiState(
    val currentStep: Int = 0, // 0..3
    val whyChoice: WhyChoice = WhyChoice.RESTFUL_SLEEP,
    val whyText: String = "",
    val personality: CompanionPersonality = CompanionPersonality.CALM_COACH,
    val nickname: String = "Chief",
    val intensity: NudgeIntensity = NudgeIntensity.BALANCED,
    val quietStart: String = "22:00",
    val quietEnd: String = "07:00",
    val isSaving: Boolean = false
) {
    companion object {
        const val TOTAL_STEPS = 4
    }
}

class OnboardingViewModel(
    private val preferencesStore: UserPreferencesStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    fun selectWhyChoice(choice: WhyChoice) {
        _uiState.update { it.copy(whyChoice = choice) }
    }

    fun updateWhyText(text: String) {
        _uiState.update { it.copy(whyText = text.take(UserSettings.MAX_WHY_LENGTH)) }
    }

    fun selectPersonality(personality: CompanionPersonality) {
        _uiState.update { it.copy(personality = personality) }
    }

    fun updateNickname(name: String) {
        _uiState.update { it.copy(nickname = name.take(24)) }
    }

    fun selectIntensity(intensity: NudgeIntensity) {
        _uiState.update { it.copy(intensity = intensity) }
    }

    fun updateQuietStart(value: String) {
        _uiState.update { it.copy(quietStart = value) }
    }

    fun updateQuietEnd(value: String) {
        _uiState.update { it.copy(quietEnd = value) }
    }

    fun goNext() {
        _uiState.update { state ->
            if (state.currentStep < OnboardingUiState.TOTAL_STEPS - 1) {
                state.copy(currentStep = state.currentStep + 1)
            } else {
                state
            }
        }
    }

    fun goBack(): Boolean {
        var moved = false
        _uiState.update { state ->
            if (state.currentStep > 0) {
                moved = true
                state.copy(currentStep = state.currentStep - 1)
            } else {
                state
            }
        }
        return moved
    }

    fun completeOnboarding(onCompleted: () -> Unit) {
        val state = _uiState.value
        if (state.isSaving) return
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            preferencesStore.saveOnboarding(
                whyChoice = state.whyChoice,
                whyText = state.whyText,
                nickname = state.nickname,
                personality = state.personality,
                intensity = state.intensity,
                quietStart = state.quietStart,
                quietEnd = state.quietEnd
            )
            _uiState.update { it.copy(isSaving = false) }
            onCompleted()
        }
    }

    companion object {
        fun factory(preferencesStore: UserPreferencesStore): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return OnboardingViewModel(preferencesStore) as T
                }
            }
        }
    }
}
