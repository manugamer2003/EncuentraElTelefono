package com.encuentraeltelefono

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.encuentraeltelefono.game.HostGame
import com.encuentraeltelefono.game.PlayerGame

enum class Mode { HOME, HOST, PLAYER }

/** Guarda la partida en curso (sobrevive a girar la pantalla). */
class AppViewModel(app: Application) : AndroidViewModel(app) {
    var mode by mutableStateOf(Mode.HOME)
        private set
    var host by mutableStateOf<HostGame?>(null)
        private set
    var player by mutableStateOf<PlayerGame?>(null)
        private set

    /** [online]: sala por internet con código; si no, partida en la misma wifi. */
    fun becomeHost(online: Boolean = false) {
        goHome()
        host = HostGame(getApplication(), online)
        mode = Mode.HOST
    }

    fun becomePlayer() {
        goHome()
        player = PlayerGame(getApplication())
        mode = Mode.PLAYER
    }

    /** Un móvil que no juega: solo enseña la partida para verla en la tele. */
    fun becomeSpectator() {
        goHome()
        player = PlayerGame(getApplication(), spectator = true)
        mode = Mode.PLAYER
    }

    fun goHome() {
        host?.close()
        player?.close()
        host = null
        player = null
        mode = Mode.HOME
    }

    override fun onCleared() {
        goHome()
    }
}
