package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.ui.GpsToggleScreen
import com.example.ui.theme.GpsToggleTheme

class MainActivity : ComponentActivity() {

    private val viewModel: GpsToggleViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GpsToggleTheme {
                GpsToggleScreen(viewModel = viewModel)
            }
        }
    }
}
