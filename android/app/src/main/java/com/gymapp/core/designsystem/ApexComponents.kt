package com.gymapp.core.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

enum class ApexTone {
    NEUTRAL,
    PURPLE,
    GREEN,
    RED,
    AMBER,
}

@Composable
fun toneAccentAndSoftBg(tone: ApexTone): Pair<Color, Color> {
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
 * Subtle tactile spring press scale for interactive buttons and cards.
 */
@Composable
fun rememberPressScale(interactionSource: MutableInteractionSource): Float {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "pressScale",
    )
    return scale
}

/**
 * Smooth lightweight staggered entrance animation for hero sections and cards.
 */
@Composable
fun ApexAnimatedEntrance(
    delayMillis: Int = 0,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var visible by remember { mutableStateOf(delayMillis == 0) }
    LaunchedEffect(Unit) {
        if (delayMillis > 0) delay(delayMillis.toLong())
        visible = true
    }
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(260, easing = FastOutSlowInEasing)) +
            slideInVertically(tween(280, easing = FastOutSlowInEasing)) { it / 10 },
    ) {
        content()
    }
}

/**
 * Primary high-contrast fitness card with subtle semantic tint, hairline border, and press bounce when clickable.
 */
@Composable
fun ApexCard(
    modifier: Modifier = Modifier,
    tone: ApexTone = ApexTone.NEUTRAL,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = ApexTheme.colors
    val sp = ApexTheme.spacing
    val (accent, softBg) = toneAccentAndSoftBg(tone)

    val startColor = if (tone == ApexTone.NEUTRAL) {
        c.surfaceElevated
    } else {
        softBg.copy(alpha = if (c.isDark) 0.72f else 0.70f)
    }
    val endColor = c.surface
    val borderColor = if (tone == ApexTone.NEUTRAL) c.borderSubtle else accent.copy(alpha = if (c.isDark) 0.42f else 0.34f)

    val interactionSource = remember { MutableInteractionSource() }
    val scale = if (onClick != null) rememberPressScale(interactionSource) else 1f
    val shape = RoundedCornerShape(ApexRadius.Card)

    Surface(
        shape = shape,
        color = c.surface,
        contentColor = c.textPrimary,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp,
        modifier = modifier
            .scale(scale)
            .clip(shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.material3.ripple(),
                        onClick = onClick,
                    )
                } else {
                    Modifier
                }
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(colors = listOf(startColor, endColor))),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(sp.lg),
                verticalArrangement = Arrangement.spacedBy(sp.xs),
                content = content,
            )
        }
    }
}

@Composable
fun ApexExpandableCard(
    title: String,
    subtitle: String? = null,
    tone: ApexTone = ApexTone.NEUTRAL,
    initiallyExpanded: Boolean = false,
    badgeText: String? = null,
    modifier: Modifier = Modifier,
    expandedContent: @Composable ColumnScope.() -> Unit,
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(220),
        label = "expandChevron",
    )

    ApexCard(
        modifier = modifier.animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
        tone = tone,
        onClick = { expanded = !expanded },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (badgeText != null) {
                    ApexStatusPill(text = badgeText, tone = tone)
                    Spacer(Modifier.height(2.dp))
                }
                Text(title, style = MaterialTheme.typography.titleMedium, color = ApexTheme.colors.textPrimary)
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = ApexTheme.colors.textSecondary)
                }
            }
            Icon(
                imageVector = Icons.Default.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = ApexTheme.colors.textSecondary,
                modifier = Modifier.rotate(chevronRotation),
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(180)) + expandVertically(tween(220)),
            exit = fadeOut(tween(140)) + shrinkVertically(tween(180)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                content = expandedContent,
            )
        }
    }
}

/**
 * Full-screen high-contrast backdrop anchored firmly on `c.background` so light and dark screens never expose black window edges.
 */
@Composable
fun ApexScreenBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val c = ApexTheme.colors
    val topGlow = if (c.isDark) {
        Color(0xFF15192B)
    } else {
        Color(0xFFEBE8FC)
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(c.background)
            .background(
                Brush.verticalGradient(
                    0.0f to topGlow.copy(alpha = 0.65f),
                    0.28f to c.background,
                    1.0f to c.background,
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
    val c = ApexTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = c.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            trailing()
        }
    }
}

@Composable
fun ApexStatusPill(
    text: String,
    tone: ApexTone = ApexTone.PURPLE,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
) {
    val (accent, softBg) = toneAccentAndSoftBg(tone)
    Surface(
        shape = RoundedCornerShape(ApexRadius.Pill),
        color = softBg.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(13.dp))
            } else {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(accent, CircleShape),
                )
            }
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
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val (accent, _) = toneAccentAndSoftBg(tone)
    val c = ApexTheme.colors
    ApexCard(modifier = modifier, tone = tone, onClick = onClick) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
            } else {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(accent, CircleShape),
                )
            }
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = c.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = if (tone == ApexTone.NEUTRAL) c.textPrimary else accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = c.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Distinct, high-contrast primary action button with optional loading spinner and spring bounce.
 */
