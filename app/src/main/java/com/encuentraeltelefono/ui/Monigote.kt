package com.encuentraeltelefono.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.encuentraeltelefono.game.Face
import com.encuentraeltelefono.game.Hat
import com.encuentraeltelefono.game.AUTO_ACCESSORY_COLOR
import com.encuentraeltelefono.game.LOOK_COLOR_COUNT
import com.encuentraeltelefono.game.Look
import com.encuentraeltelefono.game.Outfit
import kotlin.math.cos
import kotlin.math.sin

/** Colores disponibles para los monigotes. */
val MonigoteColors = listOf(
    Color(0xFFE8604C), // rojo coral
    Color(0xFFFFB627), // amarillo
    Color(0xFF4CAF50), // verde
    Color(0xFF2B8CE0), // azul
    Color(0xFF8E5BD6), // morado
    Color(0xFFEC6FAE), // rosa
    Color(0xFF26B5A8), // turquesa
    Color(0xFF8D6E63), // marrón
    Color(0xFFFF7A1A), // naranja
    Color(0xFF9CCC3D), // lima
    Color(0xFF3F51B5), // azul marino
    Color(0xFF78909C), // gris
).also { check(it.size == LOOK_COLOR_COUNT) }

fun Look.color(): Color = MonigoteColors[colorIndex.mod(MonigoteColors.size)]

/** El color elegido para un complemento, o null si va en automático. */
fun pieceColor(index: Int): Color? =
    index.takeIf { it != AUTO_ACCESSORY_COLOR }?.let { MonigoteColors[it.mod(MonigoteColors.size)] }

/** Color automático de los complementos (gorra, lazo, bufanda…): otro de la paleta que contraste con el cuerpo. */
fun Look.accentColor(): Color = MonigoteColors[(colorIndex + 5).mod(MonigoteColors.size)]

enum class Pose {
    /** Esperando, dando saltitos. */
    IDLE,
    /** Ya ha escondido su móvil. */
    READY,
    /** Su móvil está escondido y nadie lo ha encontrado aún. */
    HIDDEN,
    /** ¡Lo han encontrado! Salta de alegría. */
    FOUND,
    /** El que busca, con su lupa. */
    SEEKER,
    /** El que busca, con los ojos cerrados mientras los demás esconden. */
    SEEKER_WAITING,
    /** Sin conexión. */
    OFFLINE,
}

/** Monigote propio del juego, dibujado por código y animado. */
@Composable
fun Monigote(look: Look, pose: Pose, modifier: Modifier = Modifier, boxSize: Dp = 96.dp) {
    val transition = rememberInfiniteTransition(label = "monigote")
    val bounce by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(if (pose == Pose.FOUND) 350 else 900, easing = FastOutSlowInEasing),
            RepeatMode.Reverse,
        ),
        label = "bounce",
    )
    val jump = when (pose) {
        Pose.FOUND -> 0.16f
        Pose.IDLE, Pose.READY -> 0.04f
        Pose.SEEKER -> 0.02f
        else -> 0f
    }
    val layerAlpha = when (pose) {
        Pose.HIDDEN -> 0.45f
        Pose.OFFLINE -> 0.3f
        else -> 1f
    }
    val tilt = if (pose == Pose.SEEKER) (bounce - 0.5f) * 12f else 0f

    Box(modifier.size(boxSize), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = -bounce * jump * size.height
                    alpha = layerAlpha
                    rotationZ = tilt
                }
        ) {
            drawMonigote(look, pose)
        }
        if (pose == Pose.HIDDEN) {
            Text(
                "?",
                fontSize = (boxSize.value * 0.3f).sp,
                fontWeight = FontWeight.Black,
                color = Color(0xFF2B6CB0),
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
    }
}

