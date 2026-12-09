package com.encuentraeltelefono.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.encuentraeltelefono.game.Difficulty
import com.encuentraeltelefono.game.Hider
import com.encuentraeltelefono.game.HostGame
import com.encuentraeltelefono.game.HostPhase
import com.encuentraeltelefono.game.TvView
import com.encuentraeltelefono.game.formatTime

/** Pantalla del anfitrión: es la que se ve en la tele con «Enviar pantalla». */
@Composable
fun HostScreen(game: HostGame, onExit: () -> Unit) {
    ConfirmExitOnBack("Se terminará la partida para todos.", onExit)
    when (game.phase) {
        HostPhase.PROFILE -> HostProfileScreen(game)
        HostPhase.LOBBY -> LobbyScreen(game)
        HostPhase.HIDING, HostPhase.COUNTDOWN, HostPhase.SEARCHING, HostPhase.TURN_OVER -> TurnScreen(game, game)
        HostPhase.GAME_OVER -> GameOverScreen(game, game)
    }
}

/**
 * Pantalla de un espectador: lo mismo que se ve en la tele, pero sin poder tocar nada.
 * Sirve para emitirla al Chromecast desde un móvil que no se esconde.
 */
@Composable
fun SpectatorTv(view: TvView) {
    when (view.phase) {
        HostPhase.PROFILE, HostPhase.LOBBY -> SpectatorLobby(view)
        HostPhase.HIDING, HostPhase.COUNTDOWN, HostPhase.SEARCHING, HostPhase.TURN_OVER -> TurnScreen(view, null)
        HostPhase.GAME_OVER -> GameOverScreen(view, null)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpectatorLobby(view: TvView) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Encuentra el Teléfono",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            CastButton()
        }
        view.roomCode?.let { RoomCodeCard(it, failed = false) }
        InfoCard(
            "👀 Modo espectador: este móvil enseña la partida (monigotes y tiempos) pero no juega.\n" +
                "Pulsa «Ver en la tele» y ponlo en horizontal. El anfitrión empieza los turnos desde su móvil."
        )
        SectionTitle("Jugadores (${view.connectedCount})")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            view.players.forEach { player ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(96.dp)) {
                    Monigote(player.look, if (player.connected) Pose.IDLE else Pose.OFFLINE, boxSize = 80.dp)
                    Text(player.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (player.isHost) Text("📺 anfitrión", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (view.anyPlayed) Ranking(view.ranking)
        Text("Esperando a que empiece el turno…", style = MaterialTheme.typography.titleMedium)
    }
}

// ------------------------------------------------------------------
// El anfitrión también juega: primero elige su monigote
// ------------------------------------------------------------------

@Composable
private fun HostProfileScreen(game: HostGame) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ProfileEditor(
            name = game.hostName,
            onNameChange = { game.hostName = it },
            look = game.hostLook,
            onLookChange = { game.hostLook = it },
            externalError = null,
            buttonText = "Crear la partida",
            onConfirm = game::confirmHostProfile,
            intro = "Este móvil se verá en la tele, pero también juega: cuando no te toque buscar, ¡escóndelo como los demás!",
        )
    }
}

