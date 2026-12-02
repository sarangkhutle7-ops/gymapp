package com.gymapp.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme

enum class ApexTone {
    NEUTRAL,
    PURPLE,
    GREEN,
    RED,
    AMBER,
}

@Composable
private fun toneColors(tone: ApexTone): Pair<Color, Color> {
    val c = ApexTheme.colors
    return when (tone) {
        ApexTone.PURPLE -> c.aiPurple to c.aiPurpleBg
        ApexTone.GREEN -> c.progressGreen to c.progressGreenBg
        ApexTone.RED -> c.intensityRed to c.intensityRedBg
        ApexTone.AMBER -> c.warningAmber to c.warningAmberBg
        ApexTone.NEUTRAL -> c.textSecondary to c.surfaceElevated
    }
}

/**
 * Modern charcoal/light gradient card with a 1dp hairline border and zero nested boilerplate.
 */
@Composable
fun ApexCard(
    modifier: Modifier = Modifier,
    tone: ApexTone = ApexTone.NEUTRAL,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = ApexTheme.colors
    val (accent, softBg) = toneColors(tone)
    val startColor = if (tone == ApexTone.NEUTRAL) {
        c.surfaceElevated
    } else {
        softBg.copy(alpha = if (c.isDark) 0.72f else 0.55f)
    }
    val endColor = c.surface
    val borderColor = if (tone == ApexTone.NEUTRAL) c.borderSubtle else accent.copy(alpha = 0.38f)

    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .then(clickMod),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(colors = listOf(startColor, endColor))),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                content = content,
            )
        }
    }
}

@Composable
fun ApexScreenBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val c = ApexTheme.colors
    val glowAlpha = if (c.isDark) 0.10f else 0.06f
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        c.aiPurple.copy(alpha = glowAlpha),
                        c.background,
                        c.background,
                    ),
                )
            ),
    ) {
        content()
    }
}

@Composable
fun ApexSectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.size(8.dp))
            trailing()
        }
    }
}

@Composable
fun ApexStatusPill(
    text: String,
    tone: ApexTone = ApexTone.PURPLE,
    modifier: Modifier = Modifier,
) {
    val (accent, softBg) = toneColors(tone)
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = softBg.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(accent, CircleShape),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = accent,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun ApexMetricTile(
    title: String,
    value: String,
    subtitle: String,
    tone: ApexTone = ApexTone.PURPLE,
    modifier: Modifier = Modifier,
) {
    val (accent, _) = toneColors(tone)
    ApexCard(modifier = modifier, tone = tone) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(accent, CircleShape),
            )
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
