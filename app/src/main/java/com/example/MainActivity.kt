package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.di.DefaultAppContainer
import com.example.domain.model.ThemePreference
import com.example.platform.NudgeNotificationHelper
import com.example.platform.configureAppCheck
import com.example.ui.navigation.NudgePalApp
import com.example.ui.theme.NudgePalTheme
import com.example.ui.viewmodel.NudgePalViewModel

class MainActivity : ComponentActivity() {
    private val pendingOpenRoute = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI, ViewModel, or Firebase calls.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        pendingOpenRoute.value = intent?.getStringExtra(NudgeNotificationHelper.EXTRA_OPEN_ROUTE)

        val container = DefaultAppContainer(applicationContext)
        val viewModel = ViewModelProvider(
            this,
            NudgePalViewModel.factory(container.repository, container.aiClient)
        )[NudgePalViewModel::class.java]

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val themePref = state.preferences.themePreference
            val isDark = when (themePref) {
                ThemePreference.LIGHT -> false
                ThemePreference.DARK -> true
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
            }

            val view = LocalView.current
            LaunchedEffect(isDark) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !isDark
                    isAppearanceLightNavigationBars = !isDark
                }
            }

            NudgePalTheme(themePreference = themePref) {
                NudgePalApp(
                    viewModel = viewModel,
                    openRouteRequest = pendingOpenRoute.value,
                    onRouteRequestConsumed = { pendingOpenRoute.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingOpenRoute.value = intent.getStringExtra(NudgeNotificationHelper.EXTRA_OPEN_ROUTE)
    }
}
