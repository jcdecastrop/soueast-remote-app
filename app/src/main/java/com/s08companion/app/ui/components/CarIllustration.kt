package com.s08companion.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import com.s08companion.app.ui.theme.S08

private const val W = 400f
private const val H = 170f

/**
 * Silueta lateral de un SUV mediano, dibujada a mano (no es una imagen del fabricante). Cambia
 * de color con el tema: carro claro sobre fondo oscuro y carro oscuro sobre fondo claro.
 */
@Composable
fun CarIllustration(modifier: Modifier = Modifier, lightsOn: Boolean = false) {
    val c = S08.colors
    Canvas(modifier.fillMaxWidth().aspectRatio(W / H)) {
        val k = size.width / W
        scale(k, k, pivot = Offset.Zero) {
            // Sombra en el piso
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Black.copy(alpha = if (c.isDark) 0.55f else 0.22f), Color.Transparent),
                    center = Offset(205f, 150f),
                    radius = 190f,
                ),
                topLeft = Offset(20f, 138f),
                size = Size(370f, 24f),
            )

            val body = Path().apply {
                moveTo(30f, 128f)
                cubicTo(22f, 120f, 22f, 100f, 26f, 88f)
                lineTo(34f, 70f)
                cubicTo(44f, 56f, 62f, 46f, 84f, 43f)
                lineTo(236f, 39f)
                cubicTo(262f, 39f, 280f, 46f, 300f, 62f)
                lineTo(318f, 74f)
                cubicTo(344f, 78f, 366f, 82f, 380f, 90f)
                cubicTo(390f, 96f, 392f, 112f, 388f, 124f)
                lineTo(384f, 128f)
                lineTo(350f, 128f)
                arcTo(Rect(Offset(318f, 128f), 31f), 0f, -180f, false)
                lineTo(124f, 128f)
                arcTo(Rect(Offset(93f, 128f), 31f), 0f, -180f, false)
                close()
            }
            drawPath(body, Brush.verticalGradient(listOf(c.carBody, c.carBody, c.carShade), startY = 40f, endY = 132f))

            // Ventanas
            val glass = Path().apply {
                moveTo(50f, 72f)
                cubicTo(58f, 60f, 70f, 53f, 88f, 51f)
                lineTo(234f, 48f)
                cubicTo(256f, 48f, 272f, 54f, 290f, 70f)
                lineTo(296f, 75f)
                lineTo(48f, 77f)
                close()
            }
            drawPath(glass, Brush.verticalGradient(listOf(c.carGlass.copy(alpha = 0.95f), c.carGlass), startY = 48f, endY = 77f))
            // Pilares
            drawLine(c.carBody, Offset(158f, 48f), Offset(156f, 78f), strokeWidth = 5f)
            drawLine(c.carBody, Offset(232f, 47f), Offset(236f, 77f), strokeWidth = 4f)

            // Línea de cintura y puertas
            drawLine(c.carShade.copy(alpha = 0.45f), Offset(40f, 92f), Offset(372f, 94f), strokeWidth = 1.5f)
            drawLine(c.carShade.copy(alpha = 0.35f), Offset(156f, 80f), Offset(152f, 126f), strokeWidth = 1.2f)
            drawLine(c.carShade.copy(alpha = 0.35f), Offset(238f, 80f), Offset(242f, 126f), strokeWidth = 1.2f)
            // Manijas
            drawLine(c.carShade.copy(alpha = 0.6f), Offset(170f, 98f), Offset(184f, 98f), strokeWidth = 2.5f, cap = StrokeCap.Round)
            drawLine(c.carShade.copy(alpha = 0.6f), Offset(252f, 98f), Offset(266f, 98f), strokeWidth = 2.5f, cap = StrokeCap.Round)
            // Barras de techo
            drawLine(c.carShade.copy(alpha = 0.7f), Offset(96f, 41f), Offset(226f, 38f), strokeWidth = 2.5f, cap = StrokeCap.Round)

            // Luces: barra delantera y trasera
            val head = if (lightsOn) Color(0xFFEAF4FF) else c.carShade.copy(alpha = 0.6f)
            drawLine(head, Offset(366f, 86f), Offset(386f, 94f), strokeWidth = 3.5f, cap = StrokeCap.Round)
            drawLine(Color(0xFFE5342B), Offset(27f, 84f), Offset(36f, 70f), strokeWidth = 3.5f, cap = StrokeCap.Round)

            // Ruedas
            for (x in listOf(93f, 318f)) wheel(Offset(x, 130f), c.isDark)
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.wheel(center: Offset, dark: Boolean) {
    drawCircle(Color(0xFF0E0F11), radius = 25f, center = center)
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0xFFB9BEC6), Color(0xFF5F646C)),
            center = center,
            radius = 17f,
        ),
        radius = 16.5f,
        center = center,
    )
    // Rayos
    for (i in 0 until 5) {
        val a = Math.toRadians(i * 72.0 - 90)
        drawLine(
            Color(0xFF2A2D32),
            center,
            Offset(center.x + 15f * kotlin.math.cos(a).toFloat(), center.y + 15f * kotlin.math.sin(a).toFloat()),
            strokeWidth = 3f,
        )
    }
    drawCircle(Color(0xFF1A1C1F), radius = 4f, center = center)
    drawCircle(
        if (dark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.08f),
        radius = 25f,
        center = center,
        style = Stroke(1f),
    )
}
