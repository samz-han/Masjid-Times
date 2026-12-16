package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.di.AppContainer
import com.example.ui.MasjidTimesApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = AppContainer(applicationContext)
        val initialMosqueId = intent?.getStringExtra("mosqueId")
        setContent {
            MasjidTimesApp(
                container = container,
                initialMosqueId = initialMosqueId
            )
        }
    }
}
