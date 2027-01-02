package com.example

import android.content.Intent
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
        UpdateNotificationManager.ensureChannel(this)
        UpdateCheckWorker.schedulePeriodicCheck(this)
        handleUpdateIntent(intent)
        ShizukuManager.retainClient(CLIENT_ID, this)
        viewModel.refreshStatus()
        enableEdgeToEdge()
        setContent {
            GpsToggleTheme {
                GpsToggleScreen(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        ShizukuManager.prewarm(this)
        viewModel.refreshStatus()
    }

    override fun onDestroy() {
        ShizukuManager.releaseClient(CLIENT_ID)
        super.onDestroy()
    }

    companion object {
        private const val CLIENT_ID = "main_activity"
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleUpdateIntent(intent)
    }

    private fun handleUpdateIntent(incomingIntent: Intent?) {
        val available = UpdateNotificationManager.extractUpdateFromIntent(incomingIntent) ?: return
        UpdateNotificationManager.clearUpdateExtras(incomingIntent)
        viewModel.startUpdateFromNotification(available)
    }
}
