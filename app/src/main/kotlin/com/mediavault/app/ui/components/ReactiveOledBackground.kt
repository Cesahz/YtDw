package com.mediavault.app.ui.components

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.mediavault.app.ui.theme.StatusSuccess
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class StardustParticle(
    val xSeed: Float,
    val ySeed: Float,
    val radiusDp: Float,
    val depth: Float,
    val riseSpeed: Float,
    val swayPhase: Float,
    val baseAlpha: Float,
    val warmTint: Boolean
)

private fun buildStardustParticles(): List<StardustParticle> = List(30) { idx ->
    // Distribución determinista con proporción áurea para evitar agrupaciones artificiales
    val golden = ((idx * 0.61803398875f) % 1f)
    val depthTier = when (idx % 3) {
        0 -> 0.45f // Fondo lejano suave
        1 -> 0.80f // Plano medio
        else -> 1.20f // Primer plano luminoso
    }
    // Velocidades enteras exactas (1, 2, 3) para garantizar bucle infinito 100% continuo sin salto
    val riseTier = when (idx % 3) {
        0 -> 1f
        1 -> 2f
        else -> 3f
    }
    StardustParticle(
        xSeed = golden,
        ySeed = ((idx * 0.371f + 0.13f) % 1f),
        radiusDp = when (idx % 3) {
            0 -> 2.4f + (idx % 4) * 0.6f
            1 -> 3.8f + (idx % 3) * 1.1f
            else -> 5.4f + (idx % 3) * 1.6f
        },
        depth = depthTier,
        riseSpeed = riseTier,
        swayPhase = idx * 0.91f,
        baseAlpha = when (idx % 3) {
            0 -> 0.24f
            1 -> 0.34f
            else -> 0.46f
        },
        warmTint = (idx % 4 == 0)
    )
}

/**
 * Devuelve `true` cuando la ventana de la app es visible para el usuario (primer plano normal
 * o modo ventana / pantalla dividida en estado `STARTED`/`RESUMED`) y `false` en segundo plano
 * o con la pantalla apagada (`onStop`), deteniendo por completo las animaciones infinitas.
 */
@Composable
fun rememberIsAppForegroundOrWindowVisible(): Boolean {
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    return lifecycleState.isAtLeast(Lifecycle.State.STARTED)
}

/**
 * Fondo OLED vivo inspirado en consolas de nueva generación (PS5 / Xbox):
 * - Base negro puro (#000000) con 3 cintas de seda luminosas carmesí en flujo diagonal continuo.
 * - 30 partículas tipo polvo estelar / bokeh en 3 planos de profundidad ascendiendo suavemente.
 * - Paralaje orgánico al cambiar de pestaña, pulso energético ante música/descargas activas
 *   y destello breve al completar descargas.
 * - Cero asignaciones pesadas por frame (Paths reutilizados), 0% consumo en segundo plano
 *   y soporte total para el ajuste "Reducir animaciones".
 */
