package com.nudgepal.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.TrendingDown
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.R
import com.nudgepal.app.ui.theme.NudgeColors
import com.nudgepal.app.ui.theme.NudgePalTheme

enum class NudgeDestination(
    val route: String,
    val labelRes: Int,
    val contentDescRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", R.string.nav_home, R.string.cd_nav_home, Icons.Rounded.Home, Icons.Outlined.Home),
    PLAN("plan", R.string.nav_plan, R.string.cd_nav_plan, Icons.Rounded.TrendingDown, Icons.Outlined.TrendingDown),
    RHYTHM("rhythm", R.string.nav_rhythm, R.string.cd_nav_rhythm, Icons.Rounded.CalendarToday, Icons.Outlined.CalendarToday),
    PROFILE("profile", R.string.nav_profile, R.string.cd_nav_profile, Icons.Rounded.Person, Icons.Outlined.Person)
}

/**
 * Floating rounded pill bottom navigation bar with 4 icon buttons (Home, Plan, Rhythm, Profile).
 * Active destination is filled with Accent Orange (#F59A3C).
 */
@Composable
fun FloatingNavBar(
    currentRoute: String,
    onNavigate: (NudgeDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = NudgeColors.BackgroundMid.copy(alpha = 0.88f),
            border = BorderStroke(1.dp, NudgeColors.GlassBorder),
            shadowElevation = 12.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NudgeDestination.entries.forEach { destination ->
                    val selected = currentRoute == destination.route
                    val bgColor by animateColorAsState(
                        targetValue = if (selected) NudgeColors.AccentOrange else Color.Transparent,
                        label = "navItemBg"
                    )
                    val iconTint by animateColorAsState(
                        targetValue = if (selected) NudgeColors.OnAccentDark else NudgeColors.TextSecondary,
                        label = "navItemTint"
                    )
                    val desc = stringResource(destination.contentDescRes)

                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 52.dp, minHeight = 48.dp)
                            .size(width = 56.dp, height = 48.dp)
                            .clip(CircleShape)
                            .background(bgColor)
                            .clickable(role = Role.Tab) { onNavigate(destination) }
                            .semantics { contentDescription = desc },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF121F27)
@Composable
private fun FloatingNavBarPreview() {
    NudgePalTheme {
        FloatingNavBar(
            currentRoute = NudgeDestination.HOME.route,
            onNavigate = {}
        )
    }
}
