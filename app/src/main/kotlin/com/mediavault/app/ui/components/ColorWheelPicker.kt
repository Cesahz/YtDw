package com.mediavault.app.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Esfera / rueda de color HSV interactiva para personalizar el acento OLED en tiempo real.
 * Soporta toque directo y arrastre continuo con brillo optimizado para contraste sobre negro puro.
 */
@Composable
fun ColorWheelPicker(
    selectedColorArgb: Int,
    onColorSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    wheelSize: Dp = 188.dp
) {
    val latestOnSelected by rememberUpdatedState(onColorSelected)
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val hsv = remember(selectedColorArgb) {
        FloatArray(3).also { AndroidColor.colorToHSV(selectedColorArgb, it) }
    }
    val hueDeg = hsv[0]
    val saturation = hsv[1].coerceIn(0.18f, 1f)

    fun emitFromPoint(offset: Offset) {
        if (canvasSize.width <= 0 || canvasSize.height <= 0) return
        val cx = canvasSize.width / 2f
        val cy = canvasSize.height / 2f
        val radius = minOf(cx, cy) * 0.90f
        if (radius <= 0f) return
        val dx = offset.x - cx
        val dy = offset.y - cy
        val dist = hypot(dx, dy).coerceAtMost(radius)
        val angleRad = atan2(dy.toDouble(), dx.toDouble())
        val deg = ((Math.toDegrees(angleRad) + 360.0) % 360.0).toFloat()
        // Mantener saturación mínima y valor brillante para garantizar legibilidad OLED
        val sat = (dist / radius).coerceIn(0.22f, 1f)
        val argb = AndroidColor.HSVToColor(floatArrayOf(deg, sat, 0.98f))
        latestOnSelected(argb)
    }

    val spectrumColors = remember {
        listOf(
            Color(0xFFFF0000),
            Color(0xFFFFFF00),
            Color(0xFF00FF00),
            Color(0xFF00FFFF),
            Color(0xFF0000FF),
            Color(0xFFFF00FF),
            Color(0xFFFF0000)
        )
    }

    Box(
        modifier = modifier.size(wheelSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .aspectRatio(1f)
                .onSizeChanged { canvasSize = it }
                .pointerInput(Unit) {
                    detectTapGestures { pos -> emitFromPoint(pos) }
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { pos -> emitFromPoint(pos) },
                        onDrag = { change, _ ->
                            change.consume()
                            emitFromPoint(change.position)
                        }
                    )
                }
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = (size.minDimension / 2f) * 0.90f
            if (radius <= 0f) return@Canvas

            // Disco cromático completo de 360°
            drawCircle(
                brush = Brush.sweepGradient(colors = spectrumColors, center = center),
                radius = radius,
                center = center
            )

            // Difusión suave central para controlar saturación y dar volumen de esfera
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.82f),
                        Color.White.copy(alpha = 0.20f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )

            // Sombra sutil de esfera en el borde externo
            drawCircle(
                color = Color.White.copy(alpha = 0.20f),
                radius = radius,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Indicador táctil del color elegido
            val rad = hueDeg * (PI / 180.0)
            val thumbOffset = Offset(
                x = center.x + (cos(rad) * radius * saturation).toFloat(),
                y = center.y + (sin(rad) * radius * saturation).toFloat()
            )
            val thumbRadius = 11.dp.toPx()
            drawCircle(
                color = Color.Black.copy(alpha = 0.45f),
                radius = thumbRadius + 2.dp.toPx(),
                center = thumbOffset
            )
            drawCircle(
                color = Color(selectedColorArgb),
                radius = thumbRadius,
                center = thumbOffset
            )
            drawCircle(
                color = Color.White,
                radius = thumbRadius,
                center = thumbOffset,
                style = Stroke(width = 2.6.dp.toPx())
            )
        }
    }
}
