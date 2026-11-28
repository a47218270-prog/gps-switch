package com.gpsswitch.locationchanger.presentation.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Green pulsing dot while simulating, grey when off. */
@Composable
fun StatusDot(active: Boolean, activeColor: Color, idleColor: Color) {
    val pulse by rememberInfiniteTransition(label = "dot").animateFloat(
        initialValue = 0.35f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "dotAlpha"
    )
    Box(
        Modifier
            .size(12.dp)
            .alpha(if (active) pulse else 1f)
            .background(if (active) activeColor else idleColor, CircleShape)
    )
}
