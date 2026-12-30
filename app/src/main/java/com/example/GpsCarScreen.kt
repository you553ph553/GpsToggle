package com.example

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.core.graphics.drawable.IconCompat

/**
 * Minimal NavigationTemplate hosting the custom SurfaceCallback UI without ever starting
 * a navigation session. Action.PAN is included in the map action strip so Android Auto
 * forwards SurfaceCallback.onClick events to the tiles.
 */
class GpsCarScreen(
    carContext: CarContext,
    private val onRefreshSurface: () -> Unit,
) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        val refreshAction = Action.Builder()
            .setIcon(
                CarIcon.Builder(
                    IconCompat.createWithResource(carContext, R.drawable.ic_car_refresh)
                ).build()
            )
            .setOnClickListener { onRefreshSurface() }
            .build()

        val actionStrip = ActionStrip.Builder()
            .addAction(refreshAction)
            .build()

        val mapActionStrip = ActionStrip.Builder()
            .addAction(Action.PAN)
            .build()

        return NavigationTemplate.Builder()
            .setActionStrip(actionStrip)
            .setMapActionStrip(mapActionStrip)
            .build()
    }
}
