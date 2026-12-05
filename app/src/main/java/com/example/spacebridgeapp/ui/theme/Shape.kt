package com.example.spacebridgeapp.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

@Immutable
data class SpaceBridgeShapeTokens(
    val card: Shape = RoundedCornerShape(20.dp),
    val inner: Shape = RoundedCornerShape(12.dp),
    val checkbox: Shape = RoundedCornerShape(7.dp),
    val dialog: Shape = RoundedCornerShape(24.dp),
    val sheet: Shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    val fab: Shape = RoundedCornerShape(18.dp),
    val pill: Shape = CircleShape,
)

val SpaceBridgeShapes =
    Shapes(
        extraSmall = RoundedCornerShape(7.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(20.dp),
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(28.dp),
    )
