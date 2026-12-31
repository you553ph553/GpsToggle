package com.example

import android.net.Uri
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.Template
import androidx.car.app.model.signin.QRCodeSignInMethod
import androidx.car.app.model.signin.SignInTemplate

/**
 * Android Auto developer contact screen using the native SignInTemplate QR code layout:
 * back arrow + title, French instructions + email on the left, scannable mailto QR code on the right.
 */
class DeveloperContactCarScreen(
    carContext: CarContext,
) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        val email = carContext.getString(R.string.car_contact_email)
        val qrMethod = QRCodeSignInMethod(Uri.parse("mailto:$email"))

        return SignInTemplate.Builder(qrMethod)
            .setTitle(carContext.getString(R.string.car_contact_title))
            .setHeaderAction(Action.BACK)
            .setInstructions(carContext.getString(R.string.car_contact_instructions))
            .setAdditionalText(email)
            .build()
    }
}