private fun DrawScope.drawMonigote(look: Look, pose: Pose) {
    val w = size.width
    val h = size.height
    val color = look.color()
    val accent = look.accentColor()
    // Si el jugador ha elegido color para un complemento, también tiñe los que normalmente tienen el suyo
    val hatCustom = pieceColor(look.hatColor)
    val faceCustom = pieceColor(look.faceColor)
    val outfitCustom = pieceColor(look.outfitColor)
    val dark = lerp(color, Color.Black, 0.3f)
    val ink = Color(0xFF222222)
    val stroke = w * 0.035f

    // Pies
    drawOval(dark, topLeft = Offset(w * 0.28f, h * 0.84f), size = Size(w * 0.18f, h * 0.09f))
    drawOval(dark, topLeft = Offset(w * 0.54f, h * 0.84f), size = Size(w * 0.18f, h * 0.09f))

    // Brazos
    val leftHand = if (pose == Pose.FOUND) Offset(w * 0.08f, h * 0.34f) else Offset(w * 0.1f, h * 0.74f)
    val rightHand = when (pose) {
        Pose.FOUND -> Offset(w * 0.92f, h * 0.34f)
        Pose.SEEKER -> Offset(w * 0.84f, h * 0.5f)
        else -> Offset(w * 0.9f, h * 0.74f)
    }
    drawLine(dark, Offset(w * 0.26f, h * 0.6f), leftHand, strokeWidth = stroke * 1.6f, cap = StrokeCap.Round)
    drawLine(dark, Offset(w * 0.74f, h * 0.6f), rightHand, strokeWidth = stroke * 1.6f, cap = StrokeCap.Round)

    // Cuerpo
    val body = Path().apply {
        addRoundRect(
            RoundRect(w * 0.22f, h * 0.28f, w * 0.78f, h * 0.88f, CornerRadius(w * 0.28f, w * 0.28f))
        )
    }
    drawPath(body, color)
    if (look.outfit == Outfit.NADA) {
        drawOval(Color.White.copy(alpha = 0.25f), topLeft = Offset(w * 0.34f, h * 0.62f), size = Size(w * 0.32f, h * 0.18f))
    } else {
        clipPath(body) { drawOutfit(look.outfit, outfitCustom ?: accent, outfitCustom) }
        drawOutfitOutside(look.outfit, outfitCustom ?: accent)
    }

    // Ojos
    val eyeY = h * 0.46f
    val leftEye = w * 0.4f
    val rightEye = w * 0.6f
    val eyeR = w * 0.065f
    if (pose == Pose.SEEKER_WAITING || pose == Pose.HIDDEN) {
        for (x in listOf(leftEye, rightEye)) {
            drawArc(
                ink, 0f, 180f, false,
                topLeft = Offset(x - eyeR, eyeY - eyeR / 2),
                size = Size(eyeR * 2, eyeR),
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
    } else {
        val lookAside = if (pose == Pose.SEEKER) eyeR * 0.4f else 0f
        for (x in listOf(leftEye, rightEye)) {
            drawCircle(Color.White, eyeR, Offset(x, eyeY))
            drawCircle(ink, eyeR * 0.5f, Offset(x + lookAside, eyeY))
        }
    }

    // Boca
    if (pose == Pose.FOUND) {
        drawArc(ink, 0f, 180f, true, topLeft = Offset(w * 0.4f, h * 0.53f), size = Size(w * 0.2f, h * 0.14f))
    } else {
        drawArc(
            ink, 20f, 140f, false,
            topLeft = Offset(w * 0.42f, h * 0.52f),
            size = Size(w * 0.16f, h * 0.08f),
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
    }

    drawFace(look.face, leftEye, rightEye, eyeY, eyeR, stroke, ink, faceCustom)
    drawHat(look.hat, hatCustom ?: accent, stroke, ink, hatCustom)

    // Lupa del que busca
    if (pose == Pose.SEEKER) {
        val glass = Offset(w * 0.86f, h * 0.36f)
        val glassR = w * 0.1f
        drawLine(Color(0xFF6D4C41), Offset(w * 0.8f, h * 0.52f), Offset(w * 0.83f, h * 0.44f), strokeWidth = stroke * 1.8f, cap = StrokeCap.Round)
        drawCircle(Color(0xFFB3E5FC).copy(alpha = 0.6f), glassR, glass)
        drawCircle(ink, glassR, glass, style = Stroke(stroke * 1.2f))
    }
}

/** Lo que va dibujado sobre el cuerpo (recortado a la forma del cuerpo). */
private fun DrawScope.drawOutfit(outfit: Outfit, accent: Color, custom: Color?) {
    val w = size.width
    val h = size.height
    val white = custom ?: Color.White.copy(alpha = 0.4f)
    val bright = custom ?: Color.White.copy(alpha = 0.9f)
    when (outfit) {
        Outfit.NADA, Outfit.PAJARITA -> Unit
        Outfit.RAYAS -> {
            var y = h * 0.64f
            while (y < h * 0.9f) {
                drawRect(white, topLeft = Offset(0f, y), size = Size(w, h * 0.03f))
                y += h * 0.06f
            }
        }
        Outfit.LUNARES -> listOf(
            0.32f to 0.68f, 0.5f to 0.66f, 0.68f to 0.69f, 0.4f to 0.76f,
            0.6f to 0.77f, 0.3f to 0.84f, 0.5f to 0.85f, 0.7f to 0.84f,
        ).forEach { (x, y) -> drawCircle(white, w * 0.028f, Offset(w * x, h * y)) }
        Outfit.CORAZON -> {
            val c = Offset(w * 0.5f, h * 0.73f)
            val s = w * 0.075f
            val heart = Path().apply {
                moveTo(c.x, c.y + s)
                cubicTo(c.x - s * 1.6f, c.y - s * 0.1f, c.x - s * 0.9f, c.y - s * 1.3f, c.x, c.y - s * 0.4f)
                cubicTo(c.x + s * 0.9f, c.y - s * 1.3f, c.x + s * 1.6f, c.y - s * 0.1f, c.x, c.y + s)
                close()
            }
            drawPath(heart, bright)
        }
        Outfit.ESTRELLA -> {
            val c = Offset(w * 0.5f, h * 0.73f)
            val star = Path()
            for (i in 0 until 10) {
                val r = if (i % 2 == 0) w * 0.09f else w * 0.038f
                val angle = Math.toRadians(-90.0 + i * 36.0)
                val p = Offset(c.x + r * cos(angle).toFloat(), c.y + r * sin(angle).toFloat())
                if (i == 0) star.moveTo(p.x, p.y) else star.lineTo(p.x, p.y)
            }
            star.close()
            drawPath(star, bright)
        }
        Outfit.BUFANDA -> drawRect(accent, topLeft = Offset(0f, h * 0.585f), size = Size(w, h * 0.06f))
    }
}

/** La parte de la ropa que sobresale del cuerpo. */
private fun DrawScope.drawOutfitOutside(outfit: Outfit, accent: Color) {
    val w = size.width
    val h = size.height
    when (outfit) {
        Outfit.PAJARITA -> {
            val c = Offset(w * 0.5f, h * 0.68f)
            val bow = Path().apply {
                moveTo(c.x, c.y)
                lineTo(c.x - w * 0.1f, c.y - h * 0.04f)
                lineTo(c.x - w * 0.1f, c.y + h * 0.04f)
                close()
                moveTo(c.x, c.y)
                lineTo(c.x + w * 0.1f, c.y - h * 0.04f)
                lineTo(c.x + w * 0.1f, c.y + h * 0.04f)
                close()
            }
            drawPath(bow, accent)
            drawCircle(lerp(accent, Color.Black, 0.25f), w * 0.025f, c)
        }
        Outfit.BUFANDA -> drawRoundRect(
            lerp(accent, Color.Black, 0.12f),
            topLeft = Offset(w * 0.58f, h * 0.6f),
            size = Size(w * 0.09f, h * 0.16f),
            cornerRadius = CornerRadius(w * 0.02f, w * 0.02f),
        )
        else -> Unit
    }
}

private fun DrawScope.drawFace(face: Face, leftEye: Float, rightEye: Float, eyeY: Float, eyeR: Float, stroke: Float, ink: Color, custom: Color?) {
    val w = size.width
    val h = size.height
    val frame = custom ?: ink
    when (face) {
        Face.NADA -> Unit
        Face.GAFAS -> {
            for (x in listOf(leftEye, rightEye)) {
                drawCircle(frame, eyeR * 1.45f, Offset(x, eyeY), style = Stroke(stroke))
            }
            drawLine(frame, Offset(leftEye + eyeR * 1.45f, eyeY), Offset(rightEye - eyeR * 1.45f, eyeY), strokeWidth = stroke)
        }
        Face.GAFAS_SOL -> {
            for (x in listOf(leftEye, rightEye)) {
                drawRoundRect(
                    frame,
                    topLeft = Offset(x - eyeR * 1.5f, eyeY - eyeR * 1.05f),
                    size = Size(eyeR * 3f, eyeR * 2.1f),
                    cornerRadius = CornerRadius(eyeR * 0.9f, eyeR * 0.9f),
                )
                // Brillo del cristal
                drawLine(
                    Color.White.copy(alpha = 0.6f),
                    Offset(x - eyeR * 0.9f, eyeY - eyeR * 0.3f),
                    Offset(x - eyeR * 0.4f, eyeY - eyeR * 0.75f),
                    strokeWidth = stroke * 0.6f,
                    cap = StrokeCap.Round,
                )
            }
            drawLine(frame, Offset(leftEye + eyeR * 1.4f, eyeY - eyeR * 0.4f), Offset(rightEye - eyeR * 1.4f, eyeY - eyeR * 0.4f), strokeWidth = stroke)
        }
        Face.PARCHE -> {
            drawLine(ink, Offset(w * 0.23f, h * 0.36f), Offset(w * 0.77f, h * 0.43f), strokeWidth = stroke * 0.7f)
            drawOval(ink, topLeft = Offset(rightEye - eyeR * 1.35f, eyeY - eyeR * 1.2f), size = Size(eyeR * 2.7f, eyeR * 2.4f))
        }
        Face.BIGOTE -> {
            val brown = custom ?: Color(0xFF4E342E)
            drawOval(brown, topLeft = Offset(w * 0.37f, h * 0.51f), size = Size(w * 0.14f, h * 0.045f))
            drawOval(brown, topLeft = Offset(w * 0.49f, h * 0.51f), size = Size(w * 0.14f, h * 0.045f))
        }
        Face.COLORETES -> for (x in listOf(0.31f, 0.69f)) {
            drawCircle((custom ?: Color(0xFFFF6F91)).copy(alpha = 0.55f), w * 0.05f, Offset(w * x, h * 0.54f))
        }
        Face.PECAS -> for (side in listOf(-1f, 1f)) {
            listOf(0f to 0f, 0.045f to 0.015f, 0.02f to 0.04f).forEach { (dx, dy) ->
                drawCircle(
                    (custom ?: Color(0xFF6D4C41)).copy(alpha = 0.7f),
                    w * 0.012f,
                    Offset(w * (0.5f + side * (0.19f + dx)), h * (0.52f + dy)),
                )
            }
        }
    }
}

private fun DrawScope.drawHat(hat: Hat, accent: Color, stroke: Float, ink: Color, custom: Color?) {
    val w = size.width
    val h = size.height
    when (hat) {
        Hat.NADA -> Unit
        Hat.GORRO -> {
            val wool = custom ?: Color(0xFF37474F)
            drawArc(wool, 180f, 180f, true, topLeft = Offset(w * 0.27f, h * 0.18f), size = Size(w * 0.46f, h * 0.22f))
            drawRoundRect(
                Color(0xFFECEFF1),
                topLeft = Offset(w * 0.26f, h * 0.27f),
                size = Size(w * 0.48f, h * 0.05f),
                cornerRadius = CornerRadius(w * 0.03f, w * 0.03f),
            )
            drawCircle(Color(0xFFECEFF1), w * 0.045f, Offset(w * 0.5f, h * 0.17f))
        }
        Hat.GORRA -> {
            drawArc(accent, 180f, 180f, true, topLeft = Offset(w * 0.27f, h * 0.17f), size = Size(w * 0.46f, h * 0.24f))
            drawRoundRect(
                lerp(accent, Color.Black, 0.2f),
                topLeft = Offset(w * 0.46f, h * 0.265f),
                size = Size(w * 0.38f, h * 0.045f),
                cornerRadius = CornerRadius(w * 0.03f, w * 0.03f),
            )
            drawCircle(lerp(accent, Color.Black, 0.2f), w * 0.025f, Offset(w * 0.5f, h * 0.17f))
        }
        Hat.CHISTERA -> {
            val black = Color(0xFF212121)
            drawRect(black, topLeft = Offset(w * 0.34f, h * 0.06f), size = Size(w * 0.32f, h * 0.23f))
            drawRect(accent, topLeft = Offset(w * 0.34f, h * 0.22f), size = Size(w * 0.32f, h * 0.04f))
            drawRoundRect(
                black,
                topLeft = Offset(w * 0.24f, h * 0.27f),
                size = Size(w * 0.52f, h * 0.04f),
                cornerRadius = CornerRadius(w * 0.02f, w * 0.02f),
            )
        }
        Hat.CORONA -> {
            val crown = Path().apply {
                moveTo(w * 0.32f, h * 0.31f)
                lineTo(w * 0.32f, h * 0.15f)
                lineTo(w * 0.41f, h * 0.23f)
                lineTo(w * 0.5f, h * 0.11f)
                lineTo(w * 0.59f, h * 0.23f)
                lineTo(w * 0.68f, h * 0.15f)
                lineTo(w * 0.68f, h * 0.31f)
                close()
            }
            drawPath(crown, custom ?: Color(0xFFFFD34E))
            drawCircle(Color(0xFFE53935), w * 0.022f, Offset(w * 0.5f, h * 0.26f))
        }
        Hat.LAZO -> {
            val c = Offset(w * 0.64f, h * 0.27f)
            val bow = Path().apply {
                moveTo(c.x, c.y)
                lineTo(c.x - w * 0.13f, c.y - h * 0.08f)
                lineTo(c.x - w * 0.11f, c.y + h * 0.05f)
                close()
                moveTo(c.x, c.y)
                lineTo(c.x + w * 0.13f, c.y - h * 0.08f)
                lineTo(c.x + w * 0.11f, c.y + h * 0.05f)
                close()
            }
            drawPath(bow, accent)
            drawCircle(lerp(accent, Color.Black, 0.25f), w * 0.03f, c)
        }
        Hat.CUERNOS -> {
            val red = custom ?: Color(0xFFC62828)
            val horns = Path().apply {
                moveTo(w * 0.31f, h * 0.33f)
                quadraticTo(w * 0.24f, h * 0.22f, w * 0.29f, h * 0.14f)
                quadraticTo(w * 0.36f, h * 0.24f, w * 0.41f, h * 0.29f)
                close()
                moveTo(w * 0.69f, h * 0.33f)
                quadraticTo(w * 0.76f, h * 0.22f, w * 0.71f, h * 0.14f)
                quadraticTo(w * 0.64f, h * 0.24f, w * 0.59f, h * 0.29f)
                close()
            }
            drawPath(horns, red)
        }
        Hat.ANTENA -> {
            drawLine(ink, Offset(w * 0.5f, h * 0.29f), Offset(w * 0.5f, h * 0.13f), strokeWidth = stroke)
            drawCircle(custom ?: Color(0xFFFF5252), w * 0.05f, Offset(w * 0.5f, h * 0.11f))
        }
        Hat.AURICULARES -> {
            val grey = Color(0xFF424242)
            drawArc(
                grey, 180f, 180f, false,
                topLeft = Offset(w * 0.19f, h * 0.17f),
                size = Size(w * 0.62f, h * 0.5f),
                style = Stroke(stroke * 1.5f),
            )
            for (x in listOf(0.13f, 0.75f)) {
                drawRoundRect(
                    accent,
                    topLeft = Offset(w * x, h * 0.36f),
                    size = Size(w * 0.12f, h * 0.17f),
                    cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
                )
            }
        }
    }
}
