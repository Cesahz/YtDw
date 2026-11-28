package com.mediavault.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mediavault.app.ui.theme.StatusSuccess
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class BokehParticle(
    val xFraction: Float,
    val yFraction: Float,
    val radiusDp: Float,
    val depth: Float,
    val phaseOffset: Float,
    val driftSpeed: Float,
    val baseAlpha: Float,
    val isSecondaryTint: Boolean
)

private fun buildBokehParticles(): List<BokehParticle> = listOf(
    BokehParticle(0.12f, 0.14f, 5.5f, 0.45f, 0.2f, 1.0f, 0.18f, false),
    BokehParticle(0.84f, 0.10f, 8.5f, 0.90f, 1.1f, 0.8f, 0.22f, false),
    BokehParticle(0.68f, 0.22f, 4.0f, 0.55f, 2.3f, 1.2f, 0.16f, true),
    BokehParticle(0.28f, 0.29f, 7.0f, 0.75f, 3.0f, 0.9f, 0.14f, true),
    BokehParticle(0.91f, 0.34f, 5.0f, 0.65f, 4.1f, 1.1f, 0.19f, false),
    BokehParticle(0.08f, 0.44f, 9.0f, 1.05f, 5.2f, 0.7f, 0.15f, false),
    BokehParticle(0.52f, 0.40f, 3.5f, 0.40f, 0.9f, 1.3f, 0.13f, true),
    BokehParticle(0.76f, 0.54f, 6.5f, 0.85f, 1.8f, 0.85f, 0.17f, false),
    BokehParticle(0.22f, 0.62f, 4.5f, 0.60f, 2.7f, 1.15f, 0.16f, true),
    BokehParticle(0.88f, 0.68f, 8.0f, 1.10f, 3.6f, 0.75f, 0.18f, false),
    BokehParticle(0.41f, 0.72f, 3.8f, 0.50f, 4.4f, 1.25f, 0.14f, false),
    BokehParticle(0.14f, 0.80f, 7.5f, 0.95f, 5.5f, 0.8f, 0.20f, true),
    BokehParticle(0.63f, 0.84f, 5.2f, 0.70f, 0.5f, 1.05f, 0.16f, false),
    BokehParticle(0.32f, 0.91f, 6.0f, 0.80f, 1.6f, 0.9f, 0.15f, false),
    BokehParticle(0.79f, 0.92f, 4.2f, 0.55f, 2.9f, 1.1f, 0.14f, true),
    BokehParticle(0.48f, 0.18f, 4.8f, 0.65f, 3.9f, 0.95f, 0.15f, false)
)

/**
 * Fondo OLED carmesí reactivo a eventos (120 Hz, cero asignaciones por frame):
 * - Base negro puro (#000000) con nebulosa carmesí orgánica y 16 micro-partículas bokeh.
 * - Paralaje suave al cambiar de pestaña según profundidad de cada capa.
 * - Pulso atmosférico suave mientras hay descargas o música en reproducción.
 * - Destello sutil al completarse una descarga.
 * - Sin burbujas ni seguimiento del tacto; modo estático disponible vía `reduceAnimations`.
 */
