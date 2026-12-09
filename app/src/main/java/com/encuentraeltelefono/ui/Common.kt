package com.encuentraeltelefono.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.encuentraeltelefono.game.Player
import com.encuentraeltelefono.game.formatTime

/** Al pulsar "atrás" pregunta antes de salir de la partida. */
@Composable
fun ConfirmExitOnBack(message: String, onExit: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    BackHandler { asking = true }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text("¿Salir de la partida?") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = onExit) { Text("Salir") } },
            dismissButton = { TextButton(onClick = { asking = false }) { Text("Seguir jugando") } },
        )
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

@Composable
fun InfoCard(text: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Text(text, modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

/** Clasificación por tiempo sobrante. */
@Composable
fun Ranking(players: List<Player>, modifier: Modifier = Modifier) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SectionTitle("Clasificación · tiempo de sobra")
            players.forEachIndexed { position, player ->
                val medal = when {
                    player.timeLeft == null -> "  "
                    position == 0 -> "🥇"
                    position == 1 -> "🥈"
                    position == 2 -> "🥉"
                    else -> "${position + 1}."
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(medal, modifier = Modifier.width(32.dp), style = MaterialTheme.typography.titleMedium)
                    Monigote(player.look, if (player.connected) Pose.IDLE else Pose.OFFLINE, boxSize = 40.dp)
                    Text(
                        player.name,
                        modifier = Modifier.weight(1f).padding(start = 8.dp),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        player.timeLeft?.let { formatTime(it) } ?: "aún no ha buscado",
                        style = if (player.timeLeft != null) MaterialTheme.typography.titleLarge
                        else MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

/** Baja el brillo al mínimo mientras esta pantalla está visible. */
@Composable
fun DimScreen() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        window.attributes = window.attributes.apply { screenBrightness = 0.01f }
        onDispose {
            window.attributes = window.attributes.apply {
                screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
        }
    }
}
