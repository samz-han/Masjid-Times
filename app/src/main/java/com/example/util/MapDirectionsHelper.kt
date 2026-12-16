package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri

object MapDirectionsHelper {
    fun openDirections(
        context: Context,
        latitude: Double,
        longitude: Double,
        label: String
    ): Boolean {
        val mapsUri = Uri.parse(
            "https://www.google.com/maps/dir/?api=1&destination=$latitude,$longitude&travelmode=driving"
        )
        val googleMapsIntent = Intent(Intent.ACTION_VIEW, mapsUri).apply {
            setPackage("com.google.android.apps.maps")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            if (googleMapsIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(googleMapsIntent)
                return true
            }
        } catch (_: Exception) { }

        val browserOrChooserIntent = Intent(Intent.ACTION_VIEW, mapsUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            if (browserOrChooserIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(browserOrChooserIntent)
                return true
            }
        } catch (_: Exception) { }

        val geoUri = Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude(${Uri.encode(label)})")
        val geoIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(geoIntent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
