package com.yourapp
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFFB7A1FF),
                secondary = Color(0xFF65E5D1),
                background = Color(0xFF0B0B12),
                surface = Color(0xFF171722)
            )) {
                CameraCoPilotScreen()
            }
        }
    }
}