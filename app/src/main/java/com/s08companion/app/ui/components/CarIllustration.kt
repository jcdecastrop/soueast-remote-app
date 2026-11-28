package com.s08companion.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import com.s08companion.app.ui.theme.S08
import kotlin.math.cos
import kotlin.math.sin

private const val W = 400f
private const val H = 172f

/** Colores de la pintura del carro. Negro por defecto (el S08 DM del dueño). */
data class CarPaint(val top: Color, val bottom: Color, val highlight: Color)

private val BlackPaint = CarPaint(top = Color(0xFF2B2E33), bottom = Color(0xFF0C0D0F), highlight = Color.White)

/**
 * Vista lateral de un SUV mediano de 7 puestos con las proporciones del Soueast S08 DM
 * (4.810 mm de largo, 1.705 mm de alto, 2.820 mm entre ejes, rines de 20"): frente vertical, capó
 * plano, techo largo y recto con barras, pilares negros y portón casi vertical. Dibujada a mano en
 * código; no usa fotos ni logos del fabricante.
 *
 * Escala: 1 unidad ≈ 13 mm. El carro va de x = 15 a x = 385 y el piso está en y = 152.
 */
@Composable
fun CarIllustration(modifier: Modifier = Modifier, lightsOn: Boolean = false, paint: CarPaint = BlackPaint) {
    val c = S08.colors
    Canvas(modifier.fillMaxWidth().aspectRatio(W / H)) {
        val k = size.width / W
        scale(k, k, pivot = Offset.Zero) {
            drawCar(paint, c.isDark, lightsOn)
        }
    }
}

private val rearWheel = Offset(95f, 123.5f)
private val frontWheel = Offset(312f, 123.5f)
private const val TIRE_R = 28.5f
private const val ARCH_R = 33f
private const val SILL_Y = 136f

private fun bodyPath() = Path().apply {
    // Parachoques trasero y portón casi vertical
    moveTo(20f, 134f)
    cubicTo(15f, 130f, 14f, 118f, 15f, 108f)
    lineTo(18f, 62f)
    cubicTo(20f, 46f, 25f, 32f, 36f, 27f)
    // Techo largo y recto
    lineTo(246f, 24f)
    // Parabrisas
    cubicTo(256f, 24f, 262f, 27f, 270f, 34f)
    lineTo(306f, 62f)
    // Capó plano y frente vertical
    cubicTo(330f, 64f, 360f, 67f, 377f, 71f)
    cubicTo(384f, 73f, 386f, 78f, 386.5f, 86f)
    lineTo(387f, 120f)
    cubicTo(387f, 128f, 384f, 134f, 378f, SILL_Y)
    // Pasarruedas delantero
    val a = Math.toDegrees(kotlin.math.asin(((SILL_Y - frontWheel.y) / ARCH_R).toDouble())).toFloat()
    lineTo(frontWheel.x + ARCH_R * cos(Math.toRadians(a.toDouble())).toFloat(), SILL_Y)
    arcTo(Rect(frontWheel, ARCH_R), a, -(180f + 2 * a), false)
    // Estribo
    lineTo(rearWheel.x + ARCH_R * cos(Math.toRadians(a.toDouble())).toFloat(), SILL_Y)
    arcTo(Rect(rearWheel, ARCH_R), a, -(180f + 2 * a), false)
    lineTo(28f, SILL_Y)
    close()
}

private fun glassPath() = Path().apply {
    moveTo(28f, 69f)
    lineTo(32f, 45f)
    cubicTo(34f, 38f, 38f, 33f, 46f, 32f)
    lineTo(244f, 30f)
    cubicTo(252f, 30f, 257f, 32f, 263f, 37f)
    lineTo(296f, 64f)
    lineTo(27f, 69f)
    close()
}

