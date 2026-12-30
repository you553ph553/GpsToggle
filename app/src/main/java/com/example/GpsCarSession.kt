package com.example

import android.content.Intent
import android.content.res.Configuration
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

class GpsCarSession : Session() {

    private var surfaceRenderer: CarSurfaceRenderer? = null

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) {
                val renderer = CarSurfaceRenderer(carContext)
                surfaceRenderer = renderer
                lifecycle.addObserver(renderer)
            }

            override fun onDestroy(owner: LifecycleOwner) {
                surfaceRenderer = null
            }
        })
    }

    override fun onCreateScreen(intent: Intent): Screen {
        return GpsCarScreen(carContext) {
            surfaceRenderer?.forceRedraw()
        }
    }

    override fun onCarConfigurationChanged(newConfig: Configuration) {
        super.onCarConfigurationChanged(newConfig)
        surfaceRenderer?.onConfigurationUpdated()
    }
}
