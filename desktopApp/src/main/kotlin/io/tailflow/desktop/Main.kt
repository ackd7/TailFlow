package io.tailflow.desktop

import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.tailflow.TailFlowApp
import java.awt.Dimension

fun main() = application {
    val windowState = rememberWindowState(
        size = DpSize(1120.dp, 760.dp),
        position = WindowPosition.Aligned(Alignment.Center),
    )

    Window(
        onCloseRequest = ::exitApplication,
        state = windowState,
        title = "TailFlow — Tailscale & Multi-UA Downloader",
    ) {
        window.minimumSize = Dimension(680, 520)
        TailFlowApp()
    }
}
