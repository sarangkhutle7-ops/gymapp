package com.gymapp.core.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

object ApexRadius {
    val CardHero = 24.dp
    val Card = 20.dp
    val CardCompact = 16.dp
    val Button = 14.dp
    val Input = 14.dp
    val Chip = 12.dp
    val Pill = 999.dp
}

val ApexShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
)
