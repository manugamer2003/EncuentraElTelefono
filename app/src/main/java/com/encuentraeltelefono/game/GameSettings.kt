package com.encuentraeltelefono.game

import android.content.Context

/** Volumen del pitido de los móviles escondidos. */
enum class BeepVolume(val label: String, val volume: Float) {
    ALTO("Alto", 1.0f),
    MEDIO("Medio", 0.6f),
    BAJO("Bajo", 0.3f),
}

/** Todo lo que se puede ajustar de una partida. */
data class GameSettings(
    /** Tiempo para esconder los móviles. */
    val hideSec: Int = 180,
    /** Cuenta atrás desde que todos han escondido su móvil hasta que empieza la búsqueda. */
    val countdownSec: Int = 15,
    /** Tiempo que tiene el que busca. */
    val searchSec: Int = 180,
    /** Cuántas veces busca cada jugador. */
    val rounds: Int = 1,
    /** Cada cuántos segundos pitan los móviles escondidos. */
    val beepEverySec: Int = 6,
    val beepVolume: BeepVolume = BeepVolume.MEDIO,
) {
    /** Resumen de una línea para enseñar en la sala. */
    fun summary(): String = listOf(
        "${formatDuration(hideSec)} para esconder",
        "cuenta atrás de $countdownSec s",
        "${formatDuration(searchSec)} para buscar",
        "pita cada $beepEverySec s (${beepVolume.label.lowercase()})",
        if (rounds == 1) "1 ronda" else "$rounds rondas",
    ).joinToString(" · ")

    /** Lo mismo, pero con cada tiempo dentro de lo permitido (por si viene de una versión anterior). */
    fun clamped(): GameSettings = copy(
        hideSec = hideSec.coerceIn(HIDE_RANGE),
        countdownSec = countdownSec.coerceIn(COUNTDOWN_RANGE),
        searchSec = searchSec.coerceIn(SEARCH_RANGE),
        rounds = rounds.coerceIn(ROUND_OPTIONS.first(), ROUND_OPTIONS.last()),
        beepEverySec = beepEverySec.coerceIn(BEEP_RANGE),
    )

    companion object {
        // Tiempos permitidos, en segundos
        val HIDE_RANGE = 10..30 * 60
        val COUNTDOWN_RANGE = 3..2 * 60
        val SEARCH_RANGE = 10..60 * 60
        val BEEP_RANGE = 1..60
        val ROUND_OPTIONS = listOf(1, 2, 3, 4, 5)
    }
}

/** Tipos de partida: tres ya hechos y uno a tu gusto. */
enum class GamePreset(val label: String, val settings: GameSettings?) {
    RAPIDA(
        "Rápida",
        GameSettings(hideSec = 60, countdownSec = 10, searchSec = 120, beepEverySec = 3, beepVolume = BeepVolume.ALTO),
    ),
    CLASICA("Clásica", GameSettings()),
    LARGA(
        "Larga",
        GameSettings(hideSec = 300, searchSec = 300, rounds = 2, beepEverySec = 10, beepVolume = BeepVolume.BAJO),
    ),
    PERSONALIZADA("Personalizada", null),
}

/** «1 min», «30 s», «2:30»… */
fun formatDuration(seconds: Int): String = when {
    seconds < 60 -> "$seconds s"
    seconds % 60 == 0 -> "${seconds / 60} min"
    else -> formatTime(seconds)
}

/** Recuerda el tipo de partida y la partida personalizada para la próxima vez. */
object SettingsStore {
    private const val PREFS = "partida"

    fun loadPreset(context: Context): GamePreset {
        val name = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("preset", null)
        return GamePreset.entries.firstOrNull { it.name == name } ?: GamePreset.CLASICA
    }

    fun loadCustom(context: Context): GameSettings {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val defaults = GameSettings()
        return GameSettings(
            hideSec = prefs.getInt("hide", defaults.hideSec),
            countdownSec = prefs.getInt("countdown", defaults.countdownSec),
            searchSec = prefs.getInt("search", defaults.searchSec),
            rounds = prefs.getInt("rounds", defaults.rounds),
            beepEverySec = prefs.getInt("beep", defaults.beepEverySec),
            beepVolume = BeepVolume.entries.firstOrNull { it.name == prefs.getString("volume", null) }
                ?: defaults.beepVolume,
        ).clamped()
    }

    fun save(context: Context, preset: GamePreset, custom: GameSettings) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("preset", preset.name)
            .putInt("hide", custom.hideSec)
            .putInt("countdown", custom.countdownSec)
            .putInt("search", custom.searchSec)
            .putInt("rounds", custom.rounds)
            .putInt("beep", custom.beepEverySec)
            .putString("volume", custom.beepVolume.name)
            .apply()
    }
}
