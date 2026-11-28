package com.s08companion.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.s08companion.app.ui.theme.S08

private const val W = 400f
private const val H = 300f

/** Colores de la pintura. Negro por defecto: el S08 DM del dueño. */
data class CarPaint(val top: Color, val bottom: Color)

private val BlackPaint = CarPaint(top = Color(0xFF3A3D43), bottom = Color(0xFF0E0F11))

private val ChromeLight = Color(0xFFEEF1F4)
private val ChromeDark = Color(0xFF8E949C)
private val Gloss = Color(0xFF050506)

/**
 * Soueast S08 DM visto de frente, en negro. Rasgos del carro real: parrilla grande y trapezoidal
 * con barras cromadas horizontales gruesas, faros verticales y angostos pegados a la parrilla con
 * luz de día en forma de "L" que se une a la barra cromada superior, capó alto y plano, toma
 * inferior ancha con labio cromado, tomas laterales en "C", barras de techo y placa "S08 DM".
 * Proporciones de 1.930 mm de ancho por 1.705 mm de alto. Dibujado en código; no usa fotos ni el
 * logo de la marca.
 */
@Composable
fun CarIllustration(modifier: Modifier = Modifier, lightsOn: Boolean = false, paint: CarPaint = BlackPaint) {
    val dark = S08.colors.isDark
    val measurer = rememberTextMeasurer()
    Canvas(modifier.fillMaxWidth().aspectRatio(W / H)) {
        val k = size.width / W
        scale(k, k, pivot = Offset.Zero) {
            drawFront(paint, dark, lightsOn, measurer)
        }
    }
}

/** Espeja una coordenada x respecto al centro del carro. */
private fun m(x: Float) = W - x

private fun bodyPath() = Path().apply {
    moveTo(200f, 27f)
    lineTo(296f, 27f)
    quadraticTo(305f, 27f, 307f, 36f)
    lineTo(320f, 88f)
    quadraticTo(340f, 90f, 346f, 98f)
    lineTo(350f, 112f)
    lineTo(351f, 212f)
    quadraticTo(351f, 246f, 342f, 254f)
    lineTo(58f, 254f)
    quadraticTo(49f, 246f, 49f, 212f)
    lineTo(50f, 112f)
    lineTo(54f, 98f)
    quadraticTo(60f, 90f, 80f, 88f)
    lineTo(93f, 36f)
    quadraticTo(95f, 27f, 104f, 27f)
    close()
}

private fun windshieldPath() = Path().apply {
    moveTo(106f, 38f)
    lineTo(294f, 38f)
    quadraticTo(299f, 38f, 300f, 43f)
    lineTo(311f, 88f)
    lineTo(89f, 88f)
    lineTo(100f, 43f)
    quadraticTo(101f, 38f, 106f, 38f)
    close()
}

/** Parrilla trapezoidal: más ancha arriba, esquinas inferiores redondeadas. */
private fun grillePath() = Path().apply {
    moveTo(122f, 117f)
    lineTo(278f, 117f)
    lineTo(270f, 206f)
    quadraticTo(268f, 222f, 252f, 222f)
    lineTo(148f, 222f)
    quadraticTo(132f, 222f, 130f, 206f)
    close()
}

/** Faro izquierdo (visto de frente), vertical y angosto; el derecho se dibuja espejado. */
private fun headlampPath() = Path().apply {
    moveTo(66f, 111f)
    lineTo(118f, 111f)
    lineTo(118f, 166f)
    quadraticTo(118f, 174f, 110f, 174f)
    lineTo(80f, 174f)
    quadraticTo(70f, 173f, 68f, 162f)
    lineTo(64f, 120f)
    quadraticTo(63f, 111f, 66f, 111f)
    close()
}

/** Toma lateral en forma de "C" en la esquina del parachoques. */
private fun ventPath() = Path().apply {
    moveTo(78f, 190f)
    lineTo(70f, 190f)
    quadraticTo(62f, 192f, 62f, 204f)
    lineTo(62f, 236f)
    quadraticTo(63f, 245f, 76f, 245f)
    lineTo(96f, 245f)
    lineTo(96f, 237f)
    lineTo(80f, 237f)
    quadraticTo(71f, 237f, 71f, 228f)
    lineTo(71f, 203f)
    quadraticTo(71f, 197f, 78f, 197f)
    close()
}

private fun mirrorPath() = Path().apply {
    moveTo(52f, 86f)
    lineTo(30f, 83f)
    quadraticTo(20f, 83f, 20f, 93f)
    quadraticTo(21f, 103f, 31f, 104f)
    lineTo(53f, 104f)
    close()
}

