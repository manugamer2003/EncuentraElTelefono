package com.encuentraeltelefono.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.encuentraeltelefono.game.AUTO_ACCESSORY_COLOR
import com.encuentraeltelefono.game.Face
import com.encuentraeltelefono.game.Hat
import com.encuentraeltelefono.game.Look
import com.encuentraeltelefono.game.MAX_NAME_LENGTH
import com.encuentraeltelefono.game.Outfit
import com.encuentraeltelefono.game.PlayerGame
import com.encuentraeltelefono.game.PlayerPhase
import com.encuentraeltelefono.game.formatTime
import com.encuentraeltelefono.net.Rooms
import kotlinx.coroutines.delay

/** Pantalla del móvil de cada jugador. */
@Composable
fun PlayerScreen(game: PlayerGame, onExit: () -> Unit) {
    ConfirmExitOnBack("Saldrás de la partida.", onExit)

    // El espectador, una vez dentro, enseña lo mismo que la tele
    if (game.spectator && game.phase == PlayerPhase.WAITING) {
        SpectatorTv(game.tv)
        return
    }

    if (game.phase == PlayerPhase.SEARCHING || game.phase == PlayerPhase.HIDDEN_READY) {
        // Pantalla negra y con el brillo al mínimo para que la luz no lo delate
        DimScreen()
        DarkHiddenScreen(game)
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                if (game.phase == PlayerPhase.RECOVER) MaterialTheme.colorScheme.tertiary
                else MaterialTheme.colorScheme.background
            )
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        when (game.phase) {
            PlayerPhase.PROFILE -> ProfileContent(game)
            PlayerPhase.LOOKING_FOR_HOST -> LookingForHost(game)
            PlayerPhase.CONNECTING -> {
                CircularProgressIndicator()
                Text("Conectando…")
            }
            PlayerPhase.WAITING -> {
                Monigote(game.look, Pose.IDLE, boxSize = 160.dp)
                Text(game.name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(game.waitingText, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
            }
            PlayerPhase.HIDE -> {
                Text("Busca ${game.seekerName}", style = MaterialTheme.typography.titleLarge)
                Monigote(game.look, Pose.IDLE, boxSize = 140.dp)
                Text(
                    "¡Esconde este móvil!",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    "Te quedan ${formatTime(game.hideRemaining)} para esconderlo",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (game.hideRemaining <= 30) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    "Pulsa el botón, déjalo en su escondite y vuelve con los demás. " +
                        "Cuando todos estéis listos, ${game.countdownTotal} segundos después empezará a pitar.",
                    textAlign = TextAlign.Center,
                )
                Button(onClick = game::markReady, modifier = Modifier.fillMaxWidth().height(72.dp)) {
                    Text("¡Ya está escondido!", style = MaterialTheme.typography.titleLarge)
                }
            }
            PlayerPhase.SEEKER -> SeekerContent(game)
            PlayerPhase.FOUND -> {
                Monigote(game.look, Pose.FOUND, boxSize = 160.dp)
                Text(
                    "¡${game.seekerName} te ha encontrado!",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Text("Vuelve con los demás y mira la tele.", textAlign = TextAlign.Center)
                if (game.connectionLost) ConnectionLostNote(game)
            }
            PlayerPhase.RECOVER -> {
                Monigote(game.look, Pose.HIDDEN, boxSize = 120.dp)
                Text(
                    "⏰ ¡Se acabó el tiempo!",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Text(
                    "Nadie encontró este móvil. Pita sin parar para que lo recuperéis.",
                    textAlign = TextAlign.Center,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                )
                Button(
                    onClick = game::markRecovered,
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                ) {
                    Text("¡Recuperado!", style = MaterialTheme.typography.titleLarge)
                }
            }
            PlayerPhase.SEARCHING, PlayerPhase.HIDDEN_READY -> Unit
        }
    }
}

// ------------------------------------------------------------------
// Crear el monigote
// ------------------------------------------------------------------

@Composable
private fun ColumnScope.ProfileContent(game: PlayerGame) {
    ProfileEditor(
        name = game.name,
        onNameChange = { game.name = it },
        look = game.look,
        onLookChange = { game.look = it },
        externalError = game.error,
        buttonText = "Entrar en la partida",
        onConfirm = game::confirmProfile,
    )
}

/**
 * Elegir nombre, color y complemento del monigote.
 * [onConfirm] devuelve un mensaje de error o null si todo va bien.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColumnScope.ProfileEditor(
    name: String,
    onNameChange: (String) -> Unit,
    look: Look,
    onLookChange: (Look) -> Unit,
    externalError: String?,
    buttonText: String,
    onConfirm: () -> String?,
    intro: String? = null,
) {
    var nameError by remember { mutableStateOf<String?>(null) }
    val currentError = nameError ?: externalError
    val confirm = { nameError = onConfirm() }

    Text("Tu monigote", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
    intro?.let { Text(it, textAlign = TextAlign.Center) }
    Monigote(look, Pose.IDLE, boxSize = 160.dp)

    OutlinedTextField(
        value = name,
        onValueChange = { onNameChange(it.take(MAX_NAME_LENGTH)); nameError = null },
        label = { Text("Tu nombre") },
        singleLine = true,
        isError = currentError != null,
        supportingText = if (currentError != null) {
            { Text(currentError) }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { confirm() }),
        modifier = Modifier.fillMaxWidth(),
    )

    SectionTitle("Color")
    ColorChoice(look.colorIndex) { onLookChange(look.copy(colorIndex = it)) }

    LookChoice("Cabeza", Hat.entries, look.hat, { it.label }) { onLookChange(look.copy(hat = it)) }
    if (look.hat != Hat.NADA) {
        PieceColorChoice(look.hat.label, look.hatColor) { onLookChange(look.copy(hatColor = it)) }
    }
    LookChoice("Cara", Face.entries, look.face, { it.label }) { onLookChange(look.copy(face = it)) }
    if (look.face != Face.NADA) {
        PieceColorChoice(look.face.label, look.faceColor) { onLookChange(look.copy(faceColor = it)) }
    }
    LookChoice("Ropa", Outfit.entries, look.outfit, { it.label }) { onLookChange(look.copy(outfit = it)) }
    if (look.outfit != Outfit.NADA) {
        PieceColorChoice(look.outfit.label, look.outfitColor) { onLookChange(look.copy(outfitColor = it)) }
    }

    OutlinedButton(onClick = { onLookChange(Look.random()) }) { Text("🎲 ¡Al azar!") }

    Button(onClick = confirm, modifier = Modifier.fillMaxWidth().height(64.dp)) {
        Text(buttonText, style = MaterialTheme.typography.titleLarge)
    }
}

// ------------------------------------------------------------------
// Buscar al anfitrión
// ------------------------------------------------------------------

@Composable
private fun ColumnScope.LookingForHost(game: PlayerGame) {
    if (game.spectator) {
        Text("👀", fontSize = 64.sp)
        Text("Modo espectador", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "Este móvil no juega: enseña la partida para verla en la tele.",
            textAlign = TextAlign.Center,
        )
    } else {
        Monigote(game.look, Pose.IDLE, boxSize = 96.dp)
    }
    game.error?.let { Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }

    if (Rooms.isAvailable) {
        var code by rememberSaveable { mutableStateOf(game.roomCode) }
        Text("¿Sala por internet?", style = MaterialTheme.typography.titleLarge)
        Text("Escribe el código que sale en la tele:", textAlign = TextAlign.Center)
        OutlinedTextField(
            value = code,
            onValueChange = { code = it.take(12) },
            label = { Text("Código de sala") },
            singleLine = true,
            textStyle = MaterialTheme.typography.headlineSmall.copy(textAlign = TextAlign.Center, letterSpacing = 4.sp),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Go,
            ),
            keyboardActions = KeyboardActions(onGo = { game.joinRoom(code) }),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { game.joinRoom(code) },
            enabled = Rooms.cleanCode(code).length == Rooms.CODE_LENGTH,
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) { Text("Entrar en la sala", style = MaterialTheme.typography.titleMedium) }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
    }

    Text(if (Rooms.isAvailable) "¿En la misma wifi?" else "Buscando la partida…", style = MaterialTheme.typography.titleLarge)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
        Text("Buscando en la wifi…")
    }
    Text("Este móvil tiene que estar en la misma wifi que el anfitrión.", textAlign = TextAlign.Center)

    var ip by rememberSaveable { mutableStateOf("") }
    Text("¿No la encuentra? Escribe la dirección que sale en el anfitrión:", textAlign = TextAlign.Center)
    OutlinedTextField(
        value = ip,
        onValueChange = { ip = it },
        label = { Text("Ej.: 192.168.1.20") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { game.connectTo(ip.trim()) }),
        modifier = Modifier.fillMaxWidth(),
    )
    Button(onClick = { game.connectTo(ip.trim()) }, enabled = ip.isNotBlank()) { Text("Conectar") }
    if (!game.spectator) TextButton(onClick = game::editProfile) { Text("Cambiar nombre o monigote") }
}

// ------------------------------------------------------------------
// Te toca buscar
// ------------------------------------------------------------------

@Composable
private fun ColumnScope.SeekerContent(game: PlayerGame) {
    if (!game.seekStarted && game.countdown >= 0) {
        Text("¡Todos escondidos!", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Empiezas a buscar en", style = MaterialTheme.typography.titleLarge)
        Text("${game.countdown}", fontSize = 120.sp, fontWeight = FontWeight.Black)
        Monigote(game.look, Pose.SEEKER_WAITING, boxSize = 120.dp)
    } else if (!game.seekStarted) {
        Monigote(game.look, Pose.SEEKER_WAITING, boxSize = 160.dp)
        Text(
            "¡Te toca buscar!",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Black,
        )
        Text(
            "🙈 Cierra los ojos mientras los demás esconden su móvil (${game.seekTotal}).",
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            "Tiempo para esconder: ${formatTime(game.hideRemaining)}",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
    } else {
        Text(
            formatTime(game.seekRemaining),
            fontSize = 72.sp,
            fontWeight = FontWeight.Black,
            color = if (game.seekRemaining <= 15) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onBackground,
        )
        Monigote(game.look, Pose.SEEKER, boxSize = 140.dp)
        Text(
            "Encontrados ${game.seekFound} de ${game.seekTotal}",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text("¡Escucha los pitidos! Cuando encuentres un móvil, toca su pantalla.", textAlign = TextAlign.Center)
    }
}

// ------------------------------------------------------------------
// Móvil escondido (pantalla negra)
// ------------------------------------------------------------------

@Composable
private fun DarkHiddenScreen(game: PlayerGame) {
    var askingFound by remember { mutableStateOf(false) }
    // Si nadie confirma, vuelve a ocultarse
    LaunchedEffect(askingFound) {
        if (askingFound) {
            delay(15_000)
            askingFound = false
        }
    }
    val searching = game.phase == PlayerPhase.SEARCHING
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(searching) { detectTapGestures { if (searching) askingFound = true } }
            .safeDrawingPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (searching && askingFound) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Monigote(game.look, Pose.FOUND, boxSize = 120.dp)
                Button(onClick = game::markFound, modifier = Modifier.fillMaxWidth().height(72.dp)) {
                    Text("¡${game.seekerName} me ha encontrado!", style = MaterialTheme.typography.titleMedium)
                }
                OutlinedButton(onClick = { askingFound = false }) {
                    Text("No, sigo escondido", color = Color.White)
                }
            }
        } else {
            // Texto casi invisible: solo se ve de cerca
            Text(
                (if (searching) "${game.name}\nToca la pantalla si te han encontrado"
                else "Escondido. Esperando a que empiece la búsqueda…") +
                    if (game.connectionLost) "\n(sin conexión con el anfitrión)" else "",
                color = Color(0xFF2A2A2A),
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@Composable
private fun ConnectionLostNote(game: PlayerGame) {
    Text(
        "Se perdió la conexión con el anfitrión. En la tele pueden marcarte tocando tu monigote.",
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center,
    )
    TextButton(onClick = game::reconnect) { Text("Volver a conectar") }
}

/** Colores para elegir; con [allowAuto], la primera opción es «a juego con el cuerpo». */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorChoice(selectedIndex: Int, allowAuto: Boolean = false, onSelect: (Int) -> Unit) {
    val options = (if (allowAuto) listOf(AUTO_ACCESSORY_COLOR) else emptyList()) + MonigoteColors.indices
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        options.forEach { index ->
            val selected = selectedIndex == index
            val auto = index == AUTO_ACCESSORY_COLOR
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (auto) MaterialTheme.colorScheme.surfaceVariant else MonigoteColors[index])
                    .border(
                        width = if (selected) 4.dp else 0.dp,
                        color = if (selected) MaterialTheme.colorScheme.onBackground else Color.Transparent,
                        shape = CircleShape,
                    )
                    .clickable { onSelect(index) },
                contentAlignment = Alignment.Center,
            ) {
                if (auto) Text("Auto", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/** El color de un complemento (el gorro, las gafas, la bufanda…), justo debajo de donde se elige. */
@Composable
private fun PieceColorChoice(pieceLabel: String, selectedIndex: Int, onSelect: (Int) -> Unit) {
    Text("Color · ${pieceLabel.lowercase()}", style = MaterialTheme.typography.titleSmall)
    ColorChoice(selectedIndex, allowAuto = true, onSelect = onSelect)
}

/** Una fila de opciones del monigote (cabeza, cara, ropa…). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> LookChoice(title: String, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    SectionTitle(title)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = { Text(label(option)) },
            )
        }
    }
}