private fun DrawScope.drawCar(paint: CarPaint, dark: Boolean, lightsOn: Boolean) {
    val hl = paint.highlight

    // Sombra en el piso
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(Color.Black.copy(alpha = if (dark) 0.75f else 0.28f), Color.Transparent),
            center = Offset(200f, 153f),
            radius = 200f,
        ),
        topLeft = Offset(4f, 141f),
        size = Size(392f, 22f),
    )

    // Barras de techo
    drawRoundRect(
        color = Color(0xFF15161A),
        topLeft = Offset(58f, 18.5f),
        size = Size(178f, 4.5f),
        cornerRadius = CornerRadius(2f),
    )
    drawLine(hl.copy(alpha = if (dark) 0.25f else 0.18f), Offset(60f, 19f), Offset(234f, 19f), strokeWidth = 0.8f)
    for (x in listOf(66f, 228f)) drawRect(Color(0xFF15161A), Offset(x - 3f, 21f), Size(6f, 4f))

    // Interior oscuro de los pasarruedas (se ve por el hueco entre la llanta y la carrocería)
    for (w in listOf(rearWheel, frontWheel)) drawCircle(Color(0xFF060607), radius = ARCH_R - 0.5f, center = w)

    // Carrocería negra con degradado
    val body = bodyPath()
    drawPath(body, Brush.verticalGradient(listOf(paint.top, paint.top, paint.bottom), startY = 24f, endY = 136f))

    clipPath(body) {
        // Reflejo largo del hombro (le da volumen a la pintura negra)
        drawRect(
            Brush.verticalGradient(
                listOf(Color.Transparent, hl.copy(alpha = if (dark) 0.16f else 0.10f), Color.Transparent),
                startY = 70f,
                endY = 86f,
            ),
            topLeft = Offset(0f, 70f),
            size = Size(W, 16f),
        )
        // Reflejo del capó
        drawLine(hl.copy(alpha = if (dark) 0.22f else 0.14f), Offset(312f, 65f), Offset(376f, 71f), strokeWidth = 1.2f)
        // Moldura inferior negra mate (plásticos del estribo y pasarruedas)
        drawRect(Color(0xFF08090A), Offset(0f, 124f), Size(W, 14f))
        drawCircle(Color(0xFF08090A), radius = ARCH_R + 3.5f, center = frontWheel, style = Stroke(5f))
        drawCircle(Color(0xFF08090A), radius = ARCH_R + 3.5f, center = rearWheel, style = Stroke(5f))
        // Pliegue inferior de las puertas
        drawLine(hl.copy(alpha = if (dark) 0.10f else 0.07f), Offset(128f, 112f), Offset(282f, 111f), strokeWidth = 1f)
    }

    // Ventanas oscuras con pilares negros (techo "flotante")
    val glass = glassPath()
    drawPath(glass, Color(0xFF07080A))
    clipPath(glass) {
        // Reflejo diagonal del vidrio
        val streak = Path().apply {
            moveTo(120f, 30f); lineTo(150f, 30f); lineTo(118f, 70f); lineTo(88f, 70f); close()
        }
        drawPath(streak, hl.copy(alpha = if (dark) 0.07f else 0.10f))
        val streak2 = Path().apply {
            moveTo(205f, 30f); lineTo(218f, 30f); lineTo(190f, 70f); lineTo(177f, 70f); close()
        }
        drawPath(streak2, hl.copy(alpha = if (dark) 0.05f else 0.08f))
        drawRect(
            Brush.verticalGradient(listOf(hl.copy(alpha = if (dark) 0.10f else 0.16f), Color.Transparent), startY = 30f, endY = 52f),
            topLeft = Offset(0f, 30f),
            size = Size(W, 22f),
        )
    }
    // Pilares B y C, y marco del cristal trasero
    drawLine(Color(0xFF040405), Offset(181f, 30f), Offset(179f, 68f), strokeWidth = 6f)
    drawLine(Color(0xFF040405), Offset(112f, 31f), Offset(106f, 69f), strokeWidth = 5f)
    // Moldura cromada fina en la base de los vidrios
    drawLine(hl.copy(alpha = if (dark) 0.35f else 0.45f), Offset(28f, 69.5f), Offset(296f, 64.5f), strokeWidth = 0.9f)

    // Espejo lateral
    val mirror = Path().apply {
        moveTo(296f, 60f); lineTo(309f, 58f); cubicTo(314f, 58f, 315f, 66f, 309f, 67f); lineTo(298f, 68f); close()
    }
    drawPath(mirror, paint.top)
    drawLine(hl.copy(alpha = 0.18f), Offset(298f, 59.5f), Offset(310f, 58.5f), strokeWidth = 0.8f)

    // Cortes de puertas
    val seam = Color.Black.copy(alpha = 0.85f)
    drawLine(seam, Offset(179f, 70f), Offset(178f, 132f), strokeWidth = 1.1f)
    drawLine(seam, Offset(298f, 66f), Offset(297f, 104f), strokeWidth = 1.1f)
    drawLine(seam, Offset(106f, 70f), Offset(124f, 100f), strokeWidth = 1.1f)
    // Manijas semiocultas
    for (x in listOf(148f, 252f)) {
        drawLine(Color.Black, Offset(x, 81f), Offset(x + 15f, 81f), strokeWidth = 2.2f, cap = StrokeCap.Round)
        drawLine(hl.copy(alpha = 0.22f), Offset(x, 79.8f), Offset(x + 15f, 79.8f), strokeWidth = 0.6f)
    }

    // Faro: luz de día en forma de C en la esquina del frente
    val drl = if (lightsOn) Color(0xFFEAF4FF) else hl.copy(alpha = if (dark) 0.35f else 0.30f)
    val cPath = Path().apply {
        moveTo(372f, 73f); lineTo(384f, 76f); lineTo(385.5f, 92f); lineTo(378f, 93f)
    }
    drawPath(cPath, drl, style = Stroke(2.2f, cap = StrokeCap.Round))
    if (lightsOn) {
        drawCircle(
            Brush.radialGradient(listOf(Color(0x66EAF4FF), Color.Transparent), center = Offset(386f, 84f), radius = 18f),
            radius = 18f,
            center = Offset(386f, 84f),
        )
    }
    // Rejilla negra brillante (asoma en el frente)
    for (i in 0 until 4) drawLine(hl.copy(alpha = 0.12f), Offset(383f, 100f + i * 5f), Offset(387f, 100f + i * 5f), strokeWidth = 0.8f)
    // Calavera trasera horizontal
    drawLine(Color(0xFFE5342B), Offset(18f, 64f), Offset(31f, 64.5f), strokeWidth = 3f, cap = StrokeCap.Round)
    if (lightsOn) {
        drawCircle(
            Brush.radialGradient(listOf(Color(0x55E5342B), Color.Transparent), center = Offset(18f, 64f), radius = 12f),
            radius = 12f,
            center = Offset(18f, 64f),
        )
    }

    // Contorno tenue para que el carro negro se separe del fondo
    drawPath(body, hl.copy(alpha = if (dark) 0.14f else 0.0f), style = Stroke(0.9f))

    // Rines de 20" de varios rayos
    wheel(rearWheel, dark)
    wheel(frontWheel, dark)
}

