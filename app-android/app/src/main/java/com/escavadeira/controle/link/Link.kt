package com.escavadeira.controle.link

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

sealed interface LinkState {
    data object Idle : LinkState
    data class Connecting(val name: String) : LinkState
    data class Ready(val name: String, val demo: Boolean = false) : LinkState
    data class Failed(val reason: String) : LinkState
}

interface Link {
    val state: StateFlow<LinkState>
    val lines: SharedFlow<String>
    /** Comando que nao pode se perder (com resposta do BLE). */
    fun send(line: String)
    /** Fluxo continuo: so o valor mais novo de cada canal importa. */
    fun stream(channel: Char, line: String)
    /** Passa na frente de tudo (parada de emergencia). */
    fun urgent(line: String)
    fun close()
}
