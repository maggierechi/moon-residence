package com.moonresidence

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

// Desktop window for quick testing on a computer. The real targets are Android and iOS.
fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "Moon Residence",
        state = rememberWindowState(width = 420.dp, height = 860.dp),
    ) {
        App()
    }
}
