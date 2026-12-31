package com.example

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate

/**
 * Minimal NavigationTemplate hosting the custom SurfaceCallback UI without ever starting
 * a navigation session. Action.PAN is included in the map action strip so Android Auto
 * forwards SurfaceCallback.onClick events to the toggles.
 */
class GpsCarScreen(
    carContext: CarContext,
) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        // NavigationTemplate requires a non-empty ActionStrip; use APP_ICON instead of a refresh button.
        val actionStrip = ActionStrip.Builder()
            .addAction(Action.APP_ICON)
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
