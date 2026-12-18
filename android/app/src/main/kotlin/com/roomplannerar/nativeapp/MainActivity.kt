package com.roomplannerar.nativeapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.nativeapp.navigation.RoomPlannerNavHost
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RoomPlannerTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    RoomPlannerNavHost()
                }
            }
        }
    }
}
