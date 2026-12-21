package com.escavadeira.controle

import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.escavadeira.controle.link.LinkState
import com.escavadeira.controle.ui.*

class MainActivity : ComponentActivity() {
    private val vm: RobotViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideBars()
        setContent { AppTheme { Root(vm) } }
    }
    private fun hideBars() = WindowCompat.getInsetsController(window, window.decorView).run {
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; hide(WindowInsetsCompat.Type.systemBars())
    }
    override fun onWindowFocusChanged(f: Boolean) { super.onWindowFocusChanged(f); if (f) hideBars() }
    override fun onStart() { super.onStart(); vm.onForeground() }
    override fun onStop() { vm.onBackground(); super.onStop() }

    /** Controle Bluetooth fisico: manches iguais aos da tela; B = parar, L1/R1 = modo. */
    override fun dispatchGenericMotionEvent(e: MotionEvent): Boolean {
        if (e.source and InputDevice.SOURCE_JOYSTICK != InputDevice.SOURCE_JOYSTICK || e.action != MotionEvent.ACTION_MOVE) return super.dispatchGenericMotionEvent(e)
        vm.gamepad(Sticks(e.getAxisValue(MotionEvent.AXIS_X), -e.getAxisValue(MotionEvent.AXIS_Y), e.getAxisValue(MotionEvent.AXIS_Z), -e.getAxisValue(MotionEvent.AXIS_RZ)))
        return true
    }
    @android.annotation.SuppressLint("RestrictedApi") // falso positivo do lint: Activity.dispatchKeyEvent e API publica
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.source and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD && vm.ui.value.ready) {
            val act: (() -> Unit)? = when (e.keyCode) {
                KeyEvent.KEYCODE_BUTTON_B -> vm::stop
                KeyEvent.KEYCODE_BUTTON_L1 -> { { vm.setMode(Mode.DIG) } }
                KeyEvent.KEYCODE_BUTTON_R1 -> { { vm.setMode(Mode.DRIVE) } }
                else -> null
            }
            if (act != null) { if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) act(); return true }
        }
        return super.dispatchKeyEvent(e)
    }
}

@Composable
private fun Root(vm: RobotViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val snack = remember { SnackbarHostState() }
    var bad by remember { mutableStateOf(false) }
    var leave by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.notices.collect { n -> bad = n.bad; snack.currentSnackbarData?.dismiss(); snack.showSnackbar(n.text, duration = SnackbarDuration.Short) } }
    Box(Modifier.fillMaxSize()) {
        if (ui.link is LinkState.Ready) ControlScreen(vm, ui) else ConnectScreen(vm, ui)
        SnackbarHost(snack, Modifier.align(Alignment.TopCenter).padding(top = 52.dp).fillMaxWidth(.5f)) { Snackbar(it, containerColor = if (bad) C.red else C.raised, contentColor = Color.White) }
    }
    BackHandler(ui.link is LinkState.Ready) { leave = true }
    if (leave) AlertDialog({ leave = false }, title = { Text("Desconectar da escavadeira?") }, text = { Text("Os motores serão desarmados.") },
        confirmButton = { TextButton({ leave = false; vm.disconnect() }) { Text("Desconectar") } }, dismissButton = { TextButton({ leave = false }) { Text("Continuar") } })
}
