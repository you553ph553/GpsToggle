package com.example

import android.content.Intent
import androidx.car.app.Screen
import androidx.car.app.Session

class GpsCarSession : Session() {
    override fun onCreateScreen(intent: Intent): Screen {
        return GpsCarScreen(carContext)
    }
}
