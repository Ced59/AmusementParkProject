package com.amusementparks.spike

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import apf.spike.AndroidDiagnosticsScreen
import apf.spike.SpikeApp
import apf.spike.isDevDiagnosticsPackage

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val start = SystemClock.elapsedRealtimeNanos()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val diagnosticsAllowed = isDevDiagnosticsPackage(packageName)
        setContent {
            var showDiagnostics by remember { mutableStateOf(false) }
            var startupProxyMs by remember { mutableStateOf<Long?>(null) }
            if (diagnosticsAllowed) {
                LaunchedEffect(Unit) {
                    withFrameNanos {
                        startupProxyMs = (SystemClock.elapsedRealtimeNanos() - start) / 1_000_000
                    }
                }
            }
            BackHandler(enabled = diagnosticsAllowed && showDiagnostics) { showDiagnostics = false }
            if (diagnosticsAllowed && showDiagnostics) {
                AndroidDiagnosticsScreen(window, startupProxyMs) { showDiagnostics = false }
            } else {
                SpikeApp(onDiagnostics = if (diagnosticsAllowed) ({ showDiagnostics = true }) else null)
            }
        }
    }
}