@Composable
fun ReactiveOledBackground(
    selectedTabIndex: Int = 0,
    isActivityActive: Boolean = false,
    completionPulseCount: Int = 0,
    reduceAnimations: Boolean = false,
    overrideAccent: Color? = null,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val baseBg = MaterialTheme.colorScheme.background
    val targetPrimary = overrideAccent ?: MaterialTheme.colorScheme.primary
    val targetSecondary = if (overrideAccent != null) {
        lerp(overrideAccent, Color.White, 0.28f)
    } else {
        MaterialTheme.colorScheme.secondary
    }
    val primary by animateColorAsState(
        targetValue = targetPrimary,
        animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing),
        label = "ambientPrimary"
    )
    val secondary by animateColorAsState(
        targetValue = targetSecondary,
        animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing),
        label = "ambientSecondary"
    )
    val highlightTint = if (overrideAccent != null) lerp(primary, Color.White, 0.36f) else Color(0xFFFF7A87)
    val warmParticleTint = if (overrideAccent != null) lerp(primary, Color.White, 0.42f) else Color(0xFFFF8C96)
    val particles = remember { buildStardustParticles() }
    val ribbonPathA = remember { Path() }
    val ribbonPathB = remember { Path() }
    val ribbonPathC = remember { Path() }

    val isUiVisible = rememberIsAppForegroundOrWindowVisible()
    val shouldAnimate = !reduceAnimations && isUiVisible

    val tabParallax by animateFloatAsState(
        targetValue = if (!shouldAnimate) 0f else (selectedTabIndex - 1.5f),
        animationSpec = spring(
            dampingRatio = 0.84f,
            stiffness = Spring.StiffnessLow
        ),
        label = "tabParallax"
    )

    val activityIntensity by animateFloatAsState(
        targetValue = if (isActivityActive && shouldAnimate) 1f else 0f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "activityIntensity"
    )

    val completionFlash = remember { Animatable(0f) }
    LaunchedEffect(completionPulseCount, shouldAnimate) {
        if (completionPulseCount > 0 && shouldAnimate) {
            completionFlash.snapTo(0f)
            completionFlash.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 950, easing = FastOutSlowInEasing)
            )
            completionFlash.snapTo(0f)
        }
    }

    val waveClock: Float
    val riseClock: Float
    val shimmerClock: Float
    if (shouldAnimate) {
        val infinite = rememberInfiniteTransition(label = "ps5OledAmbient")
        val w by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 16_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "waveClock"
        )
        val r by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 28_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "riseClock"
        )
        val s by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4_800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "shimmerClock"
        )
        waveClock = w
        riseClock = r
        shimmerClock = s
    } else {
        waveClock = 0.7f
        riseClock = 0f
        shimmerClock = 0f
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

            val breath = 0.5f + 0.5f * sin(shimmerClock)
            val energyBoost = 1f + 0.32f * activityIntensity * (0.5f + 0.5f * breath)
            val parallaxX = tabParallax * (w * 0.12f)

            // 1. Auras OLED de profundidad (armónicos enteros para continuidad matemática sin salto)
            val aura1Center = Offset(
                x = w * (0.86f + 0.08f * cos(waveClock)) - parallaxX * 0.7f,
                y = h * (0.10f + 0.06f * sin(waveClock))
            )
            val aura1Radius = w * (0.95f + 0.08f * breath)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primary.copy(alpha = (0.28f * energyBoost).coerceAtMost(0.42f)),
                        primary.copy(alpha = (0.11f * energyBoost).coerceAtMost(0.20f)),
                        Color.Transparent
                    ),
                    center = aura1Center,
                    radius = aura1Radius
                ),
                radius = aura1Radius,
                center = aura1Center
            )

            val aura2Center = Offset(
                x = w * (0.12f + 0.09f * sin(waveClock + 1.1f)) + parallaxX * 0.55f,
                y = h * (0.84f + 0.06f * cos(waveClock + 0.7f))
            )
            val aura2Radius = w * 0.82f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        secondary.copy(alpha = (0.18f * energyBoost).coerceAtMost(0.28f)),
                        primary.copy(alpha = (0.06f * energyBoost).coerceAtMost(0.12f)),
                        Color.Transparent
                    ),
                    center = aura2Center,
                    radius = aura2Radius
                ),
                radius = aura2Radius,
                center = aura2Center
            )

            if (!reduceAnimations) {
                // 2. Tres cintas de luz fluida estilo PS5 cruzando en diagonal el lienzo OLED
                val ribbonBrushMain = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        primary.copy(alpha = (0.16f * energyBoost).coerceAtMost(0.26f)),
                        secondary.copy(alpha = (0.22f * energyBoost).coerceAtMost(0.32f)),
                        primary.copy(alpha = (0.14f * energyBoost).coerceAtMost(0.22f)),
                        Color.Transparent
                    ),
                    start = Offset(-w * 0.1f, h * 0.92f),
                    end = Offset(w * 1.1f, h * 0.06f)
                )

                val ribbonBrushHighlight = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        highlightTint.copy(alpha = (0.20f * energyBoost).coerceAtMost(0.34f)),
                        primary.copy(alpha = (0.26f * energyBoost).coerceAtMost(0.38f)),
                        Color.Transparent
                    ),
                    start = Offset(0f, h * 0.85f),
                    end = Offset(w, h * 0.12f)
                )

                val ampA = h * (0.065f + 0.025f * activityIntensity)
                val shiftA = sin(waveClock) * ampA
                val shiftB = cos(waveClock * 2f + 1.2f) * ampA * 0.85f
                val shiftC = sin(waveClock + 2.4f) * ampA * 0.95f

                // Banda ancha suave (velo de seda carmesí)
                ribbonPathA.reset()
                ribbonPathA.moveTo(-w * 0.18f - parallaxX * 0.5f, h * 0.86f + shiftA * 0.6f)
                ribbonPathA.cubicTo(
                    w * 0.22f - parallaxX * 0.35f, h * 0.62f - shiftB,
                    w * 0.68f - parallaxX * 0.45f, h * 0.42f + shiftA,
                    w * 1.18f - parallaxX * 0.5f, h * 0.08f - shiftC * 0.5f
                )
                drawPath(
                    path = ribbonPathA,
                    brush = ribbonBrushMain,
                    style = Stroke(width = w * 0.24f, cap = StrokeCap.Round)
                )

                // Banda media luminosa
                ribbonPathB.reset()
                ribbonPathB.moveTo(-w * 0.15f - parallaxX * 0.75f, h * 0.94f - shiftC * 0.5f)
                ribbonPathB.cubicTo(
                    w * 0.30f - parallaxX * 0.6f, h * 0.54f + shiftA * 1.1f,
                    w * 0.64f - parallaxX * 0.7f, h * 0.48f - shiftB * 0.9f,
                    w * 1.15f - parallaxX * 0.8f, h * 0.16f + shiftA * 0.6f
                )
                drawPath(
                    path = ribbonPathB,
                    brush = ribbonBrushHighlight,
                    style = Stroke(width = w * 0.085f, cap = StrokeCap.Round)
                )

                // Filamento fino de seda brillante (efecto reflejo cristalino PS5)
                ribbonPathC.reset()
                ribbonPathC.moveTo(-w * 0.12f - parallaxX * 0.9f, h * 0.80f + shiftB * 0.45f)
                ribbonPathC.cubicTo(
                    w * 0.28f - parallaxX * 0.8f, h * 0.68f - shiftA * 0.9f,
                    w * 0.74f - parallaxX * 0.85f, h * 0.32f + shiftC * 1.1f,
                    w * 1.12f - parallaxX * 0.95f, h * 0.04f - shiftB * 0.4f
                )
                drawPath(
                    path = ribbonPathC,
                    brush = ribbonBrushHighlight,
                    style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                )

                // 3. Campo continuo de 30 partículas luminosas ascendiendo sin salto de ciclo (velocidades enteras)
                for (p in particles) {
                    val progressY = (p.ySeed - riseClock * p.riseSpeed + 4f) % 1f
                    val progressX = p.xSeed

                    // Fade orgánico al entrar abajo y salir arriba
                    val edgeFade = when {
                        progressY < 0.14f -> progressY / 0.14f
                        progressY > 0.86f -> (1f - progressY) / 0.14f
                        else -> 1f
                    }.coerceIn(0f, 1f)

                    val swayPx = sin(waveClock + p.swayPhase) * (w * 0.042f) * p.depth
                    val px = ((w * progressX) - (parallaxX * p.depth) + swayPx + w * 2f) % w
                    val py = h * progressY

                    val twinkle = 0.62f + 0.38f * sin(shimmerClock + p.swayPhase)
                    val radiusPx = p.radiusDp.dp.toPx() * (0.90f + 0.22f * twinkle)
                    val alpha = (p.baseAlpha * twinkle * edgeFade * energyBoost).coerceIn(0f, 0.75f)
                    if (alpha < 0.02f) continue

                    val tint = if (p.warmTint) warmParticleTint else primary
                    val center = Offset(px, py)

                    // Halo suave exterior
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                tint.copy(alpha = alpha * 0.85f),
                                tint.copy(alpha = alpha * 0.28f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = radiusPx * 2.6f
                        ),
                        radius = radiusPx * 2.6f,
                        center = center
                    )

                    // Núcleo nítido luminoso en partículas de plano medio/cercano
                    if (p.depth >= 0.8f) {
                        drawCircle(
                            color = Color.White.copy(alpha = (alpha * 0.55f).coerceAtMost(0.45f)),
                            radius = (radiusPx * 0.35f).coerceAtLeast(1.2f),
                            center = center
                        )
                    }
                }
            }

            // 4. Destello breve al completarse una descarga
            val flashProgress = completionFlash.value
            if (flashProgress > 0.001f && flashProgress < 0.999f) {
                val bell = sin(flashProgress * PI).toFloat().coerceIn(0f, 1f)
                val flashCenter = Offset(w * 0.5f, h * 0.16f)
                val flashRadius = w * (0.35f + 0.65f * flashProgress)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            StatusSuccess.copy(alpha = 0.22f * bell),
                            primary.copy(alpha = 0.12f * bell),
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