// ------------------------------------------------------------------
// Sala de espera
// ------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LobbyScreen(game: HostGame) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Encuentra el Teléfono",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            CastButton()
        }
        if (game.online) {
            RoomCodeCard(game.roomCode, failed = game.serverError != null)
            InfoCard(
                "Los demás jugadores abren la app, pulsan «Jugar», crean su monigote y escriben este código. " +
                    "No hace falta estar en la misma wifi: vale con datos móviles.\n\n" +
                    "Para ver la partida en la tele, pulsa «Ver en la tele» (este móvil sí tiene que estar " +
                    "en la wifi del Chromecast). O que otro móvil entre como espectador con este código y emita él."
            )
        } else {
            InfoCard(
                "Los demás jugadores abren la app en su móvil, pulsan «Jugar» y crean su monigote. Aparecerán aquí." +
                    (game.localIp?.let { "\nSi no aparecen, que escriban esta dirección: $it" } ?: "") +
                    "\n\nPara ver la partida en la tele, pulsa «Ver en la tele». O que otro móvil entre como " +
                    "espectador y emita él: así este móvil se puede esconder tranquilo."
            )
        }
        game.serverError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (game.online && game.roomCode == null && game.serverError != null) {
            OutlinedButton(onClick = game::retryRoom) { Text("Reintentar") }
        }

        if (game.spectatorCount > 0) {
            Text(
                "👀 " + (if (game.spectatorCount == 1) "1 espectador" else "${game.spectatorCount} espectadores") +
                    " mirando la partida",
                style = MaterialTheme.typography.titleMedium,
            )
        }

        SectionTitle("Jugadores (${game.connectedCount})")
        if (game.players.isEmpty()) {
            Text("Todavía no ha entrado nadie…")
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            game.players.forEach { player ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(96.dp)) {
                    Monigote(player.look, if (player.connected) Pose.IDLE else Pose.OFFLINE, boxSize = 80.dp)
                    Text(player.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (player.isHost) {
                        Text("📺 este móvil", style = MaterialTheme.typography.bodySmall)
                        if (!game.anyPlayed) TextButton(onClick = game::editHostProfile) { Text("Cambiar") }
                    }
                    if (!player.connected) {
                        TextButton(onClick = { game.removePlayer(player.name) }) { Text("Quitar") }
                    }
                }
            }
        }

        SectionTitle("Dificultad del sonido")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Difficulty.entries.forEach { d ->
                FilterChip(selected = game.difficulty == d, onClick = { game.difficulty = d }, label = { Text(d.label) })
            }
        }
        Text(game.difficulty.description, style = MaterialTheme.typography.bodySmall)

        SectionTitle("Tiempo de cada turno")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(60, 120, 180, 300).forEach { seconds ->
                FilterChip(
                    selected = game.timeLimitSec == seconds,
                    onClick = { game.timeLimitSec = seconds },
                    label = { Text("${seconds / 60} min") },
                )
            }
        }

        if (game.anyPlayed) Ranking(game.ranking)

        val next = game.nextSeeker
        Button(
            onClick = game::startTurn,
            enabled = game.canStartTurn,
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            Text(
                when {
                    next == null -> "Empezar partida"
                    game.anyPlayed -> "Seguir · busca ${next.name}"
                    else -> "¡Empezar! · busca alguien al azar"
                },
                style = MaterialTheme.typography.titleMedium,
            )
        }
        if (game.connectedCount < 2) {
            Text("Hacen falta al menos 2 jugadores conectados.", style = MaterialTheme.typography.bodySmall)
        }
        if (game.anyPlayed) {
            OutlinedButton(onClick = game::newGame, modifier = Modifier.fillMaxWidth()) {
                Text("Empezar de cero")
            }
        }
    }
}

