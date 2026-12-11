package com.gymapp.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class ApexSpacingTokens(
    val xxs: Dp = 4.dp,
    val xs: Dp = 6.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 20.dp,
    val xxl: Dp = 24.dp,
)

object ApexSizes {
    val CtaHeight = 52.dp
    val CompactButtonHeight = 44.dp
    val IconButtonSize = 42.dp
    val AvatarSize = 42.dp
    val RingSize = 76.dp
    val RingStroke = 7.dp
}
