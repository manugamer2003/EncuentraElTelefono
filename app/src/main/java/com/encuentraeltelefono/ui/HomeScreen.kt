package com.encuentraeltelefono.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.encuentraeltelefono.game.Face
import com.encuentraeltelefono.game.Hat
import com.encuentraeltelefono.game.Look
import com.encuentraeltelefono.game.Outfit
import com.encuentraeltelefono.net.Rooms

@Composable
fun HomeScreen(onHost: (online: Boolean) -> Unit, onPlayer: () -> Unit, onSpectator: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Monigote(Look(0, Hat.GORRO, outfit = Outfit.RAYAS), Pose.HIDDEN, boxSize = 72.dp)
            Monigote(Look(3, Hat.CHISTERA, Face.BIGOTE, Outfit.PAJARITA), Pose.SEEKER, boxSize = 96.dp)
            Monigote(Look(5, Hat.LAZO, Face.COLORETES, Outfit.CORAZON), Pose.FOUND, boxSize = 72.dp)
        }
        Text(
            "Encuentra el Teléfono",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            "En cada turno busca un jugador y los demás esconden su móvil. Los móviles pitan de vez en cuando… " +
                "¡Gana quien los encuentre todos con más tiempo de sobra!",
            textAlign = TextAlign.Center,
        )
        InfoCard(
            "Cómo jugar:\n" +
                (if (Rooms.isAvailable) "1. Todos en la misma wifi, o con una sala por internet (vale con datos).\n"
                else "1. Todos los móviles, en la misma wifi.\n") +
                "2. Un móvil hace de anfitrión y se ve en la tele con «Enviar pantalla».\n" +
                "3. Cada jugador elige «Jugar» en su móvil y crea su monigote.\n" +
                "4. Por turnos, cada uno busca los móviles de los demás."
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = onPlayer,
            modifier = Modifier.fillMaxWidth().height(64.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
            ),
        ) {
            Text("Jugar", style = MaterialTheme.typography.titleLarge)
        }
        if (Rooms.isAvailable) {
            Text("Ser el anfitrión (la tele):", style = MaterialTheme.typography.titleMedium)
            Button(onClick = { onHost(true) }, modifier = Modifier.fillMaxWidth().height(64.dp)) {
                Text("Crear sala por internet", style = MaterialTheme.typography.titleMedium)
            }
            OutlinedButton(onClick = { onHost(false) }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text("Partida en esta wifi", style = MaterialTheme.typography.titleMedium)
            }
        } else {
            Button(onClick = { onHost(false) }, modifier = Modifier.fillMaxWidth().height(64.dp)) {
                Text("Ser el anfitrión (la tele)", style = MaterialTheme.typography.titleMedium)
            }
        }
        TextButton(onClick = onSpectator, modifier = Modifier.fillMaxWidth()) {
            Text("👀 Solo mirar (espectador)", style = MaterialTheme.typography.titleMedium)
        }
    }
}
