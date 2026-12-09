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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.encuentraeltelefono.game.Hat
import com.encuentraeltelefono.game.Look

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
)

fun Look.color(): Color = MonigoteColors[colorIndex.mod(MonigoteColors.size)]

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
            drawMonigote(look.color(), look.hat, pose)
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

private fun DrawScope.drawMonigote(color: Color, hat: Hat, pose: Pose) {
    val w = size.width
    val h = size.height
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
    drawRoundRect(
        color,
        topLeft = Offset(w * 0.22f, h * 0.28f),
        size = Size(w * 0.56f, h * 0.6f),
        cornerRadius = CornerRadius(w * 0.28f, w * 0.28f),
    )
    drawOval(Color.White.copy(alpha = 0.25f), topLeft = Offset(w * 0.34f, h * 0.62f), size = Size(w * 0.32f, h * 0.18f))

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

    // Complemento
    when (hat) {
        Hat.NADA -> Unit
        Hat.GORRO -> {
            val wool = Color(0xFF37474F)
            drawArc(wool, 180f, 180f, true, topLeft = Offset(w * 0.27f, h * 0.18f), size = Size(w * 0.46f, h * 0.22f))
            drawRoundRect(
                Color(0xFFECEFF1),
                topLeft = Offset(w * 0.26f, h * 0.27f),
                size = Size(w * 0.48f, h * 0.05f),
                cornerRadius = CornerRadius(w * 0.03f, w * 0.03f),
            )
            drawCircle(Color(0xFFECEFF1), w * 0.045f, Offset(w * 0.5f, h * 0.17f))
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
            drawPath(crown, Color(0xFFFFD34E))
        }
        Hat.GAFAS -> {
            for (x in listOf(leftEye, rightEye)) {
                drawCircle(ink, eyeR * 1.45f, Offset(x, eyeY), style = Stroke(stroke))
            }
            drawLine(ink, Offset(leftEye + eyeR * 1.45f, eyeY), Offset(rightEye - eyeR * 1.45f, eyeY), strokeWidth = stroke)
        }
        Hat.ANTENA -> {
            drawLine(ink, Offset(w * 0.5f, h * 0.29f), Offset(w * 0.5f, h * 0.13f), strokeWidth = stroke)
            drawCircle(Color(0xFFFF5252), w * 0.05f, Offset(w * 0.5f, h * 0.11f))
        }
    }

    // Lupa del que busca
    if (pose == Pose.SEEKER) {
        val glass = Offset(w * 0.86f, h * 0.36f)
        val glassR = w * 0.1f
        drawLine(Color(0xFF6D4C41), Offset(w * 0.8f, h * 0.52f), Offset(w * 0.83f, h * 0.44f), strokeWidth = stroke * 1.8f, cap = StrokeCap.Round)
        drawCircle(Color(0xFFB3E5FC).copy(alpha = 0.6f), glassR, glass)
        drawCircle(ink, glassR, glass, style = Stroke(stroke * 1.2f))
    }
}
