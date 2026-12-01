package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import coil.Coil
import com.example.data.LuminaAppContainer
import com.example.firebase.configureAppCheck
import com.example.ui.AppNavigation
import com.example.ui.theme.LuminaWallsTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Required: Configure App Check with launch intent BEFORE setContent or any Firebase operations
        configureAppCheck(this, intent)

        // Configure shared tuned Coil ImageLoader (25% memory cache + 64MB disk cache + crossfade)
        val container = LuminaAppContainer.get(applicationContext)
        Coil.setImageLoader(container.imageLoader)

        enableEdgeToEdge()
        setContent {
            LuminaWallsTheme {
                AppNavigation()
            }
        }
    }
}
