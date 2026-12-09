package com.encuentraeltelefono.game

import android.content.Context

/** Lo que lleva el monigote en la cabeza (o en la cara). */
enum class Hat(val label: String) {
    NADA("Nada"),
    GORRO("Gorro"),
    CORONA("Corona"),
    GAFAS("Gafas"),
    ANTENA("Antena"),
}

/** Aspecto del monigote de un jugador. */
data class Look(val colorIndex: Int = 0, val hat: Hat = Hat.NADA)

const val MAX_NAME_LENGTH = 12

/** Recuerda el nombre y el monigote del jugador para la próxima vez. */
object ProfileStore {
    private const val PREFS = "perfil"

    fun loadName(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("name", "") ?: ""

    fun loadLook(context: Context): Look {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val hat = Hat.entries.firstOrNull { it.name == prefs.getString("hat", null) } ?: Hat.NADA
        return Look(prefs.getInt("color", 0), hat)
    }

    fun save(context: Context, name: String, look: Look) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("name", name)
            .putInt("color", look.colorIndex)
            .putString("hat", look.hat.name)
            .apply()
    }
}
