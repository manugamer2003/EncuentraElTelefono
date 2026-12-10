package com.encuentraeltelefono.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.encuentraeltelefono.game.BeepVolume
import com.encuentraeltelefono.game.GamePreset
import com.encuentraeltelefono.game.GameSettings
import com.encuentraeltelefono.game.HostGame
import com.encuentraeltelefono.game.formatDuration

/** Tipo de partida y, si es personalizada, todos sus tiempos. */
@Composable
fun GameSettingsPicker(game: HostGame) {
    SectionTitle("Tipo de partida")
    ChipRow(GamePreset.entries, game.preset, { it.label }, game::choosePreset)
    Text(game.settings.summary(), style = MaterialTheme.typography.bodySmall)

    if (game.preset == GamePreset.PERSONALIZADA) {
        val custom = game.customSettings
        val update = game::updateCustom
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DurationField("Tiempo para esconder", custom.hideSec, GameSettings.HIDE_RANGE) {
                    update(game.customSettings.copy(hideSec = it))
                }
                DurationField("Cuenta atrás antes de buscar", custom.countdownSec, GameSettings.COUNTDOWN_RANGE) {
                    update(game.customSettings.copy(countdownSec = it))
                }
                DurationField("Tiempo para buscar", custom.searchSec, GameSettings.SEARCH_RANGE) {
                    update(game.customSettings.copy(searchSec = it))
                }
                DurationField("Los móviles pitan cada", custom.beepEverySec, GameSettings.BEEP_RANGE) {
                    update(game.customSettings.copy(beepEverySec = it))
                }
                Text("Volumen del pitido", style = MaterialTheme.typography.titleSmall)
                ChipRow(BeepVolume.entries, custom.beepVolume, { it.label }) {
                    update(game.customSettings.copy(beepVolume = it))
                }
                Text("Rondas (veces que busca cada uno)", style = MaterialTheme.typography.titleSmall)
                ChipRow(GameSettings.ROUND_OPTIONS, custom.rounds, { it.toString() }) {
                    update(game.customSettings.copy(rounds = it))
                }
            }
        }
    }
}

/**
 * Un tiempo que se escribe a mano: el número en la caja y, al lado, si son minutos o segundos.
 * Solo se guarda cuando el tiempo está dentro de [range]; si no, se avisa debajo.
 */
@Composable
private fun DurationField(title: String, seconds: Int, range: IntRange, onChange: (Int) -> Unit) {
    var inMinutes by rememberSaveable(title) { mutableStateOf(seconds >= 60 && seconds % 60 == 0) }
    var text by rememberSaveable(title) { mutableStateOf((if (inMinutes) seconds / 60 else seconds).toString()) }

    fun totalSeconds(value: String, minutes: Boolean): Int? =
        value.toIntOrNull()?.let { if (minutes) it * 60 else it }

    fun change(newText: String, newMinutes: Boolean) {
        text = newText
        inMinutes = newMinutes
        totalSeconds(newText, newMinutes)?.takeIf { it in range }?.let(onChange)
    }

    val valid = totalSeconds(text, inMinutes)?.let { it in range } == true

    Text(title, style = MaterialTheme.typography.titleSmall)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { typed -> change(typed.filter(Char::isDigit).take(4), inMinutes) },
            singleLine = true,
            isError = !valid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            textStyle = MaterialTheme.typography.titleLarge,
            modifier = Modifier.width(96.dp),
        )
        Column(Modifier.selectableGroup()) {
            UnitOption("minutos", selected = inMinutes) { change(text, true) }
            UnitOption("segundos", selected = !inMinutes) { change(text, false) }
        }
    }
    if (!valid) {
        Text(
            "Tiene que estar entre ${formatDuration(range.first)} y ${formatDuration(range.last)}",
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun UnitOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, modifier = Modifier.padding(start = 4.dp, end = 8.dp))
    }
}

@Composable
private fun <T> ChipRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(label(option)) })
        }
    }
}
