package com.escavadeira.controle.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

fun Modifier.tapOutside(f: () -> Unit) = this.pointerInput(Unit) { detectTapGestures { f() } }
