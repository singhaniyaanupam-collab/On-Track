package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ThemePreferenceRepository
import com.example.domain.model.ThemeMode
import com.example.ui.AppNavigation
import com.example.ui.theme.OnTrackTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeRepo = remember { ThemePreferenceRepository(applicationContext) }
            val themeMode by themeRepo.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            OnTrackTheme(themeMode = themeMode) {
                AppNavigation(
                    themePreferenceRepository = themeRepo,
                    themeMode = themeMode
                )
            }
        }
    }
}
