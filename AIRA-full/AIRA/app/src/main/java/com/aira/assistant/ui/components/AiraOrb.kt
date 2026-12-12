package com.aira.assistant.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.aira.assistant.ui.home.AssistantState
import com.aira.assistant.ui.theme.AiraBlue
import com.aira.assistant.ui.theme.AiraCyan
import com.aira.assistant.ui.theme.AiraViolet

/** Animated central AI orb. Speed and intensity change with [state]. */
@Composable
fun AiraOrb(state: AssistantState, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "orb")

    val pulseMs = when (state) {
        AssistantState.Idle -> 3200
        AssistantState.Listening -> 1100
        AssistantState.Thinking -> 1600
        AssistantState.Speaking -> 700
    }
    val spinMs = when (state) {
        AssistantState.Thinking -> 2500
        else -> 9000
    }

    val pulse = transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(pulseMs, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    val spin = transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(spinMs, easing = LinearEasing)),
        label = "spin"
    )

    val accent = if (state == AssistantState.Thinking) AiraViolet else AiraCyan

    Canvas(modifier = modifier.fillMaxSize()) {
        val c = Offset(size.width / 2, size.height / 2)
        val base = minOf(size.width, size.height) / 2f
        val p = pulse.value
        val energy = when (state) {
            AssistantState.Idle -> 0.04f
            AssistantState.Listening -> 0.14f
            AssistantState.Thinking -> 0.08f
            AssistantState.Speaking -> 0.18f
        }

        // outer glow
        drawCircle(
            brush = Brush.radialGradient(
                listOf(accent.copy(alpha = 0.35f), AiraBlue.copy(alpha = 0.10f), Color.Transparent),
                center = c, radius = base
            ),
            radius = base, center = c
        )

        // expanding ripple
        drawCircle(
            color = accent.copy(alpha = 0.35f * (1f - p)),
            radius = base * (0.62f + 0.3f * p),
            center = c,
            style = Stroke(width = 2f)
        )

        // rotating arcs
        rotate(spin.value, pivot = c) {
            drawArc(
                brush = Brush.sweepGradient(listOf(Color.Transparent, accent, Color.Transparent), center = c),
                startAngle = 0f, sweepAngle = 220f, useCenter = false,
                topLeft = Offset(c.x - base * 0.72f, c.y - base * 0.72f),
                size = androidx.compose.ui.geometry.Size(base * 1.44f, base * 1.44f),
                style = Stroke(width = 5f, cap = StrokeCap.Round)
            )
        }
        rotate(-spin.value * 1.6f, pivot = c) {
            drawArc(
                color = AiraBlue.copy(alpha = 0.8f),
                startAngle = 40f, sweepAngle = 90f, useCenter = false,
                topLeft = Offset(c.x - base * 0.60f, c.y - base * 0.60f),
                size = androidx.compose.ui.geometry.Size(base * 1.20f, base * 1.20f),
                style = Stroke(width = 3f, cap = StrokeCap.Round)
            )
        }

        // core
        val coreR = base * (0.42f + energy * p)
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.95f), accent, AiraBlue, Color(0xFF061030)),
                center = c, radius = coreR
            ),
            radius = coreR, center = c
        )
    }
}
