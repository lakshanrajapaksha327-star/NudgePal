package com.nudgepal.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nudgepal.app.ui.theme.NudgeColors

enum class PillButtonVariant {
    Primary,
    Secondary
}

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: PillButtonVariant = PillButtonVariant.Primary,
    enabled: Boolean = true,
    leadingIcon: (@Composable RowScope.() -> Unit)? = null
) {
    val containerColor = when (variant) {
        PillButtonVariant.Primary -> NudgeColors.AccentOrange
        PillButtonVariant.Secondary -> NudgeColors.SecondaryButtonFill
    }
    val contentColor = when (variant) {
        PillButtonVariant.Primary -> NudgeColors.OnAccentDark
        PillButtonVariant.Secondary -> NudgeColors.TextPrimary
    }
    val border = when (variant) {
        PillButtonVariant.Primary -> null
        PillButtonVariant.Secondary -> BorderStroke(1.dp, NudgeColors.GlassBorder)
    }

    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 50.dp)
            .heightIn(min = 50.dp),
        shape = RoundedCornerShape(50),
        border = border,
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = Color.White.copy(alpha = 0.08f),
            disabledContentColor = NudgeColors.TextSecondary.copy(alpha = 0.55f)
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            disabledElevation = 0.dp
        )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (leadingIcon != null) {
                leadingIcon()
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1
            )
        }
    }
}
