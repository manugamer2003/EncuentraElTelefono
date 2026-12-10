package com.encuentraeltelefono.game

import android.content.Context
import org.json.JSONObject
import kotlin.random.Random

/** Lo que lleva el monigote en la cabeza. */
enum class Hat(val label: String) {
    NADA("Nada"),
    GORRO("Gorro"),
    GORRA("Gorra"),
    CHISTERA("Chistera"),
    CORONA("Corona"),
    LAZO("Lazo"),
    CUERNOS("Cuernos"),
    ANTENA("Antena"),
    AURICULARES("Cascos"),
}

/** Lo que lleva en la cara. */
enum class Face(val label: String) {
    NADA("Nada"),
    GAFAS("Gafas"),
    GAFAS_SOL("Gafas de sol"),
    PARCHE("Parche pirata"),
    BIGOTE("Bigote"),
    COLORETES("Coloretes"),
    PECAS("Pecas"),
}

/** Lo que lleva en el cuerpo. */
enum class Outfit(val label: String) {
    NADA("Nada"),
    RAYAS("Rayas"),
    LUNARES("Lunares"),
    CORAZON("Corazón"),
    ESTRELLA("Estrella"),
    PAJARITA("Pajarita"),
    BUFANDA("Bufanda"),
}

/** Número de colores para elegir (los colores en sí están en ui/Monigote.kt). */
const val LOOK_COLOR_COUNT = 12

/** Color de los complementos elegido solo, a juego con el del cuerpo. */
const val AUTO_ACCESSORY_COLOR = -1

/** Aspecto del monigote de un jugador. */
data class Look(
    val colorIndex: Int = 0,
    val hat: Hat = Hat.NADA,
    val face: Face = Face.NADA,
    val outfit: Outfit = Outfit.NADA,
    /** Color de lo que lleva en la cabeza, o [AUTO_ACCESSORY_COLOR]. */
    val hatColor: Int = AUTO_ACCESSORY_COLOR,
    /** Color de lo que lleva en la cara (gafas, bigote…), o [AUTO_ACCESSORY_COLOR]. */
    val faceColor: Int = AUTO_ACCESSORY_COLOR,
    /** Color de la ropa, o [AUTO_ACCESSORY_COLOR]. */
    val outfitColor: Int = AUTO_ACCESSORY_COLOR,
) {
    /** Los campos con los que se manda el aspecto por la red (wifi o sala por internet). */
    fun fields(): List<Pair<String, Any>> = listOf(
        "color" to colorIndex,
        "hat" to hat.name,
        "face" to face.name,
        "outfit" to outfit.name,
        "hatc" to hatColor,
        "facec" to faceColor,
        "outc" to outfitColor,
        // Para móviles con la versión anterior, que solo tenían un color para todo
        "acc" to hatColor,
    )

    companion object {
        /** Lee el aspecto que manda otro móvil (las versiones antiguas solo mandan color y gorro). */
        fun read(get: (String) -> Any?): Look {
            val hatName = get("hat") as? String
            // Antes las gafas iban en el gorro
            val legacyGlasses = hatName == "GAFAS"
            return Look(
                colorIndex = (get("color") as? Number)?.toInt() ?: 0,
                hat = Hat.entries.firstOrNull { it.name == hatName } ?: Hat.NADA,
                face = Face.entries.firstOrNull { it.name == get("face") }
                    ?: if (legacyGlasses) Face.GAFAS else Face.NADA,
                outfit = Outfit.entries.firstOrNull { it.name == get("outfit") } ?: Outfit.NADA,
                hatColor = readColor(get("hatc") ?: get("acc")),
                faceColor = readColor(get("facec") ?: get("acc")),
                outfitColor = readColor(get("outc") ?: get("acc")),
            )
        }

        private fun readColor(value: Any?): Int =
            (value as? Number)?.toInt()?.takeIf { it in AUTO_ACCESSORY_COLOR until LOOK_COLOR_COUNT }
                ?: AUTO_ACCESSORY_COLOR

        fun read(json: JSONObject): Look = read { key -> json.opt(key) }

        fun random(): Look = Look(
            colorIndex = Random.nextInt(LOOK_COLOR_COUNT),
            hat = Hat.entries.random(),
            face = Face.entries.random(),
            outfit = Outfit.entries.random(),
            hatColor = Random.nextInt(AUTO_ACCESSORY_COLOR, LOOK_COLOR_COUNT),
            faceColor = Random.nextInt(AUTO_ACCESSORY_COLOR, LOOK_COLOR_COUNT),
            outfitColor = Random.nextInt(AUTO_ACCESSORY_COLOR, LOOK_COLOR_COUNT),
        )
    }
}

const val MAX_NAME_LENGTH = 12

/** Recuerda el nombre y el monigote del jugador para la próxima vez. */
object ProfileStore {
    private const val PREFS = "perfil"

    fun loadName(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("name", "") ?: ""

    fun loadLook(context: Context): Look {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Look.read { key ->
            when (key) {
                "color" -> prefs.getInt("color", 0)
                "hatc", "facec", "outc", "acc" -> prefs.getInt(key, AUTO_ACCESSORY_COLOR).takeIf { prefs.contains(key) }
                else -> prefs.getString(key, null)
            }
        }
    }

    fun save(context: Context, name: String, look: Look) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("name", name)
            .putInt("color", look.colorIndex)
            .putString("hat", look.hat.name)
            .putString("face", look.face.name)
            .putString("outfit", look.outfit.name)
            .putInt("hatc", look.hatColor)
            .putInt("facec", look.faceColor)
            .putInt("outc", look.outfitColor)
            .apply()
    }
}