private fun DrawScope.wheel(center: Offset, dark: Boolean) {
    // Llanta
    drawCircle(Color(0xFF0B0B0C), radius = TIRE_R, center = center)
    drawCircle(Color.White.copy(alpha = if (dark) 0.07f else 0.05f), radius = TIRE_R - 1f, center = center, style = Stroke(1f))
    // Rin
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFF3A3E45), Color(0xFF1B1D21)), center = center, radius = 20f),
        radius = 20f,
        center = center,
    )
    // 10 rayos de dos tonos (cara pulida y lado oscuro)
    for (i in 0 until 10) {
        val a = Math.toRadians(i * 36.0 - 90)
        val tip = Offset(center.x + 19f * cos(a).toFloat(), center.y + 19f * sin(a).toFloat())
        val base = Offset(center.x + 5f * cos(a).toFloat(), center.y + 5f * sin(a).toFloat())
        drawLine(Color(0xFFC3C8CF), base, tip, strokeWidth = 2.6f)
        val a2 = a + Math.toRadians(5.0)
        drawLine(
            Color(0xFF15171A),
            Offset(center.x + 6f * cos(a2).toFloat(), center.y + 6f * sin(a2).toFloat()),
            Offset(center.x + 19f * cos(a2).toFloat(), center.y + 19f * sin(a2).toFloat()),
            strokeWidth = 1.4f,
        )
    }
    drawCircle(Color(0xFF8C9199), radius = 20f, center = center, style = Stroke(1.2f))
    drawCircle(Color(0xFF1A1C1F), radius = 5f, center = center)
    drawCircle(Color(0xFF9BA1A9), radius = 2f, center = center)
}
