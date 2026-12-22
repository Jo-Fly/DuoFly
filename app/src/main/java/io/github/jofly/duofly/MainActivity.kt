package io.github.jofly.duofly

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.jofly.duofly.ui.DuoFlyUi
import io.github.jofly.duofly.ui.learn.LearnState
import io.github.jofly.duofly.ui.learn.LearnViewModel

class MainActivity : ComponentActivity() {
    private val learn: LearnViewModel by viewModels {
        viewModelFactory { initializer { LearnViewModel(container) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Auch hinter den drei Knöpfen soll die Farbe der Sprache zu sehen sein, kein weißer Balken.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
        // Erst zeigen, wenn die gemerkte Stelle geladen ist, damit nichts anderes aufblitzt.
        splash.setKeepOnScreenCondition { learn.state.value == LearnState.Loading }
        setContent { DuoFlyUi(container, learn) }
    }
}