@Composable
fun ReactiveOledBackground(
    selectedTabIndex: Int = 0,
    isActivityActive: Boolean = false,
    completionPulseCount: Int = 0,
    reduceAnimations: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val baseBg = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val particles = remember { buildBokehParticles() }

    val tabParallax by animateFloatAsState(
        targetValue = if (reduceAnimations) 0f else (selectedTabIndex - 1.5f),
        animationSpec = spring(
            dampingRatio = 0.86f,
            stiffness = Spring.StiffnessLow
        ),
        label = "tabParallax"
    )

    val activityIntensity by animateFloatAsState(
        targetValue = if (isActivityActive && !reduceAnimations) 1f else 0f,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "activityIntensity"
    )

    val completionFlash = remember { Animatable(0f) }
    LaunchedEffect(completionPulseCount, reduceAnimations) {
        if (completionPulseCount > 0 && !reduceAnimations) {
            completionFlash.snapTo(0f)
            completionFlash.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 950, easing = FastOutSlowInEasing)
            )
            completionFlash.snapTo(0f)
        }
    }

    val orbitPhase: Float
    val breathPhase: Float
    if (!reduceAnimations) {
        val infinite = rememberInfiniteTransition(label = "oledNebulaAmbient")
        val orbit by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 22_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "orbitPhase"
        )
        val breath by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5_800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "breathPhase"
        )
        orbitPhase = orbit
        breathPhase = breath
    } else {
        orbitPhase = 0.5f
        breathPhase = 0f
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseBg)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val breathWave = 0.5f + 0.5f * sin(breathPhase)
            val pulseScale = 1f + (0.06f + 0.08f * activityIntensity) * (breathWave - 0.5f)
            val activeAlphaBoost = 1f + 0.30f * activityIntensity * (0.45f + 0.55f * breathWave)

            // Nebulosa superior carmesí con paralaje horizontal suave por pestaña
            val nebula1Center = Offset(
                x = w * (0.80f - tabParallax * 0.11f + 0.08f * cos(orbitPhase)),
                y = h * (0.12f + 0.05f * sin(orbitPhase * 1.15f))
            )
            val nebula1Radius = (w * 0.86f) * pulseScale
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primary.copy(alpha = (0.20f * activeAlphaBoost).coerceAtMost(0.32f)),
                        primary.copy(alpha = (0.07f * activeAlphaBoost).coerceAtMost(0.14f)),
                        Color.Transparent
                    ),
                    center = nebula1Center,
                    radius = nebula1Radius
                ),
                radius = nebula1Radius,
                center = nebula1Center
            )

            // Nebulosa inferior rubí en contrafase
            val nebula2Center = Offset(
                x = w * (0.18f + tabParallax * 0.09f + 0.09f * sin(orbitPhase * 0.85f)),
                y = h * (0.86f + 0.05f * cos(orbitPhase * 0.9f))
            )
            val nebula2Radius = (w * 0.72f) * (2f - pulseScale).coerceIn(0.88f, 1.14f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        secondary.copy(alpha = (0.12f * activeAlphaBoost).coerceAtMost(0.22f)),
                        primary.copy(alpha = (0.04f * activeAlphaBoost).coerceAtMost(0.09f)),
                        Color.Transparent
                    ),
                    center = nebula2Center,
                    radius = nebula2Radius
                ),
                radius = nebula2Radius,
                center = nebula2Center
            )

            // Micro-partículas bokeh flotantes (desactivadas en modo reducir animaciones)
            if (!reduceAnimations) {
                val parallaxSpanPx = w * 0.075f
                for (p in particles) {
                    val angle = orbitPhase * p.driftSpeed + p.phaseOffset
                    val driftX = cos(angle) * (w * 0.022f) * p.depth
                    val driftY = sin(angle * 0.9f) * (h * 0.018f) * p.depth
                    val px = (w * p.xFraction) - (tabParallax * parallaxSpanPx * p.depth) + driftX
                    val py = (h * p.yFraction) + driftY
                    val radiusPx = p.radiusDp.dp.toPx() * (0.92f + 0.16f * breathWave)
                    val twinkle = 0.70f + 0.30f * sin(breathPhase + p.phaseOffset)
                    val tint = if (p.isSecondaryTint) secondary else primary
                    val alpha = (p.baseAlpha * twinkle * activeAlphaBoost).coerceIn(0.03f, 0.34f)

                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                tint.copy(alpha = alpha),
                                tint.copy(alpha = alpha * 0.35f),
                                Color.Transparent
                            ),
                            center = Offset(px, py),
                            radius = radiusPx * 2.2f
                        ),
                        radius = radiusPx * 2.2f,
                        center = Offset(px, py)
                    )
                }
            }

            // Destello breve al completarse una descarga
            val flashProgress = completionFlash.value
            if (flashProgress > 0.001f && flashProgress < 0.999f) {
                val bell = sin(flashProgress * PI).toFloat().coerceIn(0f, 1f)
                val flashCenter = Offset(w * 0.5f, h * 0.16f)
                val flashRadius = w * (0.35f + 0.65f * flashProgress)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            StatusSuccess.copy(alpha = 0.16f * bell),
                            primary.copy(alpha = 0.08f * bell),
                            Color.Transparent
                        ),
                        center = flashCenter,
                        radius = flashRadius
                    ),
                    radius = flashRadius,
                    center = flashCenter
                )
            }
        }

        content()
    }
}
