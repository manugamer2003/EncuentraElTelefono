package com.encuentraeltelefono.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
                SettingRow("Tiempo para esconder", GameSettings.HIDE_OPTIONS, custom.hideSec, ::formatDuration) {
                    update(custom.copy(hideSec = it))
                }
                SettingRow("Cuenta atrás antes de buscar", GameSettings.COUNTDOWN_OPTIONS, custom.countdownSec, { "$it s" }) {
                    update(custom.copy(countdownSec = it))
                }
                SettingRow("Tiempo para buscar", GameSettings.SEARCH_OPTIONS, custom.searchSec, ::formatDuration) {
                    update(custom.copy(searchSec = it))
                }
                SettingRow("Pitan cada", GameSettings.BEEP_OPTIONS, custom.beepEverySec, { "$it s" }) {
                    update(custom.copy(beepEverySec = it))
                }
                SettingRow("Volumen del pitido", BeepVolume.entries, custom.beepVolume, { it.label }) {
                    update(custom.copy(beepVolume = it))
                }
                SettingRow(
                    "Rondas (veces que busca cada uno)",
                    GameSettings.ROUND_OPTIONS,
                    custom.rounds,
                    { it.toString() },
                ) {
                    update(custom.copy(rounds = it))
                }
            }
        }
    }
}

@Composable
private fun <T> SettingRow(title: String, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Text(title, style = MaterialTheme.typography.titleSmall)
    ChipRow(options, selected, label, onSelect)
}

@Composable
private fun <T> ChipRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(label(option)) })
        }
    }
}
