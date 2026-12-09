package com.encuentraeltelefono.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.encuentraeltelefono.R

/** Pantalla del sistema para emitir la pantalla (en muchos móviles, «Enviar pantalla»). */
private val castSettingsIntent = Intent("android.settings.CAST_SETTINGS")
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

private fun canOpenCastSettings(context: Context): Boolean =
    castSettingsIntent.resolveActivity(context.packageManager) != null

private fun openCastSettings(context: Context): Boolean = try {
    context.startActivity(castSettingsIntent)
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

/**
 * Botón «Ver en la tele», con el icono de emitir.
 * Android no deja que una app empiece a compartir la pantalla por sí sola, así que el botón
 * explica los pasos y abre la pantalla de emisión del móvil si la tiene.
 */
@Composable
fun CastButton(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var showHelp by remember { mutableStateOf(false) }

    FilledTonalButton(onClick = { showHelp = true }, modifier = modifier) {
        Icon(painterResource(R.drawable.ic_cast), contentDescription = null, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text("Ver en la tele")
    }

    if (showHelp) {
        val canOpen = remember { canOpenCastSettings(context) }
        AlertDialog(
            onDismissRequest = { showHelp = false },
            icon = { Icon(painterResource(R.drawable.ic_cast), contentDescription = null) },
            title = { Text("Ver la partida en la tele") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CastStep("1", "Pon este móvil en horizontal.")
                    CastStep(
                        "2",
                        "Desliza desde arriba para abrir los ajustes rápidos y pulsa " +
                            "«Enviar», «Enviar pantalla» o «Smart View» (según el móvil).",
                    )
                    CastStep("3", "Elige vuestro Chromecast o la tele.")
                    if (canOpen) {
                        Text(
                            "También puedes probar con el botón «Abrir emisión». Si la tele no sale en esa lista, usa los ajustes rápidos.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                if (canOpen) {
                    TextButton(onClick = {
                        showHelp = false
                        openCastSettings(context)
                    }) { Text("Abrir emisión") }
                } else {
                    TextButton(onClick = { showHelp = false }) { Text("Entendido") }
                }
            },
            dismissButton = if (canOpen) {
                { TextButton(onClick = { showHelp = false }) { Text("Cerrar") } }
            } else {
                null
            },
        )
    }
}

@Composable
private fun CastStep(number: String, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text(number, style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(24.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
