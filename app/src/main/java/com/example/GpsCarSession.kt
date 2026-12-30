package com.example

import android.content.Intent
import android.content.res.Configuration
import androidx.car.app.Screen
import androidx.car.app.Session

class GpsCarSession : Session() {
    override fun onCreateScreen(intent: Intent): Screen {
        return GpsCarScreen(carContext)
    }

    override fun onCarConfigurationChanged(newConfig: Configuration) {
        super.onCarConfigurationChanged(newConfig)
        // Force redraw so Material You tile icons match day/night transitions.
        carContext.getCarService(androidx.car.app.ScreenManager::class.java).top?.invalidate()
    }
}
