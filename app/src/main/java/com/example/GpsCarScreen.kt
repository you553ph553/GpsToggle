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
 * forwards SurfaceCallback.onClick events to the toggles.
 */
class GpsCarScreen(
    carContext: CarContext,
) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        // NavigationTemplate requires a non-empty ActionStrip; host a compact (i) info button
        // that opens the developer contact QR code screen.
        val infoAction = Action.Builder()
            .setIcon(
                CarIcon.Builder(
                    IconCompat.createWithResource(carContext, R.drawable.ic_car_info)
                ).build()
            )
            .setOnClickListener {
                screenManager.push(DeveloperContactCarScreen(carContext))
            }
            .build()

        val actionStrip = ActionStrip.Builder()
            .addAction(infoAction)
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
