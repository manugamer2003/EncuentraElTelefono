package com.encuentraeltelefono.game

/** Cada cuánto pita el móvil escondido y con qué volumen. */
enum class Difficulty(
    val label: String,
    val description: String,
    val intervalMs: Long,
    val volume: Float,
) {
    FACIL("Fácil", "Pita cada 3 segundos y muy fuerte.", 3_000, 1.0f),
    NORMAL("Normal", "Pita cada 6 segundos.", 6_000, 0.6f),
    DIFICIL("Difícil", "Pita cada 10 segundos y bajito.", 10_000, 0.3f),
}

fun formatTime(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)
