package com.encuentraeltelefono

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.encuentraeltelefono.ui.EncuentraTheme
import com.encuentraeltelefono.ui.HomeScreen
import com.encuentraeltelefono.ui.HostScreen
import com.encuentraeltelefono.ui.PlayerScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Durante la partida la pantalla no se apaga sola (así la conexión no se corta)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            EncuentraTheme {
                App()
            }
        }
    }
}

@Composable
private fun App(vm: AppViewModel = viewModel()) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (vm.mode) {
            Mode.HOME -> HomeScreen(onHost = vm::becomeHost, onPlayer = vm::becomePlayer, onSpectator = vm::becomeSpectator)
            Mode.HOST -> vm.host?.let { HostScreen(it, onExit = vm::goHome) }
            Mode.PLAYER -> vm.player?.let { PlayerScreen(it, onExit = vm::goHome) }
        }
    }
}
