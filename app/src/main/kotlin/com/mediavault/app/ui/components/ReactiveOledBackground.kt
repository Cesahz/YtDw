package com.mediavault.app.ui.components

import android.content.Context
import android.os.PowerManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.mediavault.app.data.BackgroundStyle
import com.mediavault.app.ui.theme.LocalBackgroundStyle
import com.mediavault.app.ui.theme.StatusSuccess
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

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
 * Calcula un intervalo de actualización ambiental alineado con la tasa real del panel del usuario
 * (60 Hz, 90 Hz, 120 Hz o variable) sin superar nunca 30 FPS para el fondo decorativo.
 * El resto de la UI, desplazamientos y video se mantienen en la tasa nativa del dispositivo.
 */
@Composable
fun rememberAmbientFrameDelayMs(): Long {
    val view = LocalView.current
    val displayHz = runCatching { view.display?.refreshRate ?: 60f }
        .getOrDefault(60f)
        .coerceIn(30f, 240f)
    return remember(displayHz) {
        val divider = (displayHz / 30f).roundToInt().coerceAtLeast(1)
        val effectiveFps = (displayHz / divider).coerceIn(15f, 30f)
        (1000f / effectiveFps).roundToLong().coerceIn(33L, 67L)
    }
}

/**
 * Detecta si el dispositivo tiene activo el modo Ahorro de batería del sistema para
 * pausar automáticamente animaciones ambientales decorativas.
 */
@Composable
fun rememberIsPowerSaveMode(): Boolean {
    val context = LocalContext.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    return remember(context, lifecycleState) {
        runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.isPowerSaveMode == true
        }.getOrDefault(false)
    }
}

/**
 * Fondo animado adaptable de alto contraste:
 * - Base de fondo del tema activo con 3 cintas de seda luminosas en flujo diagonal continuo.
 * - 30 partículas tipo polvo estelar / bokeh en 3 planos de profundidad ascendiendo suavemente.
 * - Paralaje orgánico al cambiar de pestaña, pulso energético ante música/descargas activas
 *   y destello breve al completar descargas.
 * - Cero asignaciones pesadas por frame (Paths y buffers reutilizados), pausa automática en
 *   segundo plano y soporte total para el ajuste "Reducir animaciones".
 */
