package com.github.kusl.matchthreekotlin

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.kusl.matchthreekotlin.ui.AppRoot
import com.github.kusl.matchthreekotlin.ui.theme.Skins

class MainActivity : ComponentActivity() {

    private val container: AppContainer
        get() = (application as MatchThreeApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val progress by container.progress.state.collectAsStateWithLifecycle()
            val dark = Skins.byId(progress.themeId).dark
            LaunchedEffect(dark) {
                // Status and navigation bar icons follow the skin, not the system theme.
                val style = if (dark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            AppRoot(container)
        }
    }
}