@Composable
fun ApexPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: ApexTone = ApexTone.PURPLE,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    isLoading: Boolean = false,
) {
    val c = ApexTheme.colors
    val container = when (tone) {
        ApexTone.GREEN -> c.progressGreen
        ApexTone.RED -> c.intensityRed
        ApexTone.AMBER -> c.warningAmber
        ApexTone.PURPLE -> c.aiPurple
        ApexTone.NEUTRAL -> c.textPrimary
    }
    val interactionSource = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interactionSource)

    Button(
        onClick = onClick,
        enabled = enabled && !isLoading,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(ApexRadius.Button),
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = Color.White,
            disabledContainerColor = container.copy(alpha = 0.35f),
            disabledContentColor = Color.White.copy(alpha = 0.7f),
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        modifier = modifier
            .scale(scale)
            .height(ApexSizes.CtaHeight),
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                color = Color.White,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
        } else if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ApexSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: ApexTone = ApexTone.NEUTRAL,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val c = ApexTheme.colors
    val (accent, _) = toneAccentAndSoftBg(tone)
    val contentTint = if (tone == ApexTone.NEUTRAL) c.textPrimary else accent
    val borderTint = if (tone == ApexTone.NEUTRAL) c.borderSubtle else accent.copy(alpha = 0.5f)
    val interactionSource = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interactionSource)

    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(ApexRadius.Button),
        border = BorderStroke(1.dp, borderTint),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = c.surfaceElevated.copy(alpha = 0.75f),
            contentColor = contentTint,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        modifier = modifier.scale(scale),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ApexIconBadgeButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: ApexTone = ApexTone.NEUTRAL,
    badgeCount: Int = 0,
    isSpinning: Boolean = false,
) {
    val c = ApexTheme.colors
    val (accent, softBg) = toneAccentAndSoftBg(tone)
    val interactionSource = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interactionSource)
    val infiniteTransition = rememberInfiniteTransition(label = "spin")
    val spinAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Restart),
        label = "spinAngle",
    )

    Box(modifier = modifier.scale(scale)) {
        Surface(
            shape = RoundedCornerShape(13.dp),
            color = if (tone == ApexTone.NEUTRAL) c.surfaceElevated else softBg,
            border = BorderStroke(1.dp, if (tone == ApexTone.NEUTRAL) c.borderSubtle else accent.copy(alpha = 0.45f)),
            modifier = Modifier
                .size(ApexSizes.IconButtonSize)
                .clip(RoundedCornerShape(13.dp))
                .clickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(),
                    onClick = onClick,
                ),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = if (tone == ApexTone.NEUTRAL) c.textPrimary else accent,
                    modifier = Modifier
                        .size(20.dp)
                        .then(if (isSpinning) Modifier.rotate(spinAngle) else Modifier),
                )
            }
        }
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 3.dp, y = (-3).dp)
                    .size(18.dp)
                    .background(c.intensityRed, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (badgeCount > 9) "9+" else "$badgeCount",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/**
 * Animated circular progress ring used for Weekly Goal completion and Muscle Recovery%.
 */
@Composable
fun ApexProgressRing(
    progress: Float,
    centerLabel: String,
    centerSubLabel: String? = null,
    tone: ApexTone = ApexTone.GREEN,
    size: Dp = ApexSizes.RingSize,
    strokeWidth: Dp = ApexSizes.RingStroke,
    modifier: Modifier = Modifier,
) {
    val c = ApexTheme.colors
    val (accent, _) = toneAccentAndSoftBg(tone)
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "ringProgress",
    )

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            drawArc(
                color = c.borderSubtle,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
            drawArc(
                color = accent,
                startAngle = -90f,
                sweepAngle = 360f * animatedProgress,
                useCenter = false,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerLabel,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = c.textPrimary,
            )
            if (centerSubLabel != null) {
                Text(
                    text = centerSubLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textSecondary,
                )
            }
        }
    }
}

@Composable
fun ApexProgressBar(
    progress: Float,
    tone: ApexTone = ApexTone.GREEN,
    height: Dp = 8.dp,
    modifier: Modifier = Modifier,
) {
    val c = ApexTheme.colors
    val (accent, _) = toneAccentAndSoftBg(tone)
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "barProgress",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(999.dp))
            .background(c.borderSubtle),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animated)
                .height(height)
                .clip(RoundedCornerShape(999.dp))
                .background(accent),
        )
    }
}

@Composable
fun ApexBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    pulse: Boolean = false,
) {
    val c = ApexTheme.colors
    val scale = if (pulse) {
        val inf = rememberInfiniteTransition(label = "brandPulse")
        val v by inf.animateFloat(
            initialValue = 0.95f,
            targetValue = 1.05f,
            animationSpec = infiniteRepeatable(tween(950), RepeatMode.Reverse),
            label = "pulseVal",
        )
        v
    } else {
        1f
    }

    Box(
        modifier = modifier
            .size(size)
            .scale(scale)
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    listOf(c.aiPurple, c.intensityRed)
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Default.FitnessCenter,
            contentDescription = "ApexMuscle Emblem",
            tint = Color.White,
            modifier = Modifier.size(size * 0.54f),
        )
    }
}

@Composable
fun ApexLoadingView(
    message: String = "Syncing workout telemetry...",
    modifier: Modifier = Modifier,
) {
    val c = ApexTheme.colors
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ApexBrandMark(size = 64.dp, pulse = true)
        Spacer(Modifier.height(16.dp))
        CircularProgressIndicator(color = c.aiPurple, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
        Spacer(Modifier.height(12.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = c.textSecondary,
        )
    }
}
