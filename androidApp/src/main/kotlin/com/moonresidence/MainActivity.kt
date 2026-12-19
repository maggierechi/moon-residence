package com.moonresidence

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // Hardware-accelerated Canvas.drawVertices needs Android 10 (API 29) or newer.
            App(fastTriangles = Build.VERSION.SDK_INT >= 29)
        }
    }
}
