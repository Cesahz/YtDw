package com.mediavault.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private class TouchRipple(
    val origin: Offset,
    val progress: Animatable<Float, *> = Animatable(0f)
)

/**
 * Fondo OLED animado y reactivo al tacto:
 * - Mantiene negro puro (#000000) como base con auras carmesí flotantes en órbita orgánica.
 * - Responde a cada toque y arrastre sin interceptar ni bloquear eventos de UI (PointerEventPass.Initial).
 * - Cero consumo en segundo plano: Compose pausa el reloj de animación automáticamente al salir del foco.
 */
@Composable
fun ReactiveOledBackground(
    enabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val baseBg = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val scope = rememberCoroutineScope()

    var touchTarget by remember { mutableStateOf(Offset.Unspecified) }
    var isTouching by remember { mutableStateOf(false) }
    val ripples = remember { mutableStateListOf<TouchRipple>() }

    val smoothTouch by animateOffsetAsState(
        targetValue = if (touchTarget == Offset.Unspecified) Offset.Zero else touchTarget,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "touchHaloPos"
    )
    val touchAlpha by animateFloatAsState(
        targetValue = if (isTouching && enabled) 1f else 0f,
        animationSpec = tween(durationMillis = if (isTouching) 160 else 520, easing = FastOutSlowInEasing),
        label = "touchHaloAlpha"
    )

    val phaseA: Float
    val phaseB: Float
    val breath: Float
    if (enabled) {
        val infinite = rememberInfiniteTransition(label = "oledAmbient")
        val a by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 14_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "phaseA"
        )
        val b by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 19_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "phaseB"
        )
        val br by infinite.animateFloat(
            initialValue = 0.86f,
            targetValue = 1.14f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 6_500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "breath"
        )
        phaseA = a
        phaseB = b
        breath = br
    } else {
        phaseA = 0.6f
        phaseB = 2.1f
        breath = 1.0f
    }

    val touchModifier = if (enabled) {
        Modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val first = event.changes.firstOrNull()
                    if (first != null) {
                        if (first.changedToDownIgnoreConsumed()) {
                            touchTarget = first.position
                            isTouching = true
                            val ripple = TouchRipple(first.position)
                            if (ripples.size >= 3) ripples.removeAt(0)
                            ripples.add(ripple)
                            scope.launch {
                                ripple.progress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing)
                                )
                                ripples.remove(ripple)
                            }
                        } else if (first.pressed) {
                            touchTarget = first.position
                            isTouching = true
                        } else if (first.changedToUpIgnoreConsumed()) {
                            isTouching = false
                        }
                    }
                }
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseBg)
            .then(touchModifier)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            // Aura principal carmesí superior derecha en deriva suave
            val orb1Center = Offset(
                x = w * (0.82f + 0.12f * cos(phaseA)),
                y = h * (0.11f + 0.06f * sin(phaseA * 1.2f))
            )
            val orb1Radius = (w * 0.85f) * breath
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primary.copy(alpha = 0.24f),
                        primary.copy(alpha = 0.09f),
                        Color.Transparent
                    ),
                    center = orb1Center,
                    radius = orb1Radius
                ),
                radius = orb1Radius,
                center = orb1Center
            )

            // Aura secundaria coral/rubí inferior izquierda en contrafase
            val orb2Center = Offset(
                x = w * (0.16f + 0.14f * sin(phaseB)),
                y = h * (0.86f + 0.06f * cos(phaseB))
            )
            val orb2Radius = (w * 0.72f) * (2f - breath).coerceIn(0.85f, 1.15f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        secondary.copy(alpha = 0.14f),
                        primary.copy(alpha = 0.05f),
                        Color.Transparent
                    ),
                    center = orb2Center,
                    radius = orb2Radius
                ),
                radius = orb2Radius,
                center = orb2Center
            )

            // Halo reactivo que persigue el dedo con física de resorte
            if (touchAlpha > 0.01f && touchTarget != Offset.Unspecified) {
                val haloRadius = w * 0.42f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primary.copy(alpha = 0.28f * touchAlpha),
                            secondary.copy(alpha = 0.10f * touchAlpha),
                            Color.Transparent
                        ),
                        center = smoothTouch,
                        radius = haloRadius
                    ),
                    radius = haloRadius,
                    center = smoothTouch
                )
            }

            // Ondas carmesí cristalinas al tocar la pantalla
            for (ripple in ripples) {
                val p = ripple.progress.value
                val fade = (1f - p).coerceIn(0f, 1f)
                val ringRadius = (w * 0.06f) + (w * 0.34f * p)
                drawCircle(
                    color = primary.copy(alpha = 0.38f * fade * fade),
                    radius = ringRadius,
                    center = ripple.origin,
                    style = Stroke(width = (3.5f * fade).coerceAtLeast(0.8f))
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primary.copy(alpha = 0.16f * fade),
                            Color.Transparent
                        ),
                        center = ripple.origin,
                        radius = ringRadius * 0.85f
                    ),
                    radius = ringRadius * 0.85f,
                    center = ripple.origin
                )
            }
        }

        content()
    }
}