// ------------------------------------------------------------------
// Turno: el escenario con los monigotes y el temporizador
// ------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TurnScreen(view: TvView, host: HostGame?) {
    val seeker = view.seeker
    var confirmFound by remember { mutableStateOf<String?>(null) }
    // ¿Este mismo móvil está escondido? Entonces se baja el brillo para que su luz no lo delate
    // (a la tele sigue llegando la imagen normal).
    val hostHider = host?.hostHider
    val hostHidden = hostHider != null && !hostHider.found &&
        ((view.phase == HostPhase.HIDING && hostHider.ready) ||
            view.phase == HostPhase.COUNTDOWN || view.phase == HostPhase.SEARCHING)
    if (hostHidden) DimScreen()

    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        val landscape = maxWidth > maxHeight
        // Mientras se esconde hay más botones abajo: monigotes algo más pequeños
        val compact = view.phase == HostPhase.HIDING || view.phase == HostPhase.COUNTDOWN
        val seekerSize = if (landscape) (maxHeight * (if (compact) 0.24f else 0.32f)) else 140.dp
        val hiderSize = if (landscape) (maxHeight * (if (compact) 0.18f else 0.22f)) else 88.dp

        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // ----- Parte de arriba: temporizador o aviso -----
            TurnHeader(view, landscape)

            // ----- Escenario -----
            val stage: @Composable (Modifier) -> Unit = { modifier ->
                FlowRow(
                    modifier = modifier,
                    horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    view.hiders.forEach { hider ->
                        HiderFigure(view, hider, hiderSize) {
                            if (host != null && view.phase == HostPhase.SEARCHING && !hider.found) confirmFound = hider.name
                        }
                    }
                }
            }
            val seekerFigure: @Composable () -> Unit = {
                if (seeker != null) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Monigote(
                            seeker.look,
                            when (view.phase) {
                                HostPhase.SEARCHING -> Pose.SEEKER
                                HostPhase.TURN_OVER -> Pose.IDLE
                                else -> Pose.SEEKER_WAITING
                            },
                            boxSize = seekerSize,
                        )
                        Text(seeker.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(
                            when (view.phase) {
                                HostPhase.SEARCHING -> "busca"
                                HostPhase.TURN_OVER -> "ha buscado"
                                else -> "¡con los ojos cerrados!"
                            },
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
            if (landscape) {
                Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(0.35f), horizontalAlignment = Alignment.CenterHorizontally) { seekerFigure() }
                    stage(Modifier.weight(0.65f).verticalScroll(rememberScrollState()))
                }
            } else {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    seekerFigure()
                    stage(Modifier.fillMaxWidth())
                }
            }

            // ----- Botones del anfitrión -----
            if (host != null) TurnButtons(host)
        }

        // Este móvil está escondido y pitando: quien lo encuentre toca la pantalla
        if (hostHidden && view.phase == HostPhase.SEARCHING) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { host?.hostFound() },
                    )
            )
        }
    }

    confirmFound?.let { name ->
        AlertDialog(
            onDismissRequest = { confirmFound = null },
            title = { Text("¿Marcar a $name como encontrado?") },
            text = { Text("Úsalo si su móvil se ha quedado sin conexión.") },
            confirmButton = {
                TextButton(onClick = { host?.markFound(name); confirmFound = null }) { Text("Encontrado") }
            },
            dismissButton = { TextButton(onClick = { confirmFound = null }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun TurnHeader(game: TvView, landscape: Boolean) {
    val seekerName = game.seekerName ?: ""
    when (game.phase) {
        HostPhase.HIDING -> {
            val ready = game.hiders.count { it.ready }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Turno ${game.turnNumber}\n¡$seekerName, cierra los ojos!",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1.4f)) {
                    Text("¡Esconded vuestro móvil!", style = MaterialTheme.typography.titleMedium)
                    Text(
                        formatTime(game.hideRemainingSec),
                        fontSize = if (landscape) 64.sp else 52.sp,
                        fontWeight = FontWeight.Black,
                        color = if (game.hideRemainingSec <= 30) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onBackground,
                    )
                }
                Text(
                    "Escondidos\n$ready de ${game.hiders.size}",
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        HostPhase.COUNTDOWN -> {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "¡Todos escondidos!\n$seekerName busca en…",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${game.countdownSec}",
                    fontSize = if (landscape) 72.sp else 60.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1.4f),
                )
                Text(
                    "Turno ${game.turnNumber}",
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        HostPhase.SEARCHING -> {
            val found = game.hiders.count { it.found }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Encontrados\n$found de ${game.hiders.size}",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    formatTime(game.remainingSec),
                    fontSize = if (landscape) 72.sp else 60.sp,
                    fontWeight = FontWeight.Black,
                    color = if (game.remainingSec <= 15) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1.4f),
                )
                Text(
                    "Turno ${game.turnNumber}",
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
            }
            LinearProgressIndicator(
                progress = { game.remainingSec.toFloat() / game.timeLimitSec },
                modifier = Modifier.fillMaxWidth().height(10.dp),
            )
        }
        HostPhase.TURN_OVER -> {
            Text(
                game.turnResult,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            val stillBeeping = game.hiders.filter { !it.found && !it.recovered }
            if (stillBeeping.isNotEmpty()) {
                Text(
                    "Siguen pitando para que los encontréis: ${stillBeeping.joinToString { it.name }}",
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        else -> Unit
    }
}

@Composable
private fun HiderFigure(game: TvView, hider: Hider, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val player = game.player(hider.name) ?: return
    val (pose, status) = when (game.phase) {
        HostPhase.HIDING ->
            if (hider.ready) Pose.READY to "¡escondido!" else Pose.IDLE to "escondiendo…"
        HostPhase.COUNTDOWN -> Pose.READY to "¡escondido!"
        HostPhase.SEARCHING -> when {
            hider.found -> Pose.FOUND to "¡pillado! ${formatTime(hider.foundAtSec ?: 0)}"
            !player.connected -> Pose.HIDDEN to "sin conexión"
            else -> Pose.HIDDEN to "🔊"
        }
        else -> when {
            hider.found -> Pose.FOUND to "encontrado"
            hider.recovered -> Pose.IDLE to "recuperado"
            else -> Pose.HIDDEN to "¡sin encontrar!"
        }
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(size + 24.dp).clickable(onClick = onClick),
    ) {
        Monigote(player.look, pose, boxSize = size)
        Text(player.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(status, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
}

@Composable
private fun TurnButtons(game: HostGame) {
    val hostHider = game.hostHider
    val hostName = game.hostPlayer?.name ?: ""
    if (game.phase == HostPhase.TURN_OVER && game.hostRecovering) {
        Button(
            onClick = game::hostRecovered,
            modifier = Modifier.fillMaxWidth().height(64.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
        ) {
            Text("¡Recuperado el móvil de $hostName!", style = MaterialTheme.typography.titleMedium)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        when (game.phase) {
            HostPhase.HIDING -> {
                OutlinedButton(onClick = game::cancelTurn, modifier = Modifier.weight(1f)) { Text("Cancelar turno") }
                OutlinedButton(onClick = game::startCountdown, modifier = Modifier.weight(1f)) { Text("¡Ya están todos!") }
                // Botón grande para quien tiene el móvil anfitrión cuando le toca esconderlo
                if (hostHider != null && !hostHider.ready) {
                    Button(
                        onClick = game::hostReady,
                        modifier = Modifier.weight(2f).height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
                    ) {
                        Text("$hostName: ¡ya está escondido este móvil!", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            HostPhase.COUNTDOWN, HostPhase.SEARCHING -> {
                OutlinedButton(onClick = game::cancelTurn, modifier = Modifier.weight(1f)) { Text("Cancelar turno") }
            }
            HostPhase.TURN_OVER -> {
                OutlinedButton(onClick = game::backToLobby, modifier = Modifier.weight(1f)) { Text("Ver la sala") }
                val next = game.nextSeeker
                Button(onClick = game::nextTurn, modifier = Modifier.weight(1f)) {
                    Text(if (next != null) "Siguiente · busca ${next.name}" else "¡Ver quién gana!")
                }
            }
            else -> Unit
        }
    }
}

// ------------------------------------------------------------------
// Final: quién ha ganado
// ------------------------------------------------------------------

@Composable
private fun GameOverScreen(view: TvView, host: HostGame?) {
    val ranking = view.ranking
    val winner = ranking.firstOrNull { it.timeLeft != null }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("🏆 ¡Fin de la partida!", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        if (winner != null) {
            Monigote(winner.look, Pose.FOUND, boxSize = 160.dp)
            Text("¡Gana ${winner.name}!", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black)
            Text("con ${formatTime(winner.timeLeft ?: 0)} de sobra", style = MaterialTheme.typography.titleLarge)
        }
        Ranking(ranking)
        if (host != null) {
            Button(onClick = host::newGame, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text("Jugar otra vez", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** El código de la sala por internet, bien grande para que se lea en la tele. */
@Composable
private fun RoomCodeCard(code: String?, failed: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Código de la sala", style = MaterialTheme.typography.titleMedium)
            when {
                code != null -> Text(
                    code,
                    fontSize = 56.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 8.sp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                failed -> Text("—", fontSize = 56.sp)
                else -> {
                    CircularProgressIndicator(Modifier.padding(12.dp))
                    Text("Creando la sala…")
                }
            }
        }
    }
}
