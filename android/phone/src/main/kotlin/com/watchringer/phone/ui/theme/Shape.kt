package com.watchringer.phone.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

// OneUI 9 Squircle Corner Shapes (matching SubFilterAndroid)
val CardShape = RoundedCornerShape(24.dp)
val DialogShape = RoundedCornerShape(16.dp)
val InnerContainerShape = RoundedCornerShape(16.dp)
val ChipShape = RoundedCornerShape(12.dp)
val ButtonShape = RoundedCornerShape(12.dp)
val BadgeShape = RoundedCornerShape(8.dp)

val WatchRingerShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = ChipShape,
    medium = DialogShape,
    large = CardShape,
    extraLarge = RoundedCornerShape(28.dp)
)
