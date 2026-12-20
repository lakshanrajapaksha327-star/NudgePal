package com.nudgepal.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.nudgepal.app.ui.navigation.NudgePalRoot
import com.nudgepal.app.ui.theme.NudgePalTheme
import com.nudgepal.app.util.NotificationHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class MainActivity : ComponentActivity() {

    private val resumeTick = MutableStateFlow(0L)
    private val openTabFlow = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        openTabFlow.value = intent?.getStringExtra(NotificationHelper.EXTRA_OPEN_TAB)

        val container = (application as NudgePalApplication).appContainer

        setContent {
            val view = LocalView.current
            LaunchedEffect(Unit) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }

            NudgePalTheme {
                NudgePalRoot(
                    appContainer = container,
                    resumeTickFlow = resumeTick.asStateFlow(),
                    openTabFlow = openTabFlow.asStateFlow(),
                    onOpenTabConsumed = { openTabFlow.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(NotificationHelper.EXTRA_OPEN_TAB)?.let {
            openTabFlow.value = it
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick.value = System.currentTimeMillis()
    }
}