private fun DrawScope.drawFront(paint: CarPaint, dark: Boolean, lightsOn: Boolean, measurer: TextMeasurer) {
    val shine = if (dark) 1f else 0.8f

    // Sombra en el piso
    drawOval(
        Brush.radialGradient(
            listOf(Color.Black.copy(alpha = if (dark) 0.8f else 0.3f), Color.Transparent),
            center = Offset(200f, 281f),
            radius = 190f,
        ),
        topLeft = Offset(20f, 270f),
        size = Size(360f, 24f),
    )

    // Llantas (asoman poco bajo la carrocería)
    for (x in listOf(60f, m(98f))) {
        drawRoundRect(Color(0xFF0A0A0B), Offset(x, 220f), Size(38f, 62f), CornerRadius(10f))
        for (i in 0 until 3) {
            drawLine(Color.White.copy(alpha = 0.05f), Offset(x + 5f, 262f + i * 6f), Offset(x + 33f, 262f + i * 6f), strokeWidth = 1f)
        }
    }

    // Barras de techo
    for (x in listOf(100f, m(124f))) {
        drawRoundRect(
            Brush.verticalGradient(listOf(ChromeLight, ChromeDark), startY = 19f, endY = 28f),
            Offset(x, 19f), Size(24f, 9f), CornerRadius(3f),
        )
    }

    // Espejos: carcasa del color del carro y base negra
    for (mirror in listOf(false, true)) {
        withMirror(mirror) {
            drawPath(mirrorPath(), Brush.verticalGradient(listOf(paint.top, paint.bottom), startY = 83f, endY = 104f))
            drawLine(Color.White.copy(alpha = 0.22f * shine), Offset(30f, 84.5f), Offset(51f, 87f), strokeWidth = 1f)
            drawLine(Gloss, Offset(53f, 100f), Offset(78f, 92f), strokeWidth = 5f, cap = StrokeCap.Round)
        }
    }

    // Carrocería negra
    val body = bodyPath()
    drawPath(body, Brush.verticalGradient(listOf(paint.top, paint.bottom, paint.bottom), startY = 27f, endY = 254f))

    clipPath(body) {
        // Techo un poco más claro y reflejo del capó
        drawRect(
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.12f * shine), Color.Transparent), startY = 27f, endY = 40f),
            Offset(0f, 27f), Size(W, 13f),
        )
        drawRect(
            Brush.verticalGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = 0.10f * shine), Color.Transparent),
                startY = 88f, endY = 108f,
            ),
            Offset(0f, 88f), Size(W, 20f),
        )
        // Guardafangos: reflejos verticales en los costados
        for (x in listOf(52f, m(60f))) {
            drawRect(
                Brush.horizontalGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = 0.10f * shine), Color.Transparent),
                    startX = x, endX = x + 8f,
                ),
                Offset(x, 110f), Size(8f, 80f),
            )
        }
        // Moldura negra mate en las esquinas inferiores (pasarruedas) y bajo el parachoques
        for (x in listOf(40f, m(60f))) drawRect(Color(0xFF070708), Offset(x, 214f), Size(20f, 44f))
        drawRect(Color(0xFF070708), Offset(0f, 251f), Size(W, 6f))
    }

    // Parabrisas con pilares negros
    val glass = windshieldPath()
    drawPath(glass, Gloss)
    clipPath(glass) {
        drawRect(
            Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) 0.10f else 0.18f), Color.Transparent), startY = 38f, endY = 70f),
            Offset(0f, 38f), Size(W, 32f),
        )
        val streak = Path().apply { moveTo(150f, 38f); lineTo(185f, 38f); lineTo(150f, 88f); lineTo(115f, 88f); close() }
        drawPath(streak, Color.White.copy(alpha = if (dark) 0.06f else 0.10f))
        // Retrovisor interior
        drawRoundRect(Color(0xFF15161A), Offset(188f, 41f), Size(24f, 7f), CornerRadius(3f))
    }
    // Limpiaparabrisas y borde del capó
    drawLine(Color(0xFF16171A), Offset(108f, 87f), Offset(190f, 84f), strokeWidth = 1.6f)
    drawLine(Color(0xFF16171A), Offset(210f, 84f), Offset(292f, 87f), strokeWidth = 1.6f)
    drawLine(Color.White.copy(alpha = 0.28f * shine), Offset(58f, 106f), Offset(342f, 106f), strokeWidth = 1.1f)
    // Nervios del capó
    drawLine(Color.White.copy(alpha = 0.10f * shine), Offset(150f, 92f), Offset(146f, 105f), strokeWidth = 1f)
    drawLine(Color.White.copy(alpha = 0.10f * shine), Offset(250f, 92f), Offset(254f, 105f), strokeWidth = 1f)

    // Faros verticales con luz de día en "L"
    val drl = if (lightsOn) Color(0xFFF2F8FF) else Color(0xFFC9CED5)
    for (mirror in listOf(false, true)) {
        withMirror(mirror) {
            val lamp = headlampPath()
            drawPath(lamp, Color(0xFF0B0C0E))
            clipPath(lamp) {
                drawRect(
                    Brush.verticalGradient(listOf(Color(0xFF2A2E35), Color(0xFF0B0C0E)), startY = 111f, endY = 174f),
                    Offset(60f, 111f), Size(60f, 64f),
                )
            }
            // Dos módulos de luz, uno sobre otro
            for (y in listOf(124f, 146f)) {
                drawRoundRect(
                    if (lightsOn) {
                        Brush.radialGradient(listOf(Color.White, Color(0xFF9FB4CC)), center = Offset(94f, y + 8f), radius = 12f)
                    } else {
                        Brush.radialGradient(listOf(Color(0xFF8C939C), Color(0xFF2B2F35)), center = Offset(94f, y + 8f), radius = 12f)
                    },
                    Offset(82f, y), Size(24f, 16f), CornerRadius(4f),
                )
            }
            // Luz de día: arriba, baja por el borde junto a la parrilla y dobla hacia afuera
            val l = Path().apply {
                moveTo(62f, 112.5f); lineTo(116.5f, 112.5f); lineTo(116.5f, 166f)
                quadraticTo(116.5f, 172f, 108f, 172f); lineTo(98f, 172f)
            }
            if (lightsOn) {
                drawPath(l, Color(0x55E6F2FF), style = Stroke(9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            drawPath(l, drl, style = Stroke(2.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }

    // Parrilla: fondo negro brillante con barras cromadas horizontales gruesas
    val grille = grillePath()
    drawPath(grille, Gloss)
    clipPath(grille) {
        for (i in 0 until 8) {
            val y = 123f + i * 12.4f
            drawRoundRect(
                Brush.verticalGradient(listOf(ChromeLight, ChromeDark), startY = y, endY = y + 7.5f),
                Offset(118f, y), Size(164f, 7.5f), CornerRadius(3.7f),
            )
        }
    }
    drawPath(grille, ChromeDark, style = Stroke(1.6f))
    // Barra cromada superior que une los dos faros
    drawRoundRect(
        Brush.verticalGradient(listOf(ChromeLight, ChromeDark), startY = 111f, endY = 119f),
        Offset(114f, 111f), Size(172f, 8f), CornerRadius(4f),
    )

    // Placa "S08 DM"
    drawRoundRect(Color(0xFF101114), Offset(163f, 193f), Size(74f, 25f), CornerRadius(3f))
    drawRoundRect(Color(0xFFB9BEC5), Offset(163f, 193f), Size(74f, 25f), CornerRadius(3f), style = Stroke(1.2f))
    val label = measurer.measure(
        "S08 DM",
        TextStyle(
            color = Color(0xFFF2F4F6),
            fontSize = (13f / density / fontScale).sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = (0.5f / density / fontScale).sp,
        ),
    )
    drawText(label, topLeft = Offset(200f - label.size.width / 2f, 205.5f - label.size.height / 2f))

    // Toma inferior ancha con lamas y labio cromado
    drawRoundRect(Gloss, Offset(96f, 228f), Size(208f, 17f), CornerRadius(5f))
    for (i in 0 until 3) drawLine(Color(0xFF2A2D32), Offset(102f, 232f + i * 4.5f), Offset(298f, 232f + i * 4.5f), strokeWidth = 1.4f)
    drawLine(ChromeLight.copy(alpha = 0.9f), Offset(100f, 249f), Offset(300f, 249f), strokeWidth = 2.4f, cap = StrokeCap.Round)
    // Tomas laterales en "C" con un filo cromado
    for (mirror in listOf(false, true)) {
        withMirror(mirror) {
            drawPath(ventPath(), Gloss)
            drawLine(Color(0xFFB9BEC5).copy(alpha = 0.55f), Offset(66.5f, 203f), Offset(66.5f, 232f), strokeWidth = 1.2f)
        }
    }

    // Contorno tenue para separar el carro negro del fondo oscuro
    if (dark) drawPath(body, Color.White.copy(alpha = 0.16f), style = Stroke(1f))
}

/** Dibuja [block] tal cual, o espejado respecto al centro del carro. */
private inline fun DrawScope.withMirror(mirror: Boolean, block: DrawScope.() -> Unit) {
    if (!mirror) {
        block()
    } else {
        translate(W, 0f) { scale(-1f, 1f, pivot = Offset.Zero) { block() } }
    }
}