@Composable
fun ReactiveOledBackground(
    selectedTabIndex: Int = 0,
    isActivityActive: Boolean = false,
    completionPulseCount: Int = 0,
    reduceAnimations: Boolean = false,
    paused: Boolean = false,
    overrideAccent: Color? = null,
    backgroundStyle: BackgroundStyle = LocalBackgroundStyle.current,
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
    val highlightTint = lerp(primary, Color.White, 0.36f)
    val warmParticleTint = lerp(primary, Color.White, 0.44f)
    val particles = remember { buildStardustParticles() }
    val ribbonPathA = remember { Path() }
    val ribbonPathB = remember { Path() }
    val ribbonPathC = remember { Path() }
    val constellationX = remember { FloatArray(22) }
    val constellationY = remember { FloatArray(22) }

    val isUiVisible = rememberIsAppForegroundOrWindowVisible()
    val isPowerSave = rememberIsPowerSaveMode()
    val ambientFrameMs = rememberAmbientFrameDelayMs()
    val shouldAnimate = !reduceAnimations && !paused && isUiVisible && !isPowerSave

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
    var lastFlashedPulseCount by remember { mutableIntStateOf(completionPulseCount) }
    LaunchedEffect(completionPulseCount, shouldAnimate) {
        if (completionPulseCount > lastFlashedPulseCount && shouldAnimate) {
            lastFlashedPulseCount = completionPulseCount
            completionFlash.snapTo(0f)
            completionFlash.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 950, easing = FastOutSlowInEasing)
            )
            completionFlash.snapTo(0f)
        } else if (completionPulseCount < lastFlashedPulseCount) {
            lastFlashedPulseCount = completionPulseCount
        }
    }

    // Reloj único adaptado al refresco del panel (<= 30 FPS) leído solo en fase de dibujo (0 recomposiciones/s)
    val ambientClockMs = remember { mutableLongStateOf(1_800L) }
    LaunchedEffect(shouldAnimate, ambientFrameMs) {
        if (!shouldAnimate) return@LaunchedEffect
        while (isActive) {
            delay(ambientFrameMs)
            ambientClockMs.longValue = (ambientClockMs.longValue + ambientFrameMs) % 224_000L
        }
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

            val elapsed = ambientClockMs.longValue
            val twoPi = (2.0 * PI).toFloat()
            val waveClock = if (!reduceAnimations) ((elapsed % 16_000L) / 16_000f) * twoPi else 0.7f
            val riseClock = if (!reduceAnimations) (elapsed % 28_000L) / 28_000f else 0f
            val shimmerClock = if (!reduceAnimations) ((elapsed % 4_800L) / 4_800f) * twoPi else 0f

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
                when (backgroundStyle) {
                    BackgroundStyle.RIBBONS -> {
                        // 2. Tres cintas de luz fluida cruzando en diagonal el lienzo OLED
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

                        for (p in particles) {
                            val progressY = (p.ySeed - riseClock * p.riseSpeed + 4f) % 1f
                            val progressX = p.xSeed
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

                            // Dos círculos livianos sin crear Brush.radialGradient por partícula (10x menos GPU/RAM)
                            drawCircle(
                                color = tint.copy(alpha = alpha * 0.24f),
                                radius = radiusPx * 2.2f,
                                center = center
                            )
                            drawCircle(
                                color = tint.copy(alpha = alpha * 0.72f),
                                radius = radiusPx,
                                center = center
                            )

                            if (p.depth >= 0.8f) {
                                drawCircle(
                                    color = Color.White.copy(alpha = (alpha * 0.55f).coerceAtMost(0.45f)),
                                    radius = (radiusPx * 0.35f).coerceAtLeast(1.2f),
                                    center = center
                                )
                            }
                        }
                    }

                    BackgroundStyle.BUBBLES -> {
                        // Burbujas translúcidas con borde vítreo y reflejo especular flotando sin saltos
                        for (i in 0 until 18) {
                            val p = particles[i]
                            val progressY = (p.ySeed - riseClock * p.riseSpeed + 4f) % 1f
                            val edgeFade = when {
                                progressY < 0.15f -> progressY / 0.15f
                                progressY > 0.85f -> (1f - progressY) / 0.15f
                                else -> 1f
                            }.coerceIn(0f, 1f)

                            val swayPx = sin(waveClock + p.swayPhase) * (w * 0.055f) * p.depth
                            val px = ((w * p.xSeed) - (parallaxX * p.depth) + swayPx + w * 2f) % w
                            val py = h * progressY
                            val bubbleR = (14f + (i % 5) * 11f).dp.toPx() * (0.85f + 0.15f * breath)
                            val alpha = (0.32f * edgeFade * energyBoost).coerceIn(0f, 0.52f)
                            if (alpha < 0.02f) continue

                            val tint = if (i % 3 == 0) secondary else primary
                            val center = Offset(px, py)

                            // Cuerpo translúcido liviano sin shader radial por burbuja
                            drawCircle(
                                color = tint.copy(alpha = alpha * 0.14f),
                                radius = bubbleR,
                                center = center
                            )
                            // Borde fino vítreo
                            drawCircle(
                                color = highlightTint.copy(alpha = alpha * 0.65f),
                                radius = bubbleR,
                                center = center,
                                style = Stroke(width = 1.2.dp.toPx())
                            )
                            // Brillo especular superior izquierdo
                            drawCircle(
                                color = Color.White.copy(alpha = alpha * 0.55f),
                                radius = (bubbleR * 0.18f).coerceAtLeast(2.dp.toPx()),
                                center = Offset(px - bubbleR * 0.34f, py - bubbleR * 0.34f)
                            )
                        }
                    }

                    BackgroundStyle.AURORA -> {
                        // Cortinas amplias de aurora respirando suavemente con armónicos enteros
                        val layers = listOf(
                            Triple(0.24f, 0.24f, primary),
                            Triple(0.52f, 0.32f, secondary),
                            Triple(0.78f, 0.22f, highlightTint)
                        )
                        layers.forEachIndexed { idx, (yBase, bandHeight, tint) ->
                            val phase = waveClock + idx * 2.094f
                            val cx = w * (0.5f + 0.28f * sin(phase)) - parallaxX * (0.4f + idx * 0.2f)
                            val cy = h * (yBase + 0.05f * cos(phase))
                            val rx = w * (0.82f + 0.10f * sin(shimmerClock + idx))
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        tint.copy(alpha = (0.24f * energyBoost).coerceAtMost(0.38f)),
                                        tint.copy(alpha = (0.09f * energyBoost).coerceAtMost(0.16f)),
                                        Color.Transparent
                                    ),
                                    center = Offset(cx, cy),
                                    radius = rx * (0.75f + bandHeight)
                                ),
                                radius = rx * (0.75f + bandHeight),
                                center = Offset(cx, cy)
                            )
                        }

                        // Ondas horizontales suaves tipo cortina boreal
                        ribbonPathA.reset()
                        ribbonPathA.moveTo(-w * 0.1f, h * 0.34f + sin(waveClock) * h * 0.04f)
                        ribbonPathA.cubicTo(
                            w * 0.30f, h * 0.22f + cos(waveClock) * h * 0.05f,
                            w * 0.70f, h * 0.44f - sin(waveClock) * h * 0.05f,
                            w * 1.1f, h * 0.30f + cos(waveClock) * h * 0.04f
                        )
                        drawPath(
                            path = ribbonPathA,
                            brush = Brush.horizontalGradient(
                                listOf(
                                    Color.Transparent,
                                    primary.copy(alpha = (0.22f * energyBoost).coerceAtMost(0.32f)),
                                    highlightTint.copy(alpha = (0.24f * energyBoost).coerceAtMost(0.35f)),
                                    Color.Transparent
                                )
                            ),
                            style = Stroke(width = w * 0.16f, cap = StrokeCap.Round)
                        )
                    }

                    BackgroundStyle.CONSTELLATION -> {
                        // Campo estelar sereno con enlaces geométricos sutiles entre nodos cercanos
                        val starCount = 22
                        for (idx in 0 until starCount) {
                            val p = particles[idx]
                            val orbitAngle = waveClock + p.swayPhase
                            val ox = w * p.xSeed + cos(orbitAngle) * (w * 0.04f) - parallaxX * (0.5f * p.depth)
                            val oy = h * p.ySeed + sin(orbitAngle) * (h * 0.03f)
                            constellationX[idx] = ((ox % w) + w) % w
                            constellationY[idx] = ((oy % h) + h) % h
                        }
                        val maxLinkDist = w * 0.32f
                        val maxLinkDistSq = maxLinkDist * maxLinkDist
                        val strokeW = 1.dp.toPx()
                        for (i in 0 until starCount) {
                            val ax = constellationX[i]
                            val ay = constellationY[i]
                            for (j in i + 1 until starCount) {
                                val bx = constellationX[j]
                                val by = constellationY[j]
                                val dx = ax - bx
                                val dy = ay - by
                                val dSq = dx * dx + dy * dy
                                if (dSq < maxLinkDistSq) {
                                    val d = sqrt(dSq)
                                    val lineAlpha = ((1f - d / maxLinkDist) * 0.24f * energyBoost).coerceIn(0f, 0.34f)
                                    drawLine(
                                        color = primary.copy(alpha = lineAlpha),
                                        start = Offset(ax, ay),
                                        end = Offset(bx, by),
                                        strokeWidth = strokeW
                                    )
                                }
                            }
                        }
                        for (i in 0 until starCount) {
                            val pos = Offset(constellationX[i], constellationY[i])
                            val p = particles[i]
                            val twinkle = 0.55f + 0.45f * sin(shimmerClock + p.swayPhase)
                            val r = (2.2f + (i % 3) * 1.1f).dp.toPx() * (0.85f + 0.25f * twinkle)
                            drawCircle(
                                color = primary.copy(alpha = 0.24f * twinkle),
                                radius = r * 2.4f,
                                center = pos
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = 0.78f * twinkle),
                                radius = (r * 0.45f).coerceAtLeast(1.3f),
                                center = pos
                            )
                        }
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
